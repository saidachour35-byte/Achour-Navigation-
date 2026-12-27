import { LanguageCode, ParsedAddress, VoiceDialogMessage, VoiceDialogStatus } from '../types';
import { voiceGuidance } from './voiceGuidance';

export class VoiceAssistantService {
  private status: VoiceDialogStatus = 'idle';
  private currentLanguage: LanguageCode = 'ar';
  private recognition: any = null;
  private isListening = false;
  private listeners: ((status: VoiceDialogStatus, messages: VoiceDialogMessage[]) => void)[] = [];
  private messages: VoiceDialogMessage[] = [];

  constructor() {
    this.initRecognition();
  }

  private initRecognition(): void {
    if (typeof window !== 'undefined') {
      const SpeechRecognition =
        (window as any).SpeechRecognition || (window as any).webkitSpeechRecognition;
      if (SpeechRecognition) {
        this.recognition = new SpeechRecognition();
        this.recognition.continuous = false;
        this.recognition.interimResults = false;

        this.recognition.onresult = (event: any) => {
          const transcript = event.results[0][0].transcript;
          this.handleUserInput(transcript);
        };

        this.recognition.onerror = () => {
          this.setStatus('idle');
        };

        this.recognition.onend = () => {
          this.isListening = false;
          if (this.status === 'listening') {
            this.setStatus('idle');
          }
        };
      }
    }
  }

  public setLanguage(lang: LanguageCode): void {
    this.currentLanguage = lang;
    if (this.recognition) {
      const localeMap: Record<LanguageCode, string> = {
        ar: 'ar-SA',
        en: 'en-US',
        de: 'de-DE',
        tr: 'tr-TR',
      };
      this.recognition.lang = localeMap[lang] || 'en-US';
    }
  }

  public subscribe(
    listener: (status: VoiceDialogStatus, messages: VoiceDialogMessage[]) => void
  ): () => void {
    this.listeners.push(listener);
    listener(this.status, this.messages);
    return () => {
      this.listeners = this.listeners.filter((l) => l !== listener);
    };
  }

  private notify(): void {
    this.listeners.forEach((l) => l(this.status, this.messages));
  }

  private setStatus(status: VoiceDialogStatus): void {
    this.status = status;
    this.notify();
  }

  private addMessage(
    sender: 'user' | 'assistant',
    text: string,
    parsedAddress?: ParsedAddress,
    pendingAction?: VoiceDialogMessage['pendingAction']
  ): void {
    this.messages.push({
      id: `msg_${Date.now()}_${Math.random()}`,
      sender,
      text,
      timestamp: Date.now(),
      parsedAddress,
      pendingAction,
    });
    this.notify();

    if (sender === 'assistant') {
      voiceGuidance.speak(text);
    }
  }

  public clearMessages(): void {
    this.messages = [];
    this.setStatus('idle');
  }

  public startListening(): void {
    this.setStatus('listening');

    // Prompt greeting if beginning a conversation
    if (this.messages.length === 0) {
      const greeting = this.getGreeting();
      this.addMessage('assistant', greeting);
    }

    if (this.recognition) {
      try {
        this.recognition.start();
        this.isListening = true;
      } catch {
        // Recognition already started or error
      }
    }
  }

  public stopListening(): void {
    if (this.recognition && this.isListening) {
      try {
        this.recognition.stop();
      } catch {}
      this.isListening = false;
    }
    this.setStatus('idle');
  }

  /**
   * Processes speech transcript or simulated voice command
   */
  public handleUserInput(transcript: string, navContext?: { remainingDist: string; remainingTime: string }): void {
    this.addMessage('user', transcript);
    this.setStatus('processing');

    const clean = transcript.trim();
    const lower = clean.toLowerCase();

    // 1. Check for in-dialog confirmation ("نعم / ابدأ / تأكيد" vs "لا / إلغاء")
    const lastMsg = this.messages[this.messages.length - 2];
    if (lastMsg && lastMsg.pendingAction) {
      if (this.isAffirmative(lower)) {
        this.setStatus('idle');
        const confirmText = this.getConfirmationText(lastMsg.pendingAction.type);
        this.addMessage('assistant', confirmText, undefined, {
          type: lastMsg.pendingAction.type,
          payload: { ...lastMsg.pendingAction.payload, confirmed: true },
        });
        return;
      } else if (this.isNegative(lower)) {
        this.setStatus('idle');
        const cancelText = this.getCancellationText();
        this.addMessage('assistant', cancelText);
        return;
      }
    }

    // 2. Check in-drive commands
    // A. "كم بقي للوصول؟" / "Wie weit noch?" / "How far?"
    if (this.matchesQueryRemaining(lower)) {
      this.setStatus('answering');
      const answer = this.formatRemainingAnswer(navContext);
      this.addMessage('assistant', answer);
      this.setStatus('idle');
      return;
    }

    // B. "ابحث عن محطة وقود" / "Suche Tankstelle" / "Find gas station"
    if (this.matchesFindFuel(lower)) {
      this.setStatus('confirming_address');
      const prompt = this.getFuelSearchPrompt();
      this.addMessage('assistant', prompt, undefined, {
        type: 'navigate_poi',
        payload: { category: 'fuel' },
      });
      return;
    }

    // C. "تجنب الطرق السريعة" / "Autobahnen vermeiden" / "Avoid highways"
    if (this.matchesAvoidHighways(lower)) {
      this.setStatus('confirming_address');
      const prompt = this.getAvoidHighwaysPrompt();
      this.addMessage('assistant', prompt, undefined, {
        type: 'avoid_highways',
        payload: { avoidHighways: true },
      });
      return;
    }

    // D. "أعد حساب الطريق" / "Route neu berechnen" / "Recalculate"
    if (this.matchesRecalculate(lower)) {
      this.setStatus('answering');
      const prompt = this.getRecalculateAnswer();
      this.addMessage('assistant', prompt, undefined, {
        type: 'recalculate',
      });
      this.setStatus('idle');
      return;
    }

    // 3. Parse Full Address (e.g. "Mainstraße 5, Dormagen, Deutschland")
    const parsed = this.parseAddressString(clean);
    if (parsed.street && (parsed.city || parsed.houseNumber)) {
      this.setStatus('confirming_address');
      const confirmPrompt = this.formatAddressConfirmation(parsed);
      this.addMessage('assistant', confirmPrompt, parsed, {
        type: 'navigate_address',
        payload: parsed,
      });
      return;
    }

    // 4. Fallback clarification
    this.setStatus('clarifying');
    const clarify = this.getClarificationText();
    this.addMessage('assistant', clarify);
  }

  /**
   * Robust multilingual address parser
   * Extracts street, house number, city, and country
   */
  public parseAddressString(text: string): ParsedAddress {
    let street = '';
    let houseNumber = '';
    let city = '';
    let country = '';

    // Split by commas if present
    const parts = text.split(/[,،]/).map((p) => p.trim());

    if (parts.length >= 2) {
      // First part usually contains street and house number
      const streetPart = parts[0];
      const matchNumber = streetPart.match(/(\d+)/);
      if (matchNumber) {
        houseNumber = matchNumber[1];
        street = streetPart.replace(/(\d+)/, '').trim();
      } else {
        street = streetPart;
      }

      city = parts[1];
      if (parts.length >= 3) {
        country = parts[2];
      }
    } else {
      // Inline regex matching for common German/Arabic/English street patterns
      // German: "Mainstraße 5 Dormagen" or "Hauptstr. 12 Berlin"
      const germanMatch = text.match(/([a-zA-ZäöüÄÖÜß\s\.-]+(?:straße|strasse|str\.|weg|platz|allee|damm))\s*(\d+)?\s*(?:in)?\s*([a-zA-ZäöüÄÖÜß\s]+)?/i);
      if (germanMatch) {
        street = germanMatch[1].trim();
        houseNumber = germanMatch[2] ? germanMatch[2].trim() : '';
        city = germanMatch[3] ? germanMatch[3].trim() : '';
      } else {
        // Arabic: "شارع ديدوش مراد 5 الجزائر"
        const arabicMatch = text.match(/(?:شارع|طريق|نهج|حي)\s+([\u0621-\u064A\s]+)\s*(\d+)?\s*(?:في|ب)?\s*([\u0621-\u064A\s]+)?/i);
        if (arabicMatch) {
          street = arabicMatch[1].trim();
          houseNumber = arabicMatch[2] ? arabicMatch[2].trim() : '';
          city = arabicMatch[3] ? arabicMatch[3].trim() : '';
        } else {
          // Fallback: take entire string as search query
          street = text;
        }
      }
    }

    return {
      rawText: text,
      street: street || text,
      houseNumber: houseNumber || undefined,
      city: city || 'المدينة المحددة',
      country: country || undefined,
    };
  }

  // Language pattern matching
  private isAffirmative(text: string): boolean {
    return /^(نعم|أجل|تأكيد|ابدأ|انطلق|نعم ابدأ|ja|yes|start|bestätigen|evet|onayla|başla)/i.test(text);
  }

  private isNegative(text: string): boolean {
    return /^(لا|كلا|إلغاء|تراجع|nein|abbrechen|no|cancel|hayır|iptal)/i.test(text);
  }

  private matchesQueryRemaining(text: string): boolean {
    return /(كم بقي|المسافة المتبقية|الوقت المتبقي|wie weit|restzeit|how far|remaining|ne kadar kaldı)/i.test(text);
  }

  private matchesFindFuel(text: string): boolean {
    return /(محطة وقود|بنزين|tankstelle|fuel|gas station|benzinlik)/i.test(text);
  }

  private matchesAvoidHighways(text: string): boolean {
    return /(تجنب الطرق السريعة|بدون طريق سريع|autobahn vermeiden|avoid highway|otoban)/i.test(text);
  }

  private matchesRecalculate(text: string): boolean {
    return /(أعد حساب|إعادة توجيه|neu berechnen|recalculate|yeniden hesapla)/i.test(text);
  }

  // Multilingual Response Generators
  private getGreeting(): string {
    switch (this.currentLanguage) {
      case 'de':
        return 'Achour Sprachassistent ist bereit. Nennen Sie eine Adresse oder einen Befehl.';
      case 'tr':
        return 'Achour Sesli Asistan hazır. Lütfen bir adres veya komut söyleyin.';
      case 'en':
        return 'Achour Voice Assistant is listening. Speak an address or navigation command.';
      default:
        return 'مساعد Achour الصوتي جاهز. اذكر عنواناً كاملاً أو أمراً للملاحة.';
    }
  }

  private formatAddressConfirmation(p: ParsedAddress): string {
    const full = `${p.street} ${p.houseNumber ? p.houseNumber : ''} في ${p.city}`;
    switch (this.currentLanguage) {
      case 'de':
        return `Soll die Navigation nach ${p.street} ${p.houseNumber || ''} in ${p.city} gestartet werden?`;
      case 'tr':
        return `${p.city} konumundaki ${p.street} adresine rota oluşturulsun mu?`;
      case 'en':
        return `Would you like to start navigation to ${p.street} ${p.houseNumber || ''} in ${p.city}?`;
      default:
        return `هل ترغب في بدء الملاحة إلى ${full}؟ قل «نعم» للتأكيد.`;
    }
  }

  private getConfirmationText(actionType: string): string {
    switch (this.currentLanguage) {
      case 'de':
        return 'Verstanden. Route wird berechnet und gestartet.';
      case 'tr':
        return 'Anlaşıldı. Rota hesaplanıyor ve navigasyon başlıyor.';
      case 'en':
        return 'Understood. Calculating route and starting navigation.';
      default:
        return 'تم التأكيد بنجاح. جارٍ حساب المسار وبدء الملاحة.';
    }
  }

  private getCancellationText(): string {
    switch (this.currentLanguage) {
      case 'de':
        return 'Aktion abgebrochen. Wie kann ich weiter helfen?';
      case 'tr':
        return 'İşlem iptal edildi. Başka nasıl yardımcı olabilirim?';
      case 'en':
        return 'Action cancelled. How else can I help?';
      default:
        return 'تم إلغاء الأمر. كيف يمكنني مساعدتك؟';
    }
  }

  private formatRemainingAnswer(context?: { remainingDist: string; remainingTime: string }): string {
    const dist = context?.remainingDist || '14.2 كم';
    const time = context?.remainingTime || '18 دقيقة';
    switch (this.currentLanguage) {
      case 'de':
        return `Die verbleibende Strecke beträgt ${dist}, voraussichtliche Restfahrzeit ${time}.`;
      case 'tr':
        return `Kalan mesafe ${dist}, tahmini varış süresi ${time}.`;
      case 'en':
        return `The remaining distance is ${dist}, with about ${time} left.`;
      default:
        return `المسافة المتبقية حتى الوجهة هي ${dist}، والوقت المقدر للوصول ${time}.`;
    }
  }

  private getFuelSearchPrompt(): string {
    switch (this.currentLanguage) {
      case 'de':
        return 'Nächste Tankstelle gefunden: Aral Express (1.2 km). Als Zwischenstopp hinzufügen?';
      case 'tr':
        return 'En yakın benzinlik bulundu: Shell Express (1.2 km). Rotaya eklensin mi?';
      case 'en':
        return 'Found nearest gas station: Shell Express (1.2 km). Add as a stop?';
      default:
        return 'تم العثور على أقرب محطة وقود: Aral Station (على بعد 1.2 كم). هل ترغب في التوجه إليها؟';
    }
  }

  private getAvoidHighwaysPrompt(): string {
    switch (this.currentLanguage) {
      case 'de':
        return 'Autobahnen werden vermieden. Soll die Route jetzt neu berechnet werden?';
      case 'tr':
        return 'Otobanlar rotadan çıkarıldı. Yeni rota hesaplansın mı?';
      case 'en':
        return 'Highways are now set to avoided. Recalculate route now?';
      default:
        return 'تم تفعيل خيار تجنب الطرق السريعة. هل أبدأ في إعادة حساب المسار؟';
    }
  }

  private getRecalculateAnswer(): string {
    switch (this.currentLanguage) {
      case 'de':
        return 'Route wird sofort neu berechnet.';
      case 'tr':
        return 'Rota hemen yeniden hesaplanıyor.';
      case 'en':
        return 'Recalculating route immediately.';
      default:
        return 'جارٍ إعادة حساب المسار فوراً.';
    }
  }

  private getClarificationText(): string {
    switch (this.currentLanguage) {
      case 'de':
        return 'Entschuldigung, ich habe die Adresse nicht genau verstanden. Bitte nennen Sie Straße und Stadt.';
      case 'tr':
        return 'Özür dilerim, adresi tam anlayamadım. Lütfen sokak ve şehir adını söyleyin.';
      case 'en':
        return 'Sorry, I didn’t catch the address clearly. Please mention the street and city.';
      default:
        return 'عفواً، لم أتبين العنوان بوضوح. يرجى ذكر اسم الشارع والمدينة أو الأمر المطلوب.';
    }
  }
}

export const voiceAssistantService = new VoiceAssistantService();
