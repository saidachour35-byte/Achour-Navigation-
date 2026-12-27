import React from 'react';
import { LanguageCode, ScreenPreset, VehicleProfile, RoutePreferences, ThemeMode } from '../types';
import { translations } from '../i18n/translations';
import {
  Settings,
  Languages,
  Monitor,
  Zap,
  Shield,
  Volume2,
  Code2,
  X,
  Smartphone,
  Tablet,
  Car,
  Truck,
  Bike,
  Footprints,
  Eye,
  Camera,
  Layers,
  Moon,
  Sun,
  Compass,
} from 'lucide-react';

interface SettingsModalProps {
  isOpen: boolean;
  onClose: () => void;
  language: LanguageCode;
  onSelectLanguage: (lang: LanguageCode) => void;
  screenPreset: ScreenPreset;
  onSelectScreenPreset: (preset: ScreenPreset) => void;
  isLowRamMode: boolean;
  onToggleLowRamMode: (enabled: boolean) => void;
  isGermanStvoEnabled: boolean;
  onToggleGermanStvo: (enabled: boolean) => void;
  isVoiceGuidanceEnabled: boolean;
  onToggleVoiceGuidance: (enabled: boolean) => void;
  onOpenAndroidSource: () => void;

  // Extended Navigation & OsmAnd Settings
  routePreferences: RoutePreferences;
  onUpdateRoutePreferences: (prefs: RoutePreferences) => void;
  themeMode: ThemeMode;
  onSelectThemeMode: (theme: ThemeMode) => void;
  isSpeedCameraLayerEnabled: boolean;
  onToggleSpeedCameraLayer: (enabled: boolean) => void;
  is3dBuildingsEnabled: boolean;
  onToggle3dBuildings: (enabled: boolean) => void;
}

export const SettingsModal: React.FC<SettingsModalProps> = ({
  isOpen,
  onClose,
  language,
  onSelectLanguage,
  screenPreset,
  onSelectScreenPreset,
  isLowRamMode,
  onToggleLowRamMode,
  isGermanStvoEnabled,
  onToggleGermanStvo,
  isVoiceGuidanceEnabled,
  onToggleVoiceGuidance,
  onOpenAndroidSource,
  routePreferences,
  onUpdateRoutePreferences,
  themeMode,
  onSelectThemeMode,
  isSpeedCameraLayerEnabled,
  onToggleSpeedCameraLayer,
  is3dBuildingsEnabled,
  onToggle3dBuildings,
}) => {
  const t = translations[language];

  if (!isOpen) return null;

  const languages: { code: LanguageCode; label: string; flag: string }[] = [
    { code: 'ar', label: 'العربية (RTL)', flag: '🇩🇿 🇸🇦' },
    { code: 'en', label: 'English', flag: '🇬🇧 🇺🇸' },
    { code: 'de', label: 'Deutsch', flag: '🇩🇪' },
    { code: 'tr', label: 'Türkçe', flag: '🇹🇷' },
  ];

  const vehicleProfiles: { id: VehicleProfile; label: string; icon: React.ReactNode }[] = [
    { id: 'car', label: 'سيارة', icon: <Car className="w-5 h-5" /> },
    { id: 'truck', label: 'شاحنة', icon: <Truck className="w-5 h-5" /> },
    { id: 'motorcycle', label: 'دراجة نارية', icon: <Bike className="w-5 h-5 text-amber-400" /> },
    { id: 'bicycle', label: 'دراجة هوائية', icon: <Bike className="w-5 h-5 text-emerald-400" /> },
    { id: 'pedestrian', label: 'مشاة', icon: <Footprints className="w-5 h-5 text-sky-400" /> },
  ];

  const presets: { id: ScreenPreset; label: string; icon: React.ReactNode }[] = [
    { id: 'car_7', label: t.screenPresets.car_7, icon: <Tablet className="w-5 h-5" /> },
    { id: 'car_9', label: t.screenPresets.car_9, icon: <Monitor className="w-5 h-5" /> },
    { id: 'car_10', label: t.screenPresets.car_10, icon: <Monitor className="w-5 h-5" /> },
    { id: 'phone', label: t.screenPresets.phone, icon: <Smartphone className="w-5 h-5" /> },
  ];

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/80 backdrop-blur-md flex items-center justify-center p-4">
      <div className="bg-slate-900 border border-slate-800 rounded-3xl w-full max-w-2xl max-h-[90vh] flex flex-col shadow-2xl overflow-hidden">
        {/* Header */}
        <div className="p-4 md:p-6 border-b border-slate-800 flex items-center justify-between">
          <h2 className="text-xl md:text-2xl font-bold text-white flex items-center gap-2">
            <Settings className="w-6 h-6 text-sky-400" />
            <span>{t.settingsTitle}</span>
          </h2>
          <button
            onClick={onClose}
            className="w-10 h-10 rounded-full bg-slate-800 hover:bg-slate-700 text-slate-300 flex items-center justify-center transition-colors"
          >
            <X className="w-6 h-6" />
          </button>
        </div>

        <div className="p-6 space-y-6 overflow-y-auto flex-1">
          {/* Vehicle Profile Selection */}
          <section>
            <h3 className="text-sm font-bold text-slate-300 flex items-center gap-2 mb-3">
              <Car className="w-4 h-4 text-sky-400" />
              <span>نوع المركبة ونمط التوجيه</span>
            </h3>
            <div className="grid grid-cols-3 sm:grid-cols-5 gap-2">
              {vehicleProfiles.map((v) => (
                <button
                  key={v.id}
                  onClick={() =>
                    onUpdateRoutePreferences({ ...routePreferences, vehicleProfile: v.id })
                  }
                  className={`p-3 rounded-2xl font-bold text-xs flex flex-col items-center gap-1.5 transition-all ${
                    routePreferences.vehicleProfile === v.id
                      ? 'bg-sky-600 text-white shadow-lg ring-2 ring-white/30'
                      : 'bg-slate-800 hover:bg-slate-750 text-slate-300'
                  }`}
                >
                  {v.icon}
                  <span className="truncate">{v.label}</span>
                </button>
              ))}
            </div>
          </section>

          {/* Route Avoidance Preferences */}
          <section className="bg-slate-800/40 border border-slate-750 p-4 rounded-2xl space-y-3">
            <h3 className="text-sm font-bold text-white flex items-center gap-2">
              <Layers className="w-4 h-4 text-amber-400" />
              <span>خيارات تفادي الطرق (Avoidances)</span>
            </h3>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
              <label className="flex items-center gap-2 cursor-pointer text-slate-300">
                <input
                  type="checkbox"
                  checked={routePreferences.avoidHighways}
                  onChange={(e) =>
                    onUpdateRoutePreferences({
                      ...routePreferences,
                      avoidHighways: e.target.checked,
                    })
                  }
                  className="rounded bg-slate-700 text-sky-500 focus:ring-0"
                />
                <span>تجنب الطرق السريعة (Autobahnen)</span>
              </label>

              <label className="flex items-center gap-2 cursor-pointer text-slate-300">
                <input
                  type="checkbox"
                  checked={routePreferences.avoidTolls}
                  onChange={(e) =>
                    onUpdateRoutePreferences({ ...routePreferences, avoidTolls: e.target.checked })
                  }
                  className="rounded bg-slate-700 text-sky-500 focus:ring-0"
                />
                <span>تجنب الطرق المدفوعة (Tolls)</span>
              </label>

              <label className="flex items-center gap-2 cursor-pointer text-slate-300">
                <input
                  type="checkbox"
                  checked={routePreferences.avoidFerries}
                  onChange={(e) =>
                    onUpdateRoutePreferences({ ...routePreferences, avoidFerries: e.target.checked })
                  }
                  className="rounded bg-slate-700 text-sky-500 focus:ring-0"
                />
                <span>تجنب العبارات البحرية</span>
              </label>

              <label className="flex items-center gap-2 cursor-pointer text-slate-300">
                <input
                  type="checkbox"
                  checked={routePreferences.avoidUnpaved}
                  onChange={(e) =>
                    onUpdateRoutePreferences({ ...routePreferences, avoidUnpaved: e.target.checked })
                  }
                  className="rounded bg-slate-700 text-sky-500 focus:ring-0"
                />
                <span>تجنب الطرق غير المعبدة (Off-road)</span>
              </label>
            </div>
          </section>

          {/* Fixed Speed Camera Layer */}
          <div className="bg-slate-800/50 border border-slate-750 p-4 rounded-2xl flex items-center justify-between">
            <div className="flex items-center gap-3">
              <div className="p-2.5 bg-amber-950/60 text-amber-400 rounded-xl">
                <Camera className="w-5 h-5" />
              </div>
              <div>
                <h4 className="text-sm font-bold text-white">طبقة مواقع كاميرات السرعة الثابتة</h4>
                <p className="text-xs text-slate-400 max-w-sm">
                  عرض مواقع الكاميرات المعروفة مجسّمة. (ملاحظة: تُعطّل وتُخفى تلقائياً أثناء الملاحة النشطة داخل ألمانيا التزاماً بالقانون StVO § 23).
                </p>
              </div>
            </div>
            <label className="relative inline-flex items-center cursor-pointer">
              <input
                type="checkbox"
                checked={isSpeedCameraLayerEnabled}
                onChange={(e) => onToggleSpeedCameraLayer(e.target.checked)}
                className="sr-only peer"
              />
              <div className="w-11 h-6 bg-slate-700 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-slate-300 after:border after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:bg-amber-600"></div>
            </label>
          </div>

          {/* Language Selection */}
          <section>
            <h3 className="text-sm font-bold text-slate-300 flex items-center gap-2 mb-3">
              <Languages className="w-4 h-4 text-sky-400" />
              <span>{t.languageTitle}</span>
            </h3>
            <div className="grid grid-cols-2 gap-2.5">
              {languages.map((l) => (
                <button
                  key={l.code}
                  onClick={() => onSelectLanguage(l.code)}
                  className={`p-3 rounded-2xl font-bold text-sm flex items-center justify-between transition-all ${
                    language === l.code
                      ? 'bg-sky-600 text-white shadow-lg shadow-sky-900/30 ring-2 ring-white/30'
                      : 'bg-slate-800 hover:bg-slate-750 text-slate-300'
                  }`}
                >
                  <span>{l.label}</span>
                  <span className="text-base">{l.flag}</span>
                </button>
              ))}
            </div>
          </section>

          {/* Theme Mode: Day / Night / Auto */}
          <section>
            <h3 className="text-sm font-bold text-slate-300 flex items-center gap-2 mb-3">
              <Sun className="w-4 h-4 text-amber-400" />
              <span>نمط عرض الخريطة (Theme)</span>
            </h3>
            <div className="grid grid-cols-3 gap-2.5">
              <button
                onClick={() => onSelectThemeMode('night')}
                className={`p-3 rounded-2xl font-semibold text-xs md:text-sm flex items-center justify-center gap-2 ${
                  themeMode === 'night'
                    ? 'bg-sky-600 text-white shadow-lg'
                    : 'bg-slate-800 text-slate-300'
                }`}
              >
                <Moon className="w-4 h-4" />
                <span>ليلي (Night)</span>
              </button>
              <button
                onClick={() => onSelectThemeMode('day')}
                className={`p-3 rounded-2xl font-semibold text-xs md:text-sm flex items-center justify-center gap-2 ${
                  themeMode === 'day'
                    ? 'bg-sky-600 text-white shadow-lg'
                    : 'bg-slate-800 text-slate-300'
                }`}
              >
                <Sun className="w-4 h-4" />
                <span>نهاري (Day)</span>
              </button>
              <button
                onClick={() => onSelectThemeMode('auto')}
                className={`p-3 rounded-2xl font-semibold text-xs md:text-sm flex items-center justify-center gap-2 ${
                  themeMode === 'auto'
                    ? 'bg-sky-600 text-white shadow-lg'
                    : 'bg-slate-800 text-slate-300'
                }`}
              >
                <Eye className="w-4 h-4" />
                <span>تلقائي (Auto)</span>
              </button>
            </div>
          </section>

          {/* Screen Preset */}
          <section>
            <h3 className="text-sm font-bold text-slate-300 flex items-center gap-2 mb-3">
              <Monitor className="w-4 h-4 text-sky-400" />
              <span>{t.screenPresetTitle}</span>
            </h3>
            <div className="grid grid-cols-2 gap-2.5">
              {presets.map((p) => (
                <button
                  key={p.id}
                  onClick={() => onSelectScreenPreset(p.id)}
                  className={`p-3 rounded-2xl font-semibold text-xs md:text-sm flex items-center gap-2.5 transition-all ${
                    screenPreset === p.id
                      ? 'bg-sky-600 text-white shadow-lg shadow-sky-900/30 ring-2 ring-white/30'
                      : 'bg-slate-800 hover:bg-slate-750 text-slate-300'
                  }`}
                >
                  {p.icon}
                  <span className="truncate">{p.label}</span>
                </button>
              ))}
            </div>
          </section>

          {/* 3D Buildings Toggle */}
          <div className="bg-slate-800/50 border border-slate-750 p-4 rounded-2xl flex items-center justify-between">
            <div className="flex items-center gap-3">
              <div className="p-2.5 bg-sky-950/60 text-sky-400 rounded-xl">
                <Compass className="w-5 h-5" />
              </div>
              <div>
                <h4 className="text-sm font-bold text-white">المباني ثلاثية الأبعاد (3D Buildings)</h4>
                <p className="text-xs text-slate-400">إظهار ارتفاعات المباني والكتل المعمارية عند توفر بياناتها</p>
              </div>
            </div>
            <label className="relative inline-flex items-center cursor-pointer">
              <input
                type="checkbox"
                checked={is3dBuildingsEnabled}
                onChange={(e) => onToggle3dBuildings(e.target.checked)}
                className="sr-only peer"
              />
              <div className="w-11 h-6 bg-slate-700 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-slate-300 after:border after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:bg-sky-600"></div>
            </label>
          </div>

          {/* 1GB Low RAM Optimization */}
          <div className="bg-slate-800/50 border border-slate-750 p-4 rounded-2xl flex items-center justify-between">
            <div className="flex items-center gap-3">
              <div className="p-2.5 bg-amber-950/60 text-amber-400 rounded-xl">
                <Zap className="w-5 h-5" />
              </div>
              <div>
                <h4 className="text-sm font-bold text-white">{t.lowRamModeTitle}</h4>
                <p className="text-xs text-slate-400 max-w-sm">{t.lowRamModeDesc}</p>
              </div>
            </div>
            <label className="relative inline-flex items-center cursor-pointer">
              <input
                type="checkbox"
                checked={isLowRamMode}
                onChange={(e) => onToggleLowRamMode(e.target.checked)}
                className="sr-only peer"
              />
              <div className="w-11 h-6 bg-slate-700 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-slate-300 after:border after:rounded-full after:h-5 after:w-5 after:transition-all peer-checked:bg-amber-600"></div>
            </label>
          </div>

          {/* Android Native Source Code Button */}
          <div className="pt-2">
            <button
              onClick={() => {
                onClose();
                onOpenAndroidSource();
              }}
              className="w-full py-3.5 bg-slate-800 hover:bg-slate-750 border border-slate-700 text-sky-400 font-bold rounded-2xl flex items-center justify-center gap-2 text-sm transition-all"
            >
              <Code2 className="w-5 h-5" />
              <span>{t.viewAndroidSource}</span>
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
