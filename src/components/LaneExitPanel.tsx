import React from 'react';
import { LanguageCode } from '../types';
import { ArrowUpRight } from 'lucide-react';

export interface LaneArrowSpec {
  id: string;
  direction: 'straight' | 'slight-right' | 'right' | 'slight-left' | 'left';
  active: boolean;
}

export interface ExitGuidanceInfo {
  highwayNumber: string; // e.g., "A3"
  exitNumber?: string; // e.g., "38"
  destinations: string[]; // e.g., ["Mannheim", "Heidelberg"]
  distanceMeters: number;
  lanes: LaneArrowSpec[];
  instruction: Record<LanguageCode, string>;
}

export const A3_EXIT_SCENARIOS: ExitGuidanceInfo[] = [
  {
    highwayNumber: 'A3',
    exitNumber: '38',
    destinations: ['Mannheim', 'Heidelberg'],
    distanceMeters: 2100,
    lanes: [
      { id: 'l1', direction: 'straight', active: false },
      { id: 'l2', direction: 'straight', active: false },
      { id: 'l3', direction: 'straight', active: true },
      { id: 'l4', direction: 'slight-right', active: true },
    ],
    instruction: {
      en: 'Move right to prepare for exit A3 Mannheim / Heidelberg',
      de: 'Rechts einordnen für Ausfahrt A3 Mannheim / Heidelberg',
      ar: 'انتقل لليمين للاستعداد لمخرج A3 باتجاه Mannheim / Heidelberg',
      tr: 'A3 Mannheim / Heidelberg çıkışı için sağ şeride geçin',
    },
  },
  {
    highwayNumber: 'A3',
    exitNumber: '38',
    destinations: ['Mannheim', 'Heidelberg'],
    distanceMeters: 420,
    lanes: [
      { id: 'l1', direction: 'straight', active: false },
      { id: 'l2', direction: 'straight', active: false },
      { id: 'l3', direction: 'slight-right', active: false },
      { id: 'l4', direction: 'right', active: true },
    ],
    instruction: {
      en: 'Exit right now onto A3 Mannheim / Heidelberg',
      de: 'Jetzt rechts abfahren auf A3 Mannheim / Heidelberg',
      ar: 'اخرج الآن يميناً إلى A3 باتجاه Mannheim / Heidelberg',
      tr: 'Şimdi sağdan A3 Mannheim / Heidelberg yönüne çıkın',
    },
  },
  {
    highwayNumber: 'A67',
    exitNumber: '6',
    destinations: ['Frankfurt', 'Flughafen'],
    distanceMeters: 950,
    lanes: [
      { id: 'l1', direction: 'straight', active: true },
      { id: 'l2', direction: 'straight', active: true },
      { id: 'l3', direction: 'slight-right', active: false },
    ],
    instruction: {
      en: 'Keep left for A67 Frankfurt / Flughafen',
      de: 'Links halten Richtung A67 Frankfurt / Flughafen',
      ar: 'ابقَ يساراً باتجاه A67 Frankfurt / Flughafen',
      tr: 'A67 Frankfurt / Flughafen yönü için solda kalın',
    },
  },
];

interface LaneExitPanelProps {
  exitInfo: ExitGuidanceInfo;
  language: LanguageCode;
  isNight?: boolean;
  compact?: boolean;
}

const LaneArrowSvg: React.FC<{ direction: LaneArrowSpec['direction']; active: boolean }> = ({
  direction,
  active,
}) => {
  const stroke = active ? '#38bdf8' : 'rgba(203,213,225,0.45)';
  const dMap: Record<LaneArrowSpec['direction'], string> = {
    straight: 'M16 32 L16 8 M10 15 L16 7 L22 15',
    'slight-right': 'M12 32 L12 20 Q12 14 21 8 M14 8 L22 7 L21 15',
    right: 'M10 32 L10 18 Q10 12 24 12 M18 6 L25 12 L18 18',
    'slight-left': 'M20 32 L20 20 Q20 14 11 8 M18 8 L10 7 L11 15',
    left: 'M22 32 L22 18 Q22 12 8 12 M14 6 L7 12 L14 18',
  };
  return (
    <svg width="32" height="36" viewBox="0 0 32 36" fill="none">
      <path
        d={dMap[direction]}
        stroke={stroke}
        strokeWidth={active ? 3.5 : 2.5}
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
};

/**
 * Interactive German Autobahn Exit & Lane Guidance card.
 * Smoothly enlarges when approaching the exit (distanceMeters <= 500).
 * Preview uses curated A3/A67 demonstration data.
 */
export const LaneExitPanel: React.FC<LaneExitPanelProps> = ({
  exitInfo,
  language,
  compact = false,
}) => {
  const isClose = exitInfo.distanceMeters <= 500;
  const distText =
    exitInfo.distanceMeters >= 1000
      ? `${(exitInfo.distanceMeters / 1000).toFixed(1)} km`
      : `${Math.round(exitInfo.distanceMeters / 10) * 10} m`;

  return (
    <div
      className={`rounded-2xl shadow-2xl border border-sky-300/40 text-white transition-all duration-300 overflow-hidden ${
        isClose ? 'scale-[1.03]' : 'scale-100'
      }`}
      style={{
        background: 'linear-gradient(180deg, #0b4da2 0%, #093d82 100%)',
      }}
    >
      {/* Blue Autobahn Exit Sign Header */}
      <div className={`flex items-center justify-between gap-3 ${compact ? 'px-3.5 py-2.5' : 'px-4 py-3'}`}>
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <span className="inline-flex items-center justify-center px-2 py-0.5 rounded bg-[#0c56b8] border border-white/80 text-[11px] font-bold tracking-tight tabular-nums">
              {exitInfo.highwayNumber}
            </span>
            {exitInfo.exitNumber && (
              <span className="text-[11px] text-sky-200 font-medium tabular-nums">
                Exit {exitInfo.exitNumber}
              </span>
            )}
          </div>
          <div className={`mt-1 font-bold leading-tight truncate ${isClose ? 'text-base sm:text-lg' : 'text-sm sm:text-base'}`}>
            {exitInfo.destinations.join(' · ')}
          </div>
        </div>

        <div className="flex flex-col items-end shrink-0">
          <ArrowUpRight className={`${isClose ? 'w-7 h-7' : 'w-6 h-6'} text-white`} strokeWidth={2.5} />
          <span className="text-xs font-bold text-sky-100 tabular-nums">{distText}</span>
        </div>
      </div>

      {/* Multi-lane highway guidance bar */}
      <div className="bg-[#072652]/90 border-t border-white/15 px-3 py-2">
        <div className="flex items-center justify-center divide-x divide-dashed divide-white/25" dir="ltr">
          {exitInfo.lanes.map((lane) => (
            <div
              key={lane.id}
              className={`px-3 py-1 flex items-center justify-center rounded-lg transition-colors ${
                lane.active ? 'bg-sky-400/20' : ''
              }`}
            >
              <LaneArrowSvg direction={lane.direction} active={lane.active} />
            </div>
          ))}
        </div>
        <p className="mt-1.5 text-[11px] text-sky-100/95 text-center leading-snug">
          {exitInfo.instruction[language]}
        </p>
      </div>
    </div>
  );
};
