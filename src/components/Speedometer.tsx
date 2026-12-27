import React from 'react';
import { LanguageCode } from '../types';
import { translations } from '../i18n/translations';
import { Gauge } from 'lucide-react';

interface SpeedometerProps {
  speedKmh: number;
  speedLimit?: number;
  language: LanguageCode;
  signalConfidence: number; // 0 to 1
  isDeadReckoning?: boolean;
}

export const Speedometer: React.FC<SpeedometerProps> = ({
  speedKmh,
  speedLimit = 50,
  language,
  signalConfidence,
  isDeadReckoning,
}) => {
  const t = translations[language];
  const isSpeeding = speedKmh > speedLimit + 4;

  return (
    <div className="bg-slate-900/90 backdrop-blur-md border border-slate-800 text-white rounded-2xl p-3 md:p-4 shadow-2xl flex flex-col items-center justify-between min-w-[90px] md:min-w-[110px]">
      <div className="flex items-center gap-1 text-[11px] font-bold text-slate-400 uppercase tracking-wider">
        <Gauge className="w-3.5 h-3.5 text-sky-400" />
        <span>{t.speed}</span>
      </div>

      <div className="my-1 flex flex-col items-center">
        <span
          className={`text-3xl md:text-4xl font-black tabular-nums transition-colors ${
            isSpeeding ? 'text-rose-500 animate-pulse' : 'text-white'
          }`}
        >
          {Math.round(speedKmh)}
        </span>
        <span className="text-[10px] md:text-xs font-semibold text-slate-400">{t.speedUnit}</span>
      </div>

      {/* Speed limit sign */}
      <div className="mt-1 flex items-center justify-center">
        <div className="w-9 h-9 md:w-10 md:h-10 rounded-full bg-white border-[3.5px] border-red-600 flex items-center justify-center shadow-md">
          <span className="text-black font-extrabold text-xs md:text-sm tabular-nums">
            {speedLimit}
          </span>
        </div>
      </div>

      {/* Signal Confidence / Dead Reckoning Status */}
      <div className="mt-2 w-full flex flex-col items-center gap-1">
        <div className="w-full bg-slate-800 h-1.5 rounded-full overflow-hidden">
          <div
            className={`h-full transition-all duration-300 ${
              isDeadReckoning
                ? 'bg-amber-400'
                : signalConfidence > 0.7
                ? 'bg-emerald-500'
                : signalConfidence > 0.4
                ? 'bg-amber-500'
                : 'bg-rose-500'
            }`}
            style={{ width: `${Math.round(signalConfidence * 100)}%` }}
          />
        </div>
        <span className="text-[9px] text-slate-400 font-medium">
          {isDeadReckoning ? 'Dead Reckoning' : 'GPS Fix'}
        </span>
      </div>
    </div>
  );
};
