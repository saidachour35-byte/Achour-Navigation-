import React, { useEffect, useState } from 'react';
import { LanguageCode } from '../types';
import {
  voiceGuidance,
  VoiceGender,
  VoiceOptionInfo,
  VOICE_SAMPLE_PHRASES,
} from '../services/voiceGuidance';
import { Volume2, Play, Check, Wifi, WifiOff, X, Info, User } from 'lucide-react';

interface VoiceSelectorPanelProps {
  language: LanguageCode;
  isNight: boolean;
  onClose: () => void;
}

const LANG_TABS: { code: LanguageCode; label: string }[] = [
  { code: 'de', label: 'Deutsch' },
  { code: 'ar', label: 'العربية' },
  { code: 'en', label: 'English' },
  { code: 'tr', label: 'Türkçe' },
];

export const VoiceSelectorPanel: React.FC<VoiceSelectorPanelProps> = ({
  language,
  isNight,
  onClose,
}) => {
  const [selectedLang, setSelectedLang] = useState<LanguageCode>(language);
  const [genderFilter, setGenderFilter] = useState<'all' | VoiceGender>('all');
  const [voices, setVoices] = useState<VoiceOptionInfo[]>(() =>
    voiceGuidance.getAvailableVoices(language)
  );
  const [selectedVoiceName, setSelectedVoiceName] = useState<string | null>(() =>
    voiceGuidance.getSelectedVoiceName(language)
  );
  const [playingVoiceName, setPlayingVoiceName] = useState<string | null>(null);

  useEffect(() => {
    const refresh = () => {
      setVoices(voiceGuidance.getAvailableVoices(selectedLang));
      setSelectedVoiceName(voiceGuidance.getSelectedVoiceName(selectedLang));
    };
    refresh();
    const unsub = voiceGuidance.subscribeVoices(refresh);
    const t = window.setTimeout(refresh, 350);
    return () => {
      unsub();
      window.clearTimeout(t);
    };
  }, [selectedLang]);

  const filtered = voices.filter((v) =>
    genderFilter === 'all' ? true : v.gender === genderFilter
  );

  const surface = isNight
    ? 'bg-slate-900 border-slate-700 text-slate-100'
    : 'bg-white border-slate-200 text-slate-900';
  const cardBg = isNight
    ? 'bg-slate-800/70 border-slate-700'
    : 'bg-slate-50 border-slate-200';
  const muted = isNight ? 'text-slate-400' : 'text-slate-500';

  const label = {
    title:
      language === 'ar'
        ? 'أصوات الملاحة'
        : language === 'de'
        ? 'Navigationsstimmen'
        : language === 'tr'
        ? 'Navigasyon Sesleri'
        : 'Navigation Voices',
    all: language === 'ar' ? 'الكل' : language === 'de' ? 'Alle' : language === 'tr' ? 'Tümü' : 'All',
    female: language === 'ar' ? 'امرأة' : language === 'de' ? 'Frau' : language === 'tr' ? 'Kadın' : 'Female',
    male: language === 'ar' ? 'رجل' : language === 'de' ? 'Mann' : language === 'tr' ? 'Erkek' : 'Male',
    standard: language === 'ar' ? 'قياسي' : language === 'de' ? 'Standard' : language === 'tr' ? 'Standart' : 'Standard',
    offline: language === 'ar' ? 'بدون إنترنت' : language === 'de' ? 'Offline' : language === 'tr' ? 'Çevrimdışı' : 'Offline',
    online: language === 'ar' ? 'يتطلب إنترنت' : language === 'de' ? 'Online' : language === 'tr' ? 'Çevrimiçi' : 'Online',
    preview: language === 'ar' ? 'معاينة' : language === 'de' ? 'Vorschau' : language === 'tr' ? 'Dinle' : 'Preview',
    use: language === 'ar' ? 'اختيار' : language === 'de' ? 'Wählen' : language === 'tr' ? 'Seç' : 'Use',
    active: language === 'ar' ? 'مفعّل' : language === 'de' ? 'Aktiv' : language === 'tr' ? 'Seçili' : 'Active',
  };

  const handlePreview = (voiceName: string | null) => {
    setPlayingVoiceName(voiceName ?? '__default__');
    voiceGuidance.previewVoice(selectedLang, voiceName);
    window.setTimeout(() => setPlayingVoiceName(null), 2600);
  };

  const handleSelect = (voiceName: string) => {
    voiceGuidance.selectVoice(selectedLang, voiceName);
    setSelectedVoiceName(voiceName);
    handlePreview(voiceName);
  };

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/75 backdrop-blur-sm flex items-center justify-center p-3 sm:p-5">
      <div className={`w-full max-w-2xl h-[86vh] rounded-3xl border shadow-2xl overflow-hidden flex flex-col ${surface}`}>
        {/* Header */}
        <div className={`px-5 py-4 border-b flex items-center justify-between shrink-0 ${isNight ? 'border-slate-800' : 'border-slate-200'}`}>
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-sky-600/15 text-sky-500 flex items-center justify-center">
              <Volume2 className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-lg font-bold leading-tight">{label.title}</h2>
              <p className={`text-[11px] ${muted}`}>Deutsch · العربية · English · Türkçe</p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => {
              voiceGuidance.stop();
              onClose();
            }}
            className={`w-9 h-9 rounded-full flex items-center justify-center ${isNight ? 'bg-slate-800 hover:bg-slate-700 text-slate-300' : 'bg-slate-100 hover:bg-slate-200 text-slate-700'}`}
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Language + Gender Filters */}
        <div className={`px-5 pt-4 pb-3 border-b space-y-2.5 shrink-0 ${isNight ? 'border-slate-800' : 'border-slate-200'}`}>
          <div className="grid grid-cols-4 gap-1.5">
            {LANG_TABS.map((tab) => (
              <button
                key={tab.code}
                type="button"
                onClick={() => setSelectedLang(tab.code)}
                className={`py-2 rounded-xl text-xs font-semibold transition-colors whitespace-nowrap ${
                  selectedLang === tab.code
                    ? 'bg-[#0b4da2] text-white'
                    : isNight
                    ? 'bg-slate-800 text-slate-300 hover:bg-slate-700'
                    : 'bg-slate-100 text-slate-700 hover:bg-slate-200'
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>

          <div className="flex items-center justify-between gap-2 flex-wrap">
            <div className="flex items-center gap-1.5">
              {([
                { id: 'all', text: label.all },
                { id: 'female', text: label.female },
                { id: 'male', text: label.male },
              ] as { id: 'all' | VoiceGender; text: string }[]).map((g) => (
                <button
                  key={g.id}
                  type="button"
                  onClick={() => setGenderFilter(g.id)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-colors ${
                    genderFilter === g.id
                      ? 'bg-sky-600 text-white'
                      : isNight
                      ? 'bg-slate-800 text-slate-300 hover:bg-slate-700'
                      : 'bg-slate-100 text-slate-700 hover:bg-slate-200'
                  }`}
                >
                  {g.text}
                </button>
              ))}
            </div>

            <button
              type="button"
              onClick={() => handlePreview(selectedVoiceName)}
              className="px-3 py-1.5 rounded-lg bg-sky-500/15 text-sky-600 dark:text-sky-400 hover:bg-sky-500/25 text-xs font-semibold flex items-center gap-1.5"
            >
              <Play className="w-3.5 h-3.5 fill-current" />
              <span>{label.preview}</span>
            </button>
          </div>
        </div>

        {/* Voice List */}
        <div className="flex-1 overflow-y-auto p-5 space-y-2.5">
          {/* Honesty Notice: Real TTS vs Cloud Neural */}
          <div className={`rounded-2xl border p-3.5 text-[11px] leading-relaxed flex items-start gap-2.5 ${isNight ? 'bg-sky-950/30 border-sky-800/40 text-sky-100/90' : 'bg-sky-50 border-sky-200 text-slate-700'}`}>
            <Info className="w-4 h-4 text-sky-500 shrink-0 mt-0.5" />
            <div>
              {language === 'ar'
                ? 'تعرض هذه القائمة أصوات المتصفح/الجهاز الحقيقية. شارة "بدون إنترنت" تعني صوتاً محلياً لا يحتاج شبكة. الأصوات البشرية العصبية فائقة الطبيعية (مثل Azure أو WaveNet) تحتاج إنترنت وخادماً منفصلاً، ولا تأتي مدمجة في OsmAnd r5.5.'
                : language === 'de'
                ? 'Echte Browser-/Gerätestimmen. „Offline“ funktioniert ohne Internet. Hochrealistische neuronale Cloud-Stimmen benötigen Internet und eine separate API.'
                : 'These are real voices installed in your browser/device. "Offline" works without internet (localService). Ultra-natural cloud neural voices require internet and a separate backend API and are not bundled inside OsmAnd r5.5.'}
            </div>
          </div>

          <div className={`rounded-xl border px-3.5 py-2.5 text-xs ${cardBg}`}>
            <span className={`font-semibold ${muted}`}>Sample: </span>
            <span dir={selectedLang === 'ar' ? 'rtl' : 'ltr'}>{VOICE_SAMPLE_PHRASES[selectedLang]}</span>
          </div>

          {filtered.length === 0 ? (
            <div className={`rounded-2xl border p-6 text-center space-y-2 ${cardBg}`}>
              <p className="text-sm font-semibold">
                {language === 'ar'
                  ? 'لا توجد أصوات مطابقة مثبتة في هذا المتصفح.'
                  : 'No matching voices found in this browser for the selected filter.'}
              </p>
              <p className={`text-xs ${muted}`}>
                {language === 'ar'
                  ? 'في تطبيق Android الحقيقي، تعرض شاشة AchourVoiceSettingsActivity أصوات محرك Text-to-Speech المثبت على الهاتف مباشرة.'
                  : 'On Android, AchourVoiceSettingsActivity lists all voices from your installed Text-to-Speech engine (e.g., Google Speech Services offline packs).'}
              </p>
              {genderFilter !== 'all' && (
                <button
                  type="button"
                  onClick={() => setGenderFilter('all')}
                  className="mt-2 px-4 py-1.5 rounded-lg bg-sky-600 text-white text-xs font-semibold"
                >
                  {label.all}
                </button>
              )}
            </div>
          ) : (
            filtered.map((voice) => {
              const isSelected = selectedVoiceName === voice.name;
              const isPlaying = playingVoiceName === voice.name;
              return (
                <div
                  key={`${voice.name}_${voice.lang}`}
                  className={`rounded-2xl border p-3.5 flex items-center justify-between gap-3 transition-colors ${
                    isSelected
                      ? isNight
                        ? 'bg-sky-950/40 border-sky-500/60'
                        : 'bg-sky-50 border-sky-500/60'
                      : cardBg
                  }`}
                >
                  <div className="min-w-0 flex-1 space-y-1">
                    <div className="flex items-center gap-2 min-w-0">
                      <span className="text-sm font-bold truncate">{voice.name}</span>
                      {isSelected && <Check className="w-4 h-4 text-sky-500 shrink-0" />}
                    </div>
                    <div className={`flex items-center gap-2.5 text-[11px] flex-wrap ${muted}`}>
                      <span className="font-mono">{voice.lang}</span>
                      <span className="flex items-center gap-1">
                        <User className="w-3 h-3" />
                        {voice.gender === 'female'
                          ? label.female
                          : voice.gender === 'male'
                          ? label.male
                          : label.standard}
                      </span>
                      <span
                        className={`flex items-center gap-1 font-semibold ${
                          voice.offline ? 'text-emerald-500' : 'text-amber-500'
                        }`}
                      >
                        {voice.offline ? <WifiOff className="w-3 h-3" /> : <Wifi className="w-3 h-3" />}
                        {voice.offline ? label.offline : label.online}
                      </span>
                    </div>
                  </div>

                  <div className="flex items-center gap-1.5 shrink-0">
                    <button
                      type="button"
                      onClick={() => handlePreview(voice.name)}
                      className={`px-3 py-2 rounded-xl text-xs font-semibold flex items-center gap-1.5 transition-colors ${
                        isPlaying
                          ? 'bg-emerald-600 text-white'
                          : isNight
                          ? 'bg-slate-700 hover:bg-slate-600 text-slate-100'
                          : 'bg-white border border-slate-200 hover:bg-slate-100 text-slate-800'
                      }`}
                    >
                      <Play className="w-3.5 h-3.5 fill-current" />
                      <span>{label.preview}</span>
                    </button>

                    <button
                      type="button"
                      onClick={() => handleSelect(voice.name)}
                      className={`px-3 py-2 rounded-xl text-xs font-semibold transition-colors ${
                        isSelected
                          ? 'bg-sky-600 text-white'
                          : 'bg-[#0b4da2] hover:bg-[#093d82] text-white'
                      }`}
                    >
                      {isSelected ? label.active : label.use}
                    </button>
                  </div>
                </div>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
};
