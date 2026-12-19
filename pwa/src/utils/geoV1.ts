import { distanceBetween, geohashForLocation, geohashQueryBounds } from 'geofire-common';
import {
  AnimalRecord,
  GEOHASH_PRECISION,
  PUBLIC_COORD_ROUND_STEP,
  safeLat,
  safeLng
} from '../types/models';

export const MAP_QUERY_PAGE_LIMIT = 50;

export interface RoundedCoordinates {
  latitude: number;
  longitude: number;
}

export type GeohashBound = readonly [startHash: string, endHash: string];

export interface GeoQueryMergeResult<T> {
  animals: T[];
  isTruncated: boolean;
}

/**
 * Rounds a coordinate to the 0.005° public grid (~365–555 m at ~48.9° N)
 * while eliminating IEEE-754 floating-point tails and -0.
 */
export function roundCoord005(value: number): number {
  const stepped = Math.round(value / PUBLIC_COORD_ROUND_STEP) * PUBLIC_COORD_ROUND_STEP;
  const rounded = Math.round(stepped * 1000) / 1000;
  return rounded === 0 ? 0 : rounded;
}

export function roundPublicCoordinates(latitude: number, longitude: number): RoundedCoordinates {
  return {
    latitude: roundCoord005(safeLat(latitude)),
    longitude: roundCoord005(safeLng(longitude))
  };
}

/**
 * Computes the public 6-character geohash strictly from the 0.005°-rounded coordinates
 * (never from exact GPS coordinates) so exact locations cannot be reconstructed from geohash.
 */
export function computePublicGeohash6(exactLatitude: number, exactLongitude: number): string {
  const rounded = roundPublicCoordinates(exactLatitude, exactLongitude);
  return geohashForLocation([rounded.latitude, rounded.longitude], GEOHASH_PRECISION).slice(
    0,
    GEOHASH_PRECISION
  );
}

/**
 * Normalizes geofire query bounds to match 6-character stored geohashes:
 * 1. Strip any trailing '~' from startHash and endHash.
 * 2. Truncate both to at most 6 characters.
 * 3. Append '~' to endHash.
 * 4. Sort ascending by start, deduplicate, and merge overlapping intervals
 *    (nextStart <= currentEnd) using lexicographical max(currentEnd, nextEnd).
 */
export function normalizeGeohashBounds6(
  rawBounds: readonly (readonly [string, string])[]
): GeohashBound[] {
  if (rawBounds.length === 0) return [];

  const normalized: Array<[string, string]> = [];
  for (const [rawStart, rawEnd] of rawBounds) {
    const cleanStart = rawStart.replace(/~+$/, '').slice(0, GEOHASH_PRECISION);
    const cleanEnd = rawEnd.replace(/~+$/, '').slice(0, GEOHASH_PRECISION);
    const start = cleanStart <= cleanEnd ? cleanStart : cleanEnd;
    const endBase = cleanStart <= cleanEnd ? cleanEnd : cleanStart;
    normalized.push([start, `${endBase}~`]);
  }

  normalized.sort((a, b) => {
    if (a[0] < b[0]) return -1;
    if (a[0] > b[0]) return 1;
    if (a[1] < b[1]) return -1;
    if (a[1] > b[1]) return 1;
    return 0;
  });

  const merged: Array<[string, string]> = [];
  for (const [nextStart, nextEnd] of normalized) {
    if (merged.length === 0) {
      merged.push([nextStart, nextEnd]);
      continue;
    }
    const current = merged[merged.length - 1];
    if (nextStart <= current[1]) {
      // Lexicographical maximum so a nested shorter interval never shrinks a wider one.
      if (nextEnd > current[1]) {
        current[1] = nextEnd;
      }
    } else {
      merged.push([nextStart, nextEnd]);
    }
  }

  return merged;
}

export function getNormalizedGeohashBounds6(
  centerLatitude: number,
  centerLongitude: number,
  radiusMeters: number
): GeohashBound[] {
  const safeRadius = Number.isFinite(radiusMeters) ? Math.max(1, radiusMeters) : 1000;
  const raw = geohashQueryBounds([safeLat(centerLatitude), safeLng(centerLongitude)], safeRadius);
  return normalizeGeohashBounds6(raw);
}

/**
 * Great-circle distance in meters using geofire-common's distanceBetween (which returns km).
 */
export function distanceMetersBetween(
  lat1: number,
  lng1: number,
  lat2: number,
  lng2: number
): number {
  return distanceBetween([lat1, lng1], [lat2, lng2]) * 1000;
}

function animalSortTimestampMs(animal: Pick<AnimalRecord, 'updatedAt' | 'createdAt'>): number {
  const ts = animal.updatedAt ?? animal.createdAt;
  if (!ts) return 0;
  return ts.seconds * 1000 + Math.floor(ts.nanoseconds / 1_000_000);
}

export function filterAndDedupeGeoAnimals<
  T extends Pick<AnimalRecord, 'id' | 'latitude' | 'longitude' | 'updatedAt' | 'createdAt'>
>(
  chunks: readonly (readonly T[])[],
  centerLatitude: number,
  centerLongitude: number,
  radiusMeters: number,
  pageLimit: number = MAP_QUERY_PAGE_LIMIT
): GeoQueryMergeResult<T> {
  const isTruncated = chunks.some((chunk) => chunk.length >= pageLimit);
  const byId = new Map<string, T>();

  for (const chunk of chunks) {
    for (const item of chunk) {
      const prev = byId.get(item.id);
      if (!prev || animalSortTimestampMs(item) > animalSortTimestampMs(prev)) {
        byId.set(item.id, item);
      }
    }
  }

  const cLat = safeLat(centerLatitude);
  const cLng = safeLng(centerLongitude);
  const maxRadius = Number.isFinite(radiusMeters) ? Math.max(0, radiusMeters) : 0;

  const filtered = Array.from(byId.values())
    .filter((animal) => distanceMetersBetween(cLat, cLng, animal.latitude, animal.longitude) <= maxRadius)
    .sort((a, b) => {
      const diff = animalSortTimestampMs(b) - animalSortTimestampMs(a);
      if (diff !== 0) return diff;
      return a.id.localeCompare(b.id);
    });

  return { animals: filtered, isTruncated };
}

export function dedupeAndSortAnimalsDesc<
  T extends Pick<AnimalRecord, 'id' | 'updatedAt' | 'createdAt'>
>(chunks: readonly (readonly T[])[], pageLimit: number = MAP_QUERY_PAGE_LIMIT): GeoQueryMergeResult<T> {
  const isTruncated = chunks.some((chunk) => chunk.length >= pageLimit);
  const byId = new Map<string, T>();

  for (const chunk of chunks) {
    for (const item of chunk) {
      const prev = byId.get(item.id);
      if (!prev || animalSortTimestampMs(item) > animalSortTimestampMs(prev)) {
        byId.set(item.id, item);
      }
    }
  }

  const animals = Array.from(byId.values()).sort((a, b) => {
    const diff = animalSortTimestampMs(b) - animalSortTimestampMs(a);
    if (diff !== 0) return diff;
    return a.id.localeCompare(b.id);
  });

  return { animals, isTruncated };
}
