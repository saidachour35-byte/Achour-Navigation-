import React, { useState } from 'react';

export type BrandLogoVariant = 'official' | 'road_blue' | 'faceted_a';

export const OFFICIAL_LOGO_SRC =
  '/assets/aistudio/file_00000000e61c91f4a1bba21483aedf7c_add0002a.png';

interface BrandLogoProps {
  variant?: BrandLogoVariant;
  size?: number;
  className?: string;
}

/**
 * Official Achour Navigation emblem component.
 * Renders the approved high-resolution transparent PNG logo while preserving
 * its exact royal-blue colors, globe, skyline, highway, and lettering.
 */
export const BrandLogo: React.FC<BrandLogoProps> = ({
  size = 40,
  className = '',
}) => {
  const [imgFailed, setImgFailed] = useState(false);

  if (imgFailed) {
    return (
      <div
        style={{ width: size, height: size }}
        className={`rounded-full bg-gradient-to-br from-[#0b4da2] to-[#061b44] text-white font-bold flex items-center justify-center shrink-0 border border-sky-300/60 ${className}`}
        aria-label="Achour Navigation"
      >
        <span style={{ fontSize: Math.max(10, Math.round(size * 0.38)) }}>A</span>
      </div>
    );
  }

  return (
    <img
      src={OFFICIAL_LOGO_SRC}
      alt="Achour Navigation"
      referrerPolicy="no-referrer"
      onError={() => setImgFailed(true)}
      style={{ width: size, height: size }}
      className={`object-contain shrink-0 select-none pointer-events-none ${className}`}
    />
  );
};
