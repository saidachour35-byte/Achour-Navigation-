import React from 'react';
import { LanguageCode } from '../types';
import { BrandLogo, BrandLogoVariant } from './BrandLogo';
import { ChevronRight } from 'lucide-react';

interface LanguagePickerScreenProps {
  logoVariant?: BrandLogoVariant;
  onSelectLanguage: (lang: LanguageCode) => void;
}

const LANGUAGES: { code: LanguageCode; nativeName: string; tag: string; isRtl?: boolean }[] = [
  { code: 'de', nativeName: 'Deutsch', tag: 'DE' },
  { code: 'en', nativeName: 'English', tag: 'EN' },
  { code: 'ar', nativeName: 'العربية', tag: 'AR', isRtl: true },
  { code: 'tr', nativeName: 'Türkçe', tag: 'TR' },
];

/**
 * First-launch welcome language selector mirroring Android's AchourLanguagePickerActivity.
 * Does NOT auto-select Arabic or pre-choose a language.
 */
export const LanguagePickerScreen: React.FC<LanguagePickerScreenProps> = ({
  onSelectLanguage,
}) => {
  return (
    <div
      className="absolute inset-0 z-[90] flex flex-col items-center justify-center overflow-y-auto px-6 py-8"
      style={{
        background:
          'linear-gradient(180deg, #082a68 0%, #07193f 52%, #051129 100%)',
      }}
      dir="ltr"
    >
      <div className="w-full max-w-sm flex flex-col items-center">
        <div className="drop-shadow-[0_12px_28px_rgba(0,140,255,0.32)]">
          <BrandLogo size={140} />
        </div>

        <p className="mt-4 text-xs sm:text-sm text-sky-100/90 text-center leading-relaxed">
          Sprache wählen · Choose your language
          <br />
          اختر لغتك · Dil seçin
        </p>

        <div className="mt-6 w-full flex flex-col gap-3">
          {LANGUAGES.map((lang) => (
            <button
              key={lang.code}
              type="button"
              onClick={() => onSelectLanguage(lang.code)}
              className="group w-full h-14 px-5 rounded-xl bg-slate-900/75 hover:bg-[#0b4da2] border border-sky-400/25 hover:border-sky-300/70 flex items-center justify-between text-white transition-all active:scale-[0.98]"
            >
              <span className="text-lg font-semibold" dir={lang.isRtl ? 'rtl' : 'ltr'}>
                {lang.nativeName}
              </span>
              <span className="flex items-center gap-2 text-xs font-semibold text-sky-300 group-hover:text-white">
                <span>{lang.tag}</span>
                <ChevronRight className="w-4 h-4 opacity-70 group-hover:opacity-100" />
              </span>
            </button>
          ))}
        </div>

        <p className="mt-5 text-[11px] text-slate-300/80 text-center">
          Achour Navigation · Change anytime in Settings
        </p>
      </div>
    </div>
  );
};
