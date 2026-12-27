import React, { useState, useEffect } from 'react';
import { VoiceDialogStatus, VoiceDialogMessage, LanguageCode, ParsedAddress } from '../types';
import { voiceAssistantService } from '../services/voiceAssistantService';
import { translations } from '../i18n/translations';
import {
  Mic,
  MicOff,
  X,
  Navigation,
  Check,
  RotateCcw,
  Volume2,
  Sparkles,
  MapPin,
  Bot,
  User,
} from 'lucide-react';

interface VoiceAssistantModalProps {
  isOpen: boolean;
  onClose: () => void;
  language: LanguageCode;
  onNavigateToAddress: (parsed: ParsedAddress) => void;
  onNavigateToPoiCategory: (category: string) => void;
  onAvoidHighways: () => void;
  onRecalculateRoute: () => void;
  remainingDistance?: string;
  remainingTime?: string;
}

export const VoiceAssistantModal: React.FC<VoiceAssistantModalProps> = ({
  isOpen,
  onClose,
  language,
  onNavigateToAddress,
  onNavigateToPoiCategory,
  onAvoidHighways,
  onRecalculateRoute,
  remainingDistance = '14.2 كم',
  remainingTime = '18 دقيقة',
}) => {
  const [status, setStatus] = useState<VoiceDialogStatus>('idle');
  const [messages, setMessages] = useState<VoiceDialogMessage[]>([]);
  const [customInput, setCustomInput] = useState('');

  const t = translations[language];

  useEffect(() => {
    voiceAssistantService.setLanguage(language);
    const unsubscribe = voiceAssistantService.subscribe((newStatus, newMessages) => {
      setStatus(newStatus);
      setMessages([...newMessages]);

      // Check if the latest assistant message has a confirmed action
      const latest = newMessages[newMessages.length - 1];
      if (latest && latest.pendingAction?.payload?.confirmed) {
        if (latest.pendingAction.type === 'navigate_address' && latest.parsedAddress) {
          onNavigateToAddress(latest.parsedAddress);
          onClose();
        } else if (latest.pendingAction.type === 'navigate_poi') {
          onNavigateToPoiCategory(latest.pendingAction.payload.category);
          onClose();
        } else if (latest.pendingAction.type === 'avoid_highways') {
          onAvoidHighways();
          onClose();
        } else if (latest.pendingAction.type === 'recalculate') {
          onRecalculateRoute();
          onClose();
        }
      }
    });

    return unsubscribe;
  }, [language]);

  if (!isOpen) return null;

  const handleStartMic = () => {
    if (status === 'listening') {
      voiceAssistantService.stopListening();
    } else {
      voiceAssistantService.startListening();
    }
  };

  const handleSendSimulatedInput = (text: string) => {
    voiceAssistantService.handleUserInput(text, {
      remainingDist: remainingDistance,
      remainingTime,
    });
  };

  const handleSubmitText = (e: React.FormEvent) => {
    e.preventDefault();
    if (!customInput.trim()) return;
    handleSendSimulatedInput(customInput.trim());
    setCustomInput('');
  };

  // Sample quick voice prompts for immediate testing
  const samplePrompts = [
    { label: 'Mainstraße 5, Dormagen, Deutschland', text: 'Mainstraße 5, Dormagen, Deutschland' },
    { label: 'شارع ديدوش مراد 15، الجزائر', text: 'شارع ديدوش مراد 15، الجزائر' },
    { label: 'كم بقي للوصول؟', text: 'كم بقي للوصول؟' },
    { label: 'ابحث عن محطة وقود', text: 'ابحث عن محطة وقود' },
    { label: 'تجنب الطرق السريعة', text: 'تجنب الطرق السريعة' },
  ];

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/85 backdrop-blur-md flex items-center justify-center p-4">
      <div className="bg-slate-900 border border-slate-800 rounded-3xl w-full max-w-xl max-h-[92vh] flex flex-col shadow-2xl overflow-hidden">
        {/* Header */}
        <div className="p-4 md:p-5 border-b border-slate-800 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="w-9 h-9 rounded-xl bg-sky-500/20 text-sky-400 flex items-center justify-center border border-sky-500/30">
              <Bot className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-base md:text-lg font-bold text-white flex items-center gap-1.5">
                <span>المساعد الصوتي التفاعلي دون إنترنت</span>
                <span className="text-[10px] bg-emerald-500/20 text-emerald-400 px-2 py-0.5 rounded-full font-bold">
                  Offline Ready
                </span>
              </h2>
              <p className="text-xs text-slate-400">حوار صوتي ذكي باللغات الأربع مع استخراج العناوين</p>
            </div>
          </div>

          <button
            onClick={() => {
              voiceAssistantService.stopListening();
              onClose();
            }}
            className="w-9 h-9 rounded-full bg-slate-800 hover:bg-slate-700 text-slate-300 flex items-center justify-center transition-colors"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Chat / Dialog Timeline */}
        <div className="flex-1 p-4 overflow-y-auto space-y-3.5">
          {messages.length === 0 ? (
            <div className="text-center py-8 text-slate-400 space-y-2">
              <Sparkles className="w-10 h-10 text-sky-400 mx-auto opacity-40 animate-pulse" />
              <p className="text-sm font-semibold text-slate-300">
                اضغط على الميكروفون وتحدث بعنوانك أو اختر أحد الأمثلة
              </p>
              <p className="text-xs text-slate-500">
                مثال: «Mainstraße 5, Dormagen, Deutschland» أو «كم بقي للوصول؟»
              </p>
            </div>
          ) : (
            messages.map((msg) => (
              <div
                key={msg.id}
                className={`flex gap-2.5 ${msg.sender === 'user' ? 'justify-end' : 'justify-start'}`}
              >
                {msg.sender === 'assistant' && (
                  <div className="w-7 h-7 rounded-lg bg-sky-600/30 text-sky-400 flex items-center justify-center shrink-0 mt-1">
                    <Bot className="w-4 h-4" />
                  </div>
                )}

                <div
                  className={`max-w-[85%] p-3.5 rounded-2xl text-sm leading-relaxed ${
                    msg.sender === 'user'
                      ? 'bg-sky-600 text-white rounded-tr-none'
                      : 'bg-slate-800/90 border border-slate-750 text-slate-100 rounded-tl-none shadow-lg'
                  }`}
                >
                  <p>{msg.text}</p>

                  {/* Extracted Address Badges */}
                  {msg.parsedAddress && (
                    <div className="mt-2.5 pt-2 border-t border-slate-700/60 flex flex-wrap gap-1.5 text-xs">
                      {msg.parsedAddress.street && (
                        <span className="bg-slate-900/80 text-sky-300 px-2 py-0.5 rounded-md font-mono">
                          الشارع: {msg.parsedAddress.street}
                        </span>
                      )}
                      {msg.parsedAddress.houseNumber && (
                        <span className="bg-slate-900/80 text-emerald-300 px-2 py-0.5 rounded-md font-mono">
                          الرقم: {msg.parsedAddress.houseNumber}
                        </span>
                      )}
                      {msg.parsedAddress.city && (
                        <span className="bg-slate-900/80 text-amber-300 px-2 py-0.5 rounded-md font-mono">
                          المدينة: {msg.parsedAddress.city}
                        </span>
                      )}
                      {msg.parsedAddress.country && (
                        <span className="bg-slate-900/80 text-purple-300 px-2 py-0.5 rounded-md font-mono">
                          الدولة: {msg.parsedAddress.country}
                        </span>
                      )}
                    </div>
                  )}

                  {/* Quick Action Confirmation Buttons */}
                  {msg.pendingAction && !msg.pendingAction.payload?.confirmed && (
                    <div className="mt-3 flex items-center gap-2">
                      <button
                        onClick={() => handleSendSimulatedInput('نعم ابدأ')}
                        className="px-3.5 py-1.5 bg-emerald-600 hover:bg-emerald-500 text-white font-bold rounded-xl text-xs flex items-center gap-1 shadow-md transition-all active:scale-95"
                      >
                        <Check className="w-3.5 h-3.5" />
                        <span>تأكيد ومتابعة</span>
                      </button>

                      <button
                        onClick={() => handleSendSimulatedInput('إلغاء')}
                        className="px-3 py-1.5 bg-slate-700 hover:bg-slate-650 text-slate-300 font-semibold rounded-xl text-xs transition-colors"
                      >
                        إلغاء
                      </button>
                    </div>
                  )}
                </div>

                {msg.sender === 'user' && (
                  <div className="w-7 h-7 rounded-lg bg-sky-500 text-white flex items-center justify-center shrink-0 mt-1">
                    <User className="w-4 h-4" />
                  </div>
                )}
              </div>
            ))
          )}
        </div>

        {/* Quick Sample Voice Command Pills */}
        <div className="px-4 py-2 border-t border-slate-800 bg-slate-900/60 overflow-x-auto no-scrollbar flex items-center gap-2">
          <span className="text-[11px] text-slate-400 font-bold shrink-0">أوامر سريعة:</span>
          {samplePrompts.map((p, idx) => (
            <button
              key={idx}
              onClick={() => handleSendSimulatedInput(p.text)}
              className="px-2.5 py-1 rounded-lg bg-slate-800 hover:bg-slate-750 text-sky-300 text-xs whitespace-nowrap shrink-0 border border-slate-700/60 transition-colors"
            >
              {p.label}
            </button>
          ))}
        </div>

        {/* Bottom Voice Controls & Mic Button */}
        <div className="p-4 border-t border-slate-800 bg-slate-950 flex flex-col items-center gap-3">
          <div className="flex items-center gap-4 w-full">
            <form onSubmit={handleSubmitText} className="flex-1 flex gap-2">
              <input
                type="text"
                value={customInput}
                onChange={(e) => setCustomInput(e.target.value)}
                placeholder="تحدث أو اكتب أمراً صوتياً..."
                className="w-full bg-slate-800 border border-slate-700 rounded-xl px-3.5 py-2.5 text-sm text-white placeholder-slate-400 focus:outline-none focus:ring-2 focus:ring-sky-500"
              />
              <button
                type="submit"
                className="px-4 py-2.5 bg-sky-600 hover:bg-sky-500 text-white font-bold rounded-xl text-xs shrink-0 transition-colors"
              >
                إرسال
              </button>
            </form>

            <button
              onClick={handleStartMic}
              className={`w-12 h-12 rounded-2xl flex items-center justify-center shrink-0 shadow-xl transition-all active:scale-95 ${
                status === 'listening'
                  ? 'bg-rose-600 text-white animate-pulse ring-4 ring-rose-500/30'
                  : 'bg-sky-600 hover:bg-sky-500 text-white'
              }`}
              title={status === 'listening' ? 'جارٍ الاستماع...' : 'تحدث بالصوت'}
            >
              {status === 'listening' ? <MicOff className="w-6 h-6" /> : <Mic className="w-6 h-6" />}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
