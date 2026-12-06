import React, { useEffect, useMemo, useRef, useState } from 'react';
import L from 'leaflet';
import {
  AlertTriangle,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  Crosshair,
  ListOrdered,
  MapPin,
  Navigation,
  Plus,
  RotateCcw,
  WifiOff,
  X
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import {
  AnimalRecord,
  STATUS_COLORS,
  formatVolunteerDisplay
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
import { clusterAnimalsByZoom, spreadOverlappingPins } from '../utils/mapPinLayout';

const PRIMARY_TILE_URL =
  import.meta.env.VITE_MAP_TILE_URL?.trim() ||
  'https://tile.openstreetmap.org/{z}/{x}/{y}.png';
const FALLBACK_OSM_TILE_URL = 'https://tile.openstreetmap.de/{z}/{x}/{y}.png';

function sterilizationBadgeStyle(status: AnimalRecord['sterilizationStatus']): string {
  switch (status) {
    case 'sterilized':
      return 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950/60 dark:text-emerald-200';
    case 'not_sterilized':
      return 'bg-amber-100 text-amber-800 dark:bg-amber-950/60 dark:text-amber-200';
    default:
      return 'bg-surface-variant text-muted-fg';
  }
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
    animals,
    filteredAnimals,
    filter,
    activeFilterCount,
    clearFilters,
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
  const [startupCenterReady, setStartupCenterReady] = useState(false);
  const mapContainerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const markersLayerRef = useRef<L.LayerGroup | null>(null);
  const userMarkerRef = useRef<L.CircleMarker | null>(null);
  const lastFittedFilterKeyRef = useRef<string | null>(null);

  const [zoom, setZoom] = useState(12);
  const [center, setCenter] = useState<{ lat: number; lng: number }>(() =>
    resolveFallbackMapCenter(initialSavedCenterRef.current, [])
  );
  const [previewAnimal, setPreviewAnimal] = useState<AnimalRecord | null>(null);
  const [sheetExpanded, setSheetExpanded] = useState(false);
  const [locating, setLocating] = useState(false);
  const [tileErrors, setTileErrors] = useState(0);
  const [pinMode, setPinMode] = useState(false);

  const showOfflineOverlay = !isOnline || tileErrors >= 4;

  // Keep previewAnimal synchronized when filters exclude it
  useEffect(() => {
    if (!previewAnimal) return;
    const stillVisible = filteredAnimals.find((a) => a.id === previewAnimal.id);
    if (!stillVisible) {
      setPreviewAnimal(null);
    } else if (stillVisible !== previewAnimal) {
      setPreviewAnimal(stillVisible);
    }
  }, [filteredAnimals, previewAnimal]);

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
    let cancelled = false;
    void getCurrentPositionIfAlreadyGranted().then((location) => {
      if (cancelled) return;
      if (location && !hasInteractedMapRef.current) {
        hasSavedCenterRef.current = true;
        setCenter(location);
        saveMapCenter(storageKey, location);
        const map = mapRef.current;
        if (map) {
          map.setView([location.lat, location.lng], 15, { animate: true });
        }
      }
      setStartupCenterReady(true);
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

  // Smart auto-fit bounds ONLY when active filter criteria change (never fights manual panning)
  const filterBoundsKey = useMemo(
    () =>
      JSON.stringify({
        q: filter.searchQuery.trim().toLowerCase(),
        sc: filter.searchScope,
        tag: filter.selectedTag,
        st: filter.status,
        sp: filter.species,
        u: filter.urgentOnly,
        uv: filter.unverifiedOnly,
        vol: filter.selectedVolunteerUid,
        vq: filter.volunteerQuery.trim().toLowerCase(),
        mine: filter.myPetsOnly,
        ster: filter.sterilizationStatus
      }),
    [
      filter.searchQuery,
      filter.searchScope,
      filter.selectedTag,
      filter.status,
      filter.species,
      filter.urgentOnly,
      filter.unverifiedOnly,
      filter.selectedVolunteerUid,
      filter.volunteerQuery,
      filter.myPetsOnly,
      filter.sterilizationStatus
    ]
  );

  useEffect(() => {
    if (!startupCenterReady || isPending || filteredAnimals.length === 0) return;
    const map = mapRef.current;
    if (!map) return;

    const isInitialLoad = lastFittedFilterKeyRef.current === null;
    if (!isInitialLoad && lastFittedFilterKeyRef.current === filterBoundsKey) return;
    lastFittedFilterKeyRef.current = filterBoundsKey;
    if (isInitialLoad && (hasSavedCenterRef.current || hasInteractedMapRef.current)) return;

    if (filteredAnimals.length === 1) {
      const only = filteredAnimals[0];
      map.setView([only.latitude, only.longitude], 15, { animate: !isInitialLoad });
      const fallback = { lat: only.latitude, lng: only.longitude };
      hasSavedCenterRef.current = true;
      setCenter(fallback);
      saveMapCenter(storageKey, fallback);
    } else {
      const bounds = L.latLngBounds(
        filteredAnimals.map((a) => [a.latitude, a.longitude] as [number, number])
      );
      if (bounds.isValid()) {
        map.fitBounds(bounds, {
          paddingTopLeft: [24, 110],
          paddingBottomRight: [24, 100],
          maxZoom: 15,
          animate: !isInitialLoad
        });
        const fallback = bounds.getCenter();
        const centerFallback = { lat: fallback.lat, lng: fallback.lng };
        hasSavedCenterRef.current = true;
        setCenter(centerFallback);
        saveMapCenter(storageKey, centerFallback);
      }
    }
  }, [filterBoundsKey, filteredAnimals, isPending, startupCenterReady, storageKey]);

  const clusters = useMemo(
    () => (isPending || zoom >= 15 ? [] : clusterAnimalsByZoom(filteredAnimals, zoom)),
    [filteredAnimals, isPending, zoom]
  );

  const spreadPlacements = useMemo(
    () => (isPending ? [] : spreadOverlappingPins(filteredAnimals, Math.max(zoom, 15))),
    [filteredAnimals, isPending, zoom]
  );

  const sameSpotAnimals = useMemo(() => {
    if (!previewAnimal) return [];
    const match = spreadPlacements.find((p) => p.animal.id === previewAnimal.id);
    return match && match.groupAnimals.length > 1 ? match.groupAnimals : [];
  }, [previewAnimal, spreadPlacements]);

  const activeSpotIndex = previewAnimal
    ? sameSpotAnimals.findIndex((a) => a.id === previewAnimal.id)
    : -1;

  // Sync clustered markers (zoom < 15) and concentric-ring spiderfied markers (zoom >= 15)
  useEffect(() => {
    const layer = markersLayerRef.current;
    const map = mapRef.current;
    if (!layer || !map) return;
    layer.clearLayers();

    const selectedId = previewAnimal?.id ?? null;

    if (zoom < 15) {
      for (const cluster of clusters) {
        if (cluster.animals.length > 1) {
          const hasUrgent = cluster.animals.some((a) => a.urgentAdoption);
          const icon = L.divIcon({
            className: 'pawguard-pin-icon',
            iconSize: [48, 48],
            iconAnchor: [24, 24],
            html: `<div data-testid="map_cluster_marker" data-cluster-count="${cluster.animals.length}" style="width:44px;height:44px;border-radius:9999px;background:${
              hasUrgent ? '#D96B43' : '#1E4D3B'
            };color:#fff;border:3px solid #fff;box-shadow:0 4px 12px rgba(0,0,0,0.28);display:flex;align-items:center;justify-content:center;font-weight:700;font-size:14px;">${
              cluster.animals.length
            }</div>`
          });
          const marker = L.marker([cluster.lat, cluster.lng], { icon });
          marker.on('click', (ev) => {
            L.DomEvent.stopPropagation(ev);
            const lats = cluster.animals.map((a) => a.latitude);
            const lngs = cluster.animals.map((a) => a.longitude);
            const latSpan = Math.max(...lats) - Math.min(...lats);
            const lngSpan = Math.max(...lngs) - Math.min(...lngs);
            if (latSpan < 0.002 && lngSpan < 0.002) {
              // Co-located pets: jump directly to zoom 16+ so all pins fan out immediately
              map.setView(
                [cluster.lat, cluster.lng],
                Math.max(16, Math.min(18, map.getZoom() + 2)),
                { animate: true }
              );
            } else {
              const clusterBounds = L.latLngBounds(
                cluster.animals.map((a) => [a.latitude, a.longitude] as [number, number])
              );
              map.fitBounds(clusterBounds, {
                paddingTopLeft: [48, 120],
                paddingBottomRight: [48, 120],
                maxZoom: 17,
                animate: true
              });
            }
          });
          marker.addTo(layer);
        } else {
          const animal = cluster.animals[0];
          const color = STATUS_COLORS[animal.status];
          const isSelected = animal.id === selectedId;
          const size = isSelected ? 42 : 36;
          const box = size + 8;
          const icon = L.divIcon({
            className: 'pawguard-pin-icon',
            iconSize: [box, box],
            iconAnchor: [box / 2, box / 2],
            html: `<div data-testid="map_pin_${animal.id}" style="width:${size}px;height:${size}px;margin:4px;border-radius:9999px;background:${color};color:#fff;border:${
              isSelected ? '3.5px solid #FDE68A' : '3px solid #fff'
            };box-shadow:0 4px 10px rgba(0,0,0,0.28);display:flex;align-items:center;justify-content:center;font-size:${
              isSelected ? 17 : 15
            }px;">${animal.species === 'CAT' ? '🐱' : '🐶'}</div>`
          });
          const marker = L.marker([animal.latitude, animal.longitude], {
            icon,
            zIndexOffset: isSelected ? 1000 : 0
          });
          marker.on('click', (ev) => {
            L.DomEvent.stopPropagation(ev);
            setSheetExpanded(false);
            setPreviewAnimal(animal);
          });
          marker.addTo(layer);
        }
      }
      return;
    }

    // Zoom >= 15: render all individual pins, fanning out co-located stacks with subtle spokes
    const drawnAnchors = new Set<string>();
    for (const placement of spreadPlacements) {
      if (placement.isSpread && placement.groupId) {
        L.polyline(
          [
            [placement.anchorLat, placement.anchorLng],
            [placement.displayLat, placement.displayLng]
          ],
          {
            color: '#1E4D3B',
            weight: 1.5,
            opacity: 0.45,
            dashArray: '3 4',
            interactive: false
          }
        ).addTo(layer);

        if (!drawnAnchors.has(placement.groupId)) {
          drawnAnchors.add(placement.groupId);
          L.circleMarker([placement.anchorLat, placement.anchorLng], {
            radius: 4.5,
            color: '#ffffff',
            weight: 2,
            fillColor: '#1E4D3B',
            fillOpacity: 0.9,
            interactive: false
          }).addTo(layer);
        }
      }
    }

    for (const placement of spreadPlacements) {
      const animal = placement.animal;
      const color = STATUS_COLORS[animal.status];
      const isSelected = animal.id === selectedId;
      const size = isSelected ? 42 : 36;
      const box = size + 8;
      const icon = L.divIcon({
        className: 'pawguard-pin-icon',
        iconSize: [box, box],
        iconAnchor: [box / 2, box / 2],
        html: `<div data-testid="map_pin_${animal.id}" data-spread="${
          placement.isSpread ? 'true' : 'false'
        }" style="width:${size}px;height:${size}px;margin:4px;border-radius:9999px;background:${color};color:#fff;border:${
          isSelected ? '3.5px solid #FDE68A' : '3px solid #fff'
        };box-shadow:0 4px 10px rgba(0,0,0,0.28);display:flex;align-items:center;justify-content:center;font-size:${
          isSelected ? 17 : 15
        }px;">${animal.species === 'CAT' ? '🐱' : '🐶'}</div>`
      });
      const marker = L.marker([placement.displayLat, placement.displayLng], {
        icon,
        zIndexOffset: isSelected ? 1000 : 0
      });
      marker.on('click', (ev) => {
        L.DomEvent.stopPropagation(ev);
        setSheetExpanded(false);
        setPreviewAnimal(animal);
      });
      marker.addTo(layer);
    }
  }, [clusters, spreadPlacements, zoom, previewAnimal?.id]);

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

  const handleFocusResultRow = (animal: AnimalRecord) => {
    setSheetExpanded(false);
    setPreviewAnimal(animal);
    const map = mapRef.current;
    if (map) {
      map.setView([animal.latitude, animal.longitude], Math.max(map.getZoom(), 15), {
        animate: true
      });
    }
  };

  const showEmptyFilterBanner =
    !isPending && animals.length > 0 && filteredAnimals.length === 0 && activeFilterCount > 0;
  const showSortedSheet =
    !isPending && !previewAnimal && !showOfflineOverlay && filteredAnimals.length > 0;

  return (
    <div className="relative isolate flex h-full w-full flex-col overflow-hidden">
      {/* Floating unified search bar (or Pending Approval banner) */}
      <div className="pointer-events-none absolute inset-x-2.5 top-2 z-[420]">
        <div className="mx-auto flex max-w-xl flex-col items-center gap-1.5">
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
          {showEmptyFilterBanner && (
            <div
              data-testid="map_empty_filter_banner"
              className="pointer-events-auto flex w-full items-center justify-between gap-2 rounded-2xl border border-border bg-surface/95 px-3.5 py-2.5 shadow-lg backdrop-blur-md"
            >
              <span className="text-xs font-medium text-muted-fg">
                {strings.mapEmptyFilterHint}
              </span>
              <button
                type="button"
                data-testid="map_reset_filters_button"
                onClick={clearFilters}
                className="inline-flex min-h-[36px] shrink-0 items-center gap-1 rounded-xl bg-primary px-3 text-xs font-semibold text-on-primary"
              >
                <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                <span>{strings.resetFiltersAction}</span>
              </button>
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

      {/* Collapsible Sorted Results Sheet (reflects active sort order on Map view) */}
      {showSortedSheet && (
        <div
          data-testid="map_results_sheet"
          className="pointer-events-auto absolute bottom-4 left-3 right-20 z-[435] mx-auto max-w-lg rounded-2xl border border-border bg-surface/95 shadow-xl backdrop-blur-md"
        >
          <button
            type="button"
            data-testid="map_results_sheet_toggle"
            aria-expanded={sheetExpanded}
            onClick={() => setSheetExpanded((prev) => !prev)}
            className="flex min-h-[46px] w-full items-center justify-between gap-2 px-3.5 py-2 text-left text-xs font-semibold text-fg"
          >
            <span className="flex min-w-0 items-center gap-2">
              <ListOrdered className="h-4 w-4 shrink-0 text-primary" aria-hidden="true" />
              <span className="truncate">
                {strings.mapSortedResultsLabel} ({filteredAnimals.length}) ·{' '}
                {strings.sortLabels[filter.sortBy]}
              </span>
            </span>
            {sheetExpanded ? (
              <ChevronDown className="h-4 w-4 shrink-0 text-muted-fg" aria-hidden="true" />
            ) : (
              <ChevronUp className="h-4 w-4 shrink-0 text-muted-fg" aria-hidden="true" />
            )}
          </button>

          {sheetExpanded && (
            <div
              data-testid="map_results_sheet_list"
              className="max-h-60 space-y-1.5 overflow-y-auto border-t border-border/70 p-2.5"
            >
              {filteredAnimals.map((animal) => (
                <button
                  key={animal.id}
                  type="button"
                  data-testid={`map_result_item_${animal.id}`}
                  onClick={() => handleFocusResultRow(animal)}
                  className="flex min-h-[48px] w-full items-center justify-between gap-2 rounded-xl border border-border/80 bg-bg px-3 py-2 text-left transition hover:border-primary"
                >
                  <div className="flex min-w-0 items-center gap-2">
                    <span className="text-base" aria-hidden="true">
                      {animal.species === 'CAT' ? '🐱' : '🐶'}
                    </span>
                    <div className="min-w-0">
                      <div className="flex items-center gap-1.5">
                        <span className="truncate text-xs font-bold text-fg">
                          {animal.name}
                        </span>
                        <span
                          data-testid={`sterilization_badge_${animal.sterilizationStatus}`}
                          className={`shrink-0 rounded-full px-1.5 py-0.5 text-[10px] font-semibold ${sterilizationBadgeStyle(
                            animal.sterilizationStatus
                          )}`}
                        >
                          {strings.sterilizationLabels[animal.sterilizationStatus]}
                        </span>
                      </div>
                      <p className="truncate text-[11px] text-muted-fg">
                        {formatVolunteerDisplay(animal.createdByName, animal.createdByEmail)}
                      </p>
                    </div>
                  </div>
                  <span
                    className="h-2.5 w-2.5 shrink-0 rounded-full"
                    style={{ backgroundColor: STATUS_COLORS[animal.status] }}
                    aria-hidden="true"
                  />
                </button>
              ))}
            </div>
          )}
        </div>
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
                <span
                  data-testid={`sterilization_badge_${previewAnimal.sterilizationStatus}`}
                  className={`rounded-full px-2 py-0.5 font-semibold ${sterilizationBadgeStyle(
                    previewAnimal.sterilizationStatus
                  )}`}
                >
                  {strings.sterilizationLabels[previewAnimal.sterilizationStatus]}
                </span>
                <span className="truncate text-muted-fg">
                  {previewAnimal.locationLabel ||
                    `${previewAnimal.latitude.toFixed(4)}, ${previewAnimal.longitude.toFixed(4)}`}
                </span>
              </div>
              {(previewAnimal.createdByName || previewAnimal.createdByEmail) && (
                <p className="mt-1 truncate text-[11px] text-muted-fg">
                  {strings.reportedByLabel}:{' '}
                  {formatVolunteerDisplay(
                    previewAnimal.createdByName,
                    previewAnimal.createdByEmail
                  )}
                </p>
              )}
            </div>

            <div className="flex shrink-0 items-center gap-1">
              {sameSpotAnimals.length > 1 && activeSpotIndex >= 0 && (
                <div
                  data-testid="map_spot_switcher"
                  className="flex items-center rounded-full border border-border bg-bg px-1 py-0.5 text-[11px] font-bold text-fg"
                >
                  <button
                    type="button"
                    data-testid="map_spot_prev_btn"
                    aria-label="Previous pet at this location"
                    onClick={() => {
                      const prevIdx =
                        (activeSpotIndex - 1 + sameSpotAnimals.length) % sameSpotAnimals.length;
                      setPreviewAnimal(sameSpotAnimals[prevIdx]);
                    }}
                    className="flex h-7 w-7 items-center justify-center rounded-full text-muted-fg hover:bg-surface-variant hover:text-fg"
                  >
                    <ChevronLeft className="h-3.5 w-3.5" />
                  </button>
                  <span data-testid="map_spot_counter" className="px-1 tabular-nums">
                    {activeSpotIndex + 1}/{sameSpotAnimals.length}
                  </span>
                  <button
                    type="button"
                    data-testid="map_spot_next_btn"
                    aria-label="Next pet at this location"
                    onClick={() => {
                      const nextIdx = (activeSpotIndex + 1) % sameSpotAnimals.length;
                      setPreviewAnimal(sameSpotAnimals[nextIdx]);
                    }}
                    className="flex h-7 w-7 items-center justify-center rounded-full text-muted-fg hover:bg-surface-variant hover:text-fg"
                  >
                    <ChevronRight className="h-3.5 w-3.5" />
                  </button>
                </div>
              )}
              <button
                type="button"
                aria-label={strings.dismiss}
                onClick={() => setPreviewAnimal(null)}
                className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full text-muted-fg hover:bg-surface-variant"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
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
