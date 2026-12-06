import { AnimalRecord } from '../types/models';

export interface MapCluster {
  id: string;
  lat: number;
  lng: number;
  animals: AnimalRecord[];
}

export interface SpreadPinPlacement {
  animal: AnimalRecord;
  /** Display latitude (equals animal.latitude when not colliding with an earlier pin). */
  displayLat: number;
  /** Display longitude (equals animal.longitude when not colliding with an earlier pin). */
  displayLng: number;
  /** True geographic coordinate of this animal. */
  anchorLat: number;
  anchorLng: number;
  /** True when the pin was nudged slightly to keep a partial-overlap clickable face. */
  isSpread: boolean;
  /** Natural z-order index (higher = further south / rendered on top). */
  stackOrder: number;
  /** Nearby/co-located pets sharing this immediate spot (for quick < 1/N > cycling). */
  groupAnimals: AnimalRecord[];
}

const TILE_SIZE = 256;
const MAX_MERCATOR_LAT = 85.05112878;

export function latLngToWorldPx(
  lat: number,
  lng: number,
  zoom: number
): { x: number; y: number } {
  const safeLat = Number.isFinite(lat)
    ? Math.max(-MAX_MERCATOR_LAT, Math.min(MAX_MERCATOR_LAT, lat))
    : 50.4501;
  const safeLng = Number.isFinite(lng) ? Math.max(-180, Math.min(180, lng)) : 30.5234;
  const scale = TILE_SIZE * Math.pow(2, zoom);
  const x = ((safeLng + 180) / 360) * scale;
  const latRad = (safeLat * Math.PI) / 180;
  const y =
    ((1 - Math.log(Math.tan(latRad) + 1 / Math.cos(latRad)) / Math.PI) / 2) * scale;
  return { x, y };
}

export function worldPxToLatLng(
  x: number,
  y: number,
  zoom: number
): { lat: number; lng: number } {
  const scale = TILE_SIZE * Math.pow(2, zoom);
  const lng = Math.max(-180, Math.min(180, (x / scale) * 360 - 180));
  const latRad = Math.atan(Math.sinh(Math.PI * (1 - (2 * y) / scale)));
  const lat = Math.max(-85, Math.min(85, (latRad * 180) / Math.PI));
  return { lat, lng };
}

/**
 * Lightweight deterministic spatial clustering when zoomed out (< 15).
 * At zoom >= 15, individual pins are rendered via `spreadOverlappingPins` with tight
 * partial overlap so every pet stays visible right near its real GPS coordinates.
 */
export function clusterAnimalsByZoom(
  animals: readonly AnimalRecord[],
  zoom: number
): MapCluster[] {
  if (zoom >= 15 || animals.length <= 1) {
    return animals.map((a) => ({
      id: a.id,
      lat: a.latitude,
      lng: a.longitude,
      animals: [a]
    }));
  }
  const cellDeg = Math.max(0.002, 0.35 / Math.pow(2, Math.max(0, zoom - 9)));
  const buckets = new Map<string, AnimalRecord[]>();
  for (const animal of animals) {
    const gx = Math.round(animal.latitude / cellDeg);
    const gy = Math.round(animal.longitude / cellDeg);
    const key = `${gx}:${gy}`;
    const list = buckets.get(key);
    if (list) list.push(animal);
    else buckets.set(key, [animal]);
  }
  return Array.from(buckets.entries()).map(([key, list]) => {
    const lat = list.reduce((sum, a) => sum + a.latitude, 0) / list.length;
    const lng = list.reduce((sum, a) => sum + a.longitude, 0) / list.length;
    return { id: key, lat, lng, animals: list };
  });
}

/**
 * Google Maps–style tight partial-overlap pin placement:
 * - Pins that are already >= `minSeparationPx` apart stay at their EXACT real GPS coordinates.
 * - Co-located or nearly-overlapping pins nudge outward by the minimum tight distance (~22px for
 *   36px circles) so every pin shows a clean clickable face with crisp partial overlap and stays
 *   visually anchored right on its real street/building (no wide spider-web rings).
 */
export function spreadOverlappingPins(
  animals: readonly AnimalRecord[],
  zoom: number,
  options?: {
    minSeparationPx?: number;
    spotGroupRadiusPx?: number;
  }
): SpreadPinPlacement[] {
  if (animals.length === 0) return [];

  const minSeparationPx = options?.minSeparationPx ?? 22;
  const spotGroupRadiusPx = options?.spotGroupRadiusPx ?? minSeparationPx * 1.5;

  interface ProjectedItem {
    animal: AnimalRecord;
    origX: number;
    origY: number;
  }

  interface PlacedItem extends ProjectedItem {
    x: number;
    y: number;
    isSpread: boolean;
  }

  // Sort north-to-south, west-to-east, then id for stable natural 2.5D overlap order
  const projected: ProjectedItem[] = animals
    .map((animal) => {
      const { x, y } = latLngToWorldPx(animal.latitude, animal.longitude, zoom);
      return { animal, origX: x, origY: y };
    })
    .sort((a, b) => {
      if (Math.abs(a.origY - b.origY) > 0.5) return a.origY - b.origY;
      if (Math.abs(a.origX - b.origX) > 0.5) return a.origX - b.origX;
      return a.animal.id.localeCompare(b.animal.id);
    });

  const placed: PlacedItem[] = [];
  const minSepSq = minSeparationPx * minSeparationPx;

  const findNearestBlocker = (cx: number, cy: number): PlacedItem | null => {
    let best: PlacedItem | null = null;
    let bestDistSq = minSepSq;
    for (const p of placed) {
      const dx = cx - p.x;
      const dy = cy - p.y;
      const dSq = dx * dx + dy * dy;
      if (dSq < bestDistSq) {
        bestDistSq = dSq;
        best = p;
      }
    }
    return best;
  };

  for (const item of projected) {
    const initialBlocker = findNearestBlocker(item.origX, item.origY);
    if (!initialBlocker) {
      placed.push({
        ...item,
        x: item.origX,
        y: item.origY,
        isSpread: false
      });
      continue;
    }

    // Preserve natural relative direction when coordinates differ slightly; otherwise start
    // slightly down-right (~35°) for Google Maps–style staggered partial overlap.
    const rawDx = item.origX - initialBlocker.x;
    const rawDy = item.origY - initialBlocker.y;
    const baseAngle =
      Math.hypot(rawDx, rawDy) > 1.0 ? Math.atan2(rawDy, rawDx) : Math.PI * 0.22;

    let chosenX = item.origX;
    let chosenY = item.origY;
    let found = false;

    for (let ring = 1; ring <= 8 && !found; ring++) {
      const radius =
        ring === 1
          ? minSeparationPx * 1.02
          : minSeparationPx * (1.02 + (ring - 1) * 0.85);
      const steps = 8 + (ring - 1) * 6;

      // Test angles symmetrically outward from baseAngle so slight coordinate differences keep direction
      for (let s = 0; s < steps; s++) {
        const signedStep = s === 0 ? 0 : s % 2 === 1 ? Math.ceil(s / 2) : -Math.ceil(s / 2);
        const angle = baseAngle + (signedStep * 2 * Math.PI) / steps;
        const cx = item.origX + Math.cos(angle) * radius;
        const cy = item.origY + Math.sin(angle) * radius;
        if (!findNearestBlocker(cx, cy)) {
          chosenX = cx;
          chosenY = cy;
          found = true;
          break;
        }
      }
    }

    placed.push({
      ...item,
      x: chosenX,
      y: chosenY,
      isSpread: true
    });
  }

  // Group tightly co-located pets (connected within spotGroupRadiusPx) for the optional < 1/N > switcher
  const visited = new Array<boolean>(placed.length).fill(false);
  const groupByIndex = new Array<AnimalRecord[]>(placed.length);

  for (let i = 0; i < placed.length; i++) {
    if (visited[i]) continue;
    const queue = [i];
    visited[i] = true;
    const component: number[] = [];

    while (queue.length > 0) {
      const curr = queue.shift()!;
      component.push(curr);
      for (let j = 0; j < placed.length; j++) {
        if (visited[j]) continue;
        const dist = Math.hypot(
          placed[curr].origX - placed[j].origX,
          placed[curr].origY - placed[j].origY
        );
        if (dist <= spotGroupRadiusPx) {
          visited[j] = true;
          queue.push(j);
        }
      }
    }

    const groupAnimals = component
      .map((idx) => placed[idx].animal)
      .sort((a, b) => a.id.localeCompare(b.id));
    for (const idx of component) {
      groupByIndex[idx] = groupAnimals;
    }
  }

  // Order final output north-to-south by display Y so south pins overlap naturally on top
  const orderedIndices = placed
    .map((_, idx) => idx)
    .sort((a, b) => {
      if (Math.abs(placed[a].y - placed[b].y) > 0.5) return placed[a].y - placed[b].y;
      return placed[a].x - placed[b].x;
    });

  return orderedIndices.map((idx, order) => {
    const p = placed[idx];
    const display = p.isSpread
      ? worldPxToLatLng(p.x, p.y, zoom)
      : { lat: p.animal.latitude, lng: p.animal.longitude };
    return {
      animal: p.animal,
      displayLat: display.lat,
      displayLng: display.lng,
      anchorLat: p.animal.latitude,
      anchorLng: p.animal.longitude,
      isSpread: p.isSpread,
      stackOrder: order,
      groupAnimals: groupByIndex[idx]
    };
  });
}
