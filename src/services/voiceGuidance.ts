import { LanguageCode, RouteStep } from '../types';
import { translations } from '../i18n/translations';

export type VoiceGender = 'female' | 'male' | 'standard';

export interface VoiceOptionInfo {
  name: string;
  lang: string;
  normalizedLang: LanguageCode;
  gender: VoiceGender;
  offline: boolean;
  isDefault: boolean;
}

const VOICE_PREF_PREFIX = 'achour_tts_voice_';

export const VOICE_SAMPLE_PHRASES: Record<LanguageCode, string> = {
  de: 'In 400 Metern rechts auf die A3 Richtung Mannheim abbiegen.',
  ar: 'بعد أربعمئة متر، اتجه يميناً إلى الطريق السريع باتجاه مانهايم.',
  en: 'In 400 meters, take the exit on the right onto motorway A3 toward Mannheim.',
  tr: '400 metre sonra sağa dönerek Mannheim yönünde A3 otoyoluna girin.',
};

const LOCALE_MAP: Record<LanguageCode, string> = {
  ar: 'ar-SA',
  en: 'en-GB',
  de: 'de-DE',
  tr: 'tr-TR',
};

function normalizeLang(lang: string): LanguageCode | null {
  const lower = (lang || '').toLowerCase();
  if (lower.startsWith('de')) return 'de';
  if (lower.startsWith('ar')) return 'ar';
  if (lower.startsWith('en')) return 'en';
  if (lower.startsWith('tr')) return 'tr';
  return null;
}

export function classifyVoiceGender(voiceName: string): VoiceGender {
  const n = (voiceName || '').toLowerCase();
  // Explicit metadata markers
  if (n.includes('female') || n.includes('frau') || n.includes('kadın') || n.includes('woman')) {
    return 'female';
  }
  if (n.includes('male') || n.includes('mann') || n.includes('erkek') || n.includes('man')) {
    return 'male';
  }
  // Well-known OS / browser voice names (best-effort; otherwise honestly labeled 'standard')
  const femaleNames = [
    'anna', 'petra', 'katja', 'hedda', 'marlene', 'vicki', 'amira', 'laila', 'salma',
    'fatima', 'mageda', 'samantha', 'victoria', 'karen', 'moira', 'tessa', 'serena',
    'kate', 'hazel', 'susan', 'zira', 'aria', 'jenny', 'sonia', 'libby', 'yelda',
    'emel', 'filiz', 'seda', 'google deutsch', 'google uk english female', 'google us english',
  ];
  const maleNames = [
    'markus', 'stefan', 'hans', 'conrad', 'killian', 'maged', 'tarik', 'omar', 'hamed',
    'daniel', 'oliver', 'arthur', 'alex', 'fred', 'george', 'david', 'mark', 'guy',
    'ryan', 'thomas', 'ahmet', 'tolga', 'cem', 'google uk english male',
  ];
  if (femaleNames.some((k) => n.includes(k))) return 'female';
  if (maleNames.some((k) => n.includes(k))) return 'male';
  return 'standard';
}

class VoiceGuidanceService {
  private enabled = true;
  private currentLanguage: LanguageCode = 'de';
  private lastSpokenText = '';
  private lastSpokenTime = 0;
  private listeners = new Set<() => void>();

  constructor() {
    if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
      window.speechSynthesis.addEventListener?.('voiceschanged', () => {
        this.listeners.forEach((cb) => cb());
      });
    }
  }

  public subscribeVoices(callback: () => void): () => void {
    this.listeners.add(callback);
    return () => {
      this.listeners.delete(callback);
    };
  }

  public setEnabled(enabled: boolean): void {
    this.enabled = enabled;
    if (!enabled && typeof window !== 'undefined' && 'speechSynthesis' in window) {
      window.speechSynthesis.cancel();
    }
  }

  public isEnabled(): boolean {
    return this.enabled;
  }

  public setLanguage(lang: LanguageCode): void {
    this.currentLanguage = lang;
  }

  public getAvailableVoices(lang?: LanguageCode): VoiceOptionInfo[] {
    if (typeof window === 'undefined' || !('speechSynthesis' in window)) return [];
    const voices = window.speechSynthesis.getVoices();
    const list: VoiceOptionInfo[] = [];

    for (const v of voices) {
      const normalized = normalizeLang(v.lang);
      if (!normalized) continue;
      if (lang && normalized !== lang) continue;
      list.push({
        name: v.name,
        lang: v.lang,
        normalizedLang: normalized,
        gender: classifyVoiceGender(v.name),
        offline: Boolean(v.localService),
        isDefault: Boolean(v.default),
      });
    }

    // Prefer offline device voices first, then alphabetical
    return list.sort((a, b) => {
      if (a.offline !== b.offline) return a.offline ? -1 : 1;
      return a.name.localeCompare(b.name);
    });
  }

  public getSelectedVoiceName(lang: LanguageCode): string | null {
    if (typeof window === 'undefined') return null;
    return localStorage.getItem(VOICE_PREF_PREFIX + lang);
  }

  public selectVoice(lang: LanguageCode, voiceName: string | null): void {
    if (typeof window === 'undefined') return;
    if (voiceName) {
      localStorage.setItem(VOICE_PREF_PREFIX + lang, voiceName);
    } else {
      localStorage.removeItem(VOICE_PREF_PREFIX + lang);
    }
  }

  public previewVoice(lang: LanguageCode, voiceName?: string | null): void {
    if (typeof window === 'undefined' || !('speechSynthesis' in window)) return;
    const text = VOICE_SAMPLE_PHRASES[lang];
    this.speakWithOptions(text, lang, voiceName ?? this.getSelectedVoiceName(lang), true);
  }

  public stop(): void {
    if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
      window.speechSynthesis.cancel();
    }
  }

  public speakManeuver(step: RouteStep, distanceMeters: number, force = false): void {
    if (!this.enabled || typeof window === 'undefined' || !('speechSynthesis' in window)) return;

    const roundedDist = Math.max(50, Math.round(distanceMeters / 50) * 50);
    const street = step.streetName || '';
    const t = translations[this.currentLanguage];

    let spokenText = '';

    if (this.currentLanguage === 'ar') {
      const maneuverText = this.getArabicManeuverText(step.maneuver);
      if (distanceMeters < 35) {
        spokenText = `${t.now} ${maneuverText} ${street ? `${t.onto} ${street}` : ''}`;
      } else {
        spokenText = `${t.inMeters} ${roundedDist} ${t.meters}، ${maneuverText} ${street ? `${t.onto} ${street}` : ''}`;
      }
    } else if (this.currentLanguage === 'de') {
      const maneuverText = this.getGermanManeuverText(step.maneuver);
      if (distanceMeters < 35) {
        spokenText = `Jetzt ${maneuverText} ${street ? `auf ${street}` : ''}`;
      } else {
        spokenText = `In ${roundedDist} Metern ${maneuverText} ${street ? `auf ${street}` : ''}`;
      }
    } else if (this.currentLanguage === 'tr') {
      const maneuverText = this.getTurkishManeuverText(step.maneuver);
      if (distanceMeters < 35) {
        spokenText = `Şimdi ${maneuverText} ${street ? `${street} yönüne` : ''}`;
      } else {
        spokenText = `${roundedDist} metre sonra ${maneuverText} ${street ? `${street} yönüne` : ''}`;
      }
    } else {
      const maneuverText = this.getEnglishManeuverText(step.maneuver);
      if (distanceMeters < 35) {
        spokenText = `Now ${maneuverText} ${street ? `onto ${street}` : ''}`;
      } else {
        spokenText = `In ${roundedDist} meters, ${maneuverText} ${street ? `onto ${street}` : ''}`;
      }
    }

    const now = Date.now();
    if (!force && spokenText === this.lastSpokenText && now - this.lastSpokenTime < 8000) {
      return;
    }

    this.speak(spokenText);
  }

  public speakRecalculating(): void {
    const t = translations[this.currentLanguage];
    this.speak(t.recalculating);
  }

  public speakArrival(): void {
    const t = translations[this.currentLanguage];
    this.speak(t.arrived);
  }

  public speak(text: string): void {
    if (!this.enabled) return;
    this.speakWithOptions(text, this.currentLanguage, this.getSelectedVoiceName(this.currentLanguage), false);
  }

  private speakWithOptions(
    text: string,
    lang: LanguageCode,
    preferredVoiceName: string | null,
    ignoreEnabledFlag: boolean
  ): void {
    if ((!ignoreEnabledFlag && !this.enabled) || typeof window === 'undefined' || !('speechSynthesis' in window)) {
      return;
    }

    try {
      window.speechSynthesis.cancel();

      const utterance = new SpeechSynthesisUtterance(text);
      utterance.rate = 0.96;
      utterance.pitch = 1.0;
      utterance.lang = LOCALE_MAP[lang] || 'en-GB';

      const voices = window.speechSynthesis.getVoices();
      const selected =
        (preferredVoiceName && voices.find((v) => v.name === preferredVoiceName)) ||
        voices.find((v) => normalizeLang(v.lang) === lang && v.localService) ||
        voices.find((v) => normalizeLang(v.lang) === lang);
      if (selected) {
        utterance.voice = selected;
        utterance.lang = selected.lang;
      }

      this.lastSpokenText = text;
      this.lastSpokenTime = Date.now();

      window.speechSynthesis.speak(utterance);
    } catch {
      // Speech synthesis unavailable or blocked gracefully
    }
  }

  private getArabicManeuverText(maneuver: string): string {
    switch (maneuver) {
      case 'turn-left': return 'انعطف يساراً';
      case 'turn-right': return 'انعطف يميناً';
      case 'turn-slight-left': return 'اتجه قليلاً إلى اليسار';
      case 'turn-slight-right': return 'اتجه قليلاً إلى اليمين';
      case 'turn-sharp-left': return 'انعطف انعطافاً حاداً إلى اليسار';
      case 'turn-sharp-right': return 'انعطف انعطافاً حاداً إلى اليمين';
      case 'roundabout': return 'ادخل الدوار';
      case 'exit': return 'اسلك المخرج';
      case 'u-turn': return 'قم بالدوران للخلف';
      default: return 'تابع السير للأمام';
    }
  }

  private getGermanManeuverText(maneuver: string): string {
    switch (maneuver) {
      case 'turn-left': return 'links abbiegen';
      case 'turn-right': return 'rechts abbiegen';
      case 'turn-slight-left': return 'halb links halten';
      case 'turn-slight-right': return 'halb rechts halten';
      case 'turn-sharp-left': return 'scharf links abbiegen';
      case 'turn-sharp-right': return 'scharf rechts abbiegen';
      case 'roundabout': return 'in den Kreisverkehr einfahren';
      case 'exit': return 'die Ausfahrt nehmen';
      case 'u-turn': return 'bitte wenden';
      default: return 'geradeaus weiterfahren';
    }
  }

  private getTurkishManeuverText(maneuver: string): string {
    switch (maneuver) {
      case 'turn-left': return 'sola dönün';
      case 'turn-right': return 'sağa dönün';
      case 'turn-slight-left': return 'hafif sola yönelin';
      case 'turn-slight-right': return 'hafif sağa yönelin';
      case 'turn-sharp-left': return 'keskin sola dönün';
      case 'turn-sharp-right': return 'keskin sağa dönün';
      case 'roundabout': return 'dönel kavşağa girin';
      case 'exit': return 'çıkışı kullanın';
      case 'u-turn': return 'U dönüşü yapın';
      default: return 'düz devam edin';
    }
  }

  private getEnglishManeuverText(maneuver: string): string {
    switch (maneuver) {
      case 'turn-left': return 'turn left';
      case 'turn-right': return 'turn right';
      case 'turn-slight-left': return 'keep slightly left';
      case 'turn-slight-right': return 'keep slightly right';
      case 'turn-sharp-left': return 'turn sharp left';
      case 'turn-sharp-right': return 'turn sharp right';
      case 'roundabout': return 'enter the roundabout';
      case 'exit': return 'take the exit';
      case 'u-turn': return 'make a U-turn';
      default: return 'continue straight';
    }
  }
}

export const voiceGuidance = new VoiceGuidanceService();
