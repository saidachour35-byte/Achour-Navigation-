import React from 'react';
import { RouteStep, LanguageCode } from '../types';
import { translations } from '../i18n/translations';
import {
  CornerUpRight,
  CornerUpLeft,
  ArrowUp,
  ArrowUpRight,
  RotateCcw,
  CheckCircle2,
} from 'lucide-react';

interface TurnBannerProps {
  currentStep: RouteStep | null;
  distanceToStepMeters: number;
  language: LanguageCode;
  isRecalculating?: boolean;
  highwayShield?: string;
  exitSubtitle?: string;
}

export const TurnBanner: React.FC<TurnBannerProps> = ({
  currentStep,
  distanceToStepMeters,
  language,
  isRecalculating,
  highwayShield,
  exitSubtitle,
}) => {
  const t = translations[language];

  if (isRecalculating) {
    return (
      <div className="w-full bg-amber-500 text-slate-950 font-bold px-5 py-3.5 rounded-2xl shadow-xl flex items-center justify-center gap-3">
        <RotateCcw className="w-5 h-5 animate-spin" />
        <span className="text-base sm:text-lg">{t.recalculating}</span>
      </div>
    );
  }

  if (!currentStep) return null;

  const getMainIcon = (maneuver: string) => {
    switch (maneuver) {
      case 'turn-left':
      case 'turn-sharp-left':
      case 'turn-slight-left':
        return <CornerUpLeft className="w-8 h-8 sm:w-9 sm:h-9 text-white" strokeWidth={2.6} />;
      case 'turn-right':
      case 'turn-sharp-right':
      case 'turn-slight-right':
        return <CornerUpRight className="w-8 h-8 sm:w-9 sm:h-9 text-white" strokeWidth={2.6} />;
      case 'roundabout':
        return <RotateCcw className="w-8 h-8 sm:w-9 sm:h-9 text-white" strokeWidth={2.6} />;
      case 'arrive':
        return <CheckCircle2 className="w-8 h-8 sm:w-9 sm:h-9 text-emerald-300" strokeWidth={2.6} />;
      default:
        return <ArrowUp className="w-8 h-8 sm:w-9 sm:h-9 text-white" strokeWidth={2.8} />;
    }
  };

  const roundedDistance =
    distanceToStepMeters < 1000
      ? `${Math.max(10, Math.round(distanceToStepMeters / 10) * 10)} ${t.meters}`
      : `${(distanceToStepMeters / 1000).toFixed(1)} ${t.km}`;

  return (
    <div
      className="w-full text-white px-4 py-3 rounded-2xl shadow-2xl border border-sky-300/35 flex items-center gap-3.5 transition-all"
      style={{
        background: 'linear-gradient(90deg, #0a418d 0%, #0b56b3 60%, #0e6ad1 100%)',
      }}
    >
      {/* Distance & Arrow */}
      <div className="flex items-center gap-2.5 shrink-0">
        {getMainIcon(currentStep.maneuver)}
        <div className="flex flex-col leading-none">
          <span className="text-xl sm:text-2xl font-extrabold tracking-tight tabular-nums">
            {roundedDistance}
          </span>
          {distanceToStepMeters < 35 && (
            <span className="text-[11px] text-sky-200 font-semibold mt-0.5">{t.now}</span>
          )}
        </div>
      </div>

      {/* Subtle hairline divider */}
      <div className="h-9 w-px bg-white/30 shrink-0" />

      {/* Highway Shield & Destination */}
      <div className="flex-1 min-w-0 flex items-start gap-2.5">
        {highwayShield && (
          <span className="mt-0.5 shrink-0 inline-flex items-center justify-center px-2 py-0.5 rounded bg-[#0a499c] border border-white/85 text-xs font-bold tabular-nums">
            {highwayShield}
          </span>
        )}
        <div className="min-w-0 flex-1">
          <p className="text-sm sm:text-base font-bold truncate leading-snug">
            {exitSubtitle || currentStep.streetName || currentStep.instruction || t.keepStraight}
          </p>
          {exitSubtitle && currentStep.streetName && (
            <p className="text-xs text-sky-100/85 truncate">{currentStep.streetName}</p>
          )}
        </div>
      </div>

      {/* Upcoming exit cue */}
      {highwayShield && (
        <div className="shrink-0 hidden sm:flex items-center justify-center w-9 h-9 rounded-xl bg-white/15">
          <ArrowUpRight className="w-6 h-6 text-white" strokeWidth={2.4} />
        </div>
      )}
    </div>
  );
};
