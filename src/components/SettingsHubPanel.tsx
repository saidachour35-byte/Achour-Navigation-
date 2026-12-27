import React from 'react';
import { LanguageCode, RoutePreferences, ThemeMode, VehicleProfile } from '../types';
import {
  Globe,
  Sun,
  Moon,
  Monitor,
  Car,
  Volume2,
  ShieldCheck,
  DownloadCloud,
  Cpu,
  Palette,
  Navigation,
  Building2,
  ChevronRight,
  X,
  Info,
} from 'lucide-react';

interface SettingsHubPanelProps {
  language: LanguageCode;
  onSelectLanguage: (lang: LanguageCode) => void;
  themeMode: ThemeMode;
  onSelectThemeMode: (mode: ThemeMode) => void;
  routePreferences: RoutePreferences;
  onUpdateRoutePreferences: (prefs: RoutePreferences) => void;
  isVoiceGuidanceEnabled: boolean;
  onToggleVoiceGuidance: (enabled: boolean) => void;
  is3dBuildingsEnabled: boolean;
  onToggle3dBuildings: (enabled: boolean) => void;
  isSpeedCameraLayerEnabled: boolean;
  onToggleSpeedCameraLayer: (enabled: boolean) => void;
  onOpenCarLibrary: () => void;
  onOpenOfflineMaps: () => void;
  onOpenGpsDiagnostics: () => void;
  onOpenBrandingShowcase: () => void;
  onOpenVoiceSelector: () => void;
  onOpenSatelliteManager: () => void;
  tunnelAutoNightEnabled: boolean;
  onToggleTunnelAutoNight: (enabled: boolean) => void;
  onResetFirstLaunch: () => void;
  onClose: () => void;
  isNight: boolean;
  embedded?: boolean;
}

const VEHICLE_PROFILES: { id: VehicleProfile; label: Record<LanguageCode, string> }[] = [
  { id: 'car', label: { en: 'Car', de: 'PKW', ar: 'سيارة', tr: 'Otomobil' } },
  { id: 'motorcycle', label: { en: 'Moto', de: 'Motorrad', ar: 'دراجة نارية', tr: 'Motosiklet' } },
  { id: 'truck', label: { en: 'Truck', de: 'LKW', ar: 'شاحنة', tr: 'Kamyon' } },
  { id: 'bicycle', label: { en: 'Bike', de: 'Fahrrad', ar: 'دراجة', tr: 'Bisiklet' } },
  { id: 'pedestrian', label: { en: 'Walk', de: 'Zu Fuß', ar: 'مشي', tr: 'Yaya' } },
];

export const SettingsHubPanel: React.FC<SettingsHubPanelProps> = ({
  language,
  onSelectLanguage,
  themeMode,
  onSelectThemeMode,
  routePreferences,
  onUpdateRoutePreferences,
  isVoiceGuidanceEnabled,
  onToggleVoiceGuidance,
  is3dBuildingsEnabled,
  onToggle3dBuildings,
  isSpeedCameraLayerEnabled,
  onToggleSpeedCameraLayer,
  onOpenCarLibrary,
  onOpenOfflineMaps,
  onOpenGpsDiagnostics,
  onOpenBrandingShowcase,
  onOpenVoiceSelector,
  onOpenSatelliteManager,
  tunnelAutoNightEnabled,
  onToggleTunnelAutoNight,
  onResetFirstLaunch,
  onClose,
  isNight,
  embedded = false,
}) => {
  const surface = isNight
    ? 'bg-slate-900 border-slate-800 text-slate-100'
    : 'bg-white border-slate-200 text-slate-900';
  const sectionBg = isNight
    ? 'bg-slate-800/60 border-slate-700/70'
    : 'bg-slate-50 border-slate-200';
  const divider = isNight ? 'border-slate-700/70' : 'border-slate-200';
  const muted = isNight ? 'text-slate-400' : 'text-slate-500';

  const heading =
    language === 'ar'
      ? 'الإعدادات'
      : language === 'de'
      ? 'Einstellungen'
      : language === 'tr'
      ? 'Ayarlar'
      : 'Settings';

  const body = (
    <div className={`w-full h-full flex flex-col overflow-hidden ${surface}`}>
      <div className={`px-4 py-3.5 border-b flex items-center justify-between shrink-0 ${isNight ? 'border-slate-800' : 'border-slate-200'}`}>
        <div>
          <h2 className="text-lg font-bold">{heading}</h2>
          <p className={`text-[11px] ${muted}`}>Achour Navigation · OsmAnd r5.5 Menus</p>
        </div>
        {!embedded && (
          <button
            type="button"
            onClick={onClose}
            className={`w-9 h-9 rounded-full flex items-center justify-center transition-colors ${isNight ? 'bg-slate-800 hover:bg-slate-700 text-slate-300' : 'bg-slate-100 hover:bg-slate-200 text-slate-700'}`}
          >
            <X className="w-5 h-5" />
          </button>
        )}
      </div>

      <div className="flex-1 overflow-y-auto p-4 space-y-5">
        {/* Language & First Launch */}
        <section className="space-y-2">
          <div className={`text-xs font-semibold flex items-center gap-1.5 ${muted}`}>
            <Globe className="w-3.5 h-3.5 text-sky-500" />
            <span>{language === 'ar' ? 'اللغة وبداية التشغيل' : language === 'de' ? 'Sprache & Erststart' : language === 'tr' ? 'Dil ve İlk Açılış' : 'Language & First Launch'}</span>
          </div>
          <div className={`rounded-2xl border p-3 space-y-3 ${sectionBg}`}>
            <div className="grid grid-cols-4 gap-1.5">
              {([
                { code: 'de', label: 'Deutsch' },
                { code: 'en', label: 'English' },
                { code: 'ar', label: 'العربية' },
                { code: 'tr', label: 'Türkçe' },
              ] as { code: LanguageCode; label: string }[]).map((opt) => (
                <button
                  key={opt.code}
                  type="button"
                  onClick={() => onSelectLanguage(opt.code)}
                  className={`py-2 px-1 rounded-xl text-xs font-semibold transition-colors whitespace-nowrap ${
                    language === opt.code
                      ? 'bg-sky-600 text-white'
                      : isNight
                      ? 'bg-slate-900 text-slate-300 hover:bg-slate-700'
                      : 'bg-white text-slate-700 hover:bg-slate-100 border border-slate-200'
                  }`}
                >
                  {opt.label}
                </button>
              ))}
            </div>
            <button
              type="button"
              onClick={onResetFirstLaunch}
              className={`w-full py-2 px-3 rounded-xl text-xs font-medium border flex items-center justify-between transition-colors ${isNight ? 'border-slate-700 hover:bg-slate-700/60 text-slate-200' : 'border-slate-200 bg-white hover:bg-slate-100 text-slate-700'}`}
            >
              <span>{language === 'ar' ? 'إعادة فتح شاشة اختيار اللغة عند البداية' : language === 'de' ? 'Sprachauswahl beim Start testen' : language === 'tr' ? 'İlk açılış dil ekranını aç' : 'Preview First-Launch Language Picker'}</span>
              <ChevronRight className="w-4 h-4 opacity-60" />
            </button>
          </div>
        </section>

        {/* Appearance */}
        <section className="space-y-2">
          <div className={`text-xs font-semibold flex items-center gap-1.5 ${muted}`}>
            <Sun className="w-3.5 h-3.5 text-sky-500" />
            <span>{language === 'ar' ? 'المظهر والعرض' : language === 'de' ? 'Darstellung' : language === 'tr' ? 'Görünüm' : 'Appearance'}</span>
          </div>
          <div className={`rounded-2xl border overflow-hidden ${sectionBg}`}>
            <div className="p-3 grid grid-cols-3 gap-1.5">
              {([
                { id: 'day', label: language === 'ar' ? 'نهاري' : language === 'de' ? 'Tag' : language === 'tr' ? 'Gündüz' : 'Day', icon: <Sun className="w-3.5 h-3.5" /> },
                { id: 'night', label: language === 'ar' ? 'ليلي' : language === 'de' ? 'Nacht' : language === 'tr' ? 'Gece' : 'Night', icon: <Moon className="w-3.5 h-3.5" /> },
                { id: 'auto', label: language === 'ar' ? 'تلقائي' : 'Auto', icon: <Monitor className="w-3.5 h-3.5" /> },
              ] as { id: ThemeMode; label: string; icon: React.ReactNode }[]).map((m) => (
                <button
                  key={m.id}
                  type="button"
                  onClick={() => onSelectThemeMode(m.id)}
                  className={`py-2 rounded-xl text-xs font-semibold flex items-center justify-center gap-1.5 transition-colors ${
                    themeMode === m.id
                      ? 'bg-sky-600 text-white'
                      : isNight
                      ? 'bg-slate-900 text-slate-300 hover:bg-slate-700'
                      : 'bg-white text-slate-700 hover:bg-slate-100 border border-slate-200'
                  }`}
                >
                  {m.icon}
                  <span>{m.label}</span>
                </button>
              ))}
            </div>
            <button
              type="button"
              onClick={() => onToggle3dBuildings(!is3dBuildingsEnabled)}
              className={`w-full px-3.5 py-3 border-t flex items-center justify-between text-sm ${divider}`}
            >
              <span className="flex items-center gap-2.5">
                <Building2 className="w-4 h-4 text-sky-500" />
                <span>{language === 'ar' ? 'مباني ثلاثية الأبعاد (OpenGL في Android)' : language === 'de' ? '3D-Gebäude (OpenGL)' : language === 'tr' ? '3B Binalar (OpenGL)' : '3D Buildings (OpenGL)'}</span>
              </span>
              <span className={`text-xs font-bold ${is3dBuildingsEnabled ? 'text-sky-500' : muted}`}>
                {is3dBuildingsEnabled ? 'ON' : 'OFF'}
              </span>
            </button>
            <button
              type="button"
              onClick={() => onToggleTunnelAutoNight(!tunnelAutoNightEnabled)}
              className={`w-full px-3.5 py-3 border-t flex items-center justify-between text-sm ${divider}`}
            >
              <span className="flex items-center gap-2.5">
                <Moon className="w-4 h-4 text-sky-500" />
                <span>
                  {language === 'ar'
                    ? 'الوضع الليلي التلقائي في الأنفاق'
                    : language === 'de'
                    ? 'Auto-Nachtmodus in Tunneln'
                    : language === 'tr'
                    ? 'Tünelde Otomatik Gece Modu'
                    : 'Auto Night Mode in Tunnels'}
                </span>
              </span>
              <span className={`text-xs font-bold ${tunnelAutoNightEnabled ? 'text-sky-500' : muted}`}>
                {tunnelAutoNightEnabled ? 'ON' : 'OFF'}
              </span>
            </button>
          </div>
        </section>

        {/* Vehicle & Route Preferences */}
        <section className="space-y-2">
          <div className={`text-xs font-semibold flex items-center gap-1.5 ${muted}`}>
            <Navigation className="w-3.5 h-3.5 text-sky-500" />
            <span>{language === 'ar' ? 'ملف المركبة وتوجيه المسار' : language === 'de' ? 'Fahrzeugprofil & Routing' : language === 'tr' ? 'Araç Profili ve Rota' : 'Vehicle Profile & Routing'}</span>
          </div>
          <div className={`rounded-2xl border overflow-hidden ${sectionBg}`}>
            <div className="p-3 grid grid-cols-5 gap-1">
              {VEHICLE_PROFILES.map((p) => (
                <button
                  key={p.id}
                  type="button"
                  onClick={() => onUpdateRoutePreferences({ ...routePreferences, vehicleProfile: p.id })}
                  className={`py-2 px-1 rounded-lg text-[11px] font-semibold truncate transition-colors ${
                    routePreferences.vehicleProfile === p.id
                      ? 'bg-sky-600 text-white'
                      : isNight
                      ? 'bg-slate-900 text-slate-300'
                      : 'bg-white text-slate-700 border border-slate-200'
                  }`}
                >
                  {p.label[language]}
                </button>
              ))}
            </div>
            {(
              [
                { key: 'avoidHighways', label: language === 'ar' ? 'تجنب الطرق السريعة' : language === 'de' ? 'Autobahnen vermeiden' : language === 'tr' ? 'Otoyolları atla' : 'Avoid highways' },
                { key: 'avoidTolls', label: language === 'ar' ? 'تجنب الطرق المدفوعة' : language === 'de' ? 'Mautstraßen vermeiden' : language === 'tr' ? 'Ücretli yolları atla' : 'Avoid toll roads' },
                { key: 'avoidFerries', label: language === 'ar' ? 'تجنب العبارات' : language === 'de' ? 'Fähren vermeiden' : language === 'tr' ? 'Feribotları atla' : 'Avoid ferries' },
                { key: 'avoidUnpaved', label: language === 'ar' ? 'تجنب الطرق غير المعبدة' : language === 'de' ? 'Unbefestigte Wege meiden' : language === 'tr' ? 'Toprak yolları atla' : 'Avoid unpaved roads' },
              ] as const
            ).map((item) => (
              <button
                key={item.key}
                type="button"
                onClick={() =>
                  onUpdateRoutePreferences({
                    ...routePreferences,
                    [item.key]: !routePreferences[item.key],
                  })
                }
                className={`w-full px-3.5 py-2.5 border-t flex items-center justify-between text-xs sm:text-sm ${divider}`}
              >
                <span>{item.label}</span>
                <span className={`font-bold text-xs ${routePreferences[item.key] ? 'text-sky-500' : muted}`}>
                  {routePreferences[item.key] ? 'ON' : 'OFF'}
                </span>
              </button>
            ))}
          </div>
        </section>

        {/* Shortcuts to OsmAnd Modules */}
        <section className="space-y-2">
          <div className={`text-xs font-semibold ${muted}`}>
            {language === 'ar' ? 'الوحدات والمزايا' : language === 'de' ? 'Module & Funktionen' : language === 'tr' ? 'Modüller' : 'Modules & Tools'}
          </div>
          <div className={`rounded-2xl border overflow-hidden divide-y ${sectionBg} ${divider}`}>
            <button type="button" onClick={onOpenCarLibrary} className="w-full px-3.5 py-3 flex items-center justify-between text-sm hover:bg-sky-500/5">
              <span className="flex items-center gap-2.5"><Car className="w-4 h-4 text-sky-500" /><span>{language === 'ar' ? 'مكتبة السيارات والألوان' : language === 'de' ? 'Fahrzeug-Bibliothek' : language === 'tr' ? 'Araç Kütüphanesi' : 'Car Library'}</span></span>
              <ChevronRight className="w-4 h-4 opacity-60" />
            </button>
            <button type="button" onClick={onOpenSatelliteManager} className="w-full px-3.5 py-3 flex items-center justify-between text-sm hover:bg-sky-500/5">
              <span className="flex items-center gap-2.5"><DownloadCloud className="w-4 h-4 text-emerald-500" /><span>{language === 'ar' ? 'صور الأقمار الصناعية (Online / Offline)' : language === 'de' ? 'Satellitenbilder (Online / Offline)' : language === 'tr' ? 'Uydu Görüntüleri (Çevrimiçi/Çevrimdışı)' : 'Satellite Imagery (Online / Offline)'}</span></span>
              <ChevronRight className="w-4 h-4 opacity-60" />
            </button>
            <button type="button" onClick={onOpenOfflineMaps} className="w-full px-3.5 py-3 flex items-center justify-between text-sm hover:bg-sky-500/5">
              <span className="flex items-center gap-2.5"><DownloadCloud className="w-4 h-4 text-sky-500" /><span>{language === 'ar' ? 'الخرائط دون إنترنت (.obf)' : language === 'de' ? 'Offline-Karten (.obf)' : language === 'tr' ? 'Çevrimdışı Haritalar' : 'Offline Maps (.obf)'}</span></span>
              <ChevronRight className="w-4 h-4 opacity-60" />
            </button>
            <button type="button" onClick={onOpenBrandingShowcase} className="w-full px-3.5 py-3 flex items-center justify-between text-sm hover:bg-sky-500/5">
              <span className="flex items-center gap-2.5"><Palette className="w-4 h-4 text-sky-500" /><span>{language === 'ar' ? 'الشعار وأيقونة التطبيق وشاشة البداية' : language === 'de' ? 'Logo, App-Icon & Splash' : language === 'tr' ? 'Logo ve Açılış Ekranı' : 'Brand, App Icon & Splash'}</span></span>
              <ChevronRight className="w-4 h-4 opacity-60" />
            </button>
            <button type="button" onClick={onOpenGpsDiagnostics} className="w-full px-3.5 py-3 flex items-center justify-between text-sm hover:bg-sky-500/5">
              <span className="flex items-center gap-2.5"><Cpu className="w-4 h-4 text-sky-500" /><span>{language === 'ar' ? 'تشخيص GPS وفلتر Kalman' : language === 'de' ? 'GPS-Diagnose (Kalman)' : language === 'tr' ? 'GPS Tanılama' : 'GPS Diagnostics'}</span></span>
              <ChevronRight className="w-4 h-4 opacity-60" />
            </button>
            <button type="button" onClick={onOpenVoiceSelector} className="w-full px-3.5 py-3 flex items-center justify-between text-sm hover:bg-sky-500/5">
              <span className="flex items-center gap-2.5"><Volume2 className="w-4 h-4 text-sky-500" /><span>{language === 'ar' ? 'اختيار الصوت ومعاينته (رجل/امرأة)' : language === 'de' ? 'Stimmen & Vorschau (DE/AR/EN/TR)' : language === 'tr' ? 'Ses Seçimi ve Önizleme' : 'Voices & Preview (Male/Female)'}</span></span>
              <ChevronRight className="w-4 h-4 opacity-60" />
            </button>
            <button type="button" onClick={() => onToggleVoiceGuidance(!isVoiceGuidanceEnabled)} className="w-full px-3.5 py-3 flex items-center justify-between text-sm hover:bg-sky-500/5">
              <span className="flex items-center gap-2.5"><Volume2 className="w-4 h-4 text-sky-500" /><span>{language === 'ar' ? 'التوجيه الصوتي (TTS)' : language === 'de' ? 'Sprachführung (TTS)' : language === 'tr' ? 'Sesli Yönlendirme' : 'Voice Guidance (TTS)'}</span></span>
              <span className={`text-xs font-bold ${isVoiceGuidanceEnabled ? 'text-sky-500' : muted}`}>
                {isVoiceGuidanceEnabled ? 'ON' : 'OFF'}
              </span>
            </button>
          </div>
        </section>

        {/* Speed Cameras & German StVO Compliance (NO override toggle!) */}
        <section className="space-y-2">
          <div className={`text-xs font-semibold flex items-center gap-1.5 ${muted}`}>
            <ShieldCheck className="w-3.5 h-3.5 text-emerald-500" />
            <span>{language === 'ar' ? 'كاميرات السرعة والالتزام القانوني (StVO)' : language === 'de' ? 'Blitzer & StVO-Konformität' : language === 'tr' ? 'Hız Kameraları (StVO)' : 'Speed Cameras (German StVO)'}</span>
          </div>
          <div className={`rounded-2xl border p-3.5 space-y-2.5 ${sectionBg}`}>
            <button
              type="button"
              onClick={() => onToggleSpeedCameraLayer(!isSpeedCameraLayerEnabled)}
              className="w-full flex items-center justify-between text-sm"
            >
              <span>{language === 'ar' ? 'استعراض الكاميرات الثابتة (دون ملاحة)' : language === 'de' ? 'Feste Standorte anzeigen (ohne Navigation)' : language === 'tr' ? 'Sabit konumları göster (navigasyon dışı)' : 'Browse static locations (idle only)'}</span>
              <span className={`text-xs font-bold ${isSpeedCameraLayerEnabled ? 'text-sky-500' : muted}`}>
                {isSpeedCameraLayerEnabled ? 'ON' : 'OFF'}
              </span>
            </button>
            <p className={`text-[11px] leading-relaxed ${muted}`}>
              {language === 'ar'
                ? 'ممنوع برمجياً أثناء الملاحة النشطة داخل ألمانيا (StVO § 23 Abs. 1c)، ولا يوجد زر لتجاوز هذا المنع.'
                : language === 'de'
                ? 'Während aktiver Navigation in Deutschland automatisch gesperrt (StVO § 23 Abs. 1c). Kein Schalter zur Deaktivierung.'
                : language === 'tr'
                ? 'Almanya’da aktif navigasyon sırasında otomatik engellenir (StVO § 23 Abs. 1c).'
                : 'Automatically suppressed during active navigation in Germany (StVO § 23 Abs. 1c). No override toggle.'}
            </p>
          </div>
        </section>

        {/* Preview Status Transparency Note */}
        <section className={`rounded-2xl border p-3.5 text-[11px] leading-relaxed flex items-start gap-2.5 ${isNight ? 'bg-sky-950/30 border-sky-800/40 text-sky-100/90' : 'bg-sky-50 border-sky-200 text-slate-700'}`}>
          <Info className="w-4 h-4 text-sky-500 shrink-0 mt-0.5" />
          <div>
            <strong>Interactive Web Preview:</strong> Live OpenStreetMap tiles, OSRM routing, Nominatim search, real browser TTS voices (offline/online labeled honestly), RTL/LTR switching, and StVO guard work live. Leaflet browser view uses 2.5D CSS tilt (real 3D OpenGL buildings/terrain run in Android <code>opengl</code> build). Offline `.obf` downloads, car downloads, A3 exit/lane demo, and tunnel triggering in the Preview are simulated (Android reads real OSM <code>RouteDataObject.tunnel()</code>).
          </div>
        </section>
      </div>
    </div>
  );

  if (embedded) return body;

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/75 backdrop-blur-sm flex items-center justify-center p-3 sm:p-5">
      <div className="w-full max-w-xl h-[88vh] rounded-3xl overflow-hidden shadow-2xl border border-slate-700/50">
        {body}
      </div>
    </div>
  );
};
