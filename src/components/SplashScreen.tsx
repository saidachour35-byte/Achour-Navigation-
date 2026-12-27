import React, { useEffect } from 'react';
import { BrandLogo, BrandLogoVariant } from './BrandLogo';

interface SplashScreenProps {
  logoVariant?: BrandLogoVariant;
  onFinish: () => void;
  autoAdvanceMs?: number;
}

/**
 * Standalone animated Splash Screen featuring the official Achour Navigation emblem
 * over a matching deep royal-blue radial gradient.
 */
export const SplashScreen: React.FC<SplashScreenProps> = ({
  onFinish,
  autoAdvanceMs = 2400,
}) => {
  useEffect(() => {
    const timer = window.setTimeout(() => {
      onFinish();
    }, autoAdvanceMs);
    return () => window.clearTimeout(timer);
  }, [onFinish, autoAdvanceMs]);

  return (
    <div
      className="absolute inset-0 z-[100] flex flex-col items-center justify-center overflow-hidden"
      style={{
        background:
          'radial-gradient(ellipse 90% 72% at 50% 42%, #0d4ba6 0%, #072258 54%, #05122e 100%)',
      }}
      dir="ltr"
    >
      {/* Subtle horizon cyan glow matching the official logo rim */}
      <div
        className="pointer-events-none absolute inset-x-0 bottom-0 h-52 opacity-25"
        style={{
          background:
            'linear-gradient(to top, rgba(0,180,255,0.32), transparent 72%)',
        }}
      />

      <div className="relative flex flex-col items-center px-6 text-center">
        <div className="achour-splash-logo drop-shadow-[0_18px_36px_rgba(0,140,255,0.38)]">
          <BrandLogo size={216} />
        </div>

        <p className="achour-splash-text mt-5 text-sm text-sky-100/85 font-medium tracking-wide">
          Offline Maps &amp; Highway Guidance
        </p>

        {/* Smooth opening progress bar */}
        <div className="achour-splash-text mt-7 w-44 h-1 rounded-full bg-white/15 overflow-hidden">
          <div className="achour-splash-bar w-full h-full rounded-full bg-sky-400" />
        </div>
      </div>

      <button
        type="button"
        onClick={onFinish}
        className="absolute bottom-7 px-4 py-2 text-xs font-medium text-sky-200/80 hover:text-white transition-colors rounded-lg hover:bg-white/10"
      >
        Skip
      </button>
    </div>
  );
};
