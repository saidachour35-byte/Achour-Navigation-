import React from 'react';
import { GpsDiagnostics, LanguageCode } from '../types';
import { translations } from '../i18n/translations';
import { Cpu, Activity, ShieldCheck, X, Sliders, AlertTriangle } from 'lucide-react';

interface GpsDiagnosticsModalProps {
  isOpen: boolean;
  onClose: () => void;
  language: LanguageCode;
  diagnostics: GpsDiagnostics;
  onToggleSmoother: (active: boolean) => void;
}

export const GpsDiagnosticsModal: React.FC<GpsDiagnosticsModalProps> = ({
  isOpen,
  onClose,
  language,
  diagnostics,
  onToggleSmoother,
}) => {
  const t = translations[language];

  if (!isOpen) return null;

  return (
    <div className="fixed inset-0 z-50 bg-slate-950/80 backdrop-blur-md flex items-center justify-center p-4">
      <div className="bg-slate-900 border border-slate-800 rounded-3xl w-full max-w-2xl max-h-[90vh] flex flex-col shadow-2xl overflow-hidden">
        {/* Header */}
        <div className="p-4 md:p-6 border-b border-slate-800 flex items-center justify-between">
          <div>
            <h2 className="text-xl md:text-2xl font-bold text-white flex items-center gap-2">
              <Cpu className="w-6 h-6 text-sky-400" />
              <span>{t.gpsSmootherTitle}</span>
            </h2>
            <p className="text-xs md:text-sm text-slate-400 mt-1">{t.gpsSmootherDesc}</p>
          </div>
          <button
            onClick={onClose}
            className="w-10 h-10 rounded-full bg-slate-800 hover:bg-slate-700 text-slate-300 flex items-center justify-center transition-colors"
          >
            <X className="w-6 h-6" />
          </button>
        </div>

        {/* Master Toggle */}
        <div className="p-4 bg-slate-850 border-b border-slate-800 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <div className={`p-2.5 rounded-xl ${diagnostics.smootherActive ? 'bg-sky-500/20 text-sky-400' : 'bg-slate-800 text-slate-400'}`}>
              <ShieldCheck className="w-6 h-6" />
            </div>
            <div>
              <h3 className="text-base font-bold text-white">تفعيل فلتر كالمان والتخمين اللحظي</h3>
              <p className="text-xs text-slate-400">2D Kalman Filter + Dead Reckoning Engine</p>
            </div>
          </div>

          <label className="relative inline-flex items-center cursor-pointer">
            <input
              type="checkbox"
              checked={diagnostics.smootherActive}
              onChange={(e) => onToggleSmoother(e.target.checked)}
              className="sr-only peer"
            />
            <div className="w-14 h-8 bg-slate-700 peer-focus:outline-none rounded-full peer peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[4px] after:left-[4px] after:bg-white after:border-slate-300 after:border after:rounded-full after:h-6 after:w-6 after:transition-all peer-checked:bg-sky-600"></div>
          </label>
        </div>

        {/* Live Side-by-Side Comparison Grid */}
        <div className="p-6 space-y-6 overflow-y-auto flex-1">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {/* Raw Hardware GPS (Problematic on Chinese car stereos) */}
            <div className="bg-rose-950/20 border border-rose-900/40 rounded-2xl p-4">
              <div className="flex items-center justify-between text-rose-400 mb-2">
                <span className="text-xs font-bold uppercase tracking-wider flex items-center gap-1.5">
                  <AlertTriangle className="w-4 h-4" />
                  {t.rawGps}
                </span>
                <span className="text-xs font-mono bg-rose-950/60 px-2 py-0.5 rounded text-rose-300">
                  1Hz Dongle
                </span>
              </div>
              <p className="text-xs text-rose-300/80 mb-3">
                قراءات شريحة GPS غير المستقرة قبل المعالجة (تسبب تأخر مؤشر السيارة والقفزات).
              </p>
              <div className="space-y-1.5 text-xs font-mono text-slate-300">
                <div className="flex justify-between">
                  <span className="text-slate-400">خط العرض:</span>
                  <span className="tabular-nums font-bold text-white">{diagnostics.rawLat}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-400">خط الطول:</span>
                  <span className="tabular-nums font-bold text-white">{diagnostics.rawLng}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-400">السرعة:</span>
                  <span className="tabular-nums font-bold text-white">{diagnostics.rawSpeed} كم/س</span>
                </div>
              </div>
            </div>

            {/* Filtered Position (Achour Kalman Output) */}
            <div className="bg-sky-950/20 border border-sky-900/40 rounded-2xl p-4">
              <div className="flex items-center justify-between text-sky-400 mb-2">
                <span className="text-xs font-bold uppercase tracking-wider flex items-center gap-1.5">
                  <Activity className="w-4 h-4" />
                  {t.filteredGps}
                </span>
                <span className="text-xs font-mono bg-sky-950/60 px-2 py-0.5 rounded text-sky-300">
                  60fps Smooth
                </span>
              </div>
              <p className="text-xs text-sky-300/80 mb-3">
                الموقع المحسوب بفلتر كالمان مع التخمين اللحظي بين الثواني لمنع التأخر.
              </p>
              <div className="space-y-1.5 text-xs font-mono text-slate-300">
                <div className="flex justify-between">
                  <span className="text-slate-400">خط العرض:</span>
                  <span className="tabular-nums font-bold text-white">{diagnostics.filteredLat}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-400">خط الطول:</span>
                  <span className="tabular-nums font-bold text-white">{diagnostics.filteredLng}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-400">السرعة الملساء:</span>
                  <span className="tabular-nums font-bold text-white">{diagnostics.filteredSpeed} كم/س</span>
                </div>
              </div>
            </div>
          </div>

          {/* Telemetry Metrics */}
          <div className="grid grid-cols-2 sm:grid-cols-3 gap-3">
            <div className="bg-slate-800/60 border border-slate-750 p-3.5 rounded-xl text-center">
              <span className="text-[11px] text-slate-400 block mb-1">الاهتزاز المزال (Jitter)</span>
              <span className="text-xl font-bold text-emerald-400 tabular-nums">
                {diagnostics.jitterMeters} م
              </span>
            </div>
            <div className="bg-slate-800/60 border border-slate-750 p-3.5 rounded-xl text-center">
              <span className="text-[11px] text-slate-400 block mb-1">فارق التزامن (Latency)</span>
              <span className="text-xl font-bold text-sky-400 tabular-nums">
                {diagnostics.latencyMs} ms
              </span>
            </div>
            <div className="bg-slate-800/60 border border-slate-750 p-3.5 rounded-xl text-center col-span-2 sm:col-span-1">
              <span className="text-[11px] text-slate-400 block mb-1">حالة التخمين (Dead Reckoning)</span>
              <span className={`text-base font-bold ${diagnostics.deadReckoningActive ? 'text-amber-400' : 'text-slate-300'}`}>
                {diagnostics.deadReckoningActive ? 'نشط (بين النبضات)' : 'متزامن'}
              </span>
            </div>
          </div>

          {/* Technical Note */}
          <div className="bg-slate-800/30 rounded-2xl p-4 text-xs text-slate-400 leading-relaxed border border-slate-800">
            <strong className="text-white block mb-1">ملاحظة تقنية حول مسجلات السيارات الصينية:</strong>
            تستخدم العديد من مسجلات السيارات الصينية (Allwinner T3/T8/T507, Rockchip PX5/PX6, ESSGOO) هوائيات GPS رخيصة بمعدل تحديث 1 هرتز فقط، مما يجعل التوجيه الصوتي ينبه بالانعطاف بينما مؤشر السيارة على الشاشة يبدو متأخراً بعدة أمتار. يقوم محرك Achour Navigation بحساب متجه السرعة والاتجاه وتخمين موقع السيارة بدقة حتى وصول النبضة التالية دون القفز العشوائي.
          </div>
        </div>
      </div>
    </div>
  );
};
