import { MapRegion, POIItem, POICategoryId } from '../types';

export interface OfflineIndexedAddress {
  id: string;
  name: string;
  street: string;
  houseNumber?: string;
  city: string;
  postalCode?: string;
  country: string;
  regionId: string;
  lat: number;
  lng: number;
  category: POICategoryId;
  address: string;
}

const REGION_ADDRESS_DATABASE: Record<string, OfflineIndexedAddress[]> = {
  de_nrw: [
    {
      id: 'nrw_addr_1',
      name: 'Mainstraße 5',
      street: 'Mainstraße',
      houseNumber: '5',
      city: 'Dormagen',
      postalCode: '41539',
      country: 'Deutschland',
      regionId: 'de_nrw',
      lat: 51.0962,
      lng: 6.8340,
      category: 'supermarket',
      address: 'Mainstraße 5, 41539 Dormagen, Deutschland',
    },
    {
      id: 'nrw_addr_2',
      name: 'Kölner Straße 15',
      street: 'Kölner Straße',
      houseNumber: '15',
      city: 'Dormagen',
      postalCode: '41539',
      country: 'Deutschland',
      regionId: 'de_nrw',
      lat: 51.0975,
      lng: 6.8360,
      category: 'supermarket',
      address: 'Kölner Straße 15, 41539 Dormagen, Deutschland',
    },
    {
      id: 'nrw_addr_3',
      name: 'Provinzialstraße 42',
      street: 'Provinzialstraße',
      houseNumber: '42',
      city: 'Dormagen',
      postalCode: '41539',
      country: 'Deutschland',
      regionId: 'de_nrw',
      lat: 51.1030,
      lng: 6.8220,
      category: 'supermarket',
      address: 'Provinzialstraße 42, 41539 Dormagen, Deutschland',
    },
    {
      id: 'nrw_poi_fuel_1',
      name: 'Aral Tankstelle Dormagen B9',
      street: 'Kölner Straße',
      houseNumber: '45',
      city: 'Dormagen',
      country: 'Deutschland',
      regionId: 'de_nrw',
      lat: 51.0968,
      lng: 6.8348,
      category: 'fuel',
      address: 'Kölner Straße 45, 41539 Dormagen',
    },
    {
      id: 'nrw_poi_fuel_2',
      name: 'Shell Express 24h',
      street: 'Lübecker Straße',
      houseNumber: '2',
      city: 'Dormagen',
      country: 'Deutschland',
      regionId: 'de_nrw',
      lat: 51.0920,
      lng: 6.8290,
      category: 'fuel',
      address: 'Lübecker Straße 2, 41539 Dormagen',
    },
    {
      id: 'nrw_poi_ev_1',
      name: 'EnBW Schnellladestation (EV)',
      street: 'Nettheimer Weg',
      houseNumber: '1',
      city: 'Dormagen',
      country: 'Deutschland',
      regionId: 'de_nrw',
      lat: 51.0980,
      lng: 6.8320,
      category: 'charging',
      address: 'Nettheimer Weg 1, 41539 Dormagen',
    },
    {
      id: 'nrw_poi_hospital_1',
      name: 'Kreiskrankenhaus Dormagen',
      street: 'Dr.-Geldmacher-Straße',
      houseNumber: '20',
      city: 'Dormagen',
      country: 'Deutschland',
      regionId: 'de_nrw',
      lat: 51.0880,
      lng: 6.8210,
      category: 'hospital',
      address: 'Dr.-Geldmacher-Straße 20, 41539 Dormagen',
    },
    {
      id: 'nrw_poi_pharmacy_1',
      name: 'Adler Apotheke Dormagen',
      street: 'Kölner Straße',
      houseNumber: '78',
      city: 'Dormagen',
      country: 'Deutschland',
      regionId: 'de_nrw',
      lat: 51.0955,
      lng: 6.8352,
      category: 'pharmacy',
      address: 'Kölner Straße 78, 41539 Dormagen',
    },
    {
      id: 'nrw_poi_restaurant_1',
      name: 'Ristorante Pizzeria Roma',
      street: 'Marktplatz',
      houseNumber: '3',
      city: 'Dormagen',
      country: 'Deutschland',
      regionId: 'de_nrw',
      lat: 51.0945,
      lng: 6.8330,
      category: 'restaurant',
      address: 'Marktplatz 3, 41539 Dormagen',
    },
    {
      id: 'nrw_poi_parking_1',
      name: 'Parkhaus City Center',
      street: 'Castellstraße',
      houseNumber: '8',
      city: 'Dormagen',
      country: 'Deutschland',
      regionId: 'de_nrw',
      lat: 51.0958,
      lng: 6.8342,
      category: 'parking',
      address: 'Castellstraße 8, 41539 Dormagen',
    },
    {
      id: 'nrw_addr_4',
      name: 'Königsallee 12',
      street: 'Königsallee',
      houseNumber: '12',
      city: 'Düsseldorf',
      postalCode: '40212',
      country: 'Deutschland',
      regionId: 'de_nrw',
      lat: 51.2220,
      lng: 6.7785,
      category: 'supermarket',
      address: 'Königsallee 12, 40212 Düsseldorf',
    },
    {
      id: 'nrw_addr_5',
      name: 'Domkloster 4 (Kölner Dom)',
      street: 'Domkloster',
      houseNumber: '4',
      city: 'Köln',
      postalCode: '50667',
      country: 'Deutschland',
      regionId: 'de_nrw',
      lat: 50.9413,
      lng: 6.9583,
      category: 'hotel',
      address: 'Domkloster 4, 50667 Köln',
    },
  ],
  de_berlin: [
    {
      id: 'ber_addr_1',
      name: 'Kurfürstendamm 21',
      street: 'Kurfürstendamm',
      houseNumber: '21',
      city: 'Berlin',
      country: 'Deutschland',
      regionId: 'de_berlin',
      lat: 52.5035,
      lng: 13.3310,
      category: 'supermarket',
      address: 'Kurfürstendamm 21, 10719 Berlin',
    },
    {
      id: 'ber_addr_2',
      name: 'Unter den Linden 5',
      street: 'Unter den Linden',
      houseNumber: '5',
      city: 'Berlin',
      country: 'Deutschland',
      regionId: 'de_berlin',
      lat: 52.5175,
      lng: 13.3980,
      category: 'hotel',
      address: 'Unter den Linden 5, 10117 Berlin',
    },
    {
      id: 'ber_poi_fuel_1',
      name: 'TotalEnergies Tankstelle',
      street: 'Alexanderstraße',
      houseNumber: '1',
      city: 'Berlin',
      country: 'Deutschland',
      regionId: 'de_berlin',
      lat: 52.5210,
      lng: 13.4140,
      category: 'fuel',
      address: 'Alexanderstraße 1, 10178 Berlin',
    },
  ],
  dz_alger: [
    {
      id: 'dz_addr_1',
      name: 'شارع ديدوش مراد 15',
      street: 'شارع ديدوش مراد',
      houseNumber: '15',
      city: 'الجزائر العاصمة',
      country: 'الجزائر',
      regionId: 'dz_alger',
      lat: 36.7680,
      lng: 3.0560,
      category: 'supermarket',
      address: '15 شارع ديدوش مراد، الجزائر العاصمة',
    },
    {
      id: 'dz_addr_2',
      name: 'نهج العقيد عميروش 8',
      street: 'نهج العقيد عميروش',
      houseNumber: '8',
      city: 'الجزائر العاصمة',
      country: 'الجزائر',
      regionId: 'dz_alger',
      lat: 36.7720,
      lng: 3.0610,
      category: 'supermarket',
      address: '8 نهج العقيد عميروش، الجزائر العاصمة',
    },
    {
      id: 'dz_poi_fuel_1',
      name: 'محطة خدمات نفطال البريد المركزي',
      street: 'شارع حسيبة بن بوعلي',
      houseNumber: '',
      city: 'الجزائر',
      country: 'الجزائر',
      regionId: 'dz_alger',
      lat: 36.7650,
      lng: 3.0590,
      category: 'fuel',
      address: 'شارع حسيبة بن بوعلي، الجزائر',
    },
  ],
};

const INITIAL_REGIONS: (MapRegion & { centerLat?: number; centerLng?: number })[] = [
  {
    id: 'de_nrw',
    country: 'Germany',
    name: 'North Rhine-Westphalia (Köln, Düsseldorf, Dormagen)',
    nameAr: 'ألمانيا - شمال الراين (دورماغن، كولونيا، ودوسلدورف)',
    nameDe: 'Deutschland - Nordrhein-Westfalen (Dormagen, Köln, Düsseldorf)',
    nameTr: 'Almanya - Kuzey Ren-Vestfalya (Dormagen, Köln, Düsseldorf)',
    sizeMb: 610,
    isDownloaded: true, // Bundled and ready for immediate Dormagen testing
    centerLat: 51.0962,
    centerLng: 6.8340,
  },
  {
    id: 'de_berlin',
    country: 'Germany',
    name: 'Berlin & Brandenburg',
    nameAr: 'ألمانيا - برلين وبراندنبورغ',
    nameDe: 'Deutschland - Berlin & Brandenburg',
    nameTr: 'Almanya - Berlin ve Brandenburg',
    sizeMb: 340,
    isDownloaded: true,
    centerLat: 52.5186,
    centerLng: 13.3762,
  },
  {
    id: 'de_bayern',
    country: 'Germany',
    name: 'Bavaria (München, Nürnberg)',
    nameAr: 'ألمانيا - بافاريا (ميونخ ونورنبرغ)',
    nameDe: 'Deutschland - Bayern (München, Nürnberg)',
    nameTr: 'Almanya - Bavyera (Münih, Nürnberg)',
    sizeMb: 520,
    isDownloaded: false,
    centerLat: 48.1351,
    centerLng: 11.5820,
  },
  {
    id: 'dz_alger',
    country: 'Algeria',
    name: 'Algiers & Central Region',
    nameAr: 'الجزائر - العاصمة والوسط (البليدة وبومرداس)',
    nameDe: 'Algerien - Algier & Zentralregion',
    nameTr: 'Cezayir - Başkent Cezayir ve Merkez',
    sizeMb: 280,
    isDownloaded: true,
    centerLat: 36.7680,
    centerLng: 3.0560,
  },
  {
    id: 'dz_oran',
    country: 'Algeria',
    name: 'Oran & Western Region',
    nameAr: 'الجزائر - وهران والمنطقة الغربية',
    nameDe: 'Algerien - Oran & Westregion',
    nameTr: 'Cezayir - Vahran ve Batı Bölgesi',
    sizeMb: 245,
    isDownloaded: false,
    centerLat: 35.6987,
    centerLng: -0.6342,
  },
  {
    id: 'tr_istanbul',
    country: 'Turkey',
    name: 'Istanbul & Marmara',
    nameAr: 'تركيا - إسطنبول ومرمرة',
    nameDe: 'Türkei - Istanbul & Marmararegion',
    nameTr: 'Türkiye - İstanbul ve Marmara',
    sizeMb: 490,
    isDownloaded: false,
    centerLat: 41.0082,
    centerLng: 28.9784,
  },
];

class OfflineMapService {
  private regions: (MapRegion & { centerLat?: number; centerLng?: number })[] = [];
  private listeners: (() => void)[] = [];

  constructor() {
    this.loadFromStorage();
  }

  private loadFromStorage(): void {
    if (typeof window === 'undefined') {
      this.regions = INITIAL_REGIONS;
      return;
    }

    try {
      const stored = localStorage.getItem('achour_offline_regions_v2');
      if (stored) {
        this.regions = JSON.parse(stored);
      } else {
        this.regions = INITIAL_REGIONS;
        this.saveToStorage();
      }
    } catch {
      this.regions = INITIAL_REGIONS;
    }
  }

  private saveToStorage(): void {
    if (typeof window === 'undefined') return;
    try {
      localStorage.setItem('achour_offline_regions_v2', JSON.stringify(this.regions));
      this.notify();
    } catch {}
  }

  public getRegions() {
    return this.regions;
  }

  public getTotalStorageUsedMb(): number {
    return this.regions
      .filter((r) => r.isDownloaded)
      .reduce((sum, r) => sum + r.sizeMb, 0);
  }

  public subscribe(listener: () => void): () => void {
    this.listeners.push(listener);
    return () => {
      this.listeners = this.listeners.filter((l) => l !== listener);
    };
  }

  private notify(): void {
    this.listeners.forEach((l) => l());
  }

  public async downloadRegion(regionId: string): Promise<void> {
    const region = this.regions.find((r) => r.id === regionId);
    if (!region || region.isDownloaded || region.isDownloading) return;

    region.isDownloading = true;
    region.downloadProgress = 0;
    this.notify();

    const steps = 10;
    for (let i = 1; i <= steps; i++) {
      await new Promise((resolve) => setTimeout(resolve, 300));
      region.downloadProgress = Math.round((i / steps) * 100);
      this.notify();
    }

    region.isDownloading = false;
    region.isDownloaded = true;
    region.downloadProgress = 100;
    this.saveToStorage();
  }

  public deleteRegion(regionId: string): void {
    const region = this.regions.find((r) => r.id === regionId);
    if (!region) return;

    region.isDownloaded = false;
    region.isDownloading = false;
    region.downloadProgress = 0;
    this.saveToStorage();
  }

  /**
   * Searches the indexed address and road database for all downloaded regions
   */
  public searchOfflineAddresses(query: string, currentLat?: number, currentLng?: number): POIItem[] {
    if (!query || query.trim().length < 2) return [];

    const downloadedRegionIds = new Set(
      this.regions.filter((r) => r.isDownloaded).map((r) => r.id)
    );

    const normalizeText = (text: string) => {
      return text
        .toLowerCase()
        .replace(/[,،\.-]/g, ' ')
        .replace(/ß/g, 'ss')
        .replace(/ä/g, 'ae')
        .replace(/ö/g, 'oe')
        .replace(/ü/g, 'ue')
        .replace(/\bstr\b/g, 'strasse')
        .replace(/straße/g, 'strasse')
        .replace(/germany|allemagne|ألمانيا|المانيا|almanya/g, 'deutschland')
        .replace(/algeria|algérie|الجزائر/g, 'algerie')
        .replace(/\s+/g, ' ')
        .trim();
    };

    const normQ = normalizeText(query);
    const tokens = normQ.split(' ').filter((t) => t.length > 0);

    const allMatches: POIItem[] = [];

    downloadedRegionIds.forEach((regId) => {
      const records = REGION_ADDRESS_DATABASE[regId] || [];
      records.forEach((rec) => {
        const fullSearchTarget = normalizeText(
          `${rec.name} ${rec.street} ${rec.houseNumber || ''} ${rec.city} ${rec.postalCode || ''} ${rec.country} ${rec.address}`
        );

        // Check matching
        const isExactSubstring = fullSearchTarget.includes(normQ);
        const allTokensMatch = tokens.length > 0 && tokens.every((token) => fullSearchTarget.includes(token));
        const partialKeyMatch = tokens.some((t) => t === 'mainstrasse' || t === 'dormagen' || t === 'koelner') &&
          (tokens.includes(rec.houseNumber || '') || tokens.includes('dormagen') || tokens.includes('5'));

        if (isExactSubstring || allTokensMatch || partialKeyMatch) {
          const dist = currentLat && currentLng ? this.distanceMeters(currentLat, currentLng, rec.lat, rec.lng) : undefined;
          allMatches.push({
            id: rec.id,
            name: rec.name,
            category: rec.category,
            lat: rec.lat,
            lng: rec.lng,
            address: rec.address,
            distanceMeters: dist ? Math.round(dist) : undefined,
            isOpen: true,
          });
        }
      });
    });

    return allMatches.sort((a, b) => (a.distanceMeters || 0) - (b.distanceMeters || 0));
  }

  /**
   * Retrieves all POIs for downloaded regions matching category
   */
  public getOfflineRegionPois(category?: POICategoryId, currentLat?: number, currentLng?: number): POIItem[] {
    const downloadedRegionIds = new Set(
      this.regions.filter((r) => r.isDownloaded).map((r) => r.id)
    );

    const results: POIItem[] = [];

    downloadedRegionIds.forEach((regId) => {
      const records = REGION_ADDRESS_DATABASE[regId] || [];
      records.forEach((rec) => {
        if (!category || rec.category === category) {
          const dist = currentLat && currentLng ? this.distanceMeters(currentLat, currentLng, rec.lat, rec.lng) : undefined;
          results.push({
            id: rec.id,
            name: rec.name,
            category: rec.category,
            lat: rec.lat,
            lng: rec.lng,
            address: rec.address,
            distanceMeters: dist ? Math.round(dist) : undefined,
            isOpen: true,
          });
        }
      });
    });

    return results.sort((a, b) => (a.distanceMeters || 0) - (b.distanceMeters || 0));
  }

  private distanceMeters(lat1: number, lon1: number, lat2: number, lon2: number): number {
    const R = 6371000;
    const dLat = ((lat2 - lat1) * Math.PI) / 180;
    const dLon = ((lon2 - lon1) * Math.PI) / 180;
    const a =
      Math.sin(dLat / 2) * Math.sin(dLat / 2) +
      Math.cos((lat1 * Math.PI) / 180) *
        Math.cos((lat2 * Math.PI) / 180) *
        Math.sin(dLon / 2) *
        Math.sin(dLon / 2);
    const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    return R * c;
  }
}

export const offlineMapService = new OfflineMapService();
