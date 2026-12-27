export type LanguageCode = 'ar' | 'en' | 'de' | 'tr';

export type ScreenPreset = 'phone' | 'car_7' | 'car_9' | 'car_10' | 'car_panoramic' | 'full';

export type MapViewMode = '3d_driving' | '2d_north';

export interface VehiclePosition {
  lat: number;
  lng: number;
  bearing: number;
  speedKmh: number;
  accuracyMeters: number;
  isExtrapolated: boolean;
  confidence: number; // 0 to 1
  timestamp: number;
}

export type ManeuverType =
  | 'start'
  | 'straight'
  | 'turn-slight-left'
  | 'turn-left'
  | 'turn-sharp-left'
  | 'turn-slight-right'
  | 'turn-right'
  | 'turn-sharp-right'
  | 'roundabout'
  | 'exit'
  | 'u-turn'
  | 'arrive';

export interface RouteStep {
  maneuver: ManeuverType;
  instruction: string;
  streetName: string;
  distanceMeters: number;
  durationSeconds: number;
  lat: number;
  lng: number;
}

export interface RouteData {
  id: string;
  destinationName: string;
  totalDistanceMeters: number;
  totalDurationSeconds: number;
  polyline: [number, number][]; // [lat, lng]
  steps: RouteStep[];
}

export type POICategoryId =
  | 'fuel'
  | 'restaurant'
  | 'supermarket'
  | 'pharmacy'
  | 'hospital'
  | 'parking'
  | 'hotel'
  | 'cafe'
  | 'atm'
  | 'charging';

export interface POIItem {
  id: string;
  name: string;
  category: POICategoryId;
  lat: number;
  lng: number;
  distanceMeters?: number;
  address?: string;
  isOpen?: boolean;
}

export interface MapRegion {
  id: string;
  country: string;
  name: string;
  nameAr: string;
  nameDe: string;
  nameTr: string;
  sizeMb: number;
  isDownloaded: boolean;
  downloadProgress?: number;
  isDownloading?: boolean;
}

export interface GpsDiagnostics {
  rawLat: number;
  rawLng: number;
  rawSpeed: number;
  filteredLat: number;
  filteredLng: number;
  filteredSpeed: number;
  jitterMeters: number;
  latencyMs: number;
  smootherActive: boolean;
  deadReckoningActive: boolean;
}

// Vehicle & Routing Settings
export type VehicleProfile = 'car' | 'motorcycle' | 'bicycle' | 'pedestrian' | 'truck';

export interface RoutePreferences {
  vehicleProfile: VehicleProfile;
  avoidHighways: boolean;
  avoidTolls: boolean;
  avoidFerries: boolean;
  avoidUnpaved: boolean;
  routeOptimization: 'fastest' | 'shortest';
}

export type ThemeMode = 'day' | 'night' | 'auto';

// Fixed Speed Camera Locations
export interface SpeedCamera {
  id: string;
  lat: number;
  lng: number;
  speedLimit: number;
  type: 'fixed' | 'red_light' | 'section';
  country: string;
  street: string;
}

// Voice Assistant & Offline Dialog
export interface ParsedAddress {
  rawText: string;
  street: string;
  houseNumber?: string;
  city: string;
  country?: string;
}

export type VoiceDialogStatus =
  | 'idle'
  | 'listening'
  | 'processing'
  | 'confirming_address'
  | 'answering'
  | 'clarifying';

export interface VoiceDialogMessage {
  id: string;
  sender: 'user' | 'assistant';
  text: string;
  timestamp: number;
  parsedAddress?: ParsedAddress;
  pendingAction?: {
    type: 'navigate_address' | 'navigate_poi' | 'avoid_highways' | 'recalculate' | 'info';
    payload?: any;
  };
}
