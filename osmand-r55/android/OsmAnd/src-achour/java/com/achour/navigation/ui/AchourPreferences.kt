package com.achour.navigation.ui

import android.content.Context
import android.os.StatFs
import androidx.compose.ui.graphics.Color
import net.osmand.IndexConstants
import net.osmand.plus.OsmandApplication
import net.osmand.plus.render.RendererRegistry
import net.osmand.plus.settings.backend.ApplicationMode
import net.osmand.plus.settings.backend.OsmandSettings
import net.osmand.plus.settings.enums.DayNightMode
import java.io.File
import java.util.Locale

enum class AchourThemeMode(val prefValue: String) {
    DARK("dark"),
    LIGHT("light"),
    AUTO("auto");

    companion object {
        fun fromValue(raw: String?): AchourThemeMode =
            values().firstOrNull { it.prefValue == raw } ?: DARK
    }
}

enum class AchourAccentPalette(
    val prefValue: String,
    val primaryHex: Long,
    val highlightHex: Long,
    val labelAr: String,
    val labelDe: String,
    val labelTr: String,
    val labelEn: String
) {
    BLUE("blue", 0xFF0B4DA2, 0xFF38BDF8, "أزرق عاشور", "Achour Blau", "Achour Mavi", "Achour Blue"),
    EMERALD("emerald", 0xFF047857, 0xFF34D399, "زمردي", "Smaragd", "Zümrüt", "Emerald"),
    AMBER("amber", 0xFFB45309, 0xFFFBBF24, "كهرماني", "Bernstein", "Kehribar", "Amber"),
    CYAN("cyan", 0xFF0E7490, 0xFF22D3EE, "سماوي", "Cyan", "Camgöbeği", "Cyan");

    fun label(lang: String): String = when (lang) {
        "ar" -> labelAr
        "de" -> labelDe
        "tr" -> labelTr
        else -> labelEn
    }

    companion object {
        fun fromValue(raw: String?): AchourAccentPalette =
            values().firstOrNull { it.prefValue == raw } ?: BLUE
    }
}

data class AchourUiColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val deepHeader: Color,
    val card: Color,
    val border: Color,
    val primary: Color,
    val accent: Color,
    val text: Color,
    val muted: Color,
    val success: Color,
    val warning: Color,
    val danger: Color
)

data class AchourStorageSummary(
    val mapsBytes: Long,
    val roadsBytes: Long,
    val voiceBytes: Long,
    val modelsBytes: Long,
    val freeBytes: Long
) {
    val totalUsedBytes: Long
        get() = mapsBytes + roadsBytes + voiceBytes + modelsBytes
}

/**
 * Local-only SharedPreferences store for Achour Navigation UI customization and HUD options.
 * No accounts, no login, no external telemetry; persists across restarts and app updates.
 */
object AchourPreferences {
    private const val PREFS_NAME = "achour_ui_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_ACCENT = "accent_palette"
    private const val KEY_TEXT_SCALE = "ui_text_scale"
    private const val KEY_SHOW_SPEEDOMETER = "hud_show_speedometer"
    private const val KEY_SHOW_SPEED_LIMIT = "hud_show_speed_limit"
    private const val KEY_SHOW_CURRENT_STREET = "hud_show_current_street"
    private const val KEY_SHOW_ETA_BAR = "hud_show_eta_bar"
    private const val KEY_PREFS_VERSION = "ui_prefs_version"

    // Global persisted user appearance & safety preferences (never revert on restart or mode switch)
    private const val KEY_USER_RENDERER = "user_map_renderer"
    private const val KEY_USER_ENABLE_3D = "user_enable_3d_maps"
    private const val KEY_USER_TILT_ANGLE = "user_tilt_angle"
    private const val KEY_USER_BUILDINGS_3D = "user_buildings_3d"
    private const val KEY_USER_DAY_NIGHT = "user_day_night_mode"
    private const val KEY_USER_SHOW_CAMERAS = "user_show_cameras"
    private const val KEY_USER_SPEAK_CAMERAS = "user_speak_cameras"

    val ALL_DRIVING_MODES: List<ApplicationMode> = listOf(
        ApplicationMode.DEFAULT,
        ApplicationMode.CAR,
        ApplicationMode.TRUCK,
        ApplicationMode.MOTORCYCLE,
        ApplicationMode.BICYCLE,
        ApplicationMode.PEDESTRIAN
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getThemeMode(context: Context): AchourThemeMode {
        return AchourThemeMode.fromValue(prefs(context).getString(KEY_THEME_MODE, AchourThemeMode.DARK.prefValue))
    }

    fun setThemeMode(app: OsmandApplication, mode: AchourThemeMode) {
        prefs(app).edit()
            .putString(KEY_THEME_MODE, mode.prefValue)
            .putInt(KEY_PREFS_VERSION, getVersion(app) + 1)
            .apply()
        // Sync OsmAnd's native theme preference cleanly
        val osmandTheme = when (mode) {
            AchourThemeMode.DARK -> OsmandSettings.OSMAND_DARK_THEME
            AchourThemeMode.LIGHT -> OsmandSettings.OSMAND_LIGHT_THEME
            AchourThemeMode.AUTO -> OsmandSettings.SYSTEM_DEFAULT_THEME
        }
        val activeMode = app.settings.applicationMode ?: ApplicationMode.CAR
        app.settings.OSMAND_THEME.setModeValue(activeMode, osmandTheme)
        app.settings.OSMAND_THEME.setModeValue(ApplicationMode.DEFAULT, osmandTheme)
    }

    fun getAccent(context: Context): AchourAccentPalette {
        return AchourAccentPalette.fromValue(prefs(context).getString(KEY_ACCENT, AchourAccentPalette.BLUE.prefValue))
    }

    fun setAccent(context: Context, accent: AchourAccentPalette) {
        prefs(context).edit()
            .putString(KEY_ACCENT, accent.prefValue)
            .putInt(KEY_PREFS_VERSION, getVersion(context) + 1)
            .apply()
    }

    fun getUiTextScale(context: Context): Float {
        return prefs(context).getFloat(KEY_TEXT_SCALE, 1.0f).coerceIn(0.9f, 1.3f)
    }

    fun setUiTextScale(context: Context, scale: Float) {
        prefs(context).edit()
            .putFloat(KEY_TEXT_SCALE, scale.coerceIn(0.9f, 1.3f))
            .putInt(KEY_PREFS_VERSION, getVersion(context) + 1)
            .apply()
    }

    fun isShowSpeedometer(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_SPEEDOMETER, true)

    fun setShowSpeedometer(app: OsmandApplication, enabled: Boolean) {
        prefs(app).edit()
            .putBoolean(KEY_SHOW_SPEEDOMETER, enabled)
            .putInt(KEY_PREFS_VERSION, getVersion(app) + 1)
            .apply()
        val mode = app.settings.applicationMode ?: ApplicationMode.CAR
        app.settings.SHOW_SPEEDOMETER.setModeValue(mode, enabled)
    }

    fun isShowSpeedLimit(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_SPEED_LIMIT, true)

    fun setShowSpeedLimit(app: OsmandApplication, enabled: Boolean) {
        prefs(app).edit()
            .putBoolean(KEY_SHOW_SPEED_LIMIT, enabled)
            .putInt(KEY_PREFS_VERSION, getVersion(app) + 1)
            .apply()
        val mode = app.settings.applicationMode ?: ApplicationMode.CAR
        app.settings.SHOW_SPEED_LIMIT_WARNINGS.setModeValue(mode, enabled)
    }

    fun isShowCurrentStreet(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_CURRENT_STREET, true)

    fun setShowCurrentStreet(app: OsmandApplication, enabled: Boolean) {
        prefs(app).edit()
            .putBoolean(KEY_SHOW_CURRENT_STREET, enabled)
            .putInt(KEY_PREFS_VERSION, getVersion(app) + 1)
            .apply()
        val mode = app.settings.applicationMode ?: ApplicationMode.CAR
        app.settings.SHOW_STREET_NAME.setModeValue(mode, enabled)
    }

    fun isShowEtaBar(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_ETA_BAR, true)

    fun setShowEtaBar(context: Context, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_SHOW_ETA_BAR, enabled)
            .putInt(KEY_PREFS_VERSION, getVersion(context) + 1)
            .apply()
    }

    fun getVersion(context: Context): Int =
        prefs(context).getInt(KEY_PREFS_VERSION, 0)

    private fun bumpVersion(context: Context) {
        prefs(context).edit()
            .putInt(KEY_PREFS_VERSION, getVersion(context) + 1)
            .commit()
    }

    // --- Map Style (Renderer) ---
    fun getUserRenderer(context: Context): String? =
        prefs(context).getString(KEY_USER_RENDERER, null)?.takeIf { it.isNotBlank() }

    fun setUserRenderer(app: OsmandApplication, rendererKey: String) {
        prefs(app).edit()
            .putString(KEY_USER_RENDERER, rendererKey)
            .putInt(KEY_PREFS_VERSION, getVersion(app) + 1)
            .commit()
        ALL_DRIVING_MODES.forEach { m ->
            runCatching { app.settings.RENDERER.setModeValue(m, rendererKey) }
        }
    }

    // --- 3D Map Mode ---
    fun getUserEnable3D(context: Context): Boolean? {
        val p = prefs(context)
        return if (p.contains(KEY_USER_ENABLE_3D)) p.getBoolean(KEY_USER_ENABLE_3D, true) else null
    }

    fun setUserEnable3D(app: OsmandApplication, enabled: Boolean) {
        prefs(app).edit()
            .putBoolean(KEY_USER_ENABLE_3D, enabled)
            .putInt(KEY_PREFS_VERSION, getVersion(app) + 1)
            .commit()
        ALL_DRIVING_MODES.forEach { m ->
            runCatching { app.settings.ENABLE_3D_MAPS.setModeValue(m, enabled) }
        }
    }

    fun getUserTiltAngle(context: Context): Float =
        prefs(context).getFloat(KEY_USER_TILT_ANGLE, 40f).coerceIn(10f, 89f)

    fun setUserTiltAngle(context: Context, angle: Float) {
        prefs(context).edit()
            .putFloat(KEY_USER_TILT_ANGLE, angle.coerceIn(10f, 89f))
            .putInt(KEY_PREFS_VERSION, getVersion(context) + 1)
            .commit()
    }

    fun getUserBuildings3D(context: Context): Boolean? {
        val p = prefs(context)
        return if (p.contains(KEY_USER_BUILDINGS_3D)) p.getBoolean(KEY_USER_BUILDINGS_3D, true) else null
    }

    fun setUserBuildings3D(app: OsmandApplication, enabled: Boolean) {
        prefs(app).edit()
            .putBoolean(KEY_USER_BUILDINGS_3D, enabled)
            .putInt(KEY_PREFS_VERSION, getVersion(app) + 1)
            .commit()
        ALL_DRIVING_MODES.forEach { m ->
            runCatching { app.settings.ENABLE_3D_MAP_OBJECTS.setModeValue(m, enabled) }
            runCatching {
                app.settings.BUILDINGS_3D_VIEW_DISTANCE.setModeValue(m, if (enabled) 500 else 0)
            }
        }
    }

    // --- Day / Night Map Mode ---
    fun getUserDayNightMode(context: Context): DayNightMode? {
        val raw = prefs(context).getString(KEY_USER_DAY_NIGHT, null) ?: return null
        return runCatching { DayNightMode.valueOf(raw) }.getOrNull()
    }

    fun setUserDayNightMode(app: OsmandApplication, dayNight: DayNightMode) {
        prefs(app).edit()
            .putString(KEY_USER_DAY_NIGHT, dayNight.name)
            .putInt(KEY_PREFS_VERSION, getVersion(app) + 1)
            .commit()
        ALL_DRIVING_MODES.forEach { m ->
            runCatching { app.settings.DAYNIGHT_MODE.setModeValue(m, dayNight) }
        }
    }

    // --- Speed Cameras (StVO GPS-location rules applied separately) ---
    fun isUserShowCameras(context: Context): Boolean =
        prefs(context).getBoolean(KEY_USER_SHOW_CAMERAS, true)

    fun setUserShowCameras(app: OsmandApplication, enabled: Boolean) {
        prefs(app).edit()
            .putBoolean(KEY_USER_SHOW_CAMERAS, enabled)
            .putInt(KEY_PREFS_VERSION, getVersion(app) + 1)
            .commit()
        ALL_DRIVING_MODES.forEach { m ->
            runCatching { app.settings.SHOW_CAMERAS.setModeValue(m, enabled) }
        }
    }

    fun isUserSpeakCameras(context: Context): Boolean =
        prefs(context).getBoolean(KEY_USER_SPEAK_CAMERAS, false)

    fun setUserSpeakCameras(app: OsmandApplication, enabled: Boolean) {
        prefs(app).edit()
            .putBoolean(KEY_USER_SPEAK_CAMERAS, enabled)
            .putInt(KEY_PREFS_VERSION, getVersion(app) + 1)
            .commit()
    }

    /**
     * Re-applies the user's persisted appearance preferences (map style, 3D, buildings, lighting,
     * HUD toggles) to the given ApplicationMode so switching modes or restarting never resets them.
     */
    @JvmStatic
    fun syncAppearanceSettingsToMode(app: OsmandApplication, mode: ApplicationMode) {
        val settings = app.settings
        getUserRenderer(app)?.let { desiredRenderer ->
            val validated = runCatching {
                val rules = app.rendererRegistry.getRenderer(desiredRenderer)
                if (rules != null) {
                    app.rendererRegistry.setCurrentSelectedRender(rules)
                    desiredRenderer
                } else {
                    RendererRegistry.DEFAULT_RENDER
                }
            }.getOrDefault(RendererRegistry.DEFAULT_RENDER)
            runCatching { settings.RENDERER.setModeValue(mode, validated) }
        }
        getUserEnable3D(app)?.let { enabled3d ->
            runCatching { settings.ENABLE_3D_MAPS.setModeValue(mode, enabled3d) }
        }
        getUserBuildings3D(app)?.let { buildings ->
            runCatching { settings.ENABLE_3D_MAP_OBJECTS.setModeValue(mode, buildings) }
            runCatching { settings.BUILDINGS_3D_VIEW_DISTANCE.setModeValue(mode, if (buildings) 500 else 0) }
        }
        getUserDayNightMode(app)?.let { dayNight ->
            runCatching { settings.DAYNIGHT_MODE.setModeValue(mode, dayNight) }
        }
        val showSpeedo = isShowSpeedometer(app)
        val showLimit = isShowSpeedLimit(app)
        val showStreet = isShowCurrentStreet(app)
        runCatching { settings.SHOW_SPEEDOMETER.setModeValue(mode, showSpeedo) }
        runCatching { settings.SHOW_SPEED_LIMIT_WARNINGS.setModeValue(mode, showLimit) }
        runCatching { settings.SHOW_STREET_NAME.setModeValue(mode, showStreet) }
        bumpVersion(app)
    }

    fun resolveColors(context: Context, isSystemDark: Boolean): AchourUiColors {
        val theme = getThemeMode(context)
        val accent = getAccent(context)
        val isDark = when (theme) {
            AchourThemeMode.DARK -> true
            AchourThemeMode.LIGHT -> false
            AchourThemeMode.AUTO -> isSystemDark
        }
        return if (isDark) {
            AchourUiColors(
                isDark = true,
                background = Color(0xFF070D18),
                surface = Color(0xF20B1220),
                deepHeader = Color(0xEE061B44),
                card = Color(0xFF132038),
                border = Color(0xFF1E3A5F),
                primary = Color(accent.primaryHex),
                accent = Color(accent.highlightHex),
                text = Color(0xFFF8FAFC),
                muted = Color(0xFF94A3B8),
                success = Color(0xFF34D399),
                warning = Color(0xFFFBBF24),
                danger = Color(0xFFDC2626)
            )
        } else {
            AchourUiColors(
                isDark = false,
                background = Color(0xFFF1F5F9),
                surface = Color(0xF7FFFFFF),
                deepHeader = Color(0xF5E2E8F0),
                card = Color(0xFFE8EEF5),
                border = Color(0xFFCBD5E1),
                primary = Color(accent.primaryHex),
                accent = Color(accent.primaryHex),
                text = Color(0xFF0F172A),
                muted = Color(0xFF475569),
                success = Color(0xFF059669),
                warning = Color(0xFFD97706),
                danger = Color(0xFFDC2626)
            )
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.2f GB", mb / 1024.0)
        } else if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            val kb = (bytes / 1024.0).coerceAtLeast(1.0)
            String.format(Locale.US, "%.0f KB", kb)
        }
    }

    fun computeStorageSummary(app: OsmandApplication): AchourStorageSummary {
        val mapsDir = app.getAppPath(IndexConstants.MAPS_PATH)
        val roadsDir = app.getAppPath(IndexConstants.ROADS_INDEX_DIR)
        val tilesDir = app.getAppPath(IndexConstants.TILES_INDEX_DIR)
        val voiceDir = app.getAppPath(IndexConstants.VOICE_INDEX_DIR)
        val modelsDir = app.getAppPath(IndexConstants.MODEL_3D_DIR)

        // Count top-level .obf files directly inside MAPS_PATH (excluding roads subdir)
        val mapsBytes = mapsDir?.listFiles()?.filter {
            it.isFile && it.name.endsWith(IndexConstants.BINARY_MAP_INDEX_EXT, ignoreCase = true)
        }?.sumOf { it.length() } ?: 0L

        val roadsBytes = dirSize(roadsDir)
        val voiceBytes = dirSize(voiceDir)
        val modelsBytes = dirSize(modelsDir)

        val freeBytes = runCatching {
            val target = mapsDir ?: app.filesDir
            val stat = StatFs(target.absolutePath)
            stat.availableBytes
        }.getOrDefault(0L)

        return AchourStorageSummary(
            mapsBytes = mapsBytes,
            roadsBytes = roadsBytes,
            voiceBytes = voiceBytes,
            modelsBytes = modelsBytes,
            freeBytes = freeBytes
        )
    }

    private fun dirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var total = 0L
        dir.listFiles()?.forEach { child ->
            total += if (child.isDirectory) dirSize(child) else child.length()
        }
        return total
    }
}
