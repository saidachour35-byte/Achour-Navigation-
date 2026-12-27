import React, { useState } from 'react';
import {
  CAR_BRANDS,
  CAR_COLORS,
  CAR_MODELS,
  CarBrandId,
  getCarColor,
  getCarModel,
} from '../data/carLibrary';
import { TopDownCarSvg } from './TopDownCarSvg';
import { LanguageCode } from '../types';
import { Check, Download, Loader2, Trash2, X, RotateCw } from 'lucide-react';

interface CarLibraryPanelProps {
  language: LanguageCode;
  selectedCarId: string;
  selectedColorId: string;
  downloadedCarIds: string[];
  onSelectCar: (id: string) => void;
  onSelectColor: (colorId: string) => void;
  onDownloadCar: (id: string) => void;
  onDeleteCar: (id: string) => void;
  onClose: () => void;
  isNight: boolean;
  embedded?: boolean;
}

export const CarLibraryPanel: React.FC<CarLibraryPanelProps> = ({
  language,
  selectedCarId,
  selectedColorId,
  downloadedCarIds,
  onSelectCar,
  onSelectColor,
  onDownloadCar,
  onDeleteCar,
  onClose,
  isNight,
  embedded = false,
}) => {
  const [brandFilter, setBrandFilter] = useState<'all' | CarBrandId>('all');
  const [downloadingId, setDownloadingId] = useState<string | null>(null);
  const [previewAngle, setPreviewAngle] = useState(0);

  const activeCar = getCarModel(selectedCarId);
  const activeColor = getCarColor(selectedColorId);

  const filteredModels =
    brandFilter === 'all' ? CAR_MODELS : CAR_MODELS.filter((m) => m.brand === brandFilter);

  const handleSimulatedDownload = (carId: string) => {
    setDownloadingId(carId);
    window.setTimeout(() => {
      onDownloadCar(carId);
      setDownloadingId(null);
    }, 650);
  };

  const labels = {
    title:
      language === 'ar'
        ? 'مكتبة السيارات وألوانها'
        : language === 'de'
        ? 'Fahrzeug-Bibliothek'
        : language === 'tr'
        ? 'Araç Kütüphanesi'
        : 'Car Library',
    subtitle:
      language === 'ar'
        ? 'تصاميم علوية متجهية للمعاينة · تلوين فوري دون إعادة تنزيل'
        : language === 'de'
        ? 'Vektor-Draufsichten zur Vorschau · Farbwechsel ohne erneuten Download'
        : language === 'tr'
        ? 'Önizleme için üstten görünüm · Yeniden indirmeden renk değiştirme'
        : 'Top-down vector previews · instant color swap with no re-download',
    all: language === 'ar' ? 'الكل' : language === 'de' ? 'Alle' : language === 'tr' ? 'Tümü' : 'All',
    useOnMap:
      language === 'ar' ? 'استخدام' : language === 'de' ? 'Wählen' : language === 'tr' ? 'Seç' : 'Select',
    active:
      language === 'ar' ? 'مفعّلة' : language === 'de' ? 'Aktiv' : language === 'tr' ? 'Aktif' : 'Active',
    download:
      language === 'ar' ? 'تنزيل' : language === 'de' ? 'Laden' : language === 'tr' ? 'İndir' : 'Download',
    savedOffline:
      language === 'ar' ? 'محفوظة محلياً' : language === 'de' ? 'Offline gespeichert' : language === 'tr' ? 'Çevrimdışı hazır' : 'Saved offline',
  };

  const surface = isNight
    ? 'bg-slate-900 border-slate-800 text-slate-100'
    : 'bg-white border-slate-200 text-slate-900';
  const muted = isNight ? 'text-slate-400' : 'text-slate-500';
  const subtleCard = isNight
    ? 'bg-slate-800/70 border-slate-700/80'
    : 'bg-slate-50 border-slate-200';

  const content = (
    <div className={`w-full h-full flex flex-col overflow-hidden ${surface}`}>
      {/* Header */}
      <div className={`px-4 py-3.5 border-b flex items-center justify-between gap-2 shrink-0 ${isNight ? 'border-slate-800' : 'border-slate-200'}`}>
        <div className="min-w-0">
          <h2 className="text-lg font-bold truncate">{labels.title}</h2>
          <p className={`text-[11px] truncate ${muted}`}>{labels.subtitle}</p>
        </div>
        {!embedded && (
          <button
            type="button"
            onClick={onClose}
            className={`w-9 h-9 rounded-full flex items-center justify-center shrink-0 transition-colors ${isNight ? 'bg-slate-800 hover:bg-slate-700 text-slate-300' : 'bg-slate-100 hover:bg-slate-200 text-slate-700'}`}
          >
            <X className="w-5 h-5" />
          </button>
        )}
      </div>

      {/* Live Preview Stage + Dynamic Color Picker */}
      <div className={`p-4 border-b shrink-0 ${isNight ? 'bg-slate-950/50 border-slate-800' : 'bg-sky-50/60 border-slate-200'}`}>
        <div className="flex flex-col sm:flex-row items-center gap-4">
          <div className={`w-28 h-28 rounded-2xl border flex items-center justify-center relative shrink-0 ${isNight ? 'bg-slate-900 border-slate-800' : 'bg-white border-sky-100 shadow-sm'}`}>
            <TopDownCarSvg
              bodyStyle={activeCar.bodyStyle}
              colorId={selectedColorId}
              size={84}
              rotationDeg={previewAngle}
            />
          </div>

          <div className="flex-1 min-w-0 w-full space-y-2.5">
            <div className="flex items-baseline justify-between gap-2">
              <div className="truncate">
                <span className="font-bold text-base">
                  {activeCar.brandLabel} {activeCar.model}
                </span>
                <span className={`text-xs ms-2 ${muted}`}>{activeColor.label[language]}</span>
              </div>
              <span className={`text-[11px] tabular-nums ${muted}`}>{previewAngle}°</span>
            </div>

            {/* Color Swatches */}
            <div className="flex flex-wrap items-center gap-2">
              {CAR_COLORS.map((swatch) => {
                const isSelected = swatch.id === selectedColorId;
                return (
                  <button
                    key={swatch.id}
                    type="button"
                    onClick={() => onSelectColor(swatch.id)}
                    title={swatch.label[language]}
                    className={`w-8 h-8 rounded-full border-2 flex items-center justify-center transition-transform active:scale-95 ${
                      isSelected
                        ? 'border-sky-500 scale-110 ring-2 ring-sky-400/40'
                        : isNight
                        ? 'border-slate-700'
                        : 'border-slate-300'
                    }`}
                    style={{ backgroundColor: swatch.hex }}
                  >
                    {isSelected && (
                      <Check
                        className={`w-4 h-4 ${swatch.id === 'white' || swatch.id === 'silver' ? 'text-slate-900' : 'text-white'}`}
                        strokeWidth={3}
                      />
                    )}
                  </button>
                );
              })}
            </div>

            {/* Rotation Slider */}
            <div className="flex items-center gap-2">
              <RotateCw className={`w-3.5 h-3.5 shrink-0 ${muted}`} />
              <input
                type="range"
                min={0}
                max={360}
                value={previewAngle}
                onChange={(e) => setPreviewAngle(Number(e.target.value))}
                className="flex-1 accent-sky-600 h-1.5"
                aria-label="Preview rotation"
              />
            </div>
          </div>
        </div>
      </div>

      {/* Brand Tabs */}
      <div className={`px-4 py-2.5 border-b flex items-center gap-1.5 overflow-x-auto no-scrollbar shrink-0 ${isNight ? 'border-slate-800' : 'border-slate-200'}`}>
        <button
          type="button"
          onClick={() => setBrandFilter('all')}
          className={`px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-colors ${
            brandFilter === 'all'
              ? 'bg-sky-600 text-white'
              : isNight
              ? 'text-slate-300 hover:bg-slate-800'
              : 'text-slate-600 hover:bg-slate-100'
          }`}
        >
          {labels.all}
        </button>
        {CAR_BRANDS.map((b) => (
          <button
            key={b.id}
            type="button"
            onClick={() => setBrandFilter(b.id)}
            className={`px-3 py-1.5 rounded-lg text-xs font-semibold whitespace-nowrap shrink-0 transition-colors ${
              brandFilter === b.id
                ? 'bg-sky-600 text-white'
                : isNight
                ? 'text-slate-300 hover:bg-slate-800'
                : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            {b.name}
          </button>
        ))}
      </div>

      {/* Models Grid */}
      <div className="flex-1 overflow-y-auto p-4 grid grid-cols-2 sm:grid-cols-3 gap-2.5 content-start">
        {filteredModels.map((car) => {
          const isDownloaded = car.builtIn || downloadedCarIds.includes(car.id);
          const isSelected = selectedCarId === car.id;
          const isDownloading = downloadingId === car.id;
          return (
            <div
              key={car.id}
              className={`rounded-2xl border p-3 flex flex-col items-center text-center transition-all ${
                isSelected
                  ? 'border-sky-500 ring-2 ring-sky-500/25 bg-sky-500/10'
                  : subtleCard
              }`}
            >
              <TopDownCarSvg
                bodyStyle={car.bodyStyle}
                colorId={isSelected ? selectedColorId : selectedColorId}
                size={54}
              />
              <div className="mt-2 font-bold text-xs leading-tight">
                {car.brandLabel === 'Standard' ? car.model : `${car.brandLabel} ${car.model}`}
              </div>
              <div className={`text-[10px] mt-0.5 tabular-nums ${muted}`}>
                {car.bodyStyle.toUpperCase()} · {car.packageSizeKb} KB
                {isDownloaded && !car.builtIn ? ` · ${labels.savedOffline}` : ''}
              </div>

              <div className="mt-2.5 w-full flex items-center gap-1.5">
                {isDownloading ? (
                  <button
                    type="button"
                    disabled
                    className="flex-1 py-1.5 rounded-lg bg-sky-600/40 text-sky-200 text-[11px] font-semibold flex items-center justify-center gap-1"
                  >
                    <Loader2 className="w-3.5 h-3.5 animate-spin" />
                  </button>
                ) : isDownloaded ? (
                  <>
                    <button
                      type="button"
                      onClick={() => onSelectCar(car.id)}
                      className={`flex-1 py-1.5 rounded-lg text-[11px] font-semibold transition-colors ${
                        isSelected
                          ? 'bg-sky-600 text-white'
                          : isNight
                          ? 'bg-slate-700 hover:bg-sky-600 text-white'
                          : 'bg-slate-900 hover:bg-sky-600 text-white'
                      }`}
                    >
                      {isSelected ? labels.active : labels.useOnMap}
                    </button>
                    {!car.builtIn && !isSelected && (
                      <button
                        type="button"
                        onClick={() => onDeleteCar(car.id)}
                        className={`p-1.5 rounded-lg transition-colors ${isNight ? 'text-slate-400 hover:bg-rose-950/60 hover:text-rose-400' : 'text-slate-400 hover:bg-rose-50 hover:text-rose-600'}`}
                        title="Remove"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    )}
                  </>
                ) : (
                  <button
                    type="button"
                    onClick={() => handleSimulatedDownload(car.id)}
                    className={`w-full py-1.5 rounded-lg border text-[11px] font-semibold flex items-center justify-center gap-1 transition-colors ${
                      isNight
                        ? 'border-sky-500/50 text-sky-300 hover:bg-sky-600 hover:text-white'
                        : 'border-sky-300 text-sky-700 hover:bg-sky-600 hover:text-white'
                    }`}
                  >
                    <Download className="w-3 h-3" />
                    <span>{labels.download}</span>
                  </button>
                )}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );

  if (embedded) return content;

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/75 backdrop-blur-sm flex items-center justify-center p-3 sm:p-5">
      <div className="w-full max-w-2xl h-[86vh] rounded-3xl overflow-hidden shadow-2xl border border-slate-700/50">
        {content}
      </div>
    </div>
  );
};
