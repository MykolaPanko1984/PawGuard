import { DEFAULT_LAT, DEFAULT_LNG } from '../types/models';

export interface MapCenter {
  lat: number;
  lng: number;
}

const MAP_CENTER_STORAGE_PREFIX = 'pawguard_map_center_v1';

function isValidMapCenter(value: unknown): value is MapCenter {
  if (!value || typeof value !== 'object') return false;
  const center = value as Partial<MapCenter>;
  return (
    typeof center.lat === 'number' &&
    Number.isFinite(center.lat) &&
    center.lat >= -85 &&
    center.lat <= 85 &&
    typeof center.lng === 'number' &&
    Number.isFinite(center.lng) &&
    center.lng >= -180 &&
    center.lng <= 180
  );
}

export function mapCenterStorageKey(userId?: string): string {
  return `${MAP_CENTER_STORAGE_PREFIX}:${userId || 'anonymous'}`;
}

export function readSavedMapCenter(storageKey: string): MapCenter | null {
  if (typeof window === 'undefined') return null;
  try {
    const stored = window.localStorage.getItem(storageKey);
    if (!stored) return null;
    const parsed: unknown = JSON.parse(stored);
    return isValidMapCenter(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

export function saveMapCenter(storageKey: string, center: MapCenter): void {
  if (typeof window === 'undefined' || !isValidMapCenter(center)) return;
  try {
    window.localStorage.setItem(storageKey, JSON.stringify(center));
  } catch {
    // Map location is an optional local preference; continue without persistence.
  }
}

export function resolveFallbackMapCenter(
  savedCenter: MapCenter | null,
  animalLocations: readonly Pick<MapCenter, 'lat' | 'lng'>[]
): MapCenter {
  if (savedCenter && isValidMapCenter(savedCenter)) return savedCenter;
  const firstValidAnimal = animalLocations.find(isValidMapCenter);
  return firstValidAnimal ?? { lat: DEFAULT_LAT, lng: DEFAULT_LNG };
}

export async function getCurrentPositionIfAlreadyGranted(): Promise<MapCenter | null> {
  if (
    typeof navigator === 'undefined' ||
    !navigator.geolocation ||
    !navigator.permissions?.query
  ) {
    return null;
  }

  try {
    const permission = await navigator.permissions.query({ name: 'geolocation' });
    if (permission.state !== 'granted') return null;

    return await new Promise<MapCenter | null>((resolve) => {
      navigator.geolocation.getCurrentPosition(
        ({ coords }) => {
          const center = { lat: coords.latitude, lng: coords.longitude };
          resolve(isValidMapCenter(center) ? center : null);
        },
        () => resolve(null),
        { enableHighAccuracy: true, timeout: 10_000 }
      );
    });
  } catch {
    return null;
  }
}
