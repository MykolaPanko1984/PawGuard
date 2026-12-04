import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  getCurrentPositionIfAlreadyGranted,
  mapCenterStorageKey,
  readSavedMapCenter,
  resolveFallbackMapCenter,
  saveMapCenter
} from '../utils/mapCenter';

const originalPermissions = Object.getOwnPropertyDescriptor(navigator, 'permissions');
const originalGeolocation = Object.getOwnPropertyDescriptor(navigator, 'geolocation');

afterEach(() => {
  if (originalPermissions) {
    Object.defineProperty(navigator, 'permissions', originalPermissions);
  } else {
    Reflect.deleteProperty(navigator, 'permissions');
  }
  if (originalGeolocation) {
    Object.defineProperty(navigator, 'geolocation', originalGeolocation);
  } else {
    Reflect.deleteProperty(navigator, 'geolocation');
  }
  window.localStorage.clear();
  vi.restoreAllMocks();
});

describe('map center preferences', () => {
  it('uses a saved center, then an animal location, then Kyiv as the fallback', () => {
    expect(
      resolveFallbackMapCenter({ lat: 48.9226, lng: 24.7111 }, [
        { lat: 50.4501, lng: 30.5234 }
      ])
    ).toEqual({ lat: 48.9226, lng: 24.7111 });
    expect(resolveFallbackMapCenter(null, [{ lat: 48.9226, lng: 24.7111 }])).toEqual({
      lat: 48.9226,
      lng: 24.7111
    });
    expect(resolveFallbackMapCenter(null, [])).toEqual({ lat: 50.4501, lng: 30.5234 });
  });

  it('keeps centers in local storage separately per signed-in user', () => {
    const storageKey = mapCenterStorageKey('user-123');
    saveMapCenter(storageKey, { lat: 48.9226, lng: 24.7111 });

    expect(readSavedMapCenter(storageKey)).toEqual({ lat: 48.9226, lng: 24.7111 });
    expect(readSavedMapCenter(mapCenterStorageKey('another-user'))).toBeNull();
  });

  it('does not request geolocation unless the permission is already granted', async () => {
    const getCurrentPosition = vi.fn();
    Object.defineProperty(navigator, 'permissions', {
      configurable: true,
      value: { query: vi.fn().mockResolvedValue({ state: 'prompt' }) }
    });
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition }
    });

    await expect(getCurrentPositionIfAlreadyGranted()).resolves.toBeNull();
    expect(getCurrentPosition).not.toHaveBeenCalled();
  });

  it('uses GPS when permission is already granted', async () => {
    Object.defineProperty(navigator, 'permissions', {
      configurable: true,
      value: { query: vi.fn().mockResolvedValue({ state: 'granted' }) }
    });
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: vi.fn((success: PositionCallback) =>
          success({
            coords: { latitude: 48.9226, longitude: 24.7111 }
          } as GeolocationPosition)
        )
      }
    });

    await expect(getCurrentPositionIfAlreadyGranted()).resolves.toEqual({
      lat: 48.9226,
      lng: 24.7111
    });
  });
});
