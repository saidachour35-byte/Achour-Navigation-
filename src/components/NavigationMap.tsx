import React, { useEffect, useRef } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { VehiclePosition, RouteData, POIItem, MapViewMode, SpeedCamera } from '../types';
import { getCarModel } from '../data/carLibrary';
import { buildTopDownCarSvgString } from './TopDownCarSvg';
import {
  BaseLayerMode,
  getSatelliteSource,
  SatelliteBounds,
  SatelliteSourceConfig,
  satelliteTileService,
} from '../services/satelliteTileService';

interface NavigationMapProps {
  vehiclePosition: VehiclePosition;
  activeRoute: RouteData | null;
  pois: POIItem[];
  viewMode: MapViewMode;
  selectedCarId: string;
  selectedColorId: string;
  onSelectPoi?: (poi: POIItem) => void;
  onMapClick?: (lat: number, lng: number) => void;
  isNightMode?: boolean;
  recenterTrigger?: number;
  zoomAction?: { delta: number; seq: number };
  isRoutePreview?: boolean;
  isNavigating?: boolean;
  isInTunnel?: boolean;
  speedCameras?: SpeedCamera[];
  resizeTrigger?: string;
  baseLayerMode?: BaseLayerMode;
  satelliteSourceId?: SatelliteSourceConfig['id'];
  offlineTilesVersion?: number;
  onBoundsChange?: (bounds: SatelliteBounds) => void;
}

export const NavigationMap: React.FC<NavigationMapProps> = ({
  vehiclePosition,
  activeRoute,
  pois,
  viewMode,
  selectedCarId,
  selectedColorId,
  onSelectPoi,
  onMapClick,
  isNightMode = false,
  recenterTrigger = 0,
  zoomAction,
  isRoutePreview = false,
  isNavigating = false,
  isInTunnel = false,
  speedCameras = [],
  resizeTrigger,
  baseLayerMode = 'standard',
  satelliteSourceId = 'eox_s2_2016',
  offlineTilesVersion = 0,
  onBoundsChange,
}) => {
  const mapContainerRef = useRef<HTMLDivElement>(null);
  const mapInstanceRef = useRef<L.Map | null>(null);
  const vehicleMarkerRef = useRef<L.Marker | null>(null);
  const destMarkerRef = useRef<L.Marker | null>(null);
  const routeGroupRef = useRef<L.LayerGroup | null>(null);
  const poiLayerGroupRef = useRef<L.LayerGroup | null>(null);
  const cameraLayerGroupRef = useRef<L.LayerGroup | null>(null);
  const tileLayerRef = useRef<L.Layer | null>(null);
  const onMapClickRef = useRef(onMapClick);
  onMapClickRef.current = onMapClick;
  const onBoundsChangeRef = useRef(onBoundsChange);
  onBoundsChangeRef.current = onBoundsChange;
  const prevNavigatingRef = useRef(false);

  const buildMarkerHtml = (carId: string, colorId: string, bearing: number) => {
    const model = getCarModel(carId);
    const svg = buildTopDownCarSvgString(model.bodyStyle, colorId, 52);
    return `
      <div class="relative flex items-center justify-center w-14 h-14">
        <div class="absolute inset-1 rounded-full bg-sky-500/25 car-radar-ring pointer-events-none"></div>
        <div id="achour-car-rotator" style="transform: rotate(${bearing}deg); transition: transform 180ms linear; display:flex; align-items:center; justify-content:center;">
          ${svg}
        </div>
      </div>
    `;
  };

  // Initialize Map once
  useEffect(() => {
    if (!mapContainerRef.current || mapInstanceRef.current) return;

    const initialLat = vehiclePosition.lat || 52.5186;
    const initialLng = vehiclePosition.lng || 13.3762;

    const map = L.map(mapContainerRef.current, {
      center: [initialLat, initialLng],
      zoom: 16,
      zoomControl: false,
      attributionControl: true,
    });

    const tileUrl = 'https://{s}.tile.openstreetmap.de/{z}/{x}/{y}.png';
    const tileLayer = L.tileLayer(tileUrl, {
      maxZoom: 19,
      subdomains: ['a', 'b', 'c'],
      className: isNightMode ? 'leaflet-tile-night' : '',
      attribution: '&copy; OpenStreetMap Deutschland',
    }).addTo(map);

    tileLayer.on('tileerror', (event) => {
      const tile = event.tile as HTMLImageElement | undefined;
      if (tile && !tile.dataset.fallback) {
        tile.dataset.fallback = '1';
        const { x, y, z } = event.coords;
        tile.src = `https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/${z}/${y}/${x}`;
      }
    });

    tileLayerRef.current = tileLayer;
    routeGroupRef.current = L.layerGroup().addTo(map);
    poiLayerGroupRef.current = L.layerGroup().addTo(map);
    cameraLayerGroupRef.current = L.layerGroup().addTo(map);

    const carIcon = L.divIcon({
      html: buildMarkerHtml(selectedCarId, selectedColorId, vehiclePosition.bearing),
      className: 'achour-vehicle-marker',
      iconSize: [56, 56],
      iconAnchor: [28, 28],
    });

    vehicleMarkerRef.current = L.marker([initialLat, initialLng], {
      icon: carIcon,
      zIndexOffset: 1000,
    }).addTo(map);

    mapInstanceRef.current = map;

    map.on('click', (e) => {
      onMapClickRef.current?.(e.latlng.lat, e.latlng.lng);
    });

    const emitBounds = () => {
      const b = map.getBounds();
      onBoundsChangeRef.current?.({
        north: b.getNorth(),
        south: b.getSouth(),
        west: b.getWest(),
        east: b.getEast(),
      });
    };
    map.on('moveend zoomend', emitBounds);
    emitBounds();

    const resizeObserver = new ResizeObserver(() => {
      map.invalidateSize({ animate: false });
    });
    resizeObserver.observe(mapContainerRef.current);

    setTimeout(() => map.invalidateSize({ animate: false }), 80);

    return () => {
      resizeObserver.disconnect();
      map.remove();
      mapInstanceRef.current = null;
    };
  }, []);

  // Re-invalidate when screen preset changes
  useEffect(() => {
    const map = mapInstanceRef.current;
    if (!map) return;
    const t1 = window.setTimeout(() => map.invalidateSize({ animate: false }), 60);
    const t2 = window.setTimeout(() => map.invalidateSize({ animate: false }), 320);
    return () => {
      window.clearTimeout(t1);
      window.clearTimeout(t2);
    };
  }, [resizeTrigger, viewMode]);

  // Update car icon immediately when model or color changes in Car Library
  useEffect(() => {
    if (!vehicleMarkerRef.current) return;
    const icon = L.divIcon({
      html: buildMarkerHtml(selectedCarId, selectedColorId, vehiclePosition.bearing),
      className: 'achour-vehicle-marker',
      iconSize: [56, 56],
      iconAnchor: [28, 28],
    });
    vehicleMarkerRef.current.setIcon(icon);
  }, [selectedCarId, selectedColorId]);

  // Auto zoom-in closer when active navigation starts
  useEffect(() => {
    const map = mapInstanceRef.current;
    if (!map) return;
    if (isNavigating && !prevNavigatingRef.current) {
      map.flyTo([vehiclePosition.lat, vehiclePosition.lng], 17, {
        duration: 0.85,
      });
    }
    prevNavigatingRef.current = isNavigating;
  }, [isNavigating]);

  // Recenter action
  useEffect(() => {
    if (!mapInstanceRef.current || recenterTrigger === 0) return;
    mapInstanceRef.current.flyTo([vehiclePosition.lat, vehiclePosition.lng], isNavigating ? 17 : 16, {
      duration: 0.7,
    });
  }, [recenterTrigger]);

  // Explicit + / - zoom controls
  useEffect(() => {
    if (!mapInstanceRef.current || !zoomAction || zoomAction.seq === 0) return;
    const map = mapInstanceRef.current;
    map.setZoom(Math.min(19, Math.max(4, map.getZoom() + zoomAction.delta)), {
      animate: true,
    });
  }, [zoomAction]);

  // Dynamic Base Layer swap: Standard OSM / Satellite Online (cache-first) / Satellite Offline (IndexedDB only)
  useEffect(() => {
    const map = mapInstanceRef.current;
    if (!map) return;
    const container = map.getContainer();
    if (isNightMode || baseLayerMode !== 'standard') {
      container.classList.add('map-night-bg');
    } else {
      container.classList.remove('map-night-bg');
    }

    if (tileLayerRef.current) {
      tileLayerRef.current.remove();
      tileLayerRef.current = null;
    }

    if (baseLayerMode === 'standard') {
      const standardLayer = L.tileLayer('https://{s}.tile.openstreetmap.de/{z}/{x}/{y}.png', {
        maxZoom: 19,
        subdomains: ['a', 'b', 'c'],
        className: isNightMode ? 'leaflet-tile-night' : '',
        attribution: '&copy; OpenStreetMap Deutschland',
      }).addTo(map);

      standardLayer.on('tileerror', (event) => {
        const tile = event.tile as HTMLImageElement | undefined;
        if (tile && !tile.dataset.fallback) {
          tile.dataset.fallback = '1';
          const { x, y, z } = event.coords;
          tile.src = `https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/${z}/${y}/${x}`;
        }
      });

      tileLayerRef.current = standardLayer;
    } else {
      const source = getSatelliteSource(satelliteSourceId);
      const isOfflineOnly = baseLayerMode === 'satellite_offline';

      const SatelliteGridLayer = L.GridLayer.extend({
        createTile: function (coords: L.Coords, done: L.DoneCallback) {
          const img = document.createElement('img');
          img.width = 256;
          img.height = 256;
          img.alt = '';
          img.style.width = '256px';
          img.style.height = '256px';
          if (isNightMode) {
            img.style.filter = 'brightness(0.76) contrast(1.06)';
          }

          const renderMissingPlaceholder = () => {
            const canvas = document.createElement('canvas');
            canvas.width = 256;
            canvas.height = 256;
            const ctx = canvas.getContext('2d');
            if (ctx) {
              ctx.fillStyle = '#0f172a';
              ctx.fillRect(0, 0, 256, 256);
              ctx.strokeStyle = 'rgba(56,189,248,0.18)';
              ctx.strokeRect(0.5, 0.5, 255, 255);
              ctx.fillStyle = 'rgba(148,163,184,0.65)';
              ctx.font = '11px system-ui, sans-serif';
              ctx.textAlign = 'center';
              ctx.fillText(isOfflineOnly ? 'Offline: not saved' : 'No imagery', 128, 124);
              ctx.fillText(`z${coords.z}`, 128, 140);
            }
            img.src = canvas.toDataURL();
            done(undefined, img);
          };

          if (coords.z < source.minZoom || coords.z > source.maxZoom) {
            renderMissingPlaceholder();
            return img;
          }

          let activeObjectUrl: string | null = null;
          img.dataset.objectUrl = '';

          satelliteTileService
            .getCachedTileBlob(source.id, coords.z, coords.x, coords.y)
            .then((blob) => {
              if (blob) {
                activeObjectUrl = URL.createObjectURL(blob);
                img.dataset.objectUrl = activeObjectUrl;
                img.onload = () => done(undefined, img);
                img.onerror = () => renderMissingPlaceholder();
                img.src = activeObjectUrl;
              } else if (isOfflineOnly) {
                // Strictly refuse any network call in Offline mode!
                renderMissingPlaceholder();
              } else {
                img.crossOrigin = 'anonymous';
                img.onload = () => done(undefined, img);
                img.onerror = () => renderMissingPlaceholder();
                img.src = source.buildUrl(coords.z, coords.x, coords.y);
              }
            })
            .catch(() => renderMissingPlaceholder());

          return img;
        },
      });

      const satLayer = new (SatelliteGridLayer as unknown as new (opts?: L.GridLayerOptions) => L.GridLayer)({
        tileSize: 256,
        maxZoom: 19,
        maxNativeZoom: source.maxZoom,
        attribution: `${source.attribution} (${source.license})${isOfflineOnly ? ' · Offline Cache' : ''}`,
      });

      satLayer.on('tileunload', (e: L.TileEvent) => {
        const el = e.tile as HTMLImageElement | undefined;
        if (el?.dataset?.objectUrl) {
          URL.revokeObjectURL(el.dataset.objectUrl);
          el.dataset.objectUrl = '';
        }
      });

      satLayer.addTo(map);
      tileLayerRef.current = satLayer;
    }

    map.invalidateSize({ animate: false });
  }, [isNightMode, baseLayerMode, satelliteSourceId, offlineTilesVersion]);

  // Vehicle movement & smooth rotation
  useEffect(() => {
    if (!mapInstanceRef.current || !vehicleMarkerRef.current) return;
    const map = mapInstanceRef.current;
    const { lat, lng, bearing } = vehiclePosition;
    if (lat && lng) {
      vehicleMarkerRef.current.setLatLng([lat, lng]);
      const rotEl = document.getElementById('achour-car-rotator');
      if (rotEl) {
        rotEl.style.transform = `rotate(${bearing}deg)`;
      }
      if (!isRoutePreview && activeRoute) {
        map.panTo([lat, lng], { animate: true, duration: 0.35 });
      }
    }
  }, [vehiclePosition, isRoutePreview, activeRoute]);

  // Active blue route ribbon & destination pin
  useEffect(() => {
    if (!mapInstanceRef.current || !routeGroupRef.current) return;
    const map = mapInstanceRef.current;
    const group = routeGroupRef.current;
    group.clearLayers();

    if (destMarkerRef.current) {
      destMarkerRef.current.remove();
      destMarkerRef.current = null;
    }

    if (activeRoute && activeRoute.polyline && activeRoute.polyline.length > 0) {
      // Deep royal blue outer casing
      const outer = L.polyline(activeRoute.polyline, {
        color: '#073576',
        weight: 11,
        opacity: 0.92,
        lineJoin: 'round',
        lineCap: 'round',
      }).addTo(group);

      // Primary Achour sky-blue ribbon
      L.polyline(activeRoute.polyline, {
        color: '#0ea5e9',
        weight: 6.5,
        opacity: 1,
        lineJoin: 'round',
        lineCap: 'round',
      }).addTo(group);

      // Soft inner highlight
      L.polyline(activeRoute.polyline, {
        color: '#bae6fd',
        weight: 2,
        opacity: 0.75,
        lineJoin: 'round',
        lineCap: 'round',
      }).addTo(group);

      const lastPoint = activeRoute.polyline[activeRoute.polyline.length - 1];
      const safeName = activeRoute.destinationName.replace(/</g, '&lt;').replace(/>/g, '&gt;');
      const destIcon = L.divIcon({
        html: `
          <div class="relative flex items-center -translate-x-1/2 -translate-y-full pointer-events-none">
            <div class="px-2.5 py-1 rounded-lg bg-[#0b4da2] text-white font-bold text-xs shadow-xl border-2 border-white whitespace-nowrap">
              ${safeName}
            </div>
          </div>
        `,
        className: 'achour-dest-pin',
        iconAnchor: [0, 0],
      });

      destMarkerRef.current = L.marker(lastPoint, { icon: destIcon, zIndexOffset: 999 }).addTo(map);

      if (isRoutePreview) {
        map.fitBounds(outer.getBounds(), {
          padding: [80, 90],
          maxZoom: 15,
        });
      }
    }
  }, [activeRoute, isRoutePreview]);

  // POI markers
  useEffect(() => {
    if (!poiLayerGroupRef.current) return;
    const layer = poiLayerGroupRef.current;
    layer.clearLayers();

    pois.forEach((poi) => {
      const categoryColors: Record<string, string> = {
        fuel: '#0284c7',
        restaurant: '#ea580c',
        supermarket: '#059669',
        pharmacy: '#db2777',
        hospital: '#dc2626',
        parking: '#1d4ed8',
        hotel: '#7c3aed',
        cafe: '#b45309',
        atm: '#0891b2',
        charging: '#0d9488',
      };
      const color = categoryColors[poi.category] || '#334155';
      const safeName = poi.name.slice(0, 16).replace(/</g, '&lt;').replace(/>/g, '&gt;');
      const icon = L.divIcon({
        html: `
          <div class="px-2 py-0.5 rounded-md text-white font-semibold text-[11px] shadow-md whitespace-nowrap cursor-pointer border border-white/80" style="background-color:${color}">
            ${safeName}
          </div>
        `,
        className: 'achour-poi-marker',
        iconAnchor: [24, 10],
      });

      const marker = L.marker([poi.lat, poi.lng], { icon });
      marker.on('click', () => onSelectPoi?.(poi));
      layer.addLayer(marker);
    });
  }, [pois]);

  // Speed cameras (filtered by German StVO rules before passing in)
  useEffect(() => {
    if (!cameraLayerGroupRef.current) return;
    const layer = cameraLayerGroupRef.current;
    layer.clearLayers();

    speedCameras.forEach((cam) => {
      const icon = L.divIcon({
        html: `
          <div class="flex flex-col items-center -translate-x-1/2 -translate-y-full cursor-pointer">
            <div class="px-1.5 py-0.5 rounded bg-amber-500 text-slate-950 font-bold text-[10px] shadow-md border border-white whitespace-nowrap">
              ${cam.speedLimit}
            </div>
          </div>
        `,
        className: 'achour-camera-marker',
        iconAnchor: [0, 0],
      });
      const marker = L.marker([cam.lat, cam.lng], { icon, zIndexOffset: 850 });
      marker.bindPopup(
        `<div style="font-size:12px;color:#0f172a"><strong>${cam.street}</strong><div>${cam.speedLimit} km/h</div></div>`
      );
      layer.addLayer(marker);
    });
  }, [speedCameras]);

  return (
    <div
      className={`relative w-full h-full overflow-hidden ${
        isNightMode ? 'bg-slate-950' : 'bg-sky-100'
      }`}
    >
      <div
        ref={mapContainerRef}
        className={`w-full h-full ${
          viewMode === '3d_driving'
            ? isNavigating
              ? 'perspective-driving-nav'
              : 'perspective-driving'
            : 'perspective-flat'
        }`}
      />
      {/* Subtle horizon gradient mask when tilted in 3D driving mode */}
      {viewMode === '3d_driving' && (
        <div
          className="pointer-events-none absolute inset-x-0 top-0 z-[5] transition-all duration-500"
          style={{
            height: isNavigating ? '9rem' : '7rem',
            background: isNightMode
              ? 'linear-gradient(to bottom, rgba(4,10,24,0.94) 0%, rgba(9,27,64,0.55) 55%, transparent 100%)'
              : 'linear-gradient(to bottom, rgba(186,230,253,0.94) 0%, rgba(224,242,254,0.48) 55%, transparent 100%)',
          }}
        />
      )}
      {/* Subtle tunnel ambient vignette when simulating/inside a tunnel */}
      {isInTunnel && (
        <div
          className="pointer-events-none absolute inset-0 z-[6] transition-opacity duration-500"
          style={{
            boxShadow: 'inset 0 0 110px 34px rgba(2,6,23,0.78)',
          }}
        />
      )}
    </div>
  );
};
