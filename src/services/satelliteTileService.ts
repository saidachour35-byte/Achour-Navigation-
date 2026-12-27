export type BaseLayerMode = 'standard' | 'satellite_online' | 'satellite_offline';

export interface SatelliteSourceConfig {
  id: 'nrw_dop' | 'eox_s2_2016' | 'nasa_gibs';
  name: string;
  shortName: string;
  license: string;
  attribution: string;
  coverage: string;
  minZoom: number;
  maxZoom: number;
  avgTileBytes: number;
  usesNrwZoomOffset?: boolean;
  buildUrl: (z: number, x: number, y: number) => string;
}

export interface SatelliteBounds {
  north: number;
  south: number;
  west: number;
  east: number;
}

export interface SatelliteRegionPreset {
  id: string;
  name: string;
  subtitle: string;
  bounds: SatelliteBounds;
  recommendedSourceId: SatelliteSourceConfig['id'];
  defaultMinZoom: number;
  defaultMaxZoom: number;
}

export interface SavedSatelliteRegion {
  id: string;
  name: string;
  sourceId: SatelliteSourceConfig['id'];
  bounds: SatelliteBounds;
  minZoom: number;
  maxZoom: number;
  tileCount: number;
  bytesSaved: number;
  downloadedAt: number;
}

export interface StorageQuotaInfo {
  usageBytes: number;
  quotaBytes: number;
  availableBytes: number;
}

export const SATELLITE_SOURCES: SatelliteSourceConfig[] = [
  {
    id: 'nrw_dop',
    name: 'Geobasis NRW DOP (High-Res Aerial)',
    shortName: 'NRW DOP',
    license: 'dl-de/zero-2-0 (CC0-eq)',
    attribution: 'Geobasis NRW / Land NRW · dl-de/zero-2-0',
    coverage: 'NRW, Germany (Düsseldorf, Köln, Bonn, Essen, Dortmund)',
    minZoom: 6,
    maxZoom: 19,
    avgTileBytes: 32000,
    usesNrwZoomOffset: true,
    buildUrl: (z, x, y) => {
      const matrix = String(Math.max(0, z - 5)).padStart(2, '0');
      return `https://www.wmts.nrw.de/geobasis/wmts_nw_dop/tiles/nw_dop/EPSG_3857_16/${matrix}/${x}/${y}`;
    },
  },
  {
    id: 'eox_s2_2016',
    name: 'EOX Sentinel-2 Cloudless (2016)',
    shortName: 'EOX S2 2016',
    license: 'CC BY 4.0',
    attribution:
      'Sentinel-2 cloudless - https://s2maps.eu by EOX IT Services GmbH (Contains modified Copernicus Sentinel data 2016)',
    coverage: 'Global (~10m/px native up to zoom 13)',
    minZoom: 0,
    maxZoom: 13,
    avgTileBytes: 18000,
    buildUrl: (z, x, y) =>
      `https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless_3857/default/g/${z}/${y}/${x}.jpg`,
  },
  {
    id: 'nasa_gibs',
    name: 'NASA GIBS MODIS True Color',
    shortName: 'NASA GIBS',
    license: 'Public Domain (US Gov)',
    attribution: 'NASA Earthdata Global Imagery Browse Services (GIBS)',
    coverage: 'Global overview (zoom 0–9)',
    minZoom: 0,
    maxZoom: 9,
    avgTileBytes: 19000,
    buildUrl: (z, x, y) =>
      `https://gibs.earthdata.nasa.gov/wmts/epsg3857/best/MODIS_Terra_CorrectedReflectance_TrueColor/default/2024-06-01/GoogleMapsCompatible_Level9/${z}/${y}/${x}.jpg`,
  },
];

export const SATELLITE_REGION_PRESETS: SatelliteRegionPreset[] = [
  {
    id: 'current_view',
    name: 'Current Map View',
    subtitle: 'Visible area on the map right now',
    bounds: { north: 51.25, south: 51.19, west: 6.74, east: 6.82 },
    recommendedSourceId: 'nrw_dop',
    defaultMinZoom: 12,
    defaultMaxZoom: 15,
  },
  {
    id: 'duesseldorf',
    name: 'Düsseldorf Center (NRW)',
    subtitle: 'High-res aerial DOP · dl-de/zero-2-0',
    bounds: { north: 51.26, south: 51.19, west: 6.74, east: 6.83 },
    recommendedSourceId: 'nrw_dop',
    defaultMinZoom: 12,
    defaultMaxZoom: 15,
  },
  {
    id: 'koeln',
    name: 'Köln Center (NRW)',
    subtitle: 'High-res aerial DOP · dl-de/zero-2-0',
    bounds: { north: 50.97, south: 50.91, west: 6.91, east: 7.00 },
    recommendedSourceId: 'nrw_dop',
    defaultMinZoom: 12,
    defaultMaxZoom: 15,
  },
  {
    id: 'mannheim_a3',
    name: 'Mannheim / A3 Corridor',
    subtitle: 'Global Sentinel-2 · CC BY 4.0',
    bounds: { north: 49.62, south: 49.42, west: 8.38, east: 8.60 },
    recommendedSourceId: 'eox_s2_2016',
    defaultMinZoom: 8,
    defaultMaxZoom: 13,
  },
  {
    id: 'germany_overview',
    name: 'Germany Overview',
    subtitle: 'Global Sentinel-2 · CC BY 4.0',
    bounds: { north: 55.05, south: 47.27, west: 5.87, east: 15.04 },
    recommendedSourceId: 'eox_s2_2016',
    defaultMinZoom: 5,
    defaultMaxZoom: 9,
  },
];

export const MAX_BROWSER_DOWNLOAD_TILES = 3000;
const NRW_BLANK_PLACEHOLDER_BYTES = 854;
const DB_NAME = 'achour_satellite_cache';
const DB_VERSION = 1;
const STORE_TILES = 'tiles';
const STORE_REGIONS = 'regions';

export function getSatelliteSource(id: SatelliteSourceConfig['id']): SatelliteSourceConfig {
  return SATELLITE_SOURCES.find((s) => s.id === id) || SATELLITE_SOURCES[0];
}

export function lonToTileX(lon: number, zoom: number): number {
  const n = Math.pow(2, zoom);
  return Math.max(0, Math.min(n - 1, Math.floor(((lon + 180) / 360) * n)));
}

export function latToTileY(lat: number, zoom: number): number {
  const clamped = Math.max(-85.05112878, Math.min(85.05112878, lat));
  const rad = (clamped * Math.PI) / 180;
  const n = Math.pow(2, zoom);
  const y = Math.floor(((1 - Math.log(Math.tan(rad) + 1 / Math.cos(rad)) / Math.PI) / 2) * n);
  return Math.max(0, Math.min(n - 1, y));
}

export function enumerateTilesForBounds(
  bounds: SatelliteBounds,
  minZoom: number,
  maxZoom: number
): { z: number; x: number; y: number }[] {
  const tiles: { z: number; x: number; y: number }[] = [];
  for (let z = minZoom; z <= maxZoom; z++) {
    const x1 = Math.min(lonToTileX(bounds.west, z), lonToTileX(bounds.east, z));
    const x2 = Math.max(lonToTileX(bounds.west, z), lonToTileX(bounds.east, z));
    const y1 = Math.min(latToTileY(bounds.north, z), latToTileY(bounds.south, z));
    const y2 = Math.max(latToTileY(bounds.north, z), latToTileY(bounds.south, z));
    for (let x = x1; x <= x2; x++) {
      for (let y = y1; y <= y2; y++) {
        tiles.push({ z, x, y });
        if (tiles.length > MAX_BROWSER_DOWNLOAD_TILES + 1) {
          return tiles;
        }
      }
    }
  }
  return tiles;
}

export function countTilesForBounds(
  bounds: SatelliteBounds,
  minZoom: number,
  maxZoom: number
): number {
  let total = 0;
  for (let z = minZoom; z <= maxZoom; z++) {
    const x1 = Math.min(lonToTileX(bounds.west, z), lonToTileX(bounds.east, z));
    const x2 = Math.max(lonToTileX(bounds.west, z), lonToTileX(bounds.east, z));
    const y1 = Math.min(latToTileY(bounds.north, z), latToTileY(bounds.south, z));
    const y2 = Math.max(latToTileY(bounds.north, z), latToTileY(bounds.south, z));
    total += (x2 - x1 + 1) * (y2 - y1 + 1);
  }
  return total;
}

function makeTileKey(sourceId: string, z: number, x: number, y: number): string {
  return `${sourceId}/${z}/${x}/${y}`;
}

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_TILES)) {
        db.createObjectStore(STORE_TILES);
      }
      if (!db.objectStoreNames.contains(STORE_REGIONS)) {
        db.createObjectStore(STORE_REGIONS, { keyPath: 'id' });
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

class SatelliteTileService {
  private dbPromise: Promise<IDBDatabase> | null = null;

  private getDb(): Promise<IDBDatabase> {
    if (!this.dbPromise) {
      this.dbPromise = openDb();
    }
    return this.dbPromise;
  }

  public async getCachedTileBlob(
    sourceId: SatelliteSourceConfig['id'],
    z: number,
    x: number,
    y: number
  ): Promise<Blob | null> {
    try {
      const db = await this.getDb();
      return await new Promise((resolve, reject) => {
        const tx = db.transaction(STORE_TILES, 'readonly');
        const req = tx.objectStore(STORE_TILES).get(makeTileKey(sourceId, z, x, y));
        req.onsuccess = () => resolve((req.result as Blob) || null);
        req.onerror = () => reject(req.error);
      });
    } catch {
      return null;
    }
  }

  public async putTileBlob(
    sourceId: SatelliteSourceConfig['id'],
    z: number,
    x: number,
    y: number,
    blob: Blob
  ): Promise<void> {
    const db = await this.getDb();
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE_TILES, 'readwrite');
      tx.objectStore(STORE_TILES).put(blob, makeTileKey(sourceId, z, x, y));
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
  }

  public async listSavedRegions(): Promise<SavedSatelliteRegion[]> {
    try {
      const db = await this.getDb();
      const rows = await new Promise<SavedSatelliteRegion[]>((resolve, reject) => {
        const tx = db.transaction(STORE_REGIONS, 'readonly');
        const req = tx.objectStore(STORE_REGIONS).getAll();
        req.onsuccess = () => resolve((req.result as SavedSatelliteRegion[]) || []);
        req.onerror = () => reject(req.error);
      });
      return rows.sort((a, b) => b.downloadedAt - a.downloadedAt);
    } catch {
      return [];
    }
  }

  public async deleteSavedRegion(region: SavedSatelliteRegion): Promise<void> {
    const db = await this.getDb();
    const tiles = enumerateTilesForBounds(region.bounds, region.minZoom, region.maxZoom);
    const otherRegions = (await this.listSavedRegions()).filter(
      (r) => r.id !== region.id && r.sourceId === region.sourceId
    );
    const keepKeys = new Set<string>();
    for (const r of otherRegions) {
      for (const t of enumerateTilesForBounds(r.bounds, r.minZoom, r.maxZoom)) {
        keepKeys.add(makeTileKey(r.sourceId, t.z, t.x, t.y));
      }
    }

    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction([STORE_TILES, STORE_REGIONS], 'readwrite');
      const tileStore = tx.objectStore(STORE_TILES);
      for (const t of tiles) {
        const k = makeTileKey(region.sourceId, t.z, t.x, t.y);
        if (!keepKeys.has(k)) {
          tileStore.delete(k);
        }
      }
      tx.objectStore(STORE_REGIONS).delete(region.id);
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
  }

  public async getStorageQuota(): Promise<StorageQuotaInfo | null> {
    try {
      if (typeof navigator === 'undefined' || !navigator.storage?.estimate) {
        return null;
      }
      const est = await navigator.storage.estimate();
      const usageBytes = est.usage ?? 0;
      const quotaBytes = est.quota ?? 0;
      return {
        usageBytes,
        quotaBytes,
        availableBytes: Math.max(0, quotaBytes - usageBytes),
      };
    } catch {
      return null;
    }
  }

  public async downloadRegion(params: {
    name: string;
    sourceId: SatelliteSourceConfig['id'];
    bounds: SatelliteBounds;
    minZoom: number;
    maxZoom: number;
    signal: AbortSignal;
    onProgress: (info: {
      completed: number;
      total: number;
      saved: number;
      skipped: number;
      failed: number;
      bytesSaved: number;
    }) => void;
  }): Promise<SavedSatelliteRegion> {
    const source = getSatelliteSource(params.sourceId);
    const clampedMin = Math.max(source.minZoom, Math.min(params.minZoom, source.maxZoom));
    const clampedMax = Math.max(clampedMin, Math.min(params.maxZoom, source.maxZoom));
    const tiles = enumerateTilesForBounds(params.bounds, clampedMin, clampedMax);
    if (tiles.length > MAX_BROWSER_DOWNLOAD_TILES) {
      throw new Error(
        `Region exceeds browser fair-use cap (${MAX_BROWSER_DOWNLOAD_TILES} tiles). Reduce zoom or area.`
      );
    }

    let completed = 0;
    let saved = 0;
    let skipped = 0;
    let failed = 0;
    let bytesSaved = 0;
    let nextIdx = 0;
    const concurrency = 4;

    const worker = async () => {
      while (nextIdx < tiles.length && !params.signal.aborted) {
        const current = tiles[nextIdx++];
        try {
          const existing = await this.getCachedTileBlob(source.id, current.z, current.x, current.y);
          if (existing) {
            skipped++;
            bytesSaved += existing.size;
          } else {
            const url = source.buildUrl(current.z, current.x, current.y);
            const res = await fetch(url, { signal: params.signal, mode: 'cors' });
            if (res.ok) {
              const blob = await res.blob();
              if (source.usesNrwZoomOffset && blob.size === NRW_BLANK_PLACEHOLDER_BYTES) {
                skipped++;
              } else if (blob.size > 0) {
                await this.putTileBlob(source.id, current.z, current.x, current.y, blob);
                saved++;
                bytesSaved += blob.size;
              } else {
                failed++;
              }
            } else {
              failed++;
            }
          }
        } catch (err) {
          if (params.signal.aborted) break;
          failed++;
        }
        completed++;
        if (completed % 3 === 0 || completed === tiles.length) {
          params.onProgress({ completed, total: tiles.length, saved, skipped, failed, bytesSaved });
        }
      }
    };

    await Promise.all(Array.from({ length: concurrency }, () => worker()));

    const region: SavedSatelliteRegion = {
      id: `sat_${source.id}_${Date.now()}`,
      name: params.name,
      sourceId: source.id,
      bounds: params.bounds,
      minZoom: clampedMin,
      maxZoom: clampedMax,
      tileCount: saved + skipped,
      bytesSaved,
      downloadedAt: Date.now(),
    };

    if (region.tileCount > 0) {
      const db = await this.getDb();
      await new Promise<void>((resolve, reject) => {
        const tx = db.transaction(STORE_REGIONS, 'readwrite');
        tx.objectStore(STORE_REGIONS).put(region);
        tx.oncomplete = () => resolve();
        tx.onerror = () => reject(tx.error);
      });
    }

    return region;
  }
}

export const satelliteTileService = new SatelliteTileService();
