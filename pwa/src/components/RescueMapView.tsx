import React, { useEffect, useMemo, useRef, useState } from 'react';
import L from 'leaflet';
import {
  AlertTriangle,
  Check,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  Crosshair,
  ListOrdered,
  Lock,
  MapPin,
  Move,
  Navigation,
  Plus,
  RotateCcw,
  Search,
  Users,
  WifiOff,
  X
} from 'lucide-react';
import { useApp } from '../context/AppContext';
import { updateAnimalLocation } from '../firebase/repository';
import {
  AnimalRecord,
  STATUS_COLORS,
  formatVolunteerDisplay
} from '../types/models';
import { distanceMetersBetween } from '../utils/geoV1';
import { PendingApprovalBanner, UnverifiedSubmissionBadge } from './Banners';
import { SearchFilterBar } from './SearchFilterBar';
import { BlobImage } from './BlobImage';
import { InfoTooltip } from './InfoTooltip';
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
              <div className="flex flex-wrap items-center gap-1.5">
                <p className="truncate font-semibold text-fg">{animal.name}</p>
                {!animal.createdByApprovedUser && <UnverifiedSubmissionBadge strings={strings} />}
              </div>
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
    firebase,
    profile,
    animals,
    filteredAnimals,
    filter,
    activeFilterCount,
    clearFilters,
    isPending,
    canWrite,
    isAdmin,
    isOnline,
    user,
    setSelectedAnimalId,
    teamsMap,
    userTeamIds,
    catalogMode,
    setCatalogMode,
    myTeamAnimals,
    myTeamLoading,
    isAreaTruncated,
    areaSearchLoading,
    areaSearchCooldownUntil,
    searchPublicArea,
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
  const movingMarkerRef = useRef<L.Marker | null>(null);
  const isDraggingPinRef = useRef(false);
  const userMarkerRef = useRef<L.CircleMarker | null>(null);
  const lastFittedFilterKeyRef = useRef<string | null>(null);

  const [zoom, setZoom] = useState(12);
  const [center, setCenter] = useState<{ lat: number; lng: number }>(() =>
    resolveFallbackMapCenter(initialSavedCenterRef.current, [])
  );
  const lastSearchedCenterRef = useRef<{ lat: number; lng: number }>(center);
  const lastSearchedZoomRef = useRef<number>(12);
  const [showSearchAreaBtn, setShowSearchAreaBtn] = useState(false);
  const [cooldownNow, setCooldownNow] = useState(() => Date.now());
  const [previewAnimal, setPreviewAnimal] = useState<AnimalRecord | null>(null);
  const [movingPin, setMovingPin] = useState<{
    animal: AnimalRecord;
    lat: number;
    lng: number;
  } | null>(null);
  const [savingPinLocation, setSavingPinLocation] = useState(false);
  const [sheetExpanded, setSheetExpanded] = useState(false);
  const [locating, setLocating] = useState(false);
  const [tileErrors, setTileErrors] = useState(0);
  const [pinMode, setPinMode] = useState(false);
  const isMovingPinRef = useRef(false);
  isMovingPinRef.current = movingPin !== null;

  const isAreaSearchOnCooldown = areaSearchCooldownUntil > cooldownNow;
  useEffect(() => {
    if (areaSearchCooldownUntil <= Date.now()) return;
    setCooldownNow(Date.now());
    const remaining = Math.max(50, areaSearchCooldownUntil - Date.now() + 30);
    const timer = window.setTimeout(() => setCooldownNow(Date.now()), remaining);
    return () => window.clearTimeout(timer);
  }, [areaSearchCooldownUntil]);

  const computeViewportRadiusMeters = (): number => {
    const map = mapRef.current;
    if (!map) return 15_000;
    const bounds = map.getBounds();
    const c = map.getCenter();
    const ne = bounds.getNorthEast();
    const dist = distanceMetersBetween(c.lat, c.lng, ne.lat, ne.lng);
    return Math.max(1_000, Math.min(50_000, Math.round(dist)));
  };

  const handleSearchThisArea = async () => {
    if (areaSearchLoading || isAreaSearchOnCooldown) return;
    const map = mapRef.current;
    const targetCenter = map ? { lat: map.getCenter().lat, lng: map.getCenter().lng } : center;
    const targetZoom = map ? map.getZoom() : zoom;
    const radiusMeters = computeViewportRadiusMeters();
    lastSearchedCenterRef.current = targetCenter;
    lastSearchedZoomRef.current = targetZoom;
    setShowSearchAreaBtn(false);
    await searchPublicArea(targetCenter.lat, targetCenter.lng, radiusMeters);
  };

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

    map.on('zoomend', () => {
      const nextZoom = map.getZoom();
      setZoom(nextZoom);
      if (hasInteractedMapRef.current && Math.abs(nextZoom - lastSearchedZoomRef.current) >= 1) {
        setShowSearchAreaBtn(true);
      }
    });
    map.on('dragstart', markMapInteraction);
    map.on('moveend', () => {
      const c = map.getCenter();
      const nextCenter = { lat: c.lat, lng: c.lng };
      setCenter(nextCenter);
      if (hasInteractedMapRef.current) {
        hasSavedCenterRef.current = true;
        saveMapCenter(storageKeyRef.current, nextCenter);
        const movedMeters = distanceMetersBetween(
          lastSearchedCenterRef.current.lat,
          lastSearchedCenterRef.current.lng,
          nextCenter.lat,
          nextCenter.lng
        );
        if (movedMeters >= 300 || Math.abs(map.getZoom() - lastSearchedZoomRef.current) >= 1) {
          setShowSearchAreaBtn(true);
        }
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
    lastFittedFilterKeyRef.current = null;
    setPreviewAnimal(null);
    setSheetExpanded(false);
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

  // Wire tap-to-pin & move-pin click handler
  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    const onClick = (e: L.LeafletMouseEvent) => {
      if (movingPin) {
        if (!savingPinLocation) {
          setMovingPin((prev) =>
            prev ? { ...prev, lat: e.latlng.lat, lng: e.latlng.lng } : null
          );
        }
      } else if ((pinMode || isPending) && canWrite) {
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
  }, [movingPin !== null, savingPinLocation, pinMode, isPending, canWrite, onCreateAtLocation]);

  // Manage dedicated draggable Leaflet marker when moving an existing pet pin
  const movingAnimalId = movingPin?.animal.id ?? null;
  const movingAnimalSpecies = movingPin?.animal.species ?? 'DOG';
  useEffect(() => {
    const map = mapRef.current;
    if (movingMarkerRef.current) {
      movingMarkerRef.current.remove();
      movingMarkerRef.current = null;
    }
    if (!map || !movingAnimalId || !movingPin) return;

    const icon = L.divIcon({
      className: 'pawguard-pin-icon',
      iconSize: [48, 48],
      iconAnchor: [24, 24],
      html: `<div data-testid="map_moving_pin" style="width:46px;height:46px;border-radius:9999px;background:#D96B43;color:#fff;border:3px solid #FDE68A;box-shadow:0 6px 18px rgba(0,0,0,0.42);display:flex;align-items:center;justify-content:center;font-size:20px;cursor:grab;">${
        movingAnimalSpecies === 'CAT' ? '🐱' : '🐶'
      }</div>`
    });
    const marker = L.marker([movingPin.lat, movingPin.lng], {
      icon,
      draggable: true,
      zIndexOffset: 2000
    });
    marker.on('dragstart', () => {
      isDraggingPinRef.current = true;
    });
    marker.on('drag', () => {
      const pos = marker.getLatLng();
      setMovingPin((prev) => (prev ? { ...prev, lat: pos.lat, lng: pos.lng } : null));
    });
    marker.on('dragend', () => {
      isDraggingPinRef.current = false;
      const pos = marker.getLatLng();
      setMovingPin((prev) => (prev ? { ...prev, lat: pos.lat, lng: pos.lng } : null));
    });
    marker.addTo(map);
    movingMarkerRef.current = marker;

    return () => {
      isDraggingPinRef.current = false;
      marker.remove();
      if (movingMarkerRef.current === marker) {
        movingMarkerRef.current = null;
      }
    };
  }, [movingAnimalId, movingAnimalSpecies]);

  // Keep draggable marker synced when user taps the map to reposition it
  useEffect(() => {
    if (!movingMarkerRef.current || !movingPin || isDraggingPinRef.current) return;
    movingMarkerRef.current.setLatLng([movingPin.lat, movingPin.lng]);
  }, [movingPin?.lat, movingPin?.lng]);

  // Smart auto-fit bounds ONLY when active filter criteria change (never fights manual panning)
  const filterBoundsKey = useMemo(
    () =>
      JSON.stringify({
        q: filter.searchQuery.trim().toLowerCase(),
        sc: filter.searchScope,
        tag: filter.selectedTag,
        st: filter.status,
        sp: filter.species,
        sx: filter.sex,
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
      filter.sex,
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

  const staticMapAnimals = useMemo(
    () =>
      movingAnimalId
        ? filteredAnimals.filter((a) => a.id !== movingAnimalId)
        : filteredAnimals,
    [filteredAnimals, movingAnimalId]
  );

  const clusters = useMemo(
    () => (isPending || zoom >= 15 ? [] : clusterAnimalsByZoom(staticMapAnimals, zoom)),
    [staticMapAnimals, isPending, zoom]
  );

  const spreadPlacements = useMemo(
    () => (isPending ? [] : spreadOverlappingPins(staticMapAnimals, Math.max(zoom, 15))),
    [staticMapAnimals, isPending, zoom]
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
          const hasUnverified = cluster.animals.some((a) => !a.createdByApprovedUser);
          const unverifiedBadgeHtml = hasUnverified
            ? `<span style="position:absolute;top:-3px;right:-3px;width:16px;height:16px;border-radius:9999px;background:#F59E0B;color:#fff;border:2px solid #fff;font-size:10px;font-weight:800;display:flex;align-items:center;justify-content:center;line-height:1;">!</span>`
            : '';
          const icon = L.divIcon({
            className: 'pawguard-pin-icon',
            iconSize: [48, 48],
            iconAnchor: [24, 24],
            html: `<div data-testid="map_cluster_marker" data-cluster-count="${cluster.animals.length}" data-has-unverified="${
              hasUnverified ? 'true' : 'false'
            }" style="position:relative;width:44px;height:44px;border-radius:9999px;background:${
              hasUrgent ? '#D96B43' : '#1E4D3B'
            };color:#fff;border:3px solid ${
              hasUnverified ? '#F59E0B' : '#fff'
            };box-shadow:0 4px 12px rgba(0,0,0,0.28);display:flex;align-items:center;justify-content:center;font-weight:700;font-size:14px;">${
              cluster.animals.length
            }${unverifiedBadgeHtml}</div>`
          });
          const marker = L.marker([cluster.lat, cluster.lng], { icon });
          marker.on('click', (ev) => {
            L.DomEvent.stopPropagation(ev);
            const lats = cluster.animals.map((a) => a.latitude);
            const lngs = cluster.animals.map((a) => a.longitude);
            const latSpan = Math.max(...lats) - Math.min(...lats);
            const lngSpan = Math.max(...lngs) - Math.min(...lngs);
            if (latSpan < 0.002 && lngSpan < 0.002) {
              // Co-located pets: jump directly to zoom 16+ so all pins show with tight partial overlap
              map.setView(
                [cluster.lat, cluster.lng],
                Math.max(16, Math.min(18, map.getZoom() + 2)),
                { animate: true }
              );
            } else {
              const clusterBounds = L.latLngBounds(
                cluster.animals.map((a) => [a.latitude, a.longitude] as [number, number])
              );
              const targetZoom = Math.max(
                15,
                Math.min(17, map.getBoundsZoom(clusterBounds, false, L.point(96, 220)))
              );
              map.setView(clusterBounds.getCenter(), targetZoom, { animate: true });
            }
          });
          marker.addTo(layer);
        } else {
          const animal = cluster.animals[0];
          const color = STATUS_COLORS[animal.status];
          const isSelected = animal.id === selectedId;
          const isUnverified = !animal.createdByApprovedUser;
          const size = isSelected ? 42 : 36;
          const borderStyle = isSelected
            ? '3px solid #FDE68A'
            : isUnverified
              ? '2.5px solid #F59E0B'
              : '2.5px solid #fff';
          const unverifiedDot = isUnverified
            ? `<span data-testid="map_pin_unverified_${animal.id}" style="position:absolute;top:-4px;right:-4px;width:16px;height:16px;border-radius:9999px;background:#F59E0B;color:#fff;border:1.5px solid #fff;font-size:10px;font-weight:800;display:flex;align-items:center;justify-content:center;line-height:1;">!</span>`
            : '';
          const icon = L.divIcon({
            className: 'pawguard-pin-icon',
            iconSize: [size, size],
            iconAnchor: [size / 2, size / 2],
            html: `<div data-testid="map_pin_${animal.id}" data-unverified="${
              isUnverified ? 'true' : 'false'
            }" style="position:relative;width:${size}px;height:${size}px;border-radius:9999px;background:${color};color:#fff;border:${borderStyle};box-shadow:0 2px 7px rgba(0,0,0,0.34);display:flex;align-items:center;justify-content:center;font-size:${
              isSelected ? 17 : 15
            }px;cursor:pointer;">${animal.species === 'CAT' ? '🐱' : '🐶'}${unverifiedDot}</div>`
          });
          const marker = L.marker([animal.latitude, animal.longitude], {
            icon,
            zIndexOffset: isSelected ? 1000 : 0
          });
          marker.on('click', (ev) => {
            L.DomEvent.stopPropagation(ev);
            if (isMovingPinRef.current) return;
            setSheetExpanded(false);
            setPreviewAnimal(animal);
          });
          marker.addTo(layer);
        }
      }
      return;
    }

    // Zoom >= 15: render every pet cleanly with tight partial overlap (no spider-web lines)
    for (const placement of spreadPlacements) {
      const animal = placement.animal;
      const color = STATUS_COLORS[animal.status];
      const isSelected = animal.id === selectedId;
      const isUnverified = !animal.createdByApprovedUser;
      const size = isSelected ? 42 : 36;
      const borderStyle = isSelected
        ? '3px solid #FDE68A'
        : isUnverified
          ? '2.5px solid #F59E0B'
          : '2.5px solid #fff';
      const unverifiedDot = isUnverified
        ? `<span data-testid="map_pin_unverified_${animal.id}" style="position:absolute;top:-4px;right:-4px;width:16px;height:16px;border-radius:9999px;background:#F59E0B;color:#fff;border:1.5px solid #fff;font-size:10px;font-weight:800;display:flex;align-items:center;justify-content:center;line-height:1;">!</span>`
        : '';
      const icon = L.divIcon({
        className: 'pawguard-pin-icon',
        iconSize: [size, size],
        iconAnchor: [size / 2, size / 2],
        html: `<div data-testid="map_pin_${animal.id}" data-spread="${
          placement.isSpread ? 'true' : 'false'
        }" data-unverified="${
          isUnverified ? 'true' : 'false'
        }" style="position:relative;width:${size}px;height:${size}px;border-radius:9999px;background:${color};color:#fff;border:${borderStyle};box-shadow:0 2px 7px rgba(0,0,0,0.34);display:flex;align-items:center;justify-content:center;font-size:${
          isSelected ? 17 : 15
        }px;cursor:pointer;">${animal.species === 'CAT' ? '🐱' : '🐶'}${unverifiedDot}</div>`
      });
      const marker = L.marker([placement.displayLat, placement.displayLng], {
        icon,
        zIndexOffset: isSelected ? 1000 : placement.stackOrder
      });
      marker.on('click', (ev) => {
        L.DomEvent.stopPropagation(ev);
        if (isMovingPinRef.current) return;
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

  const handleStartMovePin = (animal: AnimalRecord) => {
    setPinMode(false);
    setSheetExpanded(false);
    setMovingPin({
      animal,
      lat: animal.latitude,
      lng: animal.longitude
    });
    const map = mapRef.current;
    if (map) {
      map.setView([animal.latitude, animal.longitude], Math.max(map.getZoom(), 16), {
        animate: true
      });
    }
  };

  const handleSaveMovedPin = async () => {
    if (!movingPin || !firebase || !profile || savingPinLocation) return;
    setSavingPinLocation(true);
    try {
      await updateAnimalLocation(
        firebase.db,
        profile,
        movingPin.animal,
        movingPin.lat,
        movingPin.lng,
        {
          onFailure: (err) => {
            showToast(`${strings.pinLocationSaveFailed}: ${err.message}`);
          }
        }
      );
      const updated: AnimalRecord = {
        ...movingPin.animal,
        latitude: movingPin.lat,
        longitude: movingPin.lng
      };
      setMovingPin(null);
      setPreviewAnimal(updated);
      showToast(strings.pinLocationSaved);
    } catch (err) {
      const msg = err instanceof Error ? err.message : strings.pinLocationSaveFailed;
      showToast(`${strings.pinLocationSaveFailed}: ${msg}`);
    } finally {
      setSavingPinLocation(false);
    }
  };

  const showEmptyFilterBanner =
    !isPending &&
    !movingPin &&
    animals.length > 0 &&
    filteredAnimals.length === 0 &&
    activeFilterCount > 0;
  const showSortedSheet =
    !isPending &&
    !movingPin &&
    !previewAnimal &&
    !showOfflineOverlay &&
    filteredAnimals.length > 0;
  const canMovePreviewPin = Boolean(
    previewAnimal && !isPending && canWrite && (previewAnimal.status !== 'PLACED' || isAdmin)
  );

  return (
    <div className="relative isolate flex h-full w-full flex-col overflow-hidden">
      {/* Floating unified search bar (or Pending Approval / Move Pin banner) */}
      <div className="pointer-events-none absolute inset-x-2.5 top-2 z-[420]">
        <div className="mx-auto flex max-w-xl flex-col items-center gap-1.5">
          {movingPin ? (
            <div
              data-testid="map_move_pin_banner"
              className="pointer-events-auto inline-flex items-center gap-2 rounded-full bg-secondary px-4 py-2.5 text-xs font-semibold text-white shadow-lg"
            >
              <Move className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>
                {strings.movePinHint} · {movingPin.animal.name}
              </span>
            </div>
          ) : (
            <div className="pointer-events-auto w-full space-y-1.5">
              {isPending ? (
                <PendingApprovalBanner strings={strings} subtitle={strings.pendingEmptyMapSubtitle} />
              ) : (
                <>
                  <SearchFilterBar compact searchInputTestId="map_search_input" />
                  {userTeamIds.length >= 1 && (
                    <div
                      role="tablist"
                      aria-label={strings.teamLabel}
                      data-testid="catalog_mode_tabs"
                      className="inline-flex rounded-2xl border border-border bg-surface/95 p-1 shadow-md backdrop-blur-md"
                    >
                      <button
                        type="button"
                        role="tab"
                        aria-selected={catalogMode === 'all'}
                        data-testid="catalog_mode_all"
                        onClick={() => setCatalogMode('all')}
                        className={`min-h-[38px] rounded-xl px-3.5 text-xs font-bold transition ${
                          catalogMode === 'all'
                            ? 'bg-primary text-on-primary shadow-sm'
                            : 'text-muted-fg hover:text-fg'
                        }`}
                      >
                        {strings.filter_all}
                      </button>
                      <button
                        type="button"
                        role="tab"
                        aria-selected={catalogMode === 'my_team'}
                        data-testid="catalog_mode_my_team"
                        onClick={() => setCatalogMode('my_team')}
                        className={`min-h-[38px] rounded-xl px-3.5 text-xs font-bold transition ${
                          catalogMode === 'my_team'
                            ? 'bg-primary text-on-primary shadow-sm'
                            : 'text-muted-fg hover:text-fg'
                        }`}
                      >
                        {strings.filter_my_team}
                      </button>
                    </div>
                  )}
                </>
              )}
            </div>
          )}

          {/* Explicit "Search this area" CTA (map pan/zoom NEVER triggers Firestore queries automatically) */}
          {!isPending && !movingPin && catalogMode === 'all' && showSearchAreaBtn && (
            <button
              type="button"
              data-testid="map_search_area_btn"
              disabled={areaSearchLoading || isAreaSearchOnCooldown}
              onClick={() => void handleSearchThisArea()}
              className="pointer-events-auto inline-flex min-h-[40px] items-center gap-1.5 rounded-full bg-primary px-4 py-2 text-xs font-bold text-on-primary shadow-lg transition hover:opacity-95 disabled:opacity-60"
            >
              <Search className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{strings.search_this_area}</span>
            </button>
          )}

          {/* Soft truncation banner when geohash chunk hit limit(50) */}
          {!isPending && !movingPin && catalogMode === 'all' && isAreaTruncated && (
            <div
              data-testid="map_limit_hint_banner"
              className="pointer-events-auto rounded-2xl border border-amber-500/40 bg-amber-50/95 px-3.5 py-2 text-center text-xs font-semibold text-amber-900 shadow-md backdrop-blur-md dark:bg-amber-950/90 dark:text-amber-100"
            >
              {strings.map_limit_hint}
            </div>
          )}

          {/* My Team empty state */}
          {!isPending &&
            !movingPin &&
            catalogMode === 'my_team' &&
            !myTeamLoading &&
            myTeamAnimals.length === 0 && (
              <div
                data-testid="my_team_empty_state"
                className="pointer-events-auto w-full rounded-2xl border border-border bg-surface/95 px-4 py-3 text-center text-xs font-medium text-muted-fg shadow-md backdrop-blur-md"
              >
                {strings.my_team_empty}
              </div>
            )}

          {pinMode && !movingPin && (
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
                      <div className="flex flex-wrap items-center gap-1.5">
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
                        {!animal.createdByApprovedUser && (
                          <UnverifiedSubmissionBadge strings={strings} />
                        )}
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
      {!movingPin && (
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
      )}

      {/* Bottom pin preview sheet */}
      {previewAnimal && !movingPin && (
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
              {(previewAnimal.teamId || previewAnimal.isPrivate) && (
                <div className="mt-1.5 flex flex-wrap items-center gap-1.5">
                  {previewAnimal.teamId && (
                    <span
                      data-testid="map_preview_team_badge"
                      className="inline-flex items-center gap-1 rounded-full bg-primary-container/80 px-2 py-0.5 text-[11px] font-semibold text-primary"
                    >
                      <Users className="h-3 w-3 shrink-0" aria-hidden="true" />
                      <span>{teamsMap.get(previewAnimal.teamId)?.name ?? previewAnimal.teamId}</span>
                    </span>
                  )}
                  {previewAnimal.isPrivate && (
                    <InfoTooltip
                      text={strings.private_badge_tooltip}
                      triggerLabel={strings.private_badge_label}
                      triggerTestId="map_preview_private_badge"
                      tooltipTestId="map_preview_private_tooltip"
                      align="left"
                    >
                      <span className="inline-flex items-center gap-1 rounded-full border border-amber-500/40 bg-amber-500/15 px-2 py-0.5 text-[11px] font-semibold text-amber-800 dark:text-amber-200">
                        <Lock className="h-3 w-3 shrink-0" aria-hidden="true" />
                        <span>{strings.private_badge_label}</span>
                      </span>
                    </InfoTooltip>
                  )}
                </div>
              )}
              {!previewAnimal.createdByApprovedUser && (
                <div className="mt-1.5">
                  <UnverifiedSubmissionBadge strings={strings} />
                </div>
              )}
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

          <div className="mt-3 flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => setSelectedAnimalId(previewAnimal.id)}
              className="min-h-[44px] flex-1 rounded-xl bg-primary px-4 text-sm font-semibold text-on-primary"
            >
              {strings.tabAnimals} / Details
            </button>
            {canMovePreviewPin && (
              <button
                type="button"
                data-testid="map_preview_move_pin_btn"
                onClick={() => handleStartMovePin(previewAnimal)}
                className="flex min-h-[44px] items-center gap-1.5 rounded-xl border border-primary/40 bg-primary/10 px-3.5 text-xs font-semibold text-primary hover:bg-primary/15"
              >
                <Move className="h-4 w-4" aria-hidden="true" />
                <span>{strings.movePin}</span>
              </button>
            )}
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

      {/* Bottom Move Pin confirmation card */}
      {movingPin && (
        <div
          data-testid="map_move_pin_card"
          className="absolute inset-x-3 bottom-4 z-[470] mx-auto max-w-xl rounded-2xl border border-border bg-surface p-3.5 shadow-2xl"
        >
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-secondary/15 text-secondary">
              <Move className="h-5 w-5" aria-hidden="true" />
            </div>
            <div className="min-w-0 flex-1">
              <p className="truncate font-display text-sm font-bold text-fg">
                {strings.movePin}: {movingPin.animal.name}
              </p>
              <p
                data-testid="map_move_pin_coords"
                className="font-mono text-xs text-muted-fg tabular-nums"
              >
                {movingPin.lat.toFixed(5)}, {movingPin.lng.toFixed(5)}
              </p>
            </div>
          </div>

          <div className="mt-3 flex items-center gap-2">
            <button
              type="button"
              data-testid="map_move_pin_cancel_btn"
              disabled={savingPinLocation}
              onClick={() => {
                setPreviewAnimal(movingPin.animal);
                setMovingPin(null);
              }}
              className="min-h-[44px] flex-1 rounded-xl border border-border bg-bg px-4 text-sm font-semibold text-fg hover:bg-surface-variant disabled:opacity-60"
            >
              {strings.cancel}
            </button>
            <button
              type="button"
              data-testid="map_move_pin_save_btn"
              disabled={savingPinLocation}
              onClick={() => void handleSaveMovedPin()}
              className="flex min-h-[44px] flex-[1.3] items-center justify-center gap-1.5 rounded-xl bg-primary px-4 text-sm font-semibold text-on-primary hover:opacity-95 disabled:opacity-60"
            >
              <Check className="h-4 w-4" aria-hidden="true" />
              <span>{savingPinLocation ? strings.saving : strings.savePinLocation}</span>
            </button>
          </div>
        </div>
      )}
    </div>
  );
};
