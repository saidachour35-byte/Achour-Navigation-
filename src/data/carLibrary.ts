export type CarBodyStyle = 'hatchback' | 'sedan' | 'suv' | 'mpv' | 'arrow';

export type CarBrandId = 'default' | 'chevrolet' | 'ford' | 'bmw';

export interface CarColorSwatch {
  id: string;
  label: {
    en: string;
    de: string;
    ar: string;
    tr: string;
  };
  hex: string;
  shadeHex: string;
  highlightHex: string;
}

export interface CarModelItem {
  id: string;
  brand: CarBrandId;
  brandLabel: string;
  model: string;
  bodyStyle: CarBodyStyle;
  packageSizeKb: number;
  builtIn?: boolean;
}

export const CAR_COLORS: CarColorSwatch[] = [
  {
    id: 'blue',
    label: { en: 'Achour Blue', de: 'Achour Blau', ar: 'أزرق عاشور', tr: 'Achour Mavi' },
    hex: '#0284c7',
    shadeHex: '#075985',
    highlightHex: '#38bdf8',
  },
  {
    id: 'black',
    label: { en: 'Midnight Black', de: 'Nachtschwarz', ar: 'أسود ليلي', tr: 'Gece Siyahı' },
    hex: '#1e293b',
    shadeHex: '#0f172a',
    highlightHex: '#475569',
  },
  {
    id: 'white',
    label: { en: 'Pearl White', de: 'Perlweiß', ar: 'أبيض لؤلؤي', tr: 'İnci Beyazı' },
    hex: '#f1f5f9',
    shadeHex: '#cbd5e1',
    highlightHex: '#ffffff',
  },
  {
    id: 'red',
    label: { en: 'Crimson Red', de: 'Karminrot', ar: 'أحمر قرمزي', tr: 'Kırmızı' },
    hex: '#dc2626',
    shadeHex: '#991b1b',
    highlightHex: '#f87171',
  },
  {
    id: 'silver',
    label: { en: 'Metallic Silver', de: 'Silbermetallic', ar: 'فضي معدني', tr: 'Gümüş Gri' },
    hex: '#94a3b8',
    shadeHex: '#64748b',
    highlightHex: '#e2e8f0',
  },
  {
    id: 'emerald',
    label: { en: 'Emerald', de: 'Smaragd', ar: 'زمردي', tr: 'Zümrüt' },
    hex: '#059669',
    shadeHex: '#065f46',
    highlightHex: '#34d399',
  },
];

export const CAR_BRANDS: { id: CarBrandId; name: string }[] = [
  { id: 'chevrolet', name: 'Chevrolet' },
  { id: 'ford', name: 'Ford' },
  { id: 'bmw', name: 'BMW' },
  { id: 'default', name: 'Standard' },
];

export const CAR_MODELS: CarModelItem[] = [
  // Default built-in markers
  { id: 'default_arrow', brand: 'default', brandLabel: 'Standard', model: 'Navigation Arrow', bodyStyle: 'arrow', packageSizeKb: 40, builtIn: true },
  { id: 'default_sedan', brand: 'default', brandLabel: 'Standard', model: 'Classic Sedan', bodyStyle: 'sedan', packageSizeKb: 120, builtIn: true },

  // Chevrolet
  { id: 'chev_spark', brand: 'chevrolet', brandLabel: 'Chevrolet', model: 'Spark', bodyStyle: 'hatchback', packageSizeKb: 185 },
  { id: 'chev_aveo', brand: 'chevrolet', brandLabel: 'Chevrolet', model: 'Aveo', bodyStyle: 'hatchback', packageSizeKb: 195 },
  { id: 'chev_cruze', brand: 'chevrolet', brandLabel: 'Chevrolet', model: 'Cruze', bodyStyle: 'sedan', packageSizeKb: 220 },
  { id: 'chev_malibu', brand: 'chevrolet', brandLabel: 'Chevrolet', model: 'Malibu', bodyStyle: 'sedan', packageSizeKb: 245 },
  { id: 'chev_captiva', brand: 'chevrolet', brandLabel: 'Chevrolet', model: 'Captiva', bodyStyle: 'suv', packageSizeKb: 280 },

  // Ford
  { id: 'ford_smax', brand: 'ford', brandLabel: 'Ford', model: 'S-Max', bodyStyle: 'mpv', packageSizeKb: 270 },
  { id: 'ford_focus', brand: 'ford', brandLabel: 'Ford', model: 'Focus', bodyStyle: 'hatchback', packageSizeKb: 210 },
  { id: 'ford_fiesta', brand: 'ford', brandLabel: 'Ford', model: 'Fiesta', bodyStyle: 'hatchback', packageSizeKb: 190 },
  { id: 'ford_mondeo', brand: 'ford', brandLabel: 'Ford', model: 'Mondeo', bodyStyle: 'sedan', packageSizeKb: 255 },
  { id: 'ford_kuga', brand: 'ford', brandLabel: 'Ford', model: 'Kuga', bodyStyle: 'suv', packageSizeKb: 275 },

  // BMW
  { id: 'bmw_1', brand: 'bmw', brandLabel: 'BMW', model: 'Series 1', bodyStyle: 'hatchback', packageSizeKb: 215 },
  { id: 'bmw_3', brand: 'bmw', brandLabel: 'BMW', model: 'Series 3', bodyStyle: 'sedan', packageSizeKb: 240 },
  { id: 'bmw_5', brand: 'bmw', brandLabel: 'BMW', model: 'Series 5', bodyStyle: 'sedan', packageSizeKb: 265 },
  { id: 'bmw_x3', brand: 'bmw', brandLabel: 'BMW', model: 'X3', bodyStyle: 'suv', packageSizeKb: 290 },
  { id: 'bmw_x5', brand: 'bmw', brandLabel: 'BMW', model: 'X5', bodyStyle: 'suv', packageSizeKb: 315 },
];

export const DEFAULT_DOWNLOADED_CARS = ['default_arrow', 'default_sedan', 'bmw_3'];

export function getCarColor(colorId: string): CarColorSwatch {
  return CAR_COLORS.find((c) => c.id === colorId) || CAR_COLORS[0];
}

export function getCarModel(modelId: string): CarModelItem {
  return CAR_MODELS.find((m) => m.id === modelId) || CAR_MODELS[1];
}
