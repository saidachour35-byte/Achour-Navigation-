import React from 'react';
import { MapRegion, LanguageCode } from '../types';
import { translations } from '../i18n/translations';
import { DownloadCloud, CheckCircle, Trash2, X, HardDrive, Loader2 } from 'lucide-react';

interface OfflineMapsModalProps {
  isOpen: boolean;
  onClose: () => void;
  language: LanguageCode;
  regions: MapRegion[];
  onDownload: (regionId: string) => void;
  onDelete: (regionId: string) => void;
  totalStorageMb: number;
}

export const OfflineMapsModal: React.FC<OfflineMapsModalProps> = ({
  isOpen,
  onClose,
  language,
  regions,
  onDownload,
  onDelete,
  totalStorageMb,
}) => {
  const t = translations[language];

  if (!isOpen) return null;

  const getRegionName = (r: MapRegion) => {
    switch (language) {
      case 'ar':
        return r.nameAr;
      case 'de':
        return r.nameDe;
      case 'tr':
        return r.nameTr;
      default:
        return r.name;
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/80 backdrop-blur-md flex items-center justify-center p-4">
      <div className="bg-slate-900 border border-slate-800 rounded-3xl w-full max-w-2xl max-h-[90vh] flex flex-col shadow-2xl overflow-hidden">
        {/* Header */}
        <div className="p-4 md:p-6 border-b border-slate-800 flex items-center justify-between">
          <div>
            <h2 className="text-xl md:text-2xl font-bold text-white flex items-center gap-2">
              <DownloadCloud className="w-6 h-6 text-sky-400" />
              <span>{t.offlineMapsTitle}</span>
            </h2>
            <p className="text-xs md:text-sm text-slate-400 mt-1">{t.offlineDesc}</p>
          </div>
          <button
            onClick={onClose}
            className="w-10 h-10 rounded-full bg-slate-800 hover:bg-slate-700 text-slate-300 flex items-center justify-center transition-colors"
          >
            <X className="w-6 h-6" />
          </button>
        </div>

        {/* Storage Bar */}
        <div className="bg-slate-800/40 p-4 border-b border-slate-800 flex items-center justify-between">
          <div className="flex items-center gap-2 text-sm text-slate-300">
            <HardDrive className="w-4 h-4 text-sky-400" />
            <span>{t.storageUsed}:</span>
            <span className="font-bold text-white tabular-nums">{totalStorageMb} MB</span>
          </div>
          <span className="text-xs text-emerald-400 font-semibold bg-emerald-500/10 px-2.5 py-1 rounded-full">
            OsmAnd Binary Maps (.obf)
          </span>
        </div>

        {/* Regions List */}
        <div className="flex-1 overflow-y-auto p-4 space-y-3">
          {regions.map((region) => (
            <div
              key={region.id}
              className="bg-slate-800/60 border border-slate-750 p-4 rounded-2xl flex flex-col sm:flex-row sm:items-center justify-between gap-4"
            >
              <div className="min-w-0 flex-1">
                <div className="flex items-center gap-2">
                  <h3 className="text-base font-bold text-white truncate">{getRegionName(region)}</h3>
                  {region.isDownloaded && (
                    <span className="text-[10px] bg-emerald-500/20 text-emerald-400 px-2 py-0.5 rounded-full font-bold flex items-center gap-1">
                      <CheckCircle className="w-3 h-3" />
                      {t.downloaded}
                    </span>
                  )}
                </div>
                <p className="text-xs text-slate-400 mt-1">
                  الحجم المقدر: <span className="font-bold text-slate-200 tabular-nums">{region.sizeMb} MB</span>
                </p>

                {/* Progress bar during download */}
                {region.isDownloading && (
                  <div className="mt-2 w-full bg-slate-700 h-2 rounded-full overflow-hidden">
                    <div
                      className="bg-sky-500 h-full transition-all duration-200"
                      style={{ width: `${region.downloadProgress || 0}%` }}
                    />
                  </div>
                )}
              </div>

              <div className="flex items-center gap-2 shrink-0">
                {region.isDownloading ? (
                  <button
                    disabled
                    className="px-4 py-2 bg-sky-900/50 text-sky-300 font-bold rounded-xl flex items-center gap-2 text-sm cursor-not-allowed"
                  >
                    <Loader2 className="w-4 h-4 animate-spin" />
                    <span>{region.downloadProgress}%</span>
                  </button>
                ) : region.isDownloaded ? (
                  <button
                    onClick={() => onDelete(region.id)}
                    className="px-3.5 py-2 bg-slate-800 hover:bg-rose-900/40 text-slate-400 hover:text-rose-400 font-semibold rounded-xl flex items-center gap-1.5 text-xs transition-colors"
                  >
                    <Trash2 className="w-4 h-4" />
                    <span>{t.deleteMap}</span>
                  </button>
                ) : (
                  <button
                    onClick={() => onDownload(region.id)}
                    className="px-4 py-2.5 bg-sky-600 hover:bg-sky-500 text-white font-bold rounded-xl flex items-center gap-2 text-sm shadow-lg shadow-sky-900/30 transition-all active:scale-95"
                  >
                    <DownloadCloud className="w-4 h-4" />
                    <span>{t.downloadMap}</span>
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};
