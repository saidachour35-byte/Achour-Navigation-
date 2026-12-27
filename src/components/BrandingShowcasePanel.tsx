import React from 'react';
import { BrandLogo, BrandLogoVariant } from './BrandLogo';
import { LanguageCode } from '../types';
import { Play, Globe, Smartphone, X, CheckCircle2 } from 'lucide-react';

interface BrandingShowcasePanelProps {
  language: LanguageCode;
  logoVariant?: BrandLogoVariant;
  onSelectLogoVariant?: (v: BrandLogoVariant) => void;
  onReplaySplash: () => void;
  onOpenLanguagePicker: () => void;
  onClose: () => void;
  isNight: boolean;
}

const ICON_SIZES = [
  { density: 'xxxhdpi', px: 76, spec: '192px' },
  { density: 'xxhdpi', px: 64, spec: '144px' },
  { density: 'xhdpi', px: 52, spec: '96px' },
  { density: 'hdpi', px: 44, spec: '72px' },
  { density: 'mdpi', px: 34, spec: '48px' },
];

const PALETTE = [
  { name: 'Primary Royal Blue', hex: '#0B4DA2' },
  { name: 'Emblem Glow Blue', hex: '#0066CC' },
  { name: 'Cyan Rim Accent', hex: '#00B4FF' },
  { name: 'Night Sky Accent', hex: '#38BDF8' },
  { name: 'Deep Navy Backdrop', hex: '#061B44' },
];

export const BrandingShowcasePanel: React.FC<BrandingShowcasePanelProps> = ({
  language,
  onReplaySplash,
  onOpenLanguagePicker,
  onClose,
  isNight,
}) => {
  const title =
    language === 'ar'
      ? 'الشعار الرسمي وأيقونة التطبيق'
      : language === 'de'
      ? 'Offizielles Logo & App-Icon'
      : language === 'tr'
      ? 'Resmi Logo ve Uygulama Simgesi'
      : 'Official Logo & App Icon';

  const surface = isNight
    ? 'bg-slate-900 border-slate-800 text-slate-100'
    : 'bg-white border-slate-200 text-slate-900';
  const muted = isNight ? 'text-slate-400' : 'text-slate-500';
  const rowCard = isNight
    ? 'bg-slate-800/70 border-slate-700/80'
    : 'bg-slate-50 border-slate-200';

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/75 backdrop-blur-sm flex items-center justify-center p-3 sm:p-5">
      <div className={`w-full max-w-3xl max-h-[90vh] rounded-3xl border shadow-2xl flex flex-col overflow-hidden ${surface}`}>
        <div className={`px-5 py-4 border-b flex items-center justify-between ${isNight ? 'border-slate-800' : 'border-slate-200'}`}>
          <div>
            <h2 className="text-lg sm:text-xl font-bold">{title}</h2>
            <p className={`text-xs mt-0.5 ${muted}`}>
              Achour Navigation — Official Approved Emblem
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className={`w-10 h-10 rounded-full flex items-center justify-center transition-colors ${isNight ? 'bg-slate-800 hover:bg-slate-700 text-slate-300' : 'bg-slate-100 hover:bg-slate-200 text-slate-700'}`}
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-5 space-y-6">
          {/* Official Hero Preview */}
          <div
            className="rounded-2xl p-6 flex flex-col sm:flex-row items-center gap-6 text-white"
            style={{
              background: 'radial-gradient(ellipse at 30% 40%, #0d4ba6 0%, #061b44 70%, #051129 100%)',
            }}
          >
            <div className="drop-shadow-[0_12px_28px_rgba(0,180,255,0.35)] shrink-0">
              <BrandLogo size={140} />
            </div>
            <div className="space-y-3 text-center sm:text-start">
              <div className="inline-flex items-center gap-1.5 text-xs font-semibold text-sky-300">
                <CheckCircle2 className="w-4 h-4" />
                <span>Applied across Web Preview &amp; Android achour flavor</span>
              </div>
              <h3 className="text-2xl font-bold">Achour Navigation</h3>
              <p className="text-xs text-sky-100/80 max-w-md leading-relaxed">
                Preserves exact original colors, transparent edges, globe &amp; skyline artwork, curving highway, exit sign, and lettering across App Icon, Splash Screen, and in-app UI.
              </p>
              <div className="flex flex-wrap justify-center sm:justify-start gap-2 pt-1">
                <button
                  type="button"
                  onClick={() => {
                    onClose();
                    onReplaySplash();
                  }}
                  className="px-4 py-2 rounded-xl bg-sky-500 hover:bg-sky-400 text-slate-950 text-xs font-bold flex items-center gap-1.5 transition-colors"
                >
                  <Play className="w-3.5 h-3.5 fill-slate-950" />
                  <span>{language === 'ar' ? 'معاينة شاشة البداية' : 'Replay Splash Screen'}</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    onClose();
                    onOpenLanguagePicker();
                  }}
                  className="px-4 py-2 rounded-xl bg-white/10 hover:bg-white/20 text-white text-xs font-semibold flex items-center gap-1.5 transition-colors"
                >
                  <Globe className="w-3.5 h-3.5 text-sky-300" />
                  <span>{language === 'ar' ? 'معاينة اختيار اللغة' : 'Open Language Picker'}</span>
                </button>
              </div>
            </div>
          </div>

          {/* Android App Icon Sizes & Adaptive Shapes */}
          <div>
            <h3 className="text-sm font-semibold mb-3 flex items-center gap-2">
              <Smartphone className="w-4 h-4 text-sky-500" />
              <span>{language === 'ar' ? 'معاينة أيقونة Android بجميع المقاسات والأشكال' : 'Android Launcher Icon Masks & Densities'}</span>
            </h3>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {/* Adaptive Masks */}
              <div className="p-4 rounded-2xl bg-slate-100 border border-slate-200 text-slate-800">
                <span className="text-xs font-medium text-slate-500">Adaptive Safe Zone · Circle / Squircle / Square</span>
                <div className="mt-4 flex items-center justify-around gap-3">
                  <div className="flex flex-col items-center gap-1.5">
                    <div className="w-16 h-16 rounded-full bg-[#061B44] flex items-center justify-center shadow-lg">
                      <BrandLogo size={54} />
                    </div>
                    <span className="text-[10px] font-medium">Circle</span>
                  </div>
                  <div className="flex flex-col items-center gap-1.5">
                    <div className="w-16 h-16 rounded-[18px] bg-[#061B44] flex items-center justify-center shadow-lg">
                      <BrandLogo size={54} />
                    </div>
                    <span className="text-[10px] font-medium">Squircle</span>
                  </div>
                  <div className="flex flex-col items-center gap-1.5">
                    <div className="w-16 h-16 rounded-lg bg-[#061B44] flex items-center justify-center shadow-lg">
                      <BrandLogo size={54} />
                    </div>
                    <span className="text-[10px] font-medium">Square</span>
                  </div>
                </div>
              </div>

              {/* Raster Densities */}
              <div className="p-4 rounded-2xl bg-[#051129] border border-slate-800 text-slate-200">
                <span className="text-xs font-medium text-slate-400">Exported PNG Densities (mdpi → xxxhdpi)</span>
                <div className="mt-4 flex items-end justify-between gap-2">
                  {ICON_SIZES.map((item) => (
                    <div key={item.density} className="flex flex-col items-center gap-1">
                      <BrandLogo size={item.px} />
                      <span className="text-[9px] text-slate-400 tabular-nums">{item.spec}</span>
                    </div>
                  ))}
                </div>
              </div>
            </div>
          </div>

          {/* Harmonized Blue Palette */}
          <div>
            <h3 className="text-sm font-semibold mb-3">
              {language === 'ar' ? 'ألوان الهوية المتناسقة مع الشعار الرسمي' : 'Harmonized Brand Palette'}
            </h3>
            <div className="grid grid-cols-2 sm:grid-cols-3 gap-2.5">
              {PALETTE.map((swatch) => (
                <div key={swatch.hex} className={`p-3 rounded-xl border flex items-center gap-3 ${rowCard}`}>
                  <div
                    className="w-9 h-9 rounded-lg shrink-0 border border-white/15 shadow-sm"
                    style={{ backgroundColor: swatch.hex }}
                  />
                  <div className="min-w-0">
                    <div className="text-xs font-semibold truncate">{swatch.name}</div>
                    <div className={`text-[11px] font-mono tabular-nums ${muted}`}>{swatch.hex}</div>
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
