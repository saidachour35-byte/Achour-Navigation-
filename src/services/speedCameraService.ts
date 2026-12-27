import { SpeedCamera } from '../types';

export class SpeedCameraService {
  private isLayerVisible = false;

  // Curated database of fixed safety cameras linked to real coordinates
  private fixedCameras: SpeedCamera[] = [
    // Germany (Dormagen / Düsseldorf / Köln area)
    {
      id: 'cam_de_1',
      lat: 51.0965,
      lng: 6.8344,
      speedLimit: 50,
      type: 'fixed',
      country: 'Germany',
      street: 'Kölner Straße / B9, Dormagen',
    },
    {
      id: 'cam_de_2',
      lat: 51.1042,
      lng: 6.8211,
      speedLimit: 70,
      type: 'fixed',
      country: 'Germany',
      street: 'Provinzialstraße, Dormagen',
    },
    {
      id: 'cam_de_3',
      lat: 51.2217,
      lng: 6.7762,
      speedLimit: 60,
      type: 'fixed',
      country: 'Germany',
      street: 'Rheinufertunnel, Düsseldorf',
    },
    // Germany (Berlin area)
    {
      id: 'cam_de_4',
      lat: 52.5085,
      lng: 13.3328,
      speedLimit: 50,
      type: 'fixed',
      country: 'Germany',
      street: 'Kurfürstendamm, Berlin',
    },
    {
      id: 'cam_de_5',
      lat: 52.5134,
      lng: 13.3888,
      speedLimit: 30,
      type: 'fixed',
      country: 'Germany',
      street: 'Unter den Linden, Berlin',
    },
    {
      id: 'cam_de_6',
      lat: 52.4822,
      lng: 13.4354,
      speedLimit: 50,
      type: 'fixed',
      country: 'Germany',
      street: 'Karl-Marx-Straße, Berlin',
    },
    // Algeria (Algiers & Oran)
    {
      id: 'cam_dz_1',
      lat: 36.7538,
      lng: 3.0588,
      speedLimit: 80,
      type: 'fixed',
      country: 'Algeria',
      street: 'Rocade Nord, Alger',
    },
    {
      id: 'cam_dz_2',
      lat: 36.7214,
      lng: 3.1245,
      speedLimit: 100,
      type: 'fixed',
      country: 'Algeria',
      street: 'Autoroute de l\'Est A1, Dar El Beïda',
    },
    {
      id: 'cam_dz_3',
      lat: 35.6987,
      lng: -0.6342,
      speedLimit: 60,
      type: 'fixed',
      country: 'Algeria',
      street: 'Boulevard Front de Mer, Oran',
    },
    // Turkey (Istanbul)
    {
      id: 'cam_tr_1',
      lat: 41.0082,
      lng: 28.9784,
      speedLimit: 70,
      type: 'fixed',
      country: 'Turkey',
      street: 'Kennedy Caddesi, İstanbul',
    },
    {
      id: 'cam_tr_2',
      lat: 41.0601,
      lng: 29.0125,
      speedLimit: 80,
      type: 'fixed',
      country: 'Turkey',
      street: 'Büyükdere Caddesi, Levent, İstanbul',
    },
    // France (Paris)
    {
      id: 'cam_fr_1',
      lat: 48.8354,
      lng: 2.3892,
      speedLimit: 70,
      type: 'fixed',
      country: 'France',
      street: 'Boulevard Périphérique Porte de Bercy, Paris',
    },
  ];

  constructor() {
    if (typeof window !== 'undefined') {
      const stored = localStorage.getItem('achour_speed_camera_layer');
      if (stored !== null) {
        this.isLayerVisible = stored === 'true';
      }
    }
  }

  public setLayerVisible(visible: boolean): void {
    this.isLayerVisible = visible;
    if (typeof window !== 'undefined') {
      localStorage.setItem('achour_speed_camera_layer', String(visible));
    }
  }

  public isLayerEnabled(): boolean {
    return this.isLayerVisible;
  }

  /**
   * Bounding box check for Germany territory (StVO jurisdiction)
   */
  public isInsideGermany(lat: number, lng: number): boolean {
    return lat >= 47.27 && lat <= 55.06 && lng >= 5.86 && lng <= 15.04;
  }

  /**
   * Retrieves active cameras respecting StVO § 23 Abs. 1c:
   * During ACTIVE NAVIGATION in Germany, camera markers and alerts are STRICTLY FORBIDDEN and suppressed.
   * Outside active driving (Exploration / Planning), browsing static known locations is allowed.
   */
  public getVisibleCameras(
    currentLat: number,
    currentLng: number,
    isActiveNavigation: boolean
  ): SpeedCamera[] {
    if (!this.isLayerVisible) return [];

    const inGermany = this.isInsideGermany(currentLat, currentLng);

    // StVO Compliance hard rule: NEVER display cameras during active driving in Germany!
    if (inGermany && isActiveNavigation) {
      return [];
    }

    return this.fixedCameras;
  }

  public getAllOfflineCameras(): SpeedCamera[] {
    return this.fixedCameras;
  }
}

export const speedCameraService = new SpeedCameraService();
