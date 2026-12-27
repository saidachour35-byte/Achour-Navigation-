import React from 'react';
import { CarBodyStyle, getCarColor } from '../data/carLibrary';

interface TopDownCarSvgProps {
  bodyStyle: CarBodyStyle;
  colorId: string;
  size?: number;
  rotationDeg?: number;
  className?: string;
}

/**
 * Generates raw inline SVG markup string so both React components
 * and Leaflet DivIcon markers share the exact same top-down vehicle rendering
 * with live color tinting (zero re-download per color).
 */
export function buildTopDownCarSvgString(
  bodyStyle: CarBodyStyle,
  colorId: string,
  size = 56
): string {
  const swatch = getCarColor(colorId);
  const body = swatch.hex;
  const shade = swatch.shadeHex;
  const highlight = swatch.highlightHex;
  const isWhite = colorId === 'white';
  const outline = isWhite ? '#475569' : '#0b1220';

  if (bodyStyle === 'arrow') {
    return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 64 64">
      <defs>
        <filter id="sh" x="-30%" y="-30%" width="160%" height="160%">
          <feDropShadow dx="0" dy="2" stdDeviation="3" flood-color="#020617" flood-opacity="0.5"/>
        </filter>
      </defs>
      <g filter="url(#sh)">
        <path d="M32 6 L54 54 L32 43 L10 54 Z" fill="${body}" stroke="#ffffff" stroke-width="2.5" stroke-linejoin="round"/>
        <path d="M32 6 L32 43 L10 54 Z" fill="${highlight}" fill-opacity="0.28"/>
      </g>
    </svg>`;
  }

  // Body geometry tuned per vehicle class (top-down facing UP / 0°)
  const specs: Record<Exclude<CarBodyStyle, 'arrow'>, { w: number; h: number; y: number; rx: number; glassY: number; glassH: number; roofY: number; roofH: number; hasRails: boolean; rearGlassH: number }> = {
    hatchback: { w: 30, h: 48, y: 8, rx: 11, glassY: 18, glassH: 9, roofY: 26, roofH: 17, hasRails: false, rearGlassH: 7 },
    sedan: { w: 31, h: 56, y: 4, rx: 10, glassY: 16, glassH: 9, roofY: 25, roofH: 16, hasRails: false, rearGlassH: 8 },
    suv: { w: 35, h: 54, y: 5, rx: 9, glassY: 16, glassH: 9, roofY: 25, roofH: 21, hasRails: true, rearGlassH: 7 },
    mpv: { w: 34, h: 56, y: 4, rx: 10, glassY: 14, glassH: 10, roofY: 24, roofH: 23, hasRails: true, rearGlassH: 7 },
  };

  const s = specs[bodyStyle];
  const x = 32 - s.w / 2;
  const wheelW = 4;
  const wheelH = 10;
  const roofW = s.w - 7;
  const roofX = 32 - roofW / 2;
  const rails = s.hasRails
    ? `<line x1="${roofX + 2.5}" y1="${s.roofY + 2}" x2="${roofX + 2.5}" y2="${s.roofY + s.roofH - 2}" stroke="${isWhite ? '#64748b' : '#cbd5e1'}" stroke-width="1.4" stroke-linecap="round"/>
       <line x1="${roofX + roofW - 2.5}" y1="${s.roofY + 2}" x2="${roofX + roofW - 2.5}" y2="${s.roofY + s.roofH - 2}" stroke="${isWhite ? '#64748b' : '#cbd5e1'}" stroke-width="1.4" stroke-linecap="round"/>`
    : '';

  return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 64 64">
    <defs>
      <linearGradient id="cg_${bodyStyle}_${colorId}" x1="0" y1="0" x2="1" y2="0">
        <stop offset="0%" stop-color="${shade}"/>
        <stop offset="28%" stop-color="${body}"/>
        <stop offset="50%" stop-color="${highlight}"/>
        <stop offset="72%" stop-color="${body}"/>
        <stop offset="100%" stop-color="${shade}"/>
      </linearGradient>
    </defs>
    <!-- Soft ground shadow -->
    <rect x="${x - 1}" y="${s.y + 3}" width="${s.w + 2}" height="${s.h}" rx="${s.rx}" fill="#020617" fill-opacity="0.38"/>
    <!-- Wheels -->
    <rect x="${x - 2.2}" y="${s.y + 9}" width="${wheelW}" height="${wheelH}" rx="1.6" fill="#0f172a"/>
    <rect x="${x + s.w - 1.8}" y="${s.y + 9}" width="${wheelW}" height="${wheelH}" rx="1.6" fill="#0f172a"/>
    <rect x="${x - 2.2}" y="${s.y + s.h - 19}" width="${wheelW}" height="${wheelH}" rx="1.6" fill="#0f172a"/>
    <rect x="${x + s.w - 1.8}" y="${s.y + s.h - 19}" width="${wheelW}" height="${wheelH}" rx="1.6" fill="#0f172a"/>
    <!-- Main body shell -->
    <rect x="${x}" y="${s.y}" width="${s.w}" height="${s.h}" rx="${s.rx}" fill="url(#cg_${bodyStyle}_${colorId})" stroke="${outline}" stroke-width="1.2"/>
    <!-- Side mirrors -->
    <ellipse cx="${x - 2}" cy="${s.glassY + 6}" rx="2.4" ry="1.6" fill="${body}" stroke="${outline}" stroke-width="0.8"/>
    <ellipse cx="${x + s.w + 2}" cy="${s.glassY + 6}" rx="2.4" ry="1.6" fill="${body}" stroke="${outline}" stroke-width="0.8"/>
    <!-- Hood crease lines -->
    <line x1="${x + 7}" y1="${s.y + 4}" x2="${x + 6}" y2="${s.glassY - 1}" stroke="${highlight}" stroke-opacity="0.45" stroke-width="0.9"/>
    <line x1="${x + s.w - 7}" y1="${s.y + 4}" x2="${x + s.w - 6}" y2="${s.glassY - 1}" stroke="${highlight}" stroke-opacity="0.45" stroke-width="0.9"/>
    <!-- Headlights -->
    <rect x="${x + 3.5}" y="${s.y + 1.5}" width="7" height="3" rx="1.4" fill="#fef9c3"/>
    <rect x="${x + s.w - 10.5}" y="${s.y + 1.5}" width="7" height="3" rx="1.4" fill="#fef9c3"/>
    <!-- Windshield -->
    <path d="M${x + 4},${s.glassY + s.glassH} Q32,${s.glassY - 2.5} ${x + s.w - 4},${s.glassY + s.glassH} L${x + s.w - 5.5},${s.glassY + s.glassH + 2} L${x + 5.5},${s.glassY + s.glassH + 2} Z" fill="#0f172a"/>
    <path d="M${x + 6.5},${s.glassY + s.glassH - 0.5} Q24,${s.glassY + 1} 33,${s.glassY + 2}" stroke="#38bdf8" stroke-opacity="0.45" stroke-width="1.3" fill="none"/>
    <!-- Roof panel -->
    <rect x="${roofX}" y="${s.roofY}" width="${roofW}" height="${s.roofH}" rx="4.5" fill="${shade}" stroke="${outline}" stroke-opacity="0.45" stroke-width="0.8"/>
    <rect x="${roofX + 1.5}" y="${s.roofY + 2}" width="${roofW - 3}" height="${s.roofH - 4}" rx="3.2" fill="${body}" fill-opacity="0.88"/>
    ${rails}
    <!-- Rear glass -->
    <rect x="${x + 5.5}" y="${s.roofY + s.roofH - 1.5}" width="${s.w - 11}" height="${s.rearGlassH}" rx="2.5" fill="#0f172a"/>
    <!-- Taillights -->
    <rect x="${x + 3.5}" y="${s.y + s.h - 3.6}" width="7" height="2.4" rx="1.1" fill="#ef4444"/>
    <rect x="${x + s.w - 10.5}" y="${s.y + s.h - 3.6}" width="7" height="2.4" rx="1.1" fill="#ef4444"/>
  </svg>`;
}

export const TopDownCarSvg: React.FC<TopDownCarSvgProps> = ({
  bodyStyle,
  colorId,
  size = 64,
  rotationDeg = 0,
  className = '',
}) => {
  const svgHtml = buildTopDownCarSvgString(bodyStyle, colorId, size);
  return (
    <div
      className={`inline-flex items-center justify-center shrink-0 transition-transform duration-150 ${className}`}
      style={{ width: size, height: size, transform: `rotate(${rotationDeg}deg)` }}
      dangerouslySetInnerHTML={{ __html: svgHtml }}
    />
  );
};
