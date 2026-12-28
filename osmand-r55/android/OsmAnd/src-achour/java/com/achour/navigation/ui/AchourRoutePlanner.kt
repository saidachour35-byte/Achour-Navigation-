package com.achour.navigation.ui

import com.achour.navigation.engine.AchourMapEngine
import net.osmand.PlatformUtil
import net.osmand.data.LatLon
import net.osmand.data.PointDescription
import net.osmand.plus.OsmandApplication
import net.osmand.plus.routing.RoutingHelperUtils
import net.osmand.plus.settings.backend.ApplicationMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class AchourRouteAvoidOption(
    val key: String,
    val labelAr: String,
    val labelDe: String,
    val labelTr: String,
    val labelEn: String
) {
    fun label(lang: String): String = when (lang) {
        "ar" -> labelAr
        "de" -> labelDe
        "tr" -> labelTr
        else -> labelEn
    }
}

/**
 * Thin wrapper around OsmAnd r5.5's real routing engine (TargetPointsHelper, MapActions,
 * RoutingHelper, ApplicationMode, OsmandSettings, RoutingHelperUtils).
 * Does NOT alter voice providers or Phase 3/4 voice code.
 */
object AchourRoutePlanner {

    private val LOG = PlatformUtil.getLog(AchourRoutePlanner::class.java)

    private val CANDIDATE_MODES: List<ApplicationMode> = listOf(
        ApplicationMode.CAR,
        ApplicationMode.TRUCK,
        ApplicationMode.MOTORCYCLE,
        ApplicationMode.BICYCLE,
        ApplicationMode.PEDESTRIAN
    )

    private val KNOWN_AVOID_OPTIONS: List<AchourRouteAvoidOption> = listOf(
        AchourRouteAvoidOption(
            key = "avoid_toll",
            labelAr = "تجنب الطرق المدفوعة",
            labelDe = "Maut vermeiden",
            labelTr = "Ücretli yollardan kaçın",
            labelEn = "Avoid tolls"
        ),
        AchourRouteAvoidOption(
            key = "avoid_motorway",
            labelAr = "تجنب الطرق السريعة",
            labelDe = "Autobahn vermeiden",
            labelTr = "Otoyoldan kaçın",
            labelEn = "Avoid motorways"
        ),
        AchourRouteAvoidOption(
            key = "avoid_ferries",
            labelAr = "تجنب العبارات",
            labelDe = "Fähren vermeiden",
            labelTr = "Feribotlardan kaçın",
            labelEn = "Avoid ferries"
        ),
        AchourRouteAvoidOption(
            key = "avoid_unpaved",
            labelAr = "تجنب الطرق غير المعبدة",
            labelDe = "Unbefestigte Straßen",
            labelTr = "Toprak yollardan kaçın",
            labelEn = "Avoid unpaved"
        )
    )

    /**
     * Opens OsmAnd's real route planning mode to let the user review the route,
     * distance, duration, ETA, transport mode, and avoid options before starting navigation.
     */
    fun openRoutePreview(
        mapEngine: AchourMapEngine,
        destination: LatLon,
        description: PointDescription
    ) {
        mapEngine.openRoutePreview(destination, description)
    }

    /**
     * Returns ONLY navigation modes genuinely backed by an active OsmAnd router profile.
     */
    fun supportedModes(app: OsmandApplication): List<ApplicationMode> {
        return CANDIDATE_MODES.filter { mode ->
            try {
                app.getRouter(mode) != null
            } catch (t: Throwable) {
                LOG.warn("Failed inspecting router for mode ${mode.stringKey}", t)
                false
            }
        }.ifEmpty { listOf(ApplicationMode.CAR) }
    }

    fun modeLabel(mode: ApplicationMode, lang: String): String = when (mode) {
        ApplicationMode.CAR -> when (lang) {
            "ar" -> "سيارة"
            "de" -> "Auto"
            "tr" -> "Araba"
            else -> "Car"
        }
        ApplicationMode.TRUCK -> when (lang) {
            "ar" -> "شاحنة"
            "de" -> "LKW"
            "tr" -> "Kamyon"
            else -> "Truck"
        }
        ApplicationMode.MOTORCYCLE -> when (lang) {
            "ar" -> "دراجة نارية"
            "de" -> "Motorrad"
            "tr" -> "Motosiklet"
            else -> "Motorcycle"
        }
        ApplicationMode.BICYCLE -> when (lang) {
            "ar" -> "دراجة"
            "de" -> "Fahrrad"
            "tr" -> "Bisiklet"
            else -> "Bike"
        }
        ApplicationMode.PEDESTRIAN -> when (lang) {
            "ar" -> "مشي"
            "de" -> "Zu Fuß"
            "tr" -> "Yürüyüş"
            else -> "Walk"
        }
        else -> mode.toHumanString()
    }

    /**
     * Queries OsmAnd's real routing.xml parameters for [mode] so only genuinely
     * effective avoid toggles are rendered.
     */
    fun supportedAvoidOptions(app: OsmandApplication, mode: ApplicationMode): List<AchourRouteAvoidOption> {
        val params = try {
            val router = app.getRouter(mode) ?: return emptyList()
            RoutingHelperUtils.getParametersForDerivedProfile(mode, router)
        } catch (t: Throwable) {
            LOG.warn("Failed loading avoid options for mode ${mode.stringKey}", t)
            null
        } ?: return emptyList()
        return KNOWN_AVOID_OPTIONS.filter { params.containsKey(it.key) }
    }

    fun supportsFastestShortest(app: OsmandApplication, mode: ApplicationMode): Boolean {
        val params = try {
            val router = app.getRouter(mode) ?: return false
            RoutingHelperUtils.getParametersForDerivedProfile(mode, router)
        } catch (t: Throwable) {
            LOG.warn("Failed checking short_way support for mode ${mode.stringKey}", t)
            null
        } ?: return false
        return params.containsKey("short_way")
    }

    fun isFastestMode(app: OsmandApplication, mode: ApplicationMode): Boolean {
        return app.settings.FAST_ROUTE_MODE.getModeValue(mode)
    }

    fun setFastestMode(app: OsmandApplication, mode: ApplicationMode, fastest: Boolean) {
        app.settings.FAST_ROUTE_MODE.setModeValue(mode, fastest)
        app.routingHelper.recalculateRouteDueToSettingsChange(false)
    }

    fun isAvoidEnabled(app: OsmandApplication, mode: ApplicationMode, key: String): Boolean {
        return app.settings.getCustomRoutingBooleanProperty(key, false).getModeValue(mode)
    }

    fun setAvoidEnabled(app: OsmandApplication, mode: ApplicationMode, key: String, enabled: Boolean) {
        app.settings.getCustomRoutingBooleanProperty(key, false).setModeValue(mode, enabled)
        app.routingHelper.recalculateRouteDueToSettingsChange(false)
    }

    fun switchModeAndRecalculate(app: OsmandApplication, mode: ApplicationMode) {
        app.settings.setApplicationMode(mode)
        app.routingHelper.setAppMode(mode)
        app.routingHelper.recalculateRouteDueToSettingsChange(false)
    }

    fun formatDuration(seconds: Int, lang: String): String {
        if (seconds <= 0) return "--"
        val totalMinutes = ((seconds + 30) / 60).coerceAtLeast(1)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours == 0 -> when (lang) {
                "ar" -> "$mins د"
                "de" -> "$mins Min."
                "tr" -> "$mins dk"
                else -> "$mins min"
            }
            mins == 0 -> when (lang) {
                "ar" -> "$hours س"
                "de" -> "$hours Std."
                "tr" -> "$hours sa"
                else -> "$hours h"
            }
            else -> when (lang) {
                "ar" -> "$hours س $mins د"
                "de" -> "$hours Std. $mins Min."
                "tr" -> "$hours sa $mins dk"
                else -> "$hours h $mins min"
            }
        }
    }

    fun formatEta(remainingSeconds: Int): String {
        if (remainingSeconds <= 0) return "--:--"
        val etaMillis = System.currentTimeMillis() + remainingSeconds.toLong() * 1000L
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(etaMillis))
    }

    fun formatRouteDelta(deltaMeters: Int, deltaSeconds: Int, lang: String): String? {
        if (abs(deltaMeters) < 100 && abs(deltaSeconds) < 60) return null
        val distSign = if (deltaMeters >= 0) "+" else "-"
        val distText = if (abs(deltaMeters) < 1000) {
            "$distSign${abs(deltaMeters)} m"
        } else {
            String.format(Locale.US, "%s%.1f km", distSign, abs(deltaMeters) / 1000.0)
        }
        val timeSign = if (deltaSeconds >= 0) "+" else "-"
        val mins = ((abs(deltaSeconds) + 30) / 60)
        val timeText = when (lang) {
            "ar" -> "$timeSign$mins د"
            "de" -> "$timeSign$mins Min."
            "tr" -> "$timeSign$mins dk"
            else -> "$timeSign$mins min"
        }
        return "$distText · $timeText"
    }
}
