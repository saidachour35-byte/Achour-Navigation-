import React, { useEffect, useMemo, useRef, useState } from 'react';
import { LanguageCode } from '../types';
import {
  BaseLayerMode,
  countTilesForBounds,
  getSatelliteSource,
  MAX_BROWSER_DOWNLOAD_TILES,
  SATELLITE_REGION_PRESETS,
  SATELLITE_SOURCES,
  SatelliteBounds,
  SatelliteSourceConfig,
  satelliteTileService,
  SavedSatelliteRegion,
  StorageQuotaInfo,
} from '../services/satelliteTileService';
import {
  Satellite,
  X,
  Download,
  Trash2,
  HardDrive,
  Wifi,
  WifiOff,
  Map as MapIcon,
  ShieldCheck,
  AlertTriangle,
  Square,
} from 'lucide-react';

interface SatelliteManagerModalProps {
  language: LanguageCode;
  isNight: boolean;
  baseLayerMode: BaseLayerMode;
  satelliteSourceId: SatelliteSourceConfig['id'];
  currentMapBounds: SatelliteBounds | null;
  onChangeMode: (mode: BaseLayerMode, sourceId: SatelliteSourceConfig['id']) => void;
  onOfflineCacheChanged: () => void;
  onClose: () => void;
}

function formatBytes(bytes: number): string {
  if (bytes >= 1024 * 1024 * 1024) return `${(bytes / (1024 * 1024 * 1024)).toFixed(2)} GB`;
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  if (bytes >= 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${bytes} B`;
}

export const SatelliteManagerModal: React.FC<SatelliteManagerModalProps> = ({
  language,
  isNight,
  baseLayerMode,
  satelliteSourceId,
  currentMapBounds,
  onChangeMode,
  onOfflineCacheChanged,
  onClose,
}) => {
  const [selectedSourceId, setSelectedSourceId] = useState<SatelliteSourceConfig['id']>(satelliteSourceId);
  const [selectedRegionId, setSelectedRegionId] = useState<string>('duesseldorf');
  const [minZoom, setMinZoom] = useState<number>(12);
  const [maxZoom, setMaxZoom] = useState<number>(14);
  const [savedRegions, setSavedRegions] = useState<SavedSatelliteRegion[]>([]);
  const [quota, setQuota] = useState<StorageQuotaInfo | null>(null);
  const [downloading, setDownloading] = useState(false);
  const [progress, setProgress] = useState({
    completed: 0,
    total: 0,
    saved: 0,
    skipped: 0,
    failed: 0,
    bytesSaved: 0,
  });
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const abortRef = useRef<AbortController | null>(null);

  const source = getSatelliteSource(selectedSourceId);

  const activeRegionPreset =
    SATELLITE_REGION_PRESETS.find((r) => r.id === selectedRegionId) || SATELLITE_REGION_PRESETS[1];

  const activeBounds: SatelliteBounds =
    selectedRegionId === 'current_view' && currentMapBounds
      ? currentMapBounds
      : activeRegionPreset.bounds;

  const refreshStorage = async () => {
    const [regions, q] = await Promise.all([
      satelliteTileService.listSavedRegions(),
      satelliteTileService.getStorageQuota(),
    ]);
    setSavedRegions(regions);
    setQuota(q);
  };

  useEffect(() => {
    refreshStorage();
    return () => {
      abortRef.current?.abort();
    };
  }, []);

  const handleSelectSource = (id: SatelliteSourceConfig['id']) => {
    const next = getSatelliteSource(id);
    setSelectedSourceId(id);
    setMaxZoom((prev) => Math.max(next.minZoom, Math.min(prev, next.maxZoom)));
    setMinZoom((prev) => Math.max(next.minZoom, Math.min(prev, next.maxZoom)));
  };

  const handleSelectRegion = (id: string) => {
    setSelectedRegionId(id);
    const preset = SATELLITE_REGION_PRESETS.find((r) => r.id === id);
    if (preset) {
      const nextSrc = getSatelliteSource(preset.recommendedSourceId);
      setSelectedSourceId(nextSrc.id);
      setMinZoom(preset.defaultMinZoom);
      setMaxZoom(preset.defaultMaxZoom);
    }
  };

  const tileCount = useMemo(
    () => countTilesForBounds(activeBounds, minZoom, maxZoom),
    [activeBounds, minZoom, maxZoom]
  );
  const estBytes = tileCount * source.avgTileBytes;
  const exceedsCap = tileCount > MAX_BROWSER_DOWNLOAD_TILES;
  const insufficientSpace = Boolean(quota && estBytes > quota.availableBytes);

  const handleStartDownload = async () => {
    if (downloading || exceedsCap || insufficientSpace) return;
    const ctrl = new AbortController();
    abortRef.current = ctrl;
    setDownloading(true);
    setStatusMsg(null);
    setProgress({ completed: 0, total: tileCount, saved: 0, skipped: 0, failed: 0, bytesSaved: 0 });

    try {
      const region = await satelliteTileService.downloadRegion({
        name: activeRegionPreset.name,
        sourceId: source.id,
        bounds: activeBounds,
        minZoom,
        maxZoom,
        signal: ctrl.signal,
        onProgress: setProgress,
      });
      await refreshStorage();
      onOfflineCacheChanged();
      setStatusMsg(
        ctrl.signal.aborted
          ? `Stopped. Saved ${region.tileCount} tiles (${formatBytes(region.bytesSaved)}).`
          : `Saved ${region.tileCount} real satellite tiles (${formatBytes(region.bytesSaved)}) to device storage.`
      );
    } catch (err) {
      setStatusMsg(err instanceof Error ? err.message : 'Download failed.');
    } finally {
      setDownloading(false);
      abortRef.current = null;
    }
  };

  const handleDeleteRegion = async (region: SavedSatelliteRegion) => {
    await satelliteTileService.deleteSavedRegion(region);
    await refreshStorage();
    onOfflineCacheChanged();
  };

  const totalSavedBytes = savedRegions.reduce((acc, r) => acc + r.bytesSaved, 0);

  const surface = isNight
    ? 'bg-slate-900 border-slate-700 text-slate-100'
    : 'bg-white border-slate-200 text-slate-900';
  const cardBg = isNight ? 'bg-slate-800/70 border-slate-700' : 'bg-slate-50 border-slate-200';
  const muted = isNight ? 'text-slate-400' : 'text-slate-500';

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/75 backdrop-blur-sm flex items-center justify-center p-3 sm:p-5">
      <div className={`w-full max-w-2xl h-[90vh] rounded-3xl border shadow-2xl overflow-hidden flex flex-col ${surface}`}>
        {/* Header */}
        <div className={`px-5 py-4 border-b flex items-center justify-between shrink-0 ${isNight ? 'border-slate-800' : 'border-slate-200'}`}>
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-sky-600/15 text-sky-500 flex items-center justify-center">
              <Satellite className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-lg font-bold leading-tight">
                {language === 'ar'
                  ? 'صور الأقمار الصناعية والتخزين دون إنترنت'
                  : language === 'de'
                  ? 'Satellitenbilder (Online / Offline)'
                  : language === 'tr'
                  ? 'Uydu Görüntüleri (Çevrimiçi / Çevrimdışı)'
                  : 'Satellite Imagery Manager'}
              </h2>
              <p className={`text-[11px] ${muted}`}>
                {language === 'ar'
                  ? 'مصادر مفتوحة وقانونية · تخزين فعلي داخل IndexedDB'
                  : 'Legally open sources · Real IndexedDB offline storage'}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => {
              abortRef.current?.abort();
              onClose();
            }}
            className={`w-9 h-9 rounded-full flex items-center justify-center ${isNight ? 'bg-slate-800 hover:bg-slate-700 text-slate-300' : 'bg-slate-100 hover:bg-slate-200 text-slate-700'}`}
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-5 space-y-5">
          {/* Display Mode Toggle */}
          <section className="space-y-2">
            <div className={`text-xs font-semibold ${muted}`}>
              {language === 'ar' ? 'وضع العرض الحالي' : 'Active Map Layer Mode'}
            </div>
            <div className="grid grid-cols-3 gap-2">
              {([
                { id: 'standard', label: language === 'ar' ? 'عادية' : 'Standard Map', icon: <MapIcon className="w-4 h-4" /> },
                { id: 'satellite_online', label: language === 'ar' ? 'مباشر (Online)' : 'Satellite Online', icon: <Wifi className="w-4 h-4" /> },
                { id: 'satellite_offline', label: language === 'ar' ? 'دون إنترنت' : 'Satellite Offline', icon: <WifiOff className="w-4 h-4" /> },
              ] as { id: BaseLayerMode; label: string; icon: React.ReactNode }[]).map((m) => (
                <button
                  key={m.id}
                  type="button"
                  onClick={() => onChangeMode(m.id, selectedSourceId)}
                  className={`py-2.5 px-2 rounded-xl border text-xs font-semibold flex flex-col items-center gap-1 transition-colors ${
                    baseLayerMode === m.id
                      ? 'bg-[#0b4da2] border-[#0b4da2] text-white'
                      : isNight
                      ? 'bg-slate-800 border-slate-700 text-slate-200 hover:bg-slate-700'
                      : 'bg-slate-50 border-slate-200 text-slate-700 hover:bg-slate-100'
                  }`}
                >
                  {m.icon}
                  <span className="truncate max-w-full">{m.label}</span>
                </button>
              ))}
            </div>
          </section>

          {/* Legally Open Source Selector */}
          <section className="space-y-2">
            <div className={`text-xs font-semibold flex items-center gap-1.5 ${muted}`}>
              <ShieldCheck className="w-3.5 h-3.5 text-emerald-500" />
              <span>
                {language === 'ar'
                  ? 'مصادر قانونية تسمح بالتنزيل والتخزين دون إنترنت'
                  : 'Legally Permissible Open Sources (No Esri/Google scraping)'}
              </span>
            </div>
            <div className="space-y-2">
              {SATELLITE_SOURCES.map((s) => {
                const active = s.id === selectedSourceId;
                return (
                  <button
                    key={s.id}
                    type="button"
                    onClick={() => handleSelectSource(s.id)}
                    className={`w-full p-3 rounded-2xl border text-start transition-colors ${
                      active
                        ? isNight
                          ? 'bg-sky-950/40 border-sky-500'
                          : 'bg-sky-50 border-sky-500'
                        : cardBg
                    }`}
                  >
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-sm font-bold">{s.name}</span>
                      <span className="text-[11px] font-semibold text-emerald-500 shrink-0">
                        {s.license}
                      </span>
                    </div>
                    <div className={`text-[11px] mt-1 ${muted}`}>
                      {s.coverage} · z{s.minZoom}–z{s.maxZoom}
                    </div>
                    <div className={`text-[10px] mt-0.5 opacity-80 ${muted}`}>{s.attribution}</div>
                  </button>
                );
              })}
            </div>
          </section>

          {/* Region & Zoom Picker */}
          <section className={`rounded-2xl border p-4 space-y-4 ${cardBg}`}>
            <div className="space-y-2">
              <div className="text-xs font-semibold">
                {language === 'ar' ? '1. اختر المنطقة للتنزيل' : '1. Select Area to Download'}
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-1.5">
                {SATELLITE_REGION_PRESETS.map((preset) => (
                  <button
                    key={preset.id}
                    type="button"
                    onClick={() => handleSelectRegion(preset.id)}
                    className={`p-2.5 rounded-xl border text-start transition-colors ${
                      selectedRegionId === preset.id
                        ? 'bg-sky-600 border-sky-600 text-white'
                        : isNight
                        ? 'bg-slate-900 border-slate-700 text-slate-200 hover:bg-slate-800'
                        : 'bg-white border-slate-200 text-slate-800 hover:bg-slate-100'
                    }`}
                  >
                    <div className="text-xs font-bold truncate">{preset.name}</div>
                    <div
                      className={`text-[10px] truncate ${
                        selectedRegionId === preset.id ? 'text-sky-100' : muted
                      }`}
                    >
                      {preset.subtitle}
                    </div>
                  </button>
                ))}
              </div>
            </div>

            {/* Zoom Sliders */}
            <div className="grid grid-cols-2 gap-4">
              <label className="space-y-1 text-xs">
                <div className="flex justify-between font-semibold">
                  <span>Min Zoom</span>
                  <span className="tabular-nums text-sky-500">z{minZoom}</span>
                </div>
                <input
                  type="range"
                  min={source.minZoom}
                  max={maxZoom}
                  value={minZoom}
                  onChange={(e) => setMinZoom(Number(e.target.value))}
                  className="w-full accent-sky-500"
                />
              </label>

              <label className="space-y-1 text-xs">
                <div className="flex justify-between font-semibold">
                  <span>Max Zoom</span>
                  <span className="tabular-nums text-sky-500">z{maxZoom}</span>
                </div>
                <input
                  type="range"
                  min={minZoom}
                  max={source.maxZoom}
                  value={maxZoom}
                  onChange={(e) => setMaxZoom(Number(e.target.value))}
                  className="w-full accent-sky-500"
                />
              </label>
            </div>

            {/* Storage & Size Estimate */}
            <div className={`rounded-xl border p-3 flex flex-col gap-1.5 text-xs ${isNight ? 'bg-slate-900/80 border-slate-700' : 'bg-white border-slate-200'}`}>
              <div className="flex items-center justify-between">
                <span className={muted}>Estimated tiles</span>
                <span className="font-bold tabular-nums">{tileCount.toLocaleString()}</span>
              </div>
              <div className="flex items-center justify-between">
                <span className={muted}>Estimated download &amp; storage</span>
                <span className="font-bold tabular-nums text-sky-500">{formatBytes(estBytes)}</span>
              </div>
              <div className="flex items-center justify-between">
                <span className={`flex items-center gap-1 ${muted}`}>
                  <HardDrive className="w-3.5 h-3.5" />
                  Available device storage
                </span>
                <span className="font-semibold tabular-nums">
                  {quota ? formatBytes(quota.availableBytes) : 'Unknown'}
                </span>
              </div>
            </div>

            {(exceedsCap || insufficientSpace) && (
              <div className="rounded-xl bg-amber-950/80 border border-amber-500/40 text-amber-100 p-2.5 text-[11px] flex items-center gap-2">
                <AlertTriangle className="w-4 h-4 shrink-0 text-amber-400" />
                <span>
                  {exceedsCap
                    ? `Too many tiles (${tileCount.toLocaleString()}). Browser batch cap is ${MAX_BROWSER_DOWNLOAD_TILES.toLocaleString()} tiles to respect fair-use limits.`
                    : 'Not enough free browser storage for this selection.'}
                </span>
              </div>
            )}

            {/* Progress Bar */}
            {(downloading || progress.total > 0) && (
              <div className="space-y-1.5">
                <div className="w-full h-2.5 rounded-full bg-slate-700/50 overflow-hidden">
                  <div
                    className="h-full bg-sky-500 transition-all duration-200"
                    style={{
                      width: `${progress.total > 0 ? Math.min(100, (progress.completed / progress.total) * 100) : 0}%`,
                    }}
                  />
                </div>
                <div className={`text-[11px] flex justify-between tabular-nums ${muted}`}>
                  <span>
                    {progress.completed} / {progress.total} tiles (saved {progress.saved}, skipped {progress.skipped}, failed {progress.failed})
                  </span>
                  <span>{formatBytes(progress.bytesSaved)}</span>
                </div>
              </div>
            )}

            {statusMsg && (
              <div className="text-xs font-medium text-emerald-500">{statusMsg}</div>
            )}

            <div className="flex gap-2">
              <button
                type="button"
                disabled={downloading || exceedsCap || insufficientSpace}
                onClick={handleStartDownload}
                className="flex-1 py-2.5 px-4 rounded-xl bg-[#0b4da2] hover:bg-[#093d82] disabled:opacity-45 text-white font-semibold text-sm flex items-center justify-center gap-2 transition-colors"
              >
                <Download className="w-4 h-4" />
                <span>
                  {downloading
                    ? 'Downloading real tiles…'
                    : language === 'ar'
                    ? 'تنزيل وحفظ المنطقة على الجهاز'
                    : 'Download & Save Offline'}
                </span>
              </button>
              {downloading && (
                <button
                  type="button"
                  onClick={() => abortRef.current?.abort()}
                  className="px-4 py-2.5 rounded-xl bg-rose-600 hover:bg-rose-500 text-white font-semibold text-sm flex items-center gap-1.5"
                >
                  <Square className="w-3.5 h-3.5 fill-white" />
                  <span>Stop</span>
                </button>
              )}
            </div>
          </section>

          {/* Saved Offline Regions */}
          <section className="space-y-2">
            <div className="flex items-center justify-between text-xs font-semibold">
              <span className={muted}>
                {language === 'ar' ? 'المناطق المحفوظة دون إنترنت' : 'Saved Offline Regions (IndexedDB)'}
              </span>
              <span className="text-emerald-500 tabular-nums">{formatBytes(totalSavedBytes)}</span>
            </div>

            {savedRegions.length === 0 ? (
              <div className={`rounded-2xl border p-5 text-center text-xs ${cardBg} ${muted}`}>
                {language === 'ar'
                  ? 'لا توجد مناطق صور أقمار صناعية محفوظة بعد. اختر منطقة واضغط تنزيل لحفظها فعلياً.'
                  : 'No satellite regions downloaded yet. Pick an area above to save real tiles offline.'}
              </div>
            ) : (
              <div className="space-y-2">
                {savedRegions.map((r) => {
                  const s = getSatelliteSource(r.sourceId);
                  return (
                    <div
                      key={r.id}
                      className={`rounded-2xl border p-3.5 flex items-center justify-between gap-3 ${cardBg}`}
                    >
                      <button
                        type="button"
                        onClick={() => {
                          setSelectedSourceId(r.sourceId);
                          onChangeMode('satellite_offline', r.sourceId);
                        }}
                        className="min-w-0 flex-1 text-start"
                      >
                        <div className="text-sm font-bold truncate">{r.name}</div>
                        <div className={`text-[11px] tabular-nums ${muted}`}>
                          {s.shortName} · z{r.minZoom}–z{r.maxZoom} · {r.tileCount} tiles · {formatBytes(r.bytesSaved)}
                        </div>
                      </button>
                      <button
                        type="button"
                        onClick={() => handleDeleteRegion(r)}
                        className={`p-2 rounded-xl hover:bg-rose-500/15 hover:text-rose-500 ${muted}`}
                        title="Delete saved region"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  );
                })}
              </div>
            )}
          </section>
        </div>
      </div>
    </div>
  );
};
