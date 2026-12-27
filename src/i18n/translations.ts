import { LanguageCode, POICategoryId } from '../types';

export interface Translations {
  appName: string;
  tagline: string;
  searchPlaceholder: string;
  startNav: string;
  stopNav: string;
  pauseNav: string;
  resumeNav: string;
  recalculating: string;
  arrived: string;
  speed: string;
  speedUnit: string;
  speedLimit: string;
  eta: string;
  remainingDistance: string;
  remainingTime: string;
  meters: string;
  km: string;
  minutes: string;
  hours: string;
  now: string;
  inMeters: string;
  turnLeft: string;
  turnRight: string;
  turnSlightLeft: string;
  turnSlightRight: string;
  turnSharpLeft: string;
  turnSharpRight: string;
  keepStraight: string;
  roundabout: string;
  takeExit: string;
  makeUturn: string;
  onto: string;
  
  // POI
  poiTitle: string;
  poiCategories: Record<POICategoryId, string>;
  nearbyPoi: string;
  navigateHere: string;
  distanceAway: string;
  
  // Offline Maps
  offlineMapsTitle: string;
  offlineDesc: string;
  downloadMap: string;
  downloading: string;
  downloaded: string;
  deleteMap: string;
  storageUsed: string;
  totalSaved: string;
  
  // Head Unit GPS Smoother
  gpsSmootherTitle: string;
  gpsSmootherBadge: string;
  gpsSmootherDesc: string;
  rawGps: string;
  filteredGps: string;
  gpsLagFixed: string;
  deadReckoning: string;
  signalConfidence: string;
  
  // Settings & Modes
  settingsTitle: string;
  screenPresetTitle: string;
  screenPresets: {
    car_7: string;
    car_9: string;
    car_10: string;
    phone: string;
  };
  languageTitle: string;
  lowRamModeTitle: string;
  lowRamModeDesc: string;
  germanStvoTitle: string;
  germanStvoDesc: string;
  voiceGuidanceTitle: string;
  voiceGuidanceDesc: string;
  viewMode3d: string;
  viewMode2d: string;
  viewAndroidSource: string;
  exportProject: string;
  close: string;
  simulationMode: string;
  simulateDrive: string;
  realGpsMode: string;
}

export const translations: Record<LanguageCode, Translations> = {
  ar: {
    appName: 'Achour Navigation',
    tagline: 'نظام ملاحة متكامل للشاشات والسيارات الصينية والهواتف الذكية',
    searchPlaceholder: 'ابحث عن وجهة، شارع، أو مدينة...',
    startNav: 'بدء الملاحة',
    stopNav: 'إيقاف الملاحة',
    pauseNav: 'إيقاف مؤقت',
    resumeNav: 'استئناف',
    recalculating: 'جارٍ إعادة حساب المسار...',
    arrived: 'لقد وصلت إلى وجهتك بنجاح!',
    speed: 'السرعة',
    speedUnit: 'كم / س',
    speedLimit: 'الحد الأقصى',
    eta: 'وقت الوصول',
    remainingDistance: 'المسافة المتبقية',
    remainingTime: 'الوقت المتبقي',
    meters: 'متر',
    km: 'كم',
    minutes: 'دقيقة',
    hours: 'ساعة',
    now: 'الآن',
    inMeters: 'بعد',
    turnLeft: 'انعطف يساراً',
    turnRight: 'انعطف يميناً',
    turnSlightLeft: 'اتجه قليلاً لليسار',
    turnSlightRight: 'اتجه قليلاً لليمين',
    turnSharpLeft: 'انعطاف حاد لليسار',
    turnSharpRight: 'انعطاف حاد لليمين',
    keepStraight: 'تابع السير للأمام',
    roundabout: 'ادخل الدوار',
    takeExit: 'اسلك المخرج',
    makeUturn: 'قم بالدوران للخلف',
    onto: 'إلى',
    poiTitle: 'الأماكن ونقاط الاهتمام',
    poiCategories: {
      fuel: 'محطات الوقود',
      restaurant: 'المطاعم',
      supermarket: 'المتاجر والسوبرماركت',
      pharmacy: 'الصيدليات',
      hospital: 'المستشفيات',
      parking: 'مواقف السيارات',
      hotel: 'الفنادق',
      cafe: 'المقاهي',
      atm: 'أجهزة الصراف الآلي',
      charging: 'شحن السيارات الكهربائية (EV)',
    },
    nearbyPoi: 'الأماكن القريبة منك',
    navigateHere: 'الانطلاق إلى هنا',
    distanceAway: 'يبعد',
    offlineMapsTitle: 'الخرائط دون إنترنت',
    offlineDesc: 'تنزيل خرائط المدن والدول للاستخدام الكامل دون الحاجة إلى شبكة الإنترنت',
    downloadMap: 'تنزيل الخريطة',
    downloading: 'جارٍ التنزيل...',
    downloaded: 'تم التنزيل (جاهزة)',
    deleteMap: 'حذف',
    storageUsed: 'المساحة المستخدمة',
    totalSaved: 'إجمالي الخرائط المحفوظة',
    gpsSmootherTitle: 'منقي إشارة GPS الصينية (Anti-Lag)',
    gpsSmootherBadge: 'Kalman Filter Active',
    gpsSmootherDesc: 'فلترة إشارات GPS غير المستقرة وتخمين الحركة اللحظية لحل مشكلة تأخر المؤشر في المسجلات الصينية وESSGOO',
    rawGps: 'GPS الخام (غير مستقر)',
    filteredGps: 'موقع كالمان المحسوب',
    gpsLagFixed: 'تم تصحيح التأخر',
    deadReckoning: 'التخمين اللحظي (Dead Reckoning)',
    signalConfidence: 'دقة الإشارة الحقيقية',
    settingsTitle: 'إعدادات النظام',
    screenPresetTitle: 'شاشة العرض المخصصة',
    screenPresets: {
      car_7: 'شاشة سيارة 7 بوصة',
      car_9: 'شاشة سيارة 9 بوصة',
      car_10: 'شاشة سيارة 10.1 بوصة عريضة',
      phone: 'وضع الهاتف الذكي',
    },
    languageTitle: 'لغة الواجهة والتوجيه الصوتي',
    lowRamModeTitle: 'وضع توفير الذاكرة (1GB RAM)',
    lowRamModeDesc: 'تعطيل الرسوميات الثقيلة وتخفيض استهلاك الذاكرة لمنع تجميد الشاشة في الأجهزة الضعيفة',
    germanStvoTitle: 'وضع الأمان في ألمانيا (StVO § 23)',
    germanStvoDesc: 'تعطيل تنبيهات كاميرات ورادارات السرعة تماماً التزاماً بالقانون المروري الألماني',
    voiceGuidanceTitle: 'التوجيه الصوتي أثناء القيادة',
    voiceGuidanceDesc: 'تنبيهات صوتية فورية بالانعطافات وأسماء الشوارع',
    viewMode3d: 'منظور 3D مائل',
    viewMode2d: 'منظور 2D مسطح',
    viewAndroidSource: 'ملفات كود Android Native (Kotlin)',
    exportProject: 'تصدير كود المشروع الأصلي',
    close: 'إغلاق',
    simulationMode: 'محاكاة القيادة',
    simulateDrive: 'تجربة القيادة على المسار',
    realGpsMode: 'استخدام GPS الفعلي',
  },
  en: {
    appName: 'Achour Navigation',
    tagline: 'Automotive Navigation System for Android Head Units and Smartphones',
    searchPlaceholder: 'Search destination, street, or city...',
    startNav: 'Start Navigation',
    stopNav: 'Stop Navigation',
    pauseNav: 'Pause',
    resumeNav: 'Resume',
    recalculating: 'Recalculating route...',
    arrived: 'You have arrived at your destination!',
    speed: 'Speed',
    speedUnit: 'km/h',
    speedLimit: 'Limit',
    eta: 'ETA',
    remainingDistance: 'Distance',
    remainingTime: 'Remaining',
    meters: 'm',
    km: 'km',
    minutes: 'min',
    hours: 'hr',
    now: 'Now',
    inMeters: 'In',
    turnLeft: 'Turn left',
    turnRight: 'Turn right',
    turnSlightLeft: 'Keep slightly left',
    turnSlightRight: 'Keep slightly right',
    turnSharpLeft: 'Sharp left',
    turnSharpRight: 'Sharp right',
    keepStraight: 'Continue straight',
    roundabout: 'Enter roundabout',
    takeExit: 'Take the exit',
    makeUturn: 'Make a U-turn',
    onto: 'onto',
    poiTitle: 'Points of Interest (POI)',
    poiCategories: {
      fuel: 'Fuel Stations',
      restaurant: 'Restaurants',
      supermarket: 'Supermarkets',
      pharmacy: 'Pharmacies',
      hospital: 'Hospitals',
      parking: 'Parking Lots',
      hotel: 'Hotels',
      cafe: 'Cafes',
      atm: 'ATMs',
      charging: 'EV Charging Stations',
    },
    nearbyPoi: 'Nearby Places',
    navigateHere: 'Drive Here',
    distanceAway: 'away',
    offlineMapsTitle: 'Offline Maps',
    offlineDesc: 'Download country and regional maps for full navigation without data connection',
    downloadMap: 'Download Map',
    downloading: 'Downloading...',
    downloaded: 'Downloaded (Ready)',
    deleteMap: 'Delete',
    storageUsed: 'Storage Used',
    totalSaved: 'Saved Maps',
    gpsSmootherTitle: 'Head Unit GPS Smoother (Anti-Lag)',
    gpsSmootherBadge: 'Kalman Filter Active',
    gpsSmootherDesc: 'Filters noisy GPS fixes and computes dead reckoning to eliminate pointer lag on Chinese head units and ESSGOO',
    rawGps: 'Raw Hardware GPS (Jittery)',
    filteredGps: 'Kalman Filtered Position',
    gpsLagFixed: 'Lag Corrected',
    deadReckoning: 'Dead Reckoning',
    signalConfidence: 'True Signal Confidence',
    settingsTitle: 'System Settings',
    screenPresetTitle: 'Display Screen Preset',
    screenPresets: {
      car_7: '7" Car Screen',
      car_9: '9" Car Screen',
      car_10: '10.1" Widescreen Head Unit',
      phone: 'Smartphone Mode',
    },
    languageTitle: 'Language & Voice Guidance',
    lowRamModeTitle: 'Low RAM Mode (1GB Optimization)',
    lowRamModeDesc: 'Disables heavy 3D rendering to protect low memory car head units against freezes and crashes',
    germanStvoTitle: 'German StVO Compliance (§ 23)',
    germanStvoDesc: 'Strictly suppresses speed trap and radar camera alerts to comply with German traffic regulations',
    voiceGuidanceTitle: 'Spoken Voice Guidance',
    voiceGuidanceDesc: 'Turn warnings with distance and street names',
    viewMode3d: '3D Driving View',
    viewMode2d: '2D North-Up View',
    viewAndroidSource: 'Android Native Code (Kotlin)',
    exportProject: 'Inspect Android Source',
    close: 'Close',
    simulationMode: 'Drive Simulation',
    simulateDrive: 'Simulate Driving Route',
    realGpsMode: 'Use Live GPS',
  },
  de: {
    appName: 'Achour Navigation',
    tagline: 'Integriertes Navigationssystem für Android-Autoradios und Smartphones',
    searchPlaceholder: 'Ziel, Straße oder Stadt suchen...',
    startNav: 'Navigation starten',
    stopNav: 'Beenden',
    pauseNav: 'Pause',
    resumeNav: 'Fortsetzen',
    recalculating: 'Route wird neu berechnet...',
    arrived: 'Sie haben Ihr Ziel erreicht!',
    speed: 'Tempo',
    speedUnit: 'km/h',
    speedLimit: 'Limit',
    eta: 'Ankunft',
    remainingDistance: 'Reststrecke',
    remainingTime: 'Restzeit',
    meters: 'm',
    km: 'km',
    minutes: 'Min.',
    hours: 'Std.',
    now: 'Jetzt',
    inMeters: 'In',
    turnLeft: 'links abbiegen',
    turnRight: 'rechts abbiegen',
    turnSlightLeft: 'halb links halten',
    turnSlightRight: 'halb rechts halten',
    turnSharpLeft: 'scharf links abbiegen',
    turnSharpRight: 'scharf rechts abbiegen',
    keepStraight: 'geradeaus weiterfahren',
    roundabout: 'in den Kreisverkehr einfahren',
    takeExit: 'die Ausfahrt nehmen',
    makeUturn: 'bitte wenden',
    onto: 'auf',
    poiTitle: 'Sonderziele (POI)',
    poiCategories: {
      fuel: 'Tankstellen',
      restaurant: 'Restaurants',
      supermarket: 'Supermärkte',
      pharmacy: 'Apotheken',
      hospital: 'Krankenhäuser',
      parking: 'Parkplätze',
      hotel: 'Hotels',
      cafe: 'Cafés',
      atm: 'Geldautomaten',
      charging: 'E-Ladestationen (EV)',
    },
    nearbyPoi: 'Orte in der Nähe',
    navigateHere: 'Hierhin navigieren',
    distanceAway: 'entfernt',
    offlineMapsTitle: 'Offline-Karten',
    offlineDesc: 'Länder- und Regionalkarten für uneingeschränkte Offline-Nutzung herunterladen',
    downloadMap: 'Karte herunterladen',
    downloading: 'Wird geladen...',
    downloaded: 'Heruntergeladen (Bereit)',
    deleteMap: 'Löschen',
    storageUsed: 'Belegter Speicher',
    totalSaved: 'Gespeicherte Karten',
    gpsSmootherTitle: 'GPS-Glättungsfilter (Anti-Verzögerung)',
    gpsSmootherBadge: 'Kalman-Filter aktiv',
    gpsSmootherDesc: 'Filtert schwankende GPS-Messungen und Koppelnavigation gegen Zeigerverzögerung auf China-Head-Units',
    rawGps: 'Rohes Hardware-GPS (Instabil)',
    filteredGps: 'Gefilterte Kalman-Position',
    gpsLagFixed: 'Latenz korrigiert',
    deadReckoning: 'Koppelnavigation (Dead Reckoning)',
    signalConfidence: 'Echtes Signalvertrauen',
    settingsTitle: 'System-Einstellungen',
    screenPresetTitle: 'Display-Format',
    screenPresets: {
      car_7: '7" Autoradio-Display',
      car_9: '9" Autoradio-Display',
      car_10: '10.1" Breitbild-Display',
      phone: 'Smartphone-Modus',
    },
    languageTitle: 'Sprache & Sprachführung',
    lowRamModeTitle: 'Niedriger RAM-Modus (1GB Optimierung)',
    lowRamModeDesc: 'Deaktiviert 3D-Last und Kachelspeicher, um Abstürze auf speicherarmen Autoradios zu verhindern',
    germanStvoTitle: 'StVO-Konformität Deutschland (§ 23)',
    germanStvoDesc: 'Unterdrückt Radar- und Blitzermeldungen strikt gemäß deutscher Straßenverkehrsordnung',
    voiceGuidanceTitle: 'Akustische Zielführung',
    voiceGuidanceDesc: 'Sprachhinweise mit Entfernungs- und Straßennamen',
    viewMode3d: '3D-Fahransicht',
    viewMode2d: '2D-Nordansicht',
    viewAndroidSource: 'Android-Native-Quellcode (Kotlin)',
    exportProject: 'Android-Quellcode ansehen',
    close: 'Schließen',
    simulationMode: 'Fahrsimulation',
    simulateDrive: 'Fahrt auf Route simulieren',
    realGpsMode: 'Live-GPS verwenden',
  },
  tr: {
    appName: 'Achour Navigation',
    tagline: 'Android Araç Multimedya ve Akıllı Telefonlar İçin Entegre Navigasyon',
    searchPlaceholder: 'Hedef, sokak veya şehir ara...',
    startNav: 'Navigasyonu Başlat',
    stopNav: 'Durdur',
    pauseNav: 'Duraklat',
    resumeNav: 'Devam Et',
    recalculating: 'Rota yeniden hesaplanıyor...',
    arrived: 'Hedefinize başarıyla ulaştınız!',
    speed: 'Hız',
    speedUnit: 'km/s',
    speedLimit: 'Hız Sınırı',
    eta: 'Varış',
    remainingDistance: 'Kalan Mesafe',
    remainingTime: 'Kalan Süre',
    meters: 'm',
    km: 'km',
    minutes: 'dk',
    hours: 'saat',
    now: 'Şimdi',
    inMeters: 'Sonra',
    turnLeft: 'sola dönün',
    turnRight: 'sağa dönün',
    turnSlightLeft: 'hafif sola yönelin',
    turnSlightRight: 'hafif sağa yönelin',
    turnSharpLeft: 'keskin sola dönün',
    turnSharpRight: 'keskin sağa dönün',
    keepStraight: 'düz devam edin',
    roundabout: 'dönel kavşağa girin',
    takeExit: 'çıkışı kullanın',
    makeUturn: 'U dönüşü yapın',
    onto: 'yönüne',
    poiTitle: 'İlgi Noktaları (POI)',
    poiCategories: {
      fuel: 'Benzin İstasyonları',
      restaurant: 'Restoranlar',
      supermarket: 'Süpermarketler',
      pharmacy: 'Eczaneler',
      hospital: 'Hastaneler',
      parking: 'Otoparklar',
      hotel: 'Oteller',
      cafe: 'Kafeler',
      atm: 'ATM\'ler',
      charging: 'Elektrikli Araç Şarj İstasyonları (EV)',
    },
    nearbyPoi: 'Yakındaki Yerler',
    navigateHere: 'Buraya Sür',
    distanceAway: 'uzaklıkta',
    offlineMapsTitle: 'Çevrimdışı Haritalar',
    offlineDesc: 'İnternet bağlantısı olmadan eksiksiz navigasyon için bölge haritalarını indirin',
    downloadMap: 'Haritayı İndir',
    downloading: 'İndiriliyor...',
    downloaded: 'İndirildi (Kullanıma Hazır)',
    deleteMap: 'Sil',
    storageUsed: 'Kullanılan Alan',
    totalSaved: 'Kayıtlı Haritalar',
    gpsSmootherTitle: 'GPS Yumuşatma Filtresi (Gecikme Önleyici)',
    gpsSmootherBadge: 'Kalman Filtresi Aktif',
    gpsSmootherDesc: 'Çin Android multimedya cihazlarında araç imlecinin gecikmesini ve titremesini engeller',
    rawGps: 'Ham Donanım GPS (Dalgalı)',
    filteredGps: 'Kalman Filtreli Konum',
    gpsLagFixed: 'Gecikme Düzeltildi',
    deadReckoning: 'Anlık Tahmin (Dead Reckoning)',
    signalConfidence: 'Gerçek GPS Güveni',
    settingsTitle: 'Sistem Ayarları',
    screenPresetTitle: 'Ekran Formatı',
    screenPresets: {
      car_7: '7" Araç Ekranı',
      car_9: '9" Araç Ekranı',
      car_10: '10.1" Geniş Araç Ekranı',
      phone: 'Akıllı Telefon Modu',
    },
    languageTitle: 'Dil ve Sesli Yönlendirme',
    lowRamModeTitle: 'Düşük RAM Modu (1GB Optimizasyonu)',
    lowRamModeDesc: 'Düşük bellekli multimedya teyplerinde donma ve çökmeyi önlemek için grafik yükünü hafifletir',
    germanStvoTitle: 'Almanya Trafik Güvenliği (StVO § 23)',
    germanStvoDesc: 'Almanya trafik yasalarına tam uyum: Radar ve hız kamerası bildirimleri devre dışıdır',
    voiceGuidanceTitle: 'Sesli Sürüş Yönlendirmesi',
    voiceGuidanceDesc: 'Mesafe ve sokak adlarıyla anlık Türkçe sesli uyarılar',
    viewMode3d: '3D Sürüş Açısı',
    viewMode2d: '2D Kuzey Yukarı',
    viewAndroidSource: 'Android Native Kaynak Kodları (Kotlin)',
    exportProject: 'Android Projesini İncele',
    close: 'Kapat',
    simulationMode: 'Sürüş Simülasyonu',
    simulateDrive: 'Rotada Sürüşü Başlat',
    realGpsMode: 'Canlı GPS Kullan',
  },
};
