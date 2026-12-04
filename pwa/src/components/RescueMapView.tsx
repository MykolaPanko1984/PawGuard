import React, { useEffect, useMemo, useRef, useState } from 'react';
import L from 'leaflet';
import {
  AlertTriangle,
  Crosshair,
  MapPin,
  Navigation,
  Plus,
  WifiOff,
  X
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  AnimalRecord,
  STATUS_COLORS
} from '../types/models';
import { PendingApprovalBanner } from './Banners';
import { SearchFilterBar } from './SearchFilterBar';
import { BlobImage } from './BlobImage';
import { buildExternalMapsUrl } from '../utils/ios';
import {
  getCurrentPositionIfAlreadyGranted,
  mapCenterStorageKey,
  readSavedMapCenter,
  resolveFallbackMapCenter,
  saveMapCenter
} from '../utils/mapCenter';

const PRIMARY_TILE_URL =
  import.meta.env.VITE_MAP_TILE_URL?.trim() ||
  'https://tile.openstreetmap.org/{z}/{x}/{y}.png';
const FALLBACK_OSM_TILE_URL = 'https://tile.openstreetmap.de/{z}/{x}/{y}.png';

interface MapCluster {
  id: string;
  lat: number;
  lng: number;
  animals: AnimalRecord[];
}

/**
 * Lightweight deterministic spatial clustering so dense street sightings never stack into
 * untappable markers on mobile Safari.
 */
function clusterAnimalsByZoom(animals: readonly AnimalRecord[], zoom: number): MapCluster[] {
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

export const OfflineMapFallbackOverlay: React.FC<{
  lat: number;
  lng: number;
  animals: AnimalRecord[];
  onSelectAnimal: (id: string) => void;
  strings: ReturnType<typeof useApp>['strings'];
}> = ({ lat, lng, animals, onSelectAnimal, strings }) => (
  <div
    data-testid="offline_map_fallback_overlay"
    className="pointer-events-auto absolute inset-x-3 bottom-20 z-[450] max-h-[45%] overflow-y-auto rounded-2xl border border-amber-500/40 bg-surface/95 p-3.5 shadow-xl backdrop-blur-md"
  >
    <div className="flex items-start gap-2.5">
      <WifiOff className="mt-0.5 h-4 w-4 shrink-0 text-amber-600 dark:text-amber-300" />
      <div className="min-w-0 flex-1">
        <p className="font-display text-sm font-bold text-fg">{strings.offlineMapTitle}</p>
        <p className="mt-0.5 text-xs text-muted-fg">{strings.offlineMapSubtitle}</p>
        <p className="mt-1.5 inline-flex items-center gap-1 rounded-lg bg-surface-variant px-2 py-1 font-mono text-[11px] text-fg">
          <MapPin className="h-3 w-3 text-primary" />
          <span>
            {strings.coordinatesLabel}: {lat.toFixed(5)}, {lng.toFixed(5)}
          </span>
        </p>
      </div>
    </div>

    {animals.length > 0 && (
      <div className="mt-3 space-y-1.5">
        {animals.slice(0, 6).map((animal) => (
          <button
            key={animal.id}
            type="button"
            onClick={() => onSelectAnimal(animal.id)}
            className="flex min-h-[44px] w-full items-center justify-between gap-2 rounded-xl border border-border bg-bg px-3 py-2 text-left text-xs hover:border-primary"
          >
            <div className="min-w-0">
              <p className="truncate font-semibold text-fg">{animal.name}</p>
              <p className="truncate text-[11px] text-muted-fg">
                {animal.locationLabel || `${animal.latitude.toFixed(4)}, ${animal.longitude.toFixed(4)}`}
              </p>
            </div>
            <span
              className="h-2.5 w-2.5 shrink-0 rounded-full"
              style={{ backgroundColor: STATUS_COLORS[animal.status] }}
            />
          </button>
        ))}
      </div>
    )}
  </div>
);

export const RescueMapView: React.FC<{
  onCreateAtLocation: (lat: number, lng: number) => void;
}> = ({ onCreateAtLocation }) => {
  const {
    filteredAnimals,
    isPending,
    canWrite,
    isOnline,
    user,
    setSelectedAnimalId,
    strings,
    showToast
  } = useApp();

  const storageKey = mapCenterStorageKey(user?.uid);
  const initialSavedCenterRef = useRef(readSavedMapCenter(storageKey));
  const storageKeyRef = useRef(storageKey);
  storageKeyRef.current = storageKey;
  const hasSavedCenterRef = useRef(initialSavedCenterRef.current !== null);
  const hasInteractedMapRef = useRef(false);
  const mapContainerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const markersLayerRef = useRef<L.LayerGroup | null>(null);
  const userMarkerRef = useRef<L.CircleMarker | null>(null);

  const [zoom, setZoom] = useState(12);
  const [center, setCenter] = useState(() =>
    resolveFallbackMapCenter(initialSavedCenterRef.current, [])
  );
  const [previewAnimal, setPreviewAnimal] = useState<AnimalRecord | null>(null);
  const [locating, setLocating] = useState(false);
  const [tileErrors, setTileErrors] = useState(0);
  const [pinMode, setPinMode] = useState(false);

  const showOfflineOverlay = !isOnline || tileErrors >= 4;

  // Initialize Leaflet map once
  useEffect(() => {
    const el = mapContainerRef.current;
    if (!el || mapRef.current) return;

    const map = L.map(el, {
      center: [center.lat, center.lng],
      zoom: 12,
      zoomControl: false
    });
    const markMapInteraction = () => {
      hasInteractedMapRef.current = true;
    };
    el.addEventListener('pointerdown', markMapInteraction);
    el.addEventListener('wheel', markMapInteraction, { passive: true });

    let switchedToFallback = false;
    const primaryLayer = L.tileLayer(PRIMARY_TILE_URL, {
      attribution: '&copy; OpenStreetMap contributors',
      maxZoom: 19
    });
    primaryLayer.on('tileerror', () => {
      setTileErrors((c) => c + 1);
      if (!switchedToFallback && navigator.onLine && PRIMARY_TILE_URL !== FALLBACK_OSM_TILE_URL) {
        switchedToFallback = true;
        const fallbackLayer = L.tileLayer(FALLBACK_OSM_TILE_URL, {
          attribution: '&copy; OpenStreetMap contributors',
          maxZoom: 19
        });
        fallbackLayer.on('tileerror', () => setTileErrors((c) => c + 1));
        fallbackLayer.on('tileload', () => setTileErrors(0));
        fallbackLayer.addTo(map);
      }
    });
    primaryLayer.on('tileload', () => setTileErrors(0));
    primaryLayer.addTo(map);

    const markersLayer = L.layerGroup().addTo(map);
    markersLayerRef.current = markersLayer;
    mapRef.current = map;

    map.on('zoomend', () => setZoom(map.getZoom()));
    map.on('dragstart', markMapInteraction);
    map.on('moveend', () => {
      const c = map.getCenter();
      const nextCenter = { lat: c.lat, lng: c.lng };
      setCenter(nextCenter);
      if (hasInteractedMapRef.current) {
        hasSavedCenterRef.current = true;
        saveMapCenter(storageKeyRef.current, nextCenter);
      }
    });

    return () => {
      el.removeEventListener('pointerdown', markMapInteraction);
      el.removeEventListener('wheel', markMapInteraction);
      map.remove();
      mapRef.current = null;
      markersLayerRef.current = null;
    };
  }, []);

  useEffect(() => {
    const savedCenter = readSavedMapCenter(storageKey);
    hasSavedCenterRef.current = savedCenter !== null;
    hasInteractedMapRef.current = false;
    const nextCenter = resolveFallbackMapCenter(savedCenter, []);
    setCenter(nextCenter);
    mapRef.current?.setView([nextCenter.lat, nextCenter.lng], 12, { animate: false });
  }, [storageKey]);

  useEffect(() => {
    if (hasSavedCenterRef.current || hasInteractedMapRef.current || filteredAnimals.length === 0) {
      return;
    }

    const nextCenter = resolveFallbackMapCenter(
      null,
      filteredAnimals.map((animal) => ({
        lat: animal.latitude,
        lng: animal.longitude
      }))
    );
    hasSavedCenterRef.current = true;
    setCenter(nextCenter);
    saveMapCenter(storageKey, nextCenter);
    mapRef.current?.setView([nextCenter.lat, nextCenter.lng], 12, { animate: false });
  }, [filteredAnimals, storageKey]);

  useEffect(() => {
    let cancelled = false;
    void getCurrentPositionIfAlreadyGranted().then((location) => {
      if (cancelled || !location || hasInteractedMapRef.current) return;
      hasSavedCenterRef.current = true;
      setCenter(location);
      saveMapCenter(storageKey, location);
      const map = mapRef.current;
      if (map) {
        map.setView([location.lat, location.lng], 15, { animate: true });
        if (userMarkerRef.current) {
          userMarkerRef.current.setLatLng([location.lat, location.lng]);
        } else {
          userMarkerRef.current = L.circleMarker([location.lat, location.lng], {
            radius: 8,
            color: '#1E4D3B',
            fillColor: '#4CAF50',
            fillOpacity: 0.9,
            weight: 3
          }).addTo(map);
        }
      }
    });
    return () => {
      cancelled = true;
    };
  }, [storageKey]);

  // Wire tap-to-pin click handler
  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    const onClick = (e: L.LeafletMouseEvent) => {
      if ((pinMode || isPending) && canWrite) {
        setPinMode(false);
        onCreateAtLocation(e.latlng.lat, e.latlng.lng);
      } else {
        setPreviewAnimal(null);
      }
    };
    map.on('click', onClick);
    return () => {
      map.off('click', onClick);
    };
  }, [pinMode, isPending, canWrite, onCreateAtLocation]);

  const clusters = useMemo(
    () => (isPending ? [] : clusterAnimalsByZoom(filteredAnimals, zoom)),
    [filteredAnimals, isPending, zoom]
  );

  // Sync clustered markers
  useEffect(() => {
    const layer = markersLayerRef.current;
    const map = mapRef.current;
    if (!layer || !map) return;
    layer.clearLayers();

    for (const cluster of clusters) {
      if (cluster.animals.length > 1) {
        const hasUrgent = cluster.animals.some((a) => a.urgentAdoption);
        const icon = L.divIcon({
          className: 'pawguard-pin-icon',
          iconSize: [48, 48],
          iconAnchor: [24, 24],
          html: `<div style="width:44px;height:44px;border-radius:9999px;background:${
            hasUrgent ? '#D96B43' : '#1E4D3B'
          };color:#fff;border:3px solid #fff;box-shadow:0 4px 12px rgba(0,0,0,0.28);display:flex;align-items:center;justify-content:center;font-weight:700;font-size:14px;">${
            cluster.animals.length
          }</div>`
        });
        const marker = L.marker([cluster.lat, cluster.lng], { icon });
        marker.on('click', (ev) => {
          L.DomEvent.stopPropagation(ev);
          map.setView([cluster.lat, cluster.lng], Math.min(17, map.getZoom() + 2), {
            animate: true
          });
        });
        marker.addTo(layer);
      } else {
        const animal = cluster.animals[0];
        const color = STATUS_COLORS[animal.status];
        const icon = L.divIcon({
          className: 'pawguard-pin-icon',
          iconSize: [44, 44],
          iconAnchor: [22, 22],
          html: `<div style="width:36px;height:36px;margin:4px;border-radius:9999px;background:${color};color:#fff;border:3px solid #fff;box-shadow:0 4px 10px rgba(0,0,0,0.28);display:flex;align-items:center;justify-content:center;font-size:15px;">${
            animal.species === 'CAT' ? '🐱' : '🐶'
          }</div>`
        });
        const marker = L.marker([animal.latitude, animal.longitude], { icon });
        marker.on('click', (ev) => {
          L.DomEvent.stopPropagation(ev);
          setPreviewAnimal(animal);
        });
        marker.addTo(layer);
      }
    }
  }, [clusters]);

  const handleLocateMe = () => {
    if (!navigator.geolocation) {
      showToast(strings.gpsError);
      return;
    }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setLocating(false);
        const { latitude, longitude } = pos.coords;
        const nextCenter = { lat: latitude, lng: longitude };
        hasSavedCenterRef.current = true;
        hasInteractedMapRef.current = true;
        setCenter(nextCenter);
        saveMapCenter(storageKeyRef.current, nextCenter);
        const map = mapRef.current;
        if (map) {
          map.setView([latitude, longitude], 15, { animate: true });
          if (userMarkerRef.current) {
            userMarkerRef.current.setLatLng([latitude, longitude]);
          } else {
            userMarkerRef.current = L.circleMarker([latitude, longitude], {
              radius: 8,
              color: '#1E4D3B',
              fillColor: '#4CAF50',
              fillOpacity: 0.9,
              weight: 3
            }).addTo(map);
          }
        }
      },
      () => {
        setLocating(false);
        showToast(strings.gpsError);
      },
      { enableHighAccuracy: true, timeout: 10_000 }
    );
  };

  return (
    <div className="relative isolate flex h-full w-full flex-col overflow-hidden">
      {/* Floating unified search bar (or Pending Approval banner) */}
      <div className="pointer-events-none absolute inset-x-3 top-3 z-[420]">
        <div className="mx-auto flex max-w-xl flex-col items-center gap-2">
          <div className="pointer-events-auto w-full">
            {isPending ? (
              <PendingApprovalBanner strings={strings} subtitle={strings.pendingEmptyMapSubtitle} />
            ) : (
              <SearchFilterBar compact searchInputTestId="map_search_input" />
            )}
          </div>
          {pinMode && (
            <div className="pointer-events-auto rounded-full bg-primary px-4 py-2 text-xs font-semibold text-on-primary shadow-lg">
              {strings.tapMapToPin}
            </div>
          )}
        </div>
      </div>

      {/* Map canvas */}
      <div ref={mapContainerRef} className="h-full w-full flex-1" data-testid="rescue_map_canvas" />

      {/* Offline GPS & Address Fallback Overlay */}
      {showOfflineOverlay && (
        <OfflineMapFallbackOverlay
          lat={center.lat}
          lng={center.lng}
          animals={isPending ? [] : filteredAnimals}
          onSelectAnimal={setSelectedAnimalId}
          strings={strings}
        />
      )}

      {/* Floating Map Action Controls */}
      <div className="absolute bottom-4 right-3 z-[440] flex flex-col gap-2.5">
        <button
          type="button"
          onClick={handleLocateMe}
          disabled={locating}
          data-testid="map_my_gps_button"
          aria-label={strings.myGps}
          className="flex h-12 w-12 items-center justify-center rounded-2xl border border-border bg-surface text-primary shadow-lg hover:bg-surface-variant active:scale-95"
        >
          <Crosshair className={`h-5 w-5 ${locating ? 'animate-spin' : ''}`} />
        </button>

        {canWrite && (
          <button
            type="button"
            onClick={() => setPinMode((prev) => !prev)}
            data-testid="map_pin_mode_button"
            aria-label={strings.tapMapToPin}
            className={`flex h-12 w-12 items-center justify-center rounded-2xl shadow-lg active:scale-95 ${
              pinMode
                ? 'bg-secondary text-white'
                : 'border border-border bg-surface text-primary hover:bg-surface-variant'
            }`}
          >
            <MapPin className="h-5 w-5" />
          </button>
        )}

        {canWrite && (
          <button
            type="button"
            onClick={() => onCreateAtLocation(center.lat, center.lng)}
            data-testid="map_add_animal_fab"
            aria-label={strings.addAnimal}
            className="flex h-14 w-14 items-center justify-center rounded-2xl bg-primary text-on-primary shadow-xl transition hover:opacity-95 active:scale-95"
          >
            <Plus className="h-6 w-6" />
          </button>
        )}
      </div>

      {/* Bottom pin preview sheet */}
      {previewAnimal && (
        <div
          data-testid="map_preview_card"
          className="absolute inset-x-3 bottom-4 z-[460] mx-auto max-w-xl rounded-2xl border border-border bg-surface p-3.5 shadow-2xl"
        >
          <div className="flex items-start gap-3">
            {previewAnimal.coverPhotoBase64 ? (
              <BlobImage
                base64={previewAnimal.coverPhotoBase64}
                alt={previewAnimal.name}
                className="h-16 w-16 shrink-0 rounded-xl object-cover"
              />
            ) : (
              <div className="flex h-16 w-16 shrink-0 items-center justify-center rounded-xl bg-surface-variant text-2xl">
                {previewAnimal.species === 'CAT' ? '🐱' : '🐶'}
              </div>
            )}

            <div className="min-w-0 flex-1">
              <div className="flex items-center gap-2">
                <h3 className="truncate font-display text-base font-bold text-fg">
                  {previewAnimal.name}
                </h3>
                {previewAnimal.urgentAdoption && (
                  <span className="inline-flex items-center gap-0.5 rounded-full bg-secondary px-2 py-0.5 text-[10px] font-bold text-white">
                    <AlertTriangle className="h-2.5 w-2.5" />
                    {strings.urgentBadge}
                  </span>
                )}
              </div>
              <div className="mt-1 flex flex-wrap items-center gap-1.5 text-xs">
                <span
                  className="rounded-full px-2 py-0.5 font-semibold text-white"
                  style={{ backgroundColor: STATUS_COLORS[previewAnimal.status] }}
                >
                  {strings.statusLabels[previewAnimal.status]}
                </span>
                <span className="truncate text-muted-fg">
                  {previewAnimal.locationLabel ||
                    `${previewAnimal.latitude.toFixed(4)}, ${previewAnimal.longitude.toFixed(4)}`}
                </span>
              </div>
            </div>

            <button
              type="button"
              aria-label={strings.dismiss}
              onClick={() => setPreviewAnimal(null)}
              className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-muted-fg hover:bg-surface-variant"
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          <div className="mt-3 flex items-center gap-2">
            <button
              type="button"
              onClick={() => setSelectedAnimalId(previewAnimal.id)}
              className="min-h-[44px] flex-1 rounded-xl bg-primary px-4 text-sm font-semibold text-on-primary"
            >
              {strings.tabAnimals} / Details
            </button>
            <a
              href={buildExternalMapsUrl(
                previewAnimal.latitude,
                previewAnimal.longitude,
                previewAnimal.locationLabel || previewAnimal.name
              )}
              target="_blank"
              rel="noreferrer"
              className="flex min-h-[44px] items-center gap-1.5 rounded-xl border border-border bg-bg px-3.5 text-xs font-semibold text-fg"
            >
              <Navigation className="h-4 w-4 text-primary" />
              <span>{strings.openInMaps}</span>
            </a>
          </div>
        </div>
      )}
    </div>
  );
};
