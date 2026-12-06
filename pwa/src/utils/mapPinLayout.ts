import { AnimalRecord } from '../types/models';

export interface MapCluster {
  id: string;
  lat: number;
  lng: number;
  animals: AnimalRecord[];
}

export interface SpreadPinPlacement {
  animal: AnimalRecord;
  /** Display latitude (equals animal.latitude when unspread). */
  displayLat: number;
  /** Display longitude (equals animal.longitude when unspread). */
  displayLng: number;
  /** True geographic anchor centroid of the co-located/colliding group. */
  anchorLat: number;
  anchorLng: number;
  /** True when the pin was fanned out from an overlapping/co-located stack. */
  isSpread: boolean;
  /** Stable identifier of the collision group (null when unspread). */
  groupId: string | null;
  /** All animals sharing this overlapping/co-located spot (sorted deterministically by id). */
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
 * At zoom >= 15, individual pins are returned and later spread via `spreadOverlappingPins`
 * so co-located pets never hide behind a single top marker.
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
 * Fans out co-located or screen-colliding pins into deterministic concentric rings around
 * their true GPS centroid so every pet in a shelter/street group stays visible and tappable.
 */
export function spreadOverlappingPins(
  animals: readonly AnimalRecord[],
  zoom: number,
  options?: {
    collisionRadiusPx?: number;
    minPinGapPx?: number;
  }
): SpreadPinPlacement[] {
  if (animals.length === 0) return [];

  const collisionRadiusPx = options?.collisionRadiusPx ?? 38;
  const minPinGapPx = options?.minPinGapPx ?? 44;

  // Deterministic ordering prevents pin angles from jumping on re-renders or panning
  const sorted = [...animals].sort((a, b) => a.id.localeCompare(b.id));

  interface PixelItem {
    animal: AnimalRecord;
    x: number;
    y: number;
  }
  interface PixelGroup {
    members: PixelItem[];
    sumX: number;
    sumY: number;
    anchorX: number;
    anchorY: number;
  }

  const groups: PixelGroup[] = [];

  for (const animal of sorted) {
    const { x, y } = latLngToWorldPx(animal.latitude, animal.longitude, zoom);
    let targetGroup: PixelGroup | null = null;
    let bestDist = collisionRadiusPx;

    for (const group of groups) {
      const dist = Math.hypot(x - group.anchorX, y - group.anchorY);
      if (dist <= bestDist) {
        bestDist = dist;
        targetGroup = group;
      }
    }

    if (targetGroup) {
      targetGroup.members.push({ animal, x, y });
      targetGroup.sumX += x;
      targetGroup.sumY += y;
      targetGroup.anchorX = targetGroup.sumX / targetGroup.members.length;
      targetGroup.anchorY = targetGroup.sumY / targetGroup.members.length;
    } else {
      groups.push({
        members: [{ animal, x, y }],
        sumX: x,
        sumY: y,
        anchorX: x,
        anchorY: y
      });
    }
  }

  const placements: SpreadPinPlacement[] = [];

  for (const group of groups) {
    const count = group.members.length;
    if (count === 1) {
      const only = group.members[0].animal;
      placements.push({
        animal: only,
        displayLat: only.latitude,
        displayLng: only.longitude,
        anchorLat: only.latitude,
        anchorLng: only.longitude,
        isSpread: false,
        groupId: null,
        groupAnimals: [only]
      });
      continue;
    }

    const anchorLatLng = worldPxToLatLng(group.anchorX, group.anchorY, zoom);
    const groupAnimals = group.members.map((m) => m.animal);
    const groupId = `spot_${groupAnimals[0].id}_${count}`;

    if (count === 2) {
      const radius = minPinGapPx * 0.62;
      group.members.forEach((member, idx) => {
        const angle = idx === 0 ? Math.PI : 0;
        const dx = Math.cos(angle) * radius;
        const dy = Math.sin(angle) * radius;
        const display = worldPxToLatLng(group.anchorX + dx, group.anchorY + dy, zoom);
        placements.push({
          animal: member.animal,
          displayLat: display.lat,
          displayLng: display.lng,
          anchorLat: anchorLatLng.lat,
          anchorLng: anchorLatLng.lng,
          isSpread: true,
          groupId,
          groupAnimals
        });
      });
      continue;
    }

    // Concentric rings for 3+ co-located pets: ring 0 holds up to 8, ring 1 holds 14, ring 2 holds 20...
    const ring0Count = Math.min(count, 8);
    const baseRadius = Math.max(
      minPinGapPx * 0.92,
      (ring0Count * minPinGapPx) / (2 * Math.PI)
    );
    const ringStep = minPinGapPx * 1.05;

    let cursor = 0;
    let ringIdx = 0;
    while (cursor < count) {
      const capacity = 8 + ringIdx * 6;
      const itemsInRing = Math.min(capacity, count - cursor);
      const radius = baseRadius + ringIdx * ringStep;
      const startAngle =
        -Math.PI / 2 + (ringIdx % 2 === 1 ? Math.PI / Math.max(itemsInRing, 6) : 0);

      for (let i = 0; i < itemsInRing; i++) {
        const member = group.members[cursor + i];
        const angle = startAngle + (2 * Math.PI * i) / itemsInRing;
        const dx = Math.cos(angle) * radius;
        const dy = Math.sin(angle) * radius;
        const display = worldPxToLatLng(group.anchorX + dx, group.anchorY + dy, zoom);
        placements.push({
          animal: member.animal,
          displayLat: display.lat,
          displayLng: display.lng,
          anchorLat: anchorLatLng.lat,
          anchorLng: anchorLatLng.lng,
          isSpread: true,
          groupId,
          groupAnimals
        });
      }

      cursor += itemsInRing;
      ringIdx += 1;
    }
  }

  return placements;
}
