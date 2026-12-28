package com.achour.navigation.ui

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import com.achour.navigation.AchourBootstrap
import com.achour.navigation.AchourVoiceHelper
import com.achour.navigation.cars.AchourCarModels
import net.osmand.plus.OsmandApplication
import net.osmand.plus.R
import net.osmand.plus.helpers.SupportedLocale
import net.osmand.plus.profiles.LocationIcon
import net.osmand.plus.render.RendererRegistry
import net.osmand.plus.settings.backend.ApplicationMode
import net.osmand.plus.settings.backend.OsmandSettings
import net.osmand.plus.settings.enums.DayNightMode
import net.osmand.shared.settings.enums.MetricsConstants
import net.osmand.shared.settings.enums.SpeedConstants
import java.util.Locale
import kotlin.math.roundToInt

internal enum class AchourSettingsSection {
    HUB,
    LANGUAGE,
    MAP_APPEARANCE,
    CAR_MARKER,
    NAVIGATION,
    UI_CUSTOMIZATION,
    STORAGE,
    ABOUT
}

/**
 * Organized 9-section Achour Navigation Settings Hub.
 * Every control maps directly to a real OsmAnd r5.5 setting or Achour local preference.
 * Reuses existing Phase 3/4/5 activities and helpers without duplicating or rebuilding them.
 */
class AchourSettingsActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_INITIAL_SECTION = "achour_initial_section"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as OsmandApplication
        val initialSection = runCatching {
            val raw = intent.getStringExtra(EXTRA_INITIAL_SECTION)
            if (raw.isNullOrBlank()) AchourSettingsSection.HUB else AchourSettingsSection.valueOf(raw)
        }.getOrDefault(AchourSettingsSection.HUB)

        setContent {
            var uiRevision by remember { mutableIntStateOf(0) }
            val activeLang = remember(uiRevision) {
                val pref = app.settings.PREFERRED_LOCALE.get()
                AchourVoiceHelper.normalizeLang(if (pref.isNullOrBlank()) "de" else pref)
            }
            val systemDark = isSystemInDarkTheme()
            val colors = remember(uiRevision, systemDark) {
                AchourPreferences.resolveColors(this, systemDark)
            }
            val textScale = remember(uiRevision) {
                AchourPreferences.getUiTextScale(this)
            }
            val layoutDir = if (activeLang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr

            CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                MaterialTheme(
                    colorScheme = if (colors.isDark) darkColorScheme(
                        primary = colors.primary,
                        background = colors.background,
                        surface = colors.surface
                    ) else lightColorScheme(
                        primary = colors.primary,
                        background = colors.background,
                        surface = colors.surface
                    )
                ) {
                    AchourSettingsRoot(
                        app = app,
                        lang = activeLang,
                        colors = colors,
                        textScale = textScale,
                        initialSection = initialSection,
                        onUiChanged = { uiRevision += 1 },
                        onApplyLanguage = { code ->
                            applyLanguageWithoutDownloadingVoices(app, code)
                            uiRevision += 1
                        },
                        onOpenOfflineMaps = {
                            startActivity(Intent(this, AchourOfflineMapsActivity::class.java))
                        },
                        onOpenSatellite = {
                            startActivity(Intent(this, AchourSatelliteManagerActivity::class.java))
                        },
                        onOpenVoiceSettings = {
                            val intent = Intent(this, AchourVoiceSettingsActivity::class.java)
                            intent.putExtra("lang", activeLang)
                            startActivity(intent)
                        },
                        onOpenCarGarage = {
                            startActivity(Intent(this, AchourCarGarageActivity::class.java))
                        },
                        onExit = { finish() }
                    )
                }
            }
        }
    }

    private fun applyLanguageWithoutDownloadingVoices(app: OsmandApplication, localeCode: String) {
        val onboarding = getSharedPreferences(AchourBootstrap.ONBOARDING_PREFS_NAME, Context.MODE_PRIVATE)
        onboarding.edit()
            .putBoolean(AchourBootstrap.KEY_LANGUAGE_SELECTED, true)
            .putString("selected_locale", localeCode)
            .apply()
        app.settings.PREFERRED_LOCALE.set(localeCode)
        val parsed = SupportedLocale.parseLocale(localeCode)
        if (parsed != null) {
            Locale.setDefault(parsed)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.create(parsed))
            }
        }
        runCatching { app.localeHelper.checkPreferredLocale() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AchourSettingsRoot(
    app: OsmandApplication,
    lang: String,
    colors: AchourUiColors,
    textScale: Float,
    initialSection: AchourSettingsSection,
    onUiChanged: () -> Unit,
    onApplyLanguage: (String) -> Unit,
    onOpenOfflineMaps: () -> Unit,
    onOpenSatellite: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onOpenCarGarage: () -> Unit,
    onExit: () -> Unit
) {
    var section by remember { mutableStateOf(initialSection) }
    val config = LocalConfiguration.current
    val isLandscapeCompact = config.orientation == Configuration.ORIENTATION_LANDSCAPE || config.screenHeightDp < 540
    val settings = app.settings

    val sectionTitle = when (section) {
        AchourSettingsSection.HUB -> t(lang, "إعدادات Achour", "Achour-Einstellungen", "Achour Ayarları", "Achour Settings")
        AchourSettingsSection.LANGUAGE -> t(lang, "اللغة والمنطقة", "Sprache & Region", "Dil ve Bölge", "Language & Region")
        AchourSettingsSection.MAP_APPEARANCE -> t(lang, "مظهر الخريطة", "Kartendarstellung", "Harita Görünümü", "Map Appearance")
        AchourSettingsSection.CAR_MARKER -> t(lang, "مؤشر السيارة", "Fahrzeugsymbol", "Araç İşaretçisi", "Vehicle Marker")
        AchourSettingsSection.NAVIGATION -> t(lang, "إعدادات الملاحة", "Navigationseinstellungen", "Navigasyon Ayarları", "Navigation Settings")
        AchourSettingsSection.UI_CUSTOMIZATION -> t(lang, "تخصيص الواجهة", "Oberfläche anpassen", "Arayüz Özelleştirme", "UI Customization")
        AchourSettingsSection.STORAGE -> t(lang, "النظام والتخزين", "System & Speicher", "Sistem ve Depolama", "System & Storage")
        AchourSettingsSection.ABOUT -> t(lang, "حول التطبيق", "Über die App", "Uygulama Hakkında", "About")
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.deepHeader,
                    titleContentColor = colors.text
                ),
                navigationIcon = {
                    IconButton(onClick = {
                        if (section == AchourSettingsSection.HUB) onExit()
                        else section = AchourSettingsSection.HUB
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = colors.text)
                    }
                },
                title = {
                    Text(
                        text = sectionTitle,
                        fontSize = (17f * textScale).sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = if (isLandscapeCompact) 720.dp else 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (section) {
                    AchourSettingsSection.HUB -> {
                        val activeMode = settings.applicationMode ?: ApplicationMode.CAR
                        val activeCar = AchourCarModels.byId(AchourCarModels.getSelectedModelId(app))
                        val voiceProvider = settings.VOICE_PROVIDER.getModeValue(activeMode).orEmpty()
                        val storage = remember { AchourPreferences.computeStorageSummary(app) }

                        HubRow(Icons.Default.Language, colors.accent,
                            t(lang, "اللغة والمنطقة", "Sprache & Region", "Dil ve Bölge", "Language & Region"),
                            when (lang) { "ar" -> "العربية (RTL)"; "de" -> "Deutsch"; "tr" -> "Türkçe"; else -> "English" },
                            colors, textScale) { section = AchourSettingsSection.LANGUAGE }

                        HubRow(Icons.Default.Map, colors.accent,
                            t(lang, "مظهر الخريطة", "Kartendarstellung", "Harita Görünümü", "Map Appearance"),
                            t(lang, "2D/3D، الميل، الليل/النهار، التفاصيل", "2D/3D, Neigung, Tag/Nacht, Details", "2D/3D, eğim, gece/gündüz, detaylar", "2D/3D, tilt, day/night, details"),
                            colors, textScale) { section = AchourSettingsSection.MAP_APPEARANCE }

                        HubRow(Icons.Default.DirectionsCar, colors.accent,
                            t(lang, "مؤشر السيارة", "Fahrzeugsymbol", "Araç İşaretçisi", "Vehicle Marker"),
                            AchourCarModels.getActiveVehicleLabel(app),
                            colors, textScale) { section = AchourSettingsSection.CAR_MARKER }

                        HubRow(Icons.Default.Navigation, colors.success,
                            t(lang, "إعدادات الملاحة", "Navigationseinstellungen", "Navigasyon Ayarları", "Navigation Settings"),
                            AchourRoutePlanner.modeLabel(activeMode, lang),
                            colors, textScale) { section = AchourSettingsSection.NAVIGATION }

                        HubRow(Icons.Default.CloudDownload, colors.accent,
                            t(lang, "الخرائط دون إنترنت", "Offline-Karten", "Çevrimdışı Haritalar", "Offline Maps"),
                            AchourPreferences.formatBytes(storage.mapsBytes + storage.roadsBytes),
                            colors, textScale) { onOpenOfflineMaps() }

                        HubRow(Icons.Default.RecordVoiceOver, colors.success,
                            t(lang, "الصوت والمساعد الصوتي", "Stimmen & Sprachassistent", "Sesler ve Sesli Asistan", "Voices & Voice Assistant"),
                            if (voiceProvider.isNotBlank()) voiceProvider else t(lang, "فتح مكتبة الأصوات الحالية", "Stimmenbibliothek öffnen", "Ses kütüphanesini aç", "Open existing voice library"),
                            colors, textScale) { onOpenVoiceSettings() }

                        HubRow(Icons.Default.Palette, colors.warning,
                            t(lang, "تخصيص الواجهة", "Oberfläche anpassen", "Arayüz Özelleştirme", "UI Customization"),
                            t(lang, "فاتح/داكن، الألوان، حجم النص، عناصر الشاشة", "Hell/Dunkel, Farben, Schrift, HUD", "Açık/Koyu, renk, yazı, ekran öğeleri", "Light/Dark, colors, text size, HUD"),
                            colors, textScale) { section = AchourSettingsSection.UI_CUSTOMIZATION }

                        HubRow(Icons.Default.Storage, colors.muted,
                            t(lang, "النظام والتخزين", "System & Speicher", "Sistem ve Depolama", "System & Storage"),
                            "${AchourPreferences.formatBytes(storage.totalUsedBytes)} / ${AchourPreferences.formatBytes(storage.freeBytes)}",
                            colors, textScale) { section = AchourSettingsSection.STORAGE }

                        HubRow(Icons.Default.Info, colors.muted,
                            t(lang, "حول التطبيق والتراخيص", "Über die App & Lizenzen", "Hakkında ve Lisanslar", "About & Licenses"),
                            "Achour Navigation",
                            colors, textScale) { section = AchourSettingsSection.ABOUT }
                    }

                    AchourSettingsSection.LANGUAGE -> {
                        SectionLabel(t(lang, "لغة التطبيق (دون تنزيل أصوات تلقائياً)", "App-Sprache (kein automatischer Stimmendownload)", "Uygulama Dili (otomatik ses indirme yok)", "App Language (no auto voice download)"), colors)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("de" to "Deutsch", "ar" to "العربية", "tr" to "Türkçe", "en" to "EN").forEach { (code, label) ->
                                ChoiceChip(
                                    label = label,
                                    selected = lang == code,
                                    colors = colors,
                                    modifier = Modifier.weight(1f),
                                    onClick = { if (lang != code) onApplyLanguage(code) }
                                )
                            }
                        }

                        var metrics by remember { mutableStateOf(settings.METRIC_SYSTEM.get() ?: MetricsConstants.KILOMETERS_AND_METERS) }
                        var speedUnit by remember { mutableStateOf(settings.SPEED_SYSTEM.get() ?: SpeedConstants.KILOMETERS_PER_HOUR) }

                        HorizontalDivider(color = colors.border)
                        SectionLabel(t(lang, "وحدات المسافة", "Entfernungseinheiten", "Mesafe Birimleri", "Distance Units"), colors)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceChip("km / m", metrics == MetricsConstants.KILOMETERS_AND_METERS, colors, Modifier.weight(1f)) {
                                metrics = MetricsConstants.KILOMETERS_AND_METERS
                                settings.METRIC_SYSTEM.set(metrics)
                            }
                            ChoiceChip("mi / ft", metrics == MetricsConstants.MILES_AND_FEET, colors, Modifier.weight(1f)) {
                                metrics = MetricsConstants.MILES_AND_FEET
                                settings.METRIC_SYSTEM.set(metrics)
                            }
                            ChoiceChip("mi / yd", metrics == MetricsConstants.MILES_AND_YARDS, colors, Modifier.weight(1f)) {
                                metrics = MetricsConstants.MILES_AND_YARDS
                                settings.METRIC_SYSTEM.set(metrics)
                            }
                        }

                        SectionLabel(t(lang, "وحدات السرعة", "Geschwindigkeitseinheiten", "Hız Birimleri", "Speed Units"), colors)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceChip("km/h", speedUnit == SpeedConstants.KILOMETERS_PER_HOUR, colors, Modifier.weight(1f)) {
                                speedUnit = SpeedConstants.KILOMETERS_PER_HOUR
                                settings.SPEED_SYSTEM.set(speedUnit)
                            }
                            ChoiceChip("mph", speedUnit == SpeedConstants.MILES_PER_HOUR, colors, Modifier.weight(1f)) {
                                speedUnit = SpeedConstants.MILES_PER_HOUR
                                settings.SPEED_SYSTEM.set(speedUnit)
                            }
                            ChoiceChip("m/s", speedUnit == SpeedConstants.METERS_PER_SECOND, colors, Modifier.weight(1f)) {
                                speedUnit = SpeedConstants.METERS_PER_SECOND
                                settings.SPEED_SYSTEM.set(speedUnit)
                            }
                        }

                        InfoNote(
                            t(lang,
                                "الألمانية هي اللغة الافتراضية عند أول تشغيل. لا يُعاد فتح شاشة اختيار اللغة عند التشغيل، ويُفعّل اتجاه RTL تلقائياً للعربية.",
                                "Deutsch ist die Standardsprache beim ersten Start. Die Sprachauswahl erscheint nicht erneut. Arabisch nutzt automatisch RTL.",
                                "İlk açılışta varsayılan dil Almanca'dır. Seçim kaydedilir ve Arapça için RTL etkinleşir.",
                                "German is the default language on first launch. Saved locally; Arabic enables RTL automatically."),
                            colors
                        )
                    }

                    AchourSettingsSection.MAP_APPEARANCE -> {
                        val mode = settings.applicationMode ?: ApplicationMode.CAR
                        var enable3d by remember { mutableStateOf(settings.ENABLE_3D_MAPS.getModeValue(mode)) }
                        var buildings3d by remember { mutableStateOf(settings.ENABLE_3D_MAP_OBJECTS.getModeValue(mode)) }
                        var buildingDist by remember { mutableIntStateOf(settings.BUILDINGS_3D_VIEW_DISTANCE.getModeValue(mode)) }
                        var tiltAngle by remember { mutableFloatStateOf(settings.getLastKnownMapElevation(mode).coerceIn(20f, 90f)) }
                        var rotateMode by remember { mutableIntStateOf(settings.ROTATE_MAP.getModeValue(mode)) }
                        var dayNight by remember { mutableStateOf(settings.DAYNIGHT_MODE.getModeValue(mode) ?: DayNightMode.AUTO) }
                        var textScaleMap by remember { mutableFloatStateOf(settings.TEXT_SCALE.getModeValue(mode).coerceIn(0.75f, 1.5f)) }
                        var density by remember { mutableFloatStateOf(settings.MAP_DENSITY.getModeValue(mode).coerceIn(0.75f, 1.5f)) }
                        var selectedRenderer by remember { mutableStateOf(settings.RENDERER.getModeValue(mode) ?: RendererRegistry.DEFAULT_RENDER) }

                        val availableRenderers = remember {
                            val reg = app.rendererRegistry
                            (reg.internalRenderers.keys + reg.externalRenderers.keys).distinct().sorted()
                        }

                        SwitchRow(t(lang, "العرض ثلاثي الأبعاد (3D)", "3D-Kartenansicht", "3D Harita Görünümü", "3D Map View"),
                            t(lang, "يتطلب نسخة OpenGL من المحرك", "Erfordert OpenGL-Engine", "OpenGL motoru gerektirir", "Requires OpenGL renderer"),
                            enable3d, colors) { enabled ->
                            enable3d = enabled
                            settings.ENABLE_3D_MAPS.setModeValue(mode, enabled)
                            if (!enabled) {
                                tiltAngle = 90f
                                settings.setLastKnownMapElevation(mode, 90f)
                                app.osmandMap?.mapView?.setElevationAngle(90f)
                            } else if (tiltAngle >= 85f) {
                                tiltAngle = 40f
                                settings.setLastKnownMapElevation(mode, 40f)
                                app.osmandMap?.mapView?.setElevationAngle(40f)
                            }
                            app.osmandMap?.refreshMap(false)
                        }

                        SliderRow(
                            title = t(lang, "زاوية ميل الخريطة", "Kartenneigung", "Harita Eğimi", "Map Tilt Angle"),
                            valueLabel = if (tiltAngle >= 85f) "2D (90°)" else "${tiltAngle.roundToInt()}°",
                            value = tiltAngle,
                            range = 20f..90f,
                            colors = colors,
                            onValueChange = { tiltAngle = it },
                            onFinish = {
                                settings.setLastKnownMapElevation(mode, tiltAngle)
                                app.osmandMap?.mapView?.setElevationAngle(tiltAngle)
                                app.osmandMap?.refreshMap(false)
                            }
                        )

                        SectionLabel(t(lang, "دوران الخريطة", "Kartenausrichtung", "Harita Döndürme", "Map Rotation"), colors)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ChoiceChip(t(lang, "الشمال للأعلى", "Nord oben", "Kuzey yukarı", "North up"), rotateMode == OsmandSettings.ROTATE_MAP_NONE, colors, Modifier.weight(1f)) {
                                rotateMode = OsmandSettings.ROTATE_MAP_NONE
                                settings.ROTATE_MAP.setModeValue(mode, rotateMode)
                                app.osmandMap?.refreshMap(false)
                            }
                            ChoiceChip(t(lang, "مع الحركة", "Fahrtrichtung", "Hareket yönü", "Movement"), rotateMode == OsmandSettings.ROTATE_MAP_BEARING, colors, Modifier.weight(1f)) {
                                rotateMode = OsmandSettings.ROTATE_MAP_BEARING
                                settings.ROTATE_MAP.setModeValue(mode, rotateMode)
                                app.osmandMap?.refreshMap(false)
                            }
                            ChoiceChip(t(lang, "البوصلة", "Kompass", "Pusula", "Compass"), rotateMode == OsmandSettings.ROTATE_MAP_COMPASS, colors, Modifier.weight(1f)) {
                                rotateMode = OsmandSettings.ROTATE_MAP_COMPASS
                                settings.ROTATE_MAP.setModeValue(mode, rotateMode)
                                app.osmandMap?.refreshMap(false)
                            }
                        }

                        SwitchRow(t(lang, "المباني ثلاثية الأبعاد", "3D-Gebäude", "3D Binalar", "3D Buildings"),
                            t(lang, "تظهر عندما تحتوي خريطة المنطقة على بيانات ارتفاع", "Wenn Kartendaten vorhanden", "Harita verisi varsa görünür", "Shown when map data supports it"),
                            buildings3d, colors) { enabled ->
                            buildings3d = enabled
                            settings.ENABLE_3D_MAP_OBJECTS.setModeValue(mode, enabled)
                            app.osmandMap?.refreshMap(true)
                        }

                        if (buildings3d) {
                            SliderRow(
                                title = t(lang, "مدى عرض المباني 3D", "3D-Gebäudesichtweite", "3D Bina Mesafesi", "3D Buildings Distance"),
                                valueLabel = "$buildingDist",
                                value = buildingDist.toFloat(),
                                range = 1f..5f,
                                colors = colors,
                                onValueChange = { buildingDist = it.roundToInt() },
                                onFinish = {
                                    settings.BUILDINGS_3D_VIEW_DISTANCE.setModeValue(mode, buildingDist)
                                    app.osmandMap?.refreshMap(false)
                                }
                            )
                        }

                        SectionLabel(t(lang, "نمط الإضاءة (النهار / الليل)", "Kartenmodus (Tag / Nacht)", "Harita Modu (Gündüz / Gece)", "Map Lighting Mode"), colors)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ChoiceChip(t(lang, "نهاري", "Tag", "Gündüz", "Day"), dayNight == DayNightMode.DAY, colors, Modifier.weight(1f)) {
                                dayNight = DayNightMode.DAY
                                settings.DAYNIGHT_MODE.setModeValue(mode, dayNight)
                                app.osmandMap?.refreshMap(true)
                            }
                            ChoiceChip(t(lang, "ليلي", "Nacht", "Gece", "Night"), dayNight == DayNightMode.NIGHT, colors, Modifier.weight(1f)) {
                                dayNight = DayNightMode.NIGHT
                                settings.DAYNIGHT_MODE.setModeValue(mode, dayNight)
                                app.osmandMap?.refreshMap(true)
                            }
                            ChoiceChip(t(lang, "تلقائي", "Auto", "Otomatik", "Auto"), dayNight == DayNightMode.AUTO, colors, Modifier.weight(1f)) {
                                dayNight = DayNightMode.AUTO
                                settings.DAYNIGHT_MODE.setModeValue(mode, dayNight)
                                app.osmandMap?.refreshMap(true)
                            }
                        }

                        SliderRow(
                            title = t(lang, "حجم الخطوط والتفاصيل", "Text- & Symbolgröße", "Metin ve Sembol Boyutu", "Map Text & Marker Scale"),
                            valueLabel = String.format(Locale.US, "%.2fx", textScaleMap),
                            value = textScaleMap,
                            range = 0.75f..1.5f,
                            colors = colors,
                            onValueChange = { textScaleMap = it },
                            onFinish = {
                                settings.TEXT_SCALE.setModeValue(mode, textScaleMap)
                                app.osmandMap?.refreshMap(true)
                            }
                        )

                        SliderRow(
                            title = t(lang, "كثافة تفاصيل الخريطة", "Kartendichte", "Harita Yoğunluğu", "Map Density"),
                            valueLabel = String.format(Locale.US, "%.2fx", density),
                            value = density,
                            range = 0.75f..1.5f,
                            colors = colors,
                            onValueChange = { density = it },
                            onFinish = {
                                settings.MAP_DENSITY.setModeValue(mode, density)
                                app.osmandMap?.refreshMap(true)
                            }
                        )

                        if (availableRenderers.isNotEmpty()) {
                            SectionLabel(t(lang, "أسلوب رسم الخريطة", "Kartenstil", "Harita Stili", "Map Style"), colors)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                availableRenderers.forEach { key ->
                                    val label = runCatching {
                                        RendererRegistry.getTranslatedRendererName(app, key)
                                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: key
                                    ChoiceChip(label, selectedRenderer == key, colors) {
                                        selectedRenderer = key
                                        settings.RENDERER.setModeValue(mode, key)
                                        val rules = app.rendererRegistry.getRenderer(key)
                                        if (rules != null) {
                                            app.rendererRegistry.setCurrentSelectedRender(rules)
                                        }
                                        app.osmandMap?.refreshMap(true)
                                    }
                                }
                            }
                        }

                        HubRow(Icons.Default.SatelliteAlt, colors.accent,
                            t(lang, "صور الأقمار الصناعية", "Satellitenbilder", "Uydu Görüntüleri", "Satellite Imagery"),
                            t(lang, "إدارة الطبقات الفضائية الموجودة", "Vorhandenen Manager öffnen", "Mevcut yöneticiyi aç", "Open existing manager"),
                            colors, textScale) { onOpenSatellite() }
                    }

                    AchourSettingsSection.CAR_MARKER -> {
                        val mode = settings.applicationMode ?: ApplicationMode.CAR
                        val activeCarLabel = AchourCarModels.getActiveVehicleLabel(app)
                        val customCount = remember { AchourCarModels.listCustomModels(app).size }
                        var navIcon by remember { mutableStateOf(settings.NAVIGATION_ICON.getModeValue(mode) ?: LocationIcon.MOVEMENT_DEFAULT.name) }
                        var textScaleMap by remember { mutableFloatStateOf(settings.TEXT_SCALE.getModeValue(mode).coerceIn(0.75f, 1.5f)) }
                        var selectedColorHex by remember { mutableStateOf(settings.CUSTOM_ICON_COLOR.getModeValue(mode)) }
                        var smoothMove by remember { mutableStateOf(settings.ANIMATE_MY_LOCATION.get()) }

                        HubRow(Icons.Default.DirectionsCar, colors.accent,
                            t(lang,
                                "مرآب السيارات ثلاثية الأبعاد (${AchourCarModels.ALL_MODELS.size} موديل${if (customCount > 0) " + $customCount" else ""})",
                                "3D-Fahrzeuggarage (${AchourCarModels.ALL_MODELS.size} Modelle${if (customCount > 0) " + $customCount" else ""})",
                                "3D Araç Garajı (${AchourCarModels.ALL_MODELS.size} Model${if (customCount > 0) " + $customCount" else ""})",
                                "3D Vehicle Garage (${AchourCarModels.ALL_MODELS.size} Models${if (customCount > 0) " + $customCount" else ""})"),
                            "$activeCarLabel · ${t(lang, "معاينة 3D واستيراد OBJ", "3D-Vorschau & OBJ-Import", "3D önizleme ve OBJ içe aktarma", "3D preview & OBJ import")}",
                            colors, textScale) { onOpenCarGarage() }

                        SwitchRow(
                            t(lang, "حركة ودوران سلس على الخريطة", "Flüssige Bewegung & Drehung", "Akıcı hareket ve dönüş", "Smooth movement & rotation"),
                            null,
                            smoothMove,
                            colors
                        ) {
                            smoothMove = it
                            settings.ANIMATE_MY_LOCATION.set(it)
                        }

                        SectionLabel(t(lang, "مؤشرات الملاحة", "Navigationssymbole", "Navigasyon İşaretçileri", "Navigation Markers"), colors)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                LocationIcon.MOVEMENT_DEFAULT.name to t(lang, "سهم الحركة", "Pfeil", "Ok", "Arrow"),
                                LocationIcon.MOVEMENT_CAR.name to t(lang, "سيارة متحركة", "Auto (Fahrt)", "Araç (Hareket)", "Moving Car"),
                                LocationIcon.STATIC_CAR.name to t(lang, "سيارة ثابتة", "Auto (Stand)", "Araç (Sabit)", "Static Car"),
                                LocationIcon.STATIC_DEFAULT.name to t(lang, "دائرة الموقع", "Punkt", "Nokta", "Location Dot")
                            ).forEach { (key, label) ->
                                ChoiceChip(label, navIcon == key, colors) {
                                    navIcon = key
                                    settings.NAVIGATION_ICON.setModeValue(mode, key)
                                    settings.LOCATION_ICON.setModeValue(mode, key)
                                    app.osmandMap?.refreshMap(false)
                                }
                            }
                        }

                        SectionLabel(t(lang, "لون مؤشر الموقع (للأيقونات ثنائية الأبعاد)", "Symbolfarbe (2D-Symbole)", "İşaretçi Rengi (2D)", "Marker Color (2D Icons)"), colors)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf<Pair<Int?, Color>>(
                                null to Color(0xFF0B4DA2),
                                android.graphics.Color.rgb(3, 132, 199) to Color(0xFF0384C7),
                                android.graphics.Color.rgb(16, 138, 92) to Color(0xFF108A5C),
                                android.graphics.Color.rgb(198, 32, 46) to Color(0xFFC6202E),
                                android.graphics.Color.rgb(217, 119, 6) to Color(0xFFD97706),
                                android.graphics.Color.rgb(124, 58, 237) to Color(0xFF7C3AED)
                            ).forEach { (argb, swatch) ->
                                val isSelected = if (argb == null) selectedColorHex.isNullOrBlank() else {
                                    runCatching { mode.customIconColor == argb }.getOrDefault(false)
                                }
                                Surface(
                                    onClick = {
                                        mode.updateCustomIconColor(argb)
                                        selectedColorHex = settings.CUSTOM_ICON_COLOR.getModeValue(mode)
                                        app.osmandMap?.refreshMap(false)
                                    },
                                    color = swatch,
                                    shape = CircleShape,
                                    border = BorderStroke(if (isSelected) 3.dp else 1.dp, if (isSelected) colors.text else colors.border),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    if (isSelected) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }

                        SliderRow(
                            title = t(lang, "حجم المؤشر ونصوص الخريطة", "Symbol- & Textgröße", "İşaretçi ve Yazı Boyutu", "Marker & Label Size"),
                            valueLabel = String.format(Locale.US, "%.2fx", textScaleMap),
                            value = textScaleMap,
                            range = 0.75f..1.5f,
                            colors = colors,
                            onValueChange = { textScaleMap = it },
                            onFinish = {
                                settings.TEXT_SCALE.setModeValue(mode, textScaleMap)
                                app.osmandMap?.refreshMap(true)
                            }
                        )

                        InfoNote(
                            t(lang,
                                "يتحكم هذا الخيار بحجم مؤشر السيارة وتسميات الخريطة معاً. ألوان السيارات ثلاثية الأبعاد تُحفظ من داخل مرآب السيارات.",
                                "Dieser Regler skaliert Fahrzeugsymbol und Kartenbeschriftungen gemeinsam. Farben der 3D-Autos werden in der 3D-Garage geändert.",
                                "Bu ayar araç işaretçisi ve harita etiketlerini birlikte ölçekler. 3D araç renkleri garaj ekranından ayarlanır.",
                                "This setting scales the vehicle marker and map labels together. 3D car paint colors are changed in the 3D Garage."),
                            colors
                        )
                    }

                    AchourSettingsSection.NAVIGATION -> {
                        val modes = remember { AchourRoutePlanner.supportedModes(app) }
                        var activeMode by remember { mutableStateOf(settings.applicationMode ?: ApplicationMode.CAR) }
                        var fastest by remember(activeMode) { mutableStateOf(AchourRoutePlanner.isFastestMode(app, activeMode)) }
                        val avoidOptions = remember(activeMode) { AchourRoutePlanner.supportedAvoidOptions(app, activeMode) }
                        var avoidTick by remember { mutableIntStateOf(0) }

                        var disableOffroute by remember(activeMode) { mutableStateOf(settings.DISABLE_OFFROUTE_RECALC.getModeValue(activeMode)) }
                        var disableWrongDir by remember(activeMode) { mutableStateOf(settings.DISABLE_WRONG_DIRECTION_RECALC.getModeValue(activeMode)) }
                        var autoZoom by remember(activeMode) { mutableStateOf(settings.AUTO_ZOOM_MAP.getModeValue(activeMode)) }
                        var autoFollow by remember(activeMode) { mutableIntStateOf(settings.AUTO_FOLLOW_ROUTE.getModeValue(activeMode)) }
                        var placement by remember(activeMode) { mutableIntStateOf(settings.POSITION_PLACEMENT_ON_MAP.getModeValue(activeMode)) }
                        var showSpeedo by remember { mutableStateOf(AchourPreferences.isShowSpeedometer(app)) }
                        var showSpeedLimit by remember { mutableStateOf(AchourPreferences.isShowSpeedLimit(app)) }
                        var showCameras by remember(activeMode) { mutableStateOf(settings.SHOW_CAMERAS.getModeValue(activeMode)) }
                        var showTrafficWarn by remember(activeMode) { mutableStateOf(settings.SHOW_TRAFFIC_WARNINGS.getModeValue(activeMode)) }
                        var showStreet by remember { mutableStateOf(AchourPreferences.isShowCurrentStreet(app)) }

                        SectionLabel(t(lang, "وضع التنقل الافتراضي", "Standard-Navigationsmodus", "Varsayılan Mod", "Default Navigation Mode"), colors)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            modes.forEach { m ->
                                ChoiceChip(AchourRoutePlanner.modeLabel(m, lang), activeMode == m, colors) {
                                    activeMode = m
                                    settings.setApplicationMode(m)
                                    app.routingHelper.setAppMode(m)
                                }
                            }
                        }

                        if (AchourRoutePlanner.supportsFastestShortest(app, activeMode)) {
                            SectionLabel(t(lang, "أسلوب توجيه المسار", "Routenpräferenz", "Rota Tercihi", "Route Preference"), colors)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ChoiceChip(t(lang, "الأسرع", "Schnellste", "En hızlı", "Fastest"), fastest, colors, Modifier.weight(1f)) {
                                    fastest = true
                                    AchourRoutePlanner.setFastestMode(app, activeMode, true)
                                }
                                ChoiceChip(t(lang, "الأقصر", "Kürzeste", "En kısa", "Shortest"), !fastest, colors, Modifier.weight(1f)) {
                                    fastest = false
                                    AchourRoutePlanner.setFastestMode(app, activeMode, false)
                                }
                            }
                        }

                        if (avoidOptions.isNotEmpty() && avoidTick >= 0) {
                            SectionLabel(t(lang, "خيارات التجنب (مرتبطة بالمرحلة الخامسة)", "Vermeidungen (Phase 5)", "Kaçınma Seçenekleri", "Avoid Options"), colors)
                            avoidOptions.forEach { opt ->
                                val enabled = AchourRoutePlanner.isAvoidEnabled(app, activeMode, opt.key)
                                SwitchRow(opt.label(lang), null, enabled, colors) { next ->
                                    AchourRoutePlanner.setAvoidEnabled(app, activeMode, opt.key, next)
                                    avoidTick += 1
                                }
                            }
                        }

                        HorizontalDivider(color = colors.border)
                        SectionLabel(t(lang, "إعادة الحساب والكاميرا", "Neuberechnung & Kamera", "Yeniden Hesaplama ve Kamera", "Recalculation & Camera"), colors)
                        SwitchRow(t(lang, "إعادة الحساب عند الخروج عن المسار", "Bei Abweichung neu berechnen", "Rotadan çıkınca yeniden hesapla", "Recalculate off-route"), null, !disableOffroute, colors) { enabled ->
                            disableOffroute = !enabled
                            settings.DISABLE_OFFROUTE_RECALC.setModeValue(activeMode, disableOffroute)
                        }
                        SwitchRow(t(lang, "إعادة الحساب عند عكس الاتجاه", "Bei Gegenrichtung neu berechnen", "Ters yönde yeniden hesapla", "Recalculate wrong direction"), null, !disableWrongDir, colors) { enabled ->
                            disableWrongDir = !enabled
                            settings.DISABLE_WRONG_DIRECTION_RECALC.setModeValue(activeMode, disableWrongDir)
                        }
                        SwitchRow(t(lang, "تقريب تلقائي للخريطة", "Automatischer Zoom", "Otomatik yakınlaştırma", "Auto-zoom map"), null, autoZoom, colors) { enabled ->
                            autoZoom = enabled
                            settings.AUTO_ZOOM_MAP.setModeValue(activeMode, enabled)
                        }

                        SectionLabel(t(lang, "موضع المؤشر على الشاشة", "Fahrzeugposition", "İşaretçi Konumu", "Marker Screen Placement"), colors)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ChoiceChip(t(lang, "تلقائي", "Auto", "Otomatik", "Auto"), placement == OsmandSettings.POSITION_PLACEMENT_AUTOMATIC, colors, Modifier.weight(1f)) {
                                placement = OsmandSettings.POSITION_PLACEMENT_AUTOMATIC
                                settings.POSITION_PLACEMENT_ON_MAP.setModeValue(activeMode, placement)
                            }
                            ChoiceChip(t(lang, "المنتصف", "Mitte", "Orta", "Center"), placement == OsmandSettings.POSITION_PLACEMENT_CENTER, colors, Modifier.weight(1f)) {
                                placement = OsmandSettings.POSITION_PLACEMENT_CENTER
                                settings.POSITION_PLACEMENT_ON_MAP.setModeValue(activeMode, placement)
                            }
                            ChoiceChip(t(lang, "الأسفل", "Unten", "Alt", "Bottom"), placement == OsmandSettings.POSITION_PLACEMENT_BOTTOM, colors, Modifier.weight(1f)) {
                                placement = OsmandSettings.POSITION_PLACEMENT_BOTTOM
                                settings.POSITION_PLACEMENT_ON_MAP.setModeValue(activeMode, placement)
                            }
                        }

                        SliderRow(
                            title = t(lang, "العودة التلقائية للمتابعة (ثانية)", "Auto-Follow Verzögerung (s)", "Otomatik takip süresi (sn)", "Auto-follow delay (s)"),
                            valueLabel = if (autoFollow <= 0) t(lang, "موقوف", "Aus", "Kapalı", "Off") else "${autoFollow}s",
                            value = autoFollow.toFloat(),
                            range = 0f..30f,
                            colors = colors,
                            onValueChange = { autoFollow = it.roundToInt() },
                            onFinish = { settings.AUTO_FOLLOW_ROUTE.setModeValue(activeMode, autoFollow) }
                        )

                        HorizontalDivider(color = colors.border)
                        SectionLabel(t(lang, "العرض والتنبيهات أثناء القيادة", "Anzeige & Warnungen", "Sürüş Göstergeleri", "Driving Display & Alerts"), colors)
                        SwitchRow(t(lang, "السرعة الحالية (GPS)", "Aktuelle Geschwindigkeit", "Anlık hız (GPS)", "Current speed (GPS)"), null, showSpeedo, colors) {
                            showSpeedo = it
                            AchourPreferences.setShowSpeedometer(app, it)
                            onUiChanged()
                        }
                        SwitchRow(t(lang, "السرعة المحددة للطريق (إن توفرت)", "Tempolimit (falls verfügbar)", "Hız sınırı (veri varsa)", "Road speed limit (when available)"), null, showSpeedLimit, colors) {
                            showSpeedLimit = it
                            AchourPreferences.setShowSpeedLimit(app, it)
                            onUiChanged()
                        }
                        SwitchRow(t(lang, "عرض اسم الشارع الحالي", "Aktuellen Straßennamen zeigen", "Mevcut cadde adı", "Show current street name"), null, showStreet, colors) {
                            showStreet = it
                            AchourPreferences.setShowCurrentStreet(app, it)
                            onUiChanged()
                        }
                        SwitchRow(t(lang, "تنبيهات المرور", "Verkehrswarnungen", "Trafik uyarıları", "Traffic warnings"), null, showTrafficWarn, colors) {
                            showTrafficWarn = it
                            settings.SHOW_TRAFFIC_WARNINGS.setModeValue(activeMode, it)
                        }
                        SwitchRow(t(lang, "كاميرات السرعة (إن توفرت البيانات)", "Blitzer (falls vorhanden)", "Hız kameraları", "Speed cameras (if data available)"), null, showCameras, colors) {
                            showCameras = it
                            settings.SHOW_CAMERAS.setModeValue(activeMode, it)
                        }
                    }

                    AchourSettingsSection.UI_CUSTOMIZATION -> {
                        var themeMode by remember { mutableStateOf(AchourPreferences.getThemeMode(app)) }
                        var accent by remember { mutableStateOf(AchourPreferences.getAccent(app)) }
                        var uiScale by remember { mutableFloatStateOf(AchourPreferences.getUiTextScale(app)) }
                        var showSpeedo by remember { mutableStateOf(AchourPreferences.isShowSpeedometer(app)) }
                        var showLimit by remember { mutableStateOf(AchourPreferences.isShowSpeedLimit(app)) }
                        var showStreet by remember { mutableStateOf(AchourPreferences.isShowCurrentStreet(app)) }
                        var showEtaBar by remember { mutableStateOf(AchourPreferences.isShowEtaBar(app)) }

                        SectionLabel(t(lang, "مظهر واجهة Achour", "Designmodus", "Tema Modu", "UI Theme Mode"), colors)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceChip(t(lang, "داكن", "Dunkel", "Koyu", "Dark"), themeMode == AchourThemeMode.DARK, colors, Modifier.weight(1f)) {
                                themeMode = AchourThemeMode.DARK
                                AchourPreferences.setThemeMode(app, themeMode)
                                onUiChanged()
                            }
                            ChoiceChip(t(lang, "فاتح", "Hell", "Açık", "Light"), themeMode == AchourThemeMode.LIGHT, colors, Modifier.weight(1f)) {
                                themeMode = AchourThemeMode.LIGHT
                                AchourPreferences.setThemeMode(app, themeMode)
                                onUiChanged()
                            }
                            ChoiceChip(t(lang, "تلقائي", "Auto", "Otomatik", "Auto"), themeMode == AchourThemeMode.AUTO, colors, Modifier.weight(1f)) {
                                themeMode = AchourThemeMode.AUTO
                                AchourPreferences.setThemeMode(app, themeMode)
                                onUiChanged()
                            }
                        }

                        SectionLabel(t(lang, "اللون الأساسي للواجهة", "Akzentfarbe", "Vurgu Rengi", "Accent Color"), colors)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AchourAccentPalette.values().forEach { pal ->
                                Surface(
                                    onClick = {
                                        accent = pal
                                        AchourPreferences.setAccent(app, pal)
                                        onUiChanged()
                                    },
                                    color = Color(pal.primaryHex),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(if (accent == pal) 2.5.dp else 1.dp, if (accent == pal) colors.text else colors.border),
                                    modifier = Modifier.weight(1f).height(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(pal.label(lang), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }

                        SliderRow(
                            title = t(lang, "حجم نصوص واجهة Achour", "UI-Textgröße", "Arayüz Yazı Boyutu", "Achour UI Text Size"),
                            valueLabel = String.format(Locale.US, "%.0f%%", uiScale * 100f),
                            value = uiScale,
                            range = 0.9f..1.3f,
                            colors = colors,
                            onValueChange = { uiScale = it },
                            onFinish = {
                                AchourPreferences.setUiTextScale(app, uiScale)
                                onUiChanged()
                            }
                        )

                        HorizontalDivider(color = colors.border)
                        SectionLabel(t(lang, "العناصر الظاهرة على شاشة الملاحة", "Sichtbare Navigationselemente", "Navigasyon Ekranı Öğeleri", "Visible Navigation HUD Elements"), colors)
                        SwitchRow(t(lang, "عداد السرعة الحالية", "Tacho", "Hız göstergesi", "Speedometer"), null, showSpeedo, colors) {
                            showSpeedo = it
                            AchourPreferences.setShowSpeedometer(app, it)
                            onUiChanged()
                        }
                        SwitchRow(t(lang, "شارة السرعة المحددة", "Tempolimit-Schild", "Hız sınırı işareti", "Speed limit badge"), null, showLimit, colors) {
                            showLimit = it
                            AchourPreferences.setShowSpeedLimit(app, it)
                            onUiChanged()
                        }
                        SwitchRow(t(lang, "اسم الشارع الحالي", "Straßenname", "Cadde adı", "Current street name"), null, showStreet, colors) {
                            showStreet = it
                            AchourPreferences.setShowCurrentStreet(app, it)
                            onUiChanged()
                        }
                        SwitchRow(t(lang, "شريط الوقت المتبقي ووقت الوصول", "ETA-/Restzeitleiste", "Varış süresi çubuğu", "ETA & remaining bar"), null, showEtaBar, colors) {
                            showEtaBar = it
                            AchourPreferences.setShowEtaBar(app, it)
                            onUiChanged()
                        }
                    }

                    AchourSettingsSection.STORAGE -> {
                        var storageTick by remember { mutableIntStateOf(0) }
                        var showClearHistoryConfirm by remember { mutableStateOf(false) }
                        var clearedNotice by remember { mutableStateOf(false) }
                        val storage = remember(storageTick) { AchourPreferences.computeStorageSummary(app) }

                        StorageLine(t(lang, "خرائط أوفلاين (.obf)", "Offline-Karten (.obf)", "Çevrimdışı haritalar (.obf)", "Offline maps (.obf)"), AchourPreferences.formatBytes(storage.mapsBytes), colors)
                        StorageLine(t(lang, "خرائط الطرق فقط", "Straßenkarten", "Sadece yol haritaları", "Roads-only maps"), AchourPreferences.formatBytes(storage.roadsBytes), colors)
                        StorageLine(t(lang, "صور الأقمار الصناعية", "Satellitenbilder", "Uydu görüntüleri", "Satellite tiles"), AchourPreferences.formatBytes(storage.satelliteBytes), colors)
                        StorageLine(t(lang, "حزم أصوات الملاحة", "Sprachpakete", "Ses paketleri", "Voice packs"), AchourPreferences.formatBytes(storage.voiceBytes), colors)
                        StorageLine(t(lang, "مجسمات السيارات 3D", "3D-Fahrzeugmodelle", "3D araç modelleri", "3D vehicle models"), AchourPreferences.formatBytes(storage.modelsBytes), colors)
                        HorizontalDivider(color = colors.border)
                        StorageLine(t(lang, "الإجمالي المستخدم", "Gesamt belegt", "Toplam kullanılan", "Total used"), AchourPreferences.formatBytes(storage.totalUsedBytes), colors, highlight = true)
                        StorageLine(t(lang, "المساحة الحرة على الجهاز", "Freier Speicher", "Boş alan", "Available free space"), AchourPreferences.formatBytes(storage.freeBytes), colors, highlight = true)

                        HubRow(Icons.Default.DeleteSweep, colors.danger,
                            t(lang, "مسح سجل البحث", "Suchverlauf löschen", "Arama geçmişini temizle", "Clear search history"),
                            if (clearedNotice) t(lang, "تم المسح بنجاح", "Gelöscht", "Temizlendi", "Cleared") else t(lang, "إزالة الوجهات الأخيرة فقط", "Nur letzte Suchen", "Sadece son aramalar", "Recent searches only"),
                            colors, textScale) { showClearHistoryConfirm = true }

                        if (showClearHistoryConfirm) {
                            AlertDialog(
                                onDismissRequest = { showClearHistoryConfirm = false },
                                containerColor = colors.surface,
                                titleContentColor = colors.text,
                                textContentColor = colors.muted,
                                title = { Text(t(lang, "مسح سجل البحث؟", "Suchverlauf löschen?", "Geçmiş silinsin mi?", "Clear search history?")) },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            runCatching { app.searchHistoryHelper.removeAll() }
                                            showClearHistoryConfirm = false
                                            clearedNotice = true
                                            storageTick += 1
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
                                    ) {
                                        Text(t(lang, "مسح", "Löschen", "Sil", "Clear"), color = Color.White)
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showClearHistoryConfirm = false }) {
                                        Text(t(lang, "إلغاء", "Abbrechen", "İptal", "Cancel"), color = colors.accent)
                                    }
                                }
                            )
                        }
                    }

                    AchourSettingsSection.ABOUT -> {
                        Surface(
                            color = colors.card,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_achour_brand_logo),
                                    contentDescription = "Achour Navigation",
                                    modifier = Modifier.size(64.dp).clip(CircleShape)
                                )
                                Text("Achour Navigation", color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    t(lang,
                                        "ملاحة دون إنترنت وخرائط محلية. جميع التفضيلات محفوظة على جهازك فقط — لا توجد حسابات أو تسجيل دخول أو تتبع خارجي.",
                                        "Offline-Navigation mit lokalen Karten. Alle Einstellungen bleiben nur lokal auf dem Gerät — kein Konto, kein Login, kein Tracking.",
                                        "Yerel haritalarla çevrimdışı navigasyon. Tüm ayarlar yalnızca cihazınızda saklanır — hesap veya izleme yoktur.",
                                        "Offline navigation with local maps. All preferences stay strictly on your device — no accounts, no login, no external tracking."),
                                    color = colors.muted,
                                    fontSize = 11.5.sp
                                )
                            }
                        }

                        SectionLabel(
                            t(lang, "التراخيص وحقوق النسب", "Lizenzen & Hinweise", "Lisanslar ve Atıflar", "Licenses & Credits"),
                            colors
                        )
                        Surface(
                            color = colors.card,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    t(lang, "المحرك والخرائط مفتوحة المصدر", "Open-Source-Engine & Kartendaten", "Açık Kaynak Motor ve Harita Verisi", "Open-Source Engine & Map Data"),
                                    color = colors.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    t(lang,
                                        "يستخدم Achour Navigation محرك الخرائط والتوجيه مفتوح المصدر OsmAnd (رخصة GNU GPLv3) وبيانات الخرائط من OpenStreetMap (رخصة ODbL — © OpenStreetMap contributors).",
                                        "Achour Navigation nutzt die Open-Source-Karten- und Routing-Engine OsmAnd (GNU GPLv3) sowie Kartendaten von OpenStreetMap (ODbL — © OpenStreetMap contributors).",
                                        "Achour Navigation, açık kaynaklı OsmAnd (GNU GPLv3) harita ve rota motorunu ve OpenStreetMap (ODbL — © OpenStreetMap contributors) harita verilerini kullanır.",
                                        "Achour Navigation uses the open-source OsmAnd mapping and routing engine (GNU GPLv3) and map data from OpenStreetMap (ODbL — © OpenStreetMap contributors)."),
                                    color = colors.muted,
                                    fontSize = 11.sp
                                )
                                Text(
                                    "GNU General Public License v3.0 (GPLv3)",
                                    color = colors.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun t(lang: String, ar: String, de: String, tr: String, en: String): String = when (lang) {
    "ar" -> ar
    "de" -> de
    "tr" -> tr
    else -> en
}

@Composable
private fun SectionLabel(text: String, colors: AchourUiColors) {
    Text(
        text = text,
        color = colors.muted,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun InfoNote(text: String, colors: AchourUiColors) {
    Surface(
        color = colors.card,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text = text, color = colors.muted, fontSize = 11.sp, modifier = Modifier.padding(10.dp))
    }
}

@Composable
private fun HubRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    colors: AchourUiColors,
    textScale: Float,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = colors.card,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = colors.text, fontSize = (13.5f * textScale).sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = colors.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.muted)
        }
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    colors: AchourUiColors,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) colors.primary else colors.card,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) colors.accent else colors.border),
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                text = label,
                color = if (selected) Color.White else colors.text,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    colors: AchourUiColors,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        color = colors.card,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = colors.text, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, color = colors.muted, fontSize = 10.5.sp)
                }
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun SliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    colors: AchourUiColors,
    onValueChange: (Float) -> Unit,
    onFinish: () -> Unit
) {
    Surface(
        color = colors.card,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(valueLabel, color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = range,
                onValueChangeFinished = onFinish
            )
        }
    }
}

@Composable
private fun StorageLine(label: String, value: String, colors: AchourUiColors, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = if (highlight) colors.text else colors.muted, fontSize = 12.5.sp, fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal)
        Text(value, color = if (highlight) colors.accent else colors.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    }
}
