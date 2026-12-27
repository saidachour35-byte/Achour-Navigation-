import { CarFront, Layers, Mic, Navigation, Volume2 } from 'lucide-react';
import { BrandLogo } from './components/BrandLogo';

export default function App() {
  const modules = [
    {
      icon: Navigation,
      title: 'OsmAnd r5.5 Native Engine',
      desc: 'Kotlin + Jetpack Compose HUD & Activity integration inside osmand-r55/android/OsmAnd/src-achour/.',
    },
    {
      icon: Mic,
      title: 'In-Map Voice Commands',
      desc: 'AchourVoiceCommandController + Overlay running directly on MapActivity via Android SpeechRecognizer & QuickSearchHelper.',
    },
    {
      icon: Volume2,
      title: 'Real Android TTS Voices',
      desc: 'AchourVoiceHelper + JsTtsCommandPlayer hook + AchourVoiceSettingsActivity (DE / AR / EN / TR, Male & Female).',
    },
    {
      icon: CarFront,
      title: '9 Distinct 3D Vehicles',
      desc: 'Chevrolet (Spark, Cruze, Captiva), BMW (3er, 5er, X5), Ford (Focus, S-MAX, Mondeo) + live MTL paint color switching.',
    },
    {
      icon: Layers,
      title: 'Verified Satellite & StVO Safety',
      desc: 'AchourSatelliteManager (MapLayers.updateMapSource + .sqlitedb cache) & GermanStVOCompliance (§ 23 Abs. 1c).',
    },
  ];

  return (
    <div dir="rtl" className="min-h-screen bg-[#070D18] text-slate-100 flex items-center justify-center p-6">
      <div className="w-full max-w-3xl rounded-2xl bg-[#0B1220] border border-slate-800 p-6 sm:p-8 shadow-2xl space-y-6">
        <div className="flex items-center gap-4">
          <BrandLogo className="w-14 h-14 shrink-0" />
          <div>
            <h1 className="text-2xl font-bold text-white">Achour Navigation — Android (OsmAnd r5.5)</h1>
            <p className="text-sm text-slate-300 mt-1">
              التطبيق الأصلي مبني بـ Kotlin وJetpack Compose داخل مجلد <span dir="ltr" className="font-mono text-sky-300">osmand-r55/</span>، ويُجمع بالكامل تلقائياً عبر GitHub Actions.
            </p>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
          {modules.map((m) => {
            const Icon = m.icon;
            return (
              <div key={m.title} className="rounded-xl bg-[#0F172A] border border-slate-800 p-4 space-y-1.5">
                <div className="flex items-center gap-2 text-sky-300 font-semibold text-sm">
                  <Icon className="w-4 h-4 shrink-0" />
                  <span dir="ltr">{m.title}</span>
                </div>
                <p className="text-xs text-slate-300 leading-relaxed" dir="ltr">
                  {m.desc}
                </p>
              </div>
            );
          })}
        </div>
      </div>
    </div>
  );
}
