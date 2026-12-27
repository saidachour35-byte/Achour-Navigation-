import React from 'react';
import { RouteData, LanguageCode } from '../types';
import { translations } from '../i18n/translations';
import { Navigation, Play, X, Clock, MapPin, Route, ShieldCheck } from 'lucide-react';

interface RoutePreviewCardProps {
  route: RouteData;
  language: LanguageCode;
  onStartNavigation: () => void;
  onCancelPreview: () => void;
}

export const RoutePreviewCard: React.FC<RoutePreviewCardProps> = ({
  route,
  language,
  onStartNavigation,
  onCancelPreview,
}) => {
  const t = translations[language];

  const durationMin = Math.max(1, Math.round(route.totalDurationSeconds / 60));
  const etaTime = new Date(Date.now() + route.totalDurationSeconds * 1000).toLocaleTimeString([], {
    hour: '2-digit',
    minute: '2-digit',
  });

  const formattedDistance =
    route.totalDistanceMeters < 1000
      ? `${route.totalDistanceMeters} ${t.meters}`
      : `${(route.totalDistanceMeters / 1000).toFixed(1)} ${t.km}`;

  return (
    <div className="w-full max-w-xl mx-auto bg-slate-900/95 backdrop-blur-md border border-slate-750 rounded-3xl p-5 md:p-6 shadow-2xl text-white animate-in fade-in slide-in-from-bottom-6 duration-300">
      {/* Top Header: Destination title and Cancel button */}
      <div className="flex items-start justify-between gap-4 border-b border-slate-800 pb-4">
        <div className="flex items-center gap-3 min-w-0">
          <div className="w-12 h-12 rounded-2xl bg-sky-500/20 text-sky-400 flex items-center justify-center shrink-0 border border-sky-500/30">
            <MapPin className="w-6 h-6" />
          </div>
          <div className="min-w-0">
            <span className="text-xs font-bold text-sky-400 uppercase tracking-wider block mb-0.5">
              معاينة المسار المتاح
            </span>
            <h2 className="text-xl md:text-2xl font-black text-white truncate">
              {route.destinationName}
            </h2>
          </div>
        </div>

        <button
          onClick={onCancelPreview}
          className="w-10 h-10 rounded-full bg-slate-800 hover:bg-slate-700 text-slate-300 flex items-center justify-center shrink-0 transition-colors"
          title="إلغاء المسار"
        >
          <X className="w-5 h-5" />
        </button>
      </div>

      {/* Route Metric Grid: Travel Time, ETA, Distance */}
      <div className="grid grid-cols-3 gap-3 my-4 py-2">
        <div className="bg-slate-800/60 border border-slate-750/60 p-3 rounded-2xl text-center">
          <div className="flex items-center justify-center gap-1 text-slate-400 text-xs mb-1">
            <Clock className="w-3.5 h-3.5 text-sky-400" />
            <span>{t.remainingTime}</span>
          </div>
          <span className="text-xl md:text-2xl font-black text-white tabular-nums">
            {durationMin} {t.minutes}
          </span>
        </div>

        <div className="bg-slate-800/60 border border-slate-750/60 p-3 rounded-2xl text-center">
          <div className="flex items-center justify-center gap-1 text-slate-400 text-xs mb-1">
            <Route className="w-3.5 h-3.5 text-emerald-400" />
            <span>{t.remainingDistance}</span>
          </div>
          <span className="text-xl md:text-2xl font-black text-white tabular-nums">
            {formattedDistance}
          </span>
        </div>

        <div className="bg-slate-800/60 border border-slate-750/60 p-3 rounded-2xl text-center">
          <div className="flex items-center justify-center gap-1 text-slate-400 text-xs mb-1">
            <ShieldCheck className="w-3.5 h-3.5 text-amber-400" />
            <span>{t.eta}</span>
          </div>
          <span className="text-xl md:text-2xl font-black text-sky-400 tabular-nums">
            {etaTime}
          </span>
        </div>
      </div>

      {/* Action Buttons: Big Green "Start Navigation" button */}
      <div className="flex items-center gap-3 pt-2">
        <button
          onClick={onCancelPreview}
          className="px-5 py-3.5 bg-slate-800 hover:bg-slate-750 border border-slate-700 text-slate-300 font-bold rounded-2xl text-sm transition-all"
        >
          إلغاء
        </button>

        <button
          onClick={onStartNavigation}
          className="flex-1 py-4 bg-emerald-600 hover:bg-emerald-500 text-white font-extrabold rounded-2xl flex items-center justify-center gap-3 text-lg shadow-xl shadow-emerald-950/40 transition-all active:scale-[0.98]"
        >
          <Play className="w-6 h-6 fill-white" />
          <span>{t.startNav}</span>
        </button>
      </div>
    </div>
  );
};
