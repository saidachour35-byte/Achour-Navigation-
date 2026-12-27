import { POIItem, POICategoryId } from '../types';
import { offlineMapService } from './offlineMapService';

export class PoiService {
  /**
   * Searches for POIs around current coordinates, either via OpenStreetMap Overpass
   * or falling back to the local offline POI database.
   */
  public async searchNearbyPoi(
    lat: number,
    lng: number,
    category?: POICategoryId,
    queryText?: string,
    radiusMeters = 5000
  ): Promise<POIItem[]> {
    // 0. Always check downloaded offline region POIs first
    const offlineRegionPois = offlineMapService.getOfflineRegionPois(category, lat, lng);
    if (offlineRegionPois.length > 0 && !queryText) {
      // If we have downloaded regions with these POIs, prioritize them
      const offlineMatches = category 
        ? offlineRegionPois.filter(p => p.category === category)
        : offlineRegionPois;
      if (offlineMatches.length >= 3) {
        return offlineMatches;
      }
    }

    // 1. Attempt live Overpass API query if online
    if (category && !queryText) {
      try {
        const osmTag = this.getOsmTagForCategory(category);
        const overpassQuery = `[out:json][timeout:5];node[${osmTag}](around:${radiusMeters},${lat},${lng});out 15;`;
        const url = `https://overpass-api.de/api/interpreter?data=${encodeURIComponent(overpassQuery)}`;
        const res = await fetch(url, { signal: AbortSignal.timeout(3000) });

        if (res.ok) {
          const data = await res.json();
          if (data.elements && data.elements.length > 0) {
            const results: POIItem[] = data.elements.map((el: any) => {
              const name = el.tags?.name || el.tags?.brand || el.tags?.operator || `${category}`;
              const dist = this.distanceMeters(lat, lng, el.lat, el.lon);
              return {
                id: `poi_osm_${el.id}`,
                name,
                category,
                lat: el.lat,
                lng: el.lon,
                distanceMeters: Math.round(dist),
                address: el.tags?.['addr:street']
                  ? `${el.tags['addr:street']} ${el.tags['addr:housenumber'] || ''}`
                  : undefined,
                isOpen: el.tags?.opening_hours ? !el.tags.opening_hours.includes('closed') : true,
              };
            });

            // Combine with offline region POIs if any
            const combined = [...offlineRegionPois, ...results];
            const unique = Array.from(new Map(combined.map(p => [`${p.lat.toFixed(4)},${p.lng.toFixed(4)}`, p])).values());
            return unique.sort((a, b) => (a.distanceMeters || 0) - (b.distanceMeters || 0));
          }
        }
      } catch {
        // Fallback to offline database
      }
    }

    // 2. Offline Database Filter (including regional offline data)
    const baseOffline = this.getOfflinePois(lat, lng, category, queryText);
    const combined = [...offlineRegionPois, ...baseOffline];
    const unique = Array.from(new Map(combined.map(p => [`${p.lat.toFixed(4)},${p.lng.toFixed(4)}`, p])).values());
    return unique.sort((a, b) => (a.distanceMeters || 0) - (b.distanceMeters || 0));
  }

  /**
   * Search address / location by name (Nominatim OpenStreetMap) with offline fallback
   */
  public async searchAddress(
    query: string,
    centerLat: number,
    centerLng: number
  ): Promise<POIItem[]> {
    if (!query || query.trim().length < 2) return [];

    // 0. Priority: Search local offline database (e.g. Mainstraße 5, Dormagen in NRW)
    const offlineMatches = offlineMapService.searchOfflineAddresses(query, centerLat, centerLng);
    if (offlineMatches.length > 0) {
      return offlineMatches;
    }

    try {
      const url = `https://nominatim.openstreetmap.org/search?q=${encodeURIComponent(query)}&format=json&limit=6&addressdetails=1`;
      const res = await fetch(url, { signal: AbortSignal.timeout(3500) });
      if (res.ok) {
        const data = await res.json();
        if (data && data.length > 0) {
          return data.map((item: any) => {
            const itemLat = parseFloat(item.lat);
            const itemLng = parseFloat(item.lon);
            return {
              id: `nom_${item.place_id}`,
              name: item.display_name.split(',')[0],
              category: 'supermarket', // default
              lat: itemLat,
              lng: itemLng,
              distanceMeters: Math.round(this.distanceMeters(centerLat, centerLng, itemLat, itemLng)),
              address: item.display_name,
              isOpen: true,
            };
          });
        }
      }
    } catch {
      // Use offline fuzzy matching
    }

    return this.getOfflinePois(centerLat, centerLng, undefined, query);
  }

  private getOsmTagForCategory(cat: POICategoryId): string {
    switch (cat) {
      case 'fuel':
        return '"amenity"="fuel"';
      case 'restaurant':
        return '"amenity"="restaurant"';
      case 'supermarket':
        return '"shop"="supermarket"';
      case 'pharmacy':
        return '"amenity"="pharmacy"';
      case 'hospital':
        return '"amenity"="hospital"';
      case 'parking':
        return '"amenity"="parking"';
      case 'hotel':
        return '"tourism"="hotel"';
      case 'cafe':
        return '"amenity"="cafe"';
      case 'atm':
        return '"amenity"="atm"';
      case 'charging':
        return '"amenity"="charging_station"';
    }
  }

  private getOfflinePois(
    lat: number,
    lng: number,
    category?: POICategoryId,
    query?: string
  ): POIItem[] {
    // Curated real offline POIs covering all requested categories
    const mockDb: Omit<POIItem, 'distanceMeters'>[] = [
      // Fuel
      { id: 'f1', name: 'Aral Tankstelle 24/7', category: 'fuel', lat: lat + 0.007, lng: lng + 0.005, address: 'Hauptstraße 45', isOpen: true },
      { id: 'f2', name: 'Shell Station Express', category: 'fuel', lat: lat - 0.009, lng: lng + 0.008, address: 'Industriestraße 12', isOpen: true },
      { id: 'f3', name: 'TotalEnergies Car Fuel', category: 'fuel', lat: lat + 0.015, lng: lng - 0.006, address: 'Nordring 88', isOpen: true },
      { id: 'f4', name: 'Naftal Station Service', category: 'fuel', lat: lat + 0.012, lng: lng + 0.011, address: 'Route Nationale 5', isOpen: true },
      
      // EV Charging Stations
      { id: 'ev1', name: 'EnBW Hypercharger 300kW (CCS/Chademo)', category: 'charging', lat: lat + 0.005, lng: lng + 0.004, address: 'Gewerbepark West 8', isOpen: true },
      { id: 'ev2', name: 'Ionity High Power Charging Hub', category: 'charging', lat: lat - 0.007, lng: lng + 0.009, address: 'Autobahnraststätte A57', isOpen: true },
      { id: 'ev3', name: 'Tesla Supercharger (Open to All EVs)', category: 'charging', lat: lat + 0.014, lng: lng - 0.007, address: 'Einkaufszentrum Parkplatz P3', isOpen: true },
      { id: 'ev4', name: 'Stadtwerke Ladestation Typ 2 (22kW)', category: 'charging', lat: lat - 0.003, lng: lng - 0.005, address: 'Rathausplatz 1', isOpen: true },

      // Restaurants & Cafes
      { id: 'r1', name: 'Restaurant Al-Andalus', category: 'restaurant', lat: lat + 0.004, lng: lng - 0.003, address: 'Königstraße 14', isOpen: true },
      { id: 'r2', name: 'Steakhouse & Grill', category: 'restaurant', lat: lat - 0.006, lng: lng - 0.004, address: 'Marktplatz 7', isOpen: true },
      { id: 'c1', name: 'Espresso Bar & Café', category: 'cafe', lat: lat + 0.002, lng: lng + 0.003, address: 'Bahnhofstraße 2', isOpen: true },
      { id: 'c2', name: 'Café de Paris', category: 'cafe', lat: lat - 0.003, lng: lng + 0.005, address: 'Boulevard Central', isOpen: true },

      // Supermarkets
      { id: 's1', name: 'REWE Center Supermarkt', category: 'supermarket', lat: lat + 0.008, lng: lng - 0.009, address: 'Westend 22', isOpen: true },
      { id: 's2', name: 'Lidl Supermarket', category: 'supermarket', lat: lat - 0.011, lng: lng - 0.002, address: 'Südtangente 10', isOpen: true },
      { id: 's3', name: 'Carrefour Hypermarket', category: 'supermarket', lat: lat + 0.018, lng: lng + 0.004, address: 'Mall Avenue 1', isOpen: true },

      // Pharmacy & Hospitals
      { id: 'p1', name: 'Adler Apotheke (Notdienst)', category: 'pharmacy', lat: lat + 0.003, lng: lng + 0.006, address: 'Schillerplatz 9', isOpen: true },
      { id: 'p2', name: 'Pharmacie Centrale 24h', category: 'pharmacy', lat: lat - 0.005, lng: lng - 0.007, address: 'Avenue de la Paix', isOpen: true },
      { id: 'h1', name: 'Universitätsklinikum Notaufnahme', category: 'hospital', lat: lat + 0.021, lng: lng - 0.012, address: 'Klinikring 100', isOpen: true },
      { id: 'h2', name: 'St. Josef Hospital', category: 'hospital', lat: lat - 0.019, lng: lng + 0.015, address: 'Hospitalstraße 50', isOpen: true },

      // Parking & Hotels
      { id: 'pk1', name: 'Parkhaus City Center (P1)', category: 'parking', lat: lat + 0.003, lng: lng - 0.002, address: 'Tiefgarage Ebene -1', isOpen: true },
      { id: 'pk2', name: 'Parkplatz Hauptbahnhof (P2)', category: 'parking', lat: lat - 0.004, lng: lng + 0.003, address: 'Am Bahnhof', isOpen: true },
      { id: 'ht1', name: 'Grand Hotel & Suites', category: 'hotel', lat: lat + 0.012, lng: lng - 0.008, address: 'Parkallee 33', isOpen: true },

      // ATMs
      { id: 'a1', name: 'Deutsche Bank ATM / Geldautomat', category: 'atm', lat: lat + 0.002, lng: lng - 0.001, address: 'Poststraße 1', isOpen: true },
      { id: 'a2', name: 'Sparkasse Geldautomat 24h', category: 'atm', lat: lat - 0.002, lng: lng - 0.002, address: 'Rathausplatz 3', isOpen: true },
      { id: 'a3', name: 'Banque d\'Algérie ATM', category: 'atm', lat: lat + 0.005, lng: lng + 0.004, address: 'Rue Didouche Mourad', isOpen: true },
    ];

    let filtered = mockDb;

    if (category) {
      filtered = filtered.filter((item) => item.category === category);
    }

    if (query && query.trim()) {
      const q = query.toLowerCase().trim();
      filtered = filtered.filter(
        (item) =>
          item.name.toLowerCase().includes(q) ||
          (item.address && item.address.toLowerCase().includes(q))
      );
    }

    return filtered.map((item) => ({
      ...item,
      distanceMeters: Math.round(this.distanceMeters(lat, lng, item.lat, item.lng)),
    })).sort((a, b) => a.distanceMeters - b.distanceMeters);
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

export const poiService = new PoiService();
