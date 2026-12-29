package com.achour.navigation.safety

import com.achour.navigation.ui.AchourPreferences
import net.osmand.plus.OsmandApplication
import net.osmand.plus.settings.backend.ApplicationMode

/**
 * German Road Traffic Regulations (StVO § 23 Abs. 1c) Compliance Engine.
 *
 * Strictly enforces speed-camera alert restrictions based on the vehicle's actual
 * GPS location (NEVER based on UI language such as German "de").
 * User preferences remain visible and preserved outside Germany.
 *
 * Note: Uses an approximate Germany geographic bounding box rather than an exact
 * administrative border polygon.
 */
object GermanStVOCompliance {

    private const val GERMANY_MIN_LAT = 47.27
    private const val GERMANY_MAX_LAT = 55.06
    private const val GERMANY_MIN_LON = 5.86
    private const val GERMANY_MAX_LON = 15.04

    @JvmStatic
    fun isInsideGermany(latitude: Double, longitude: Double): Boolean {
        return latitude in GERMANY_MIN_LAT..GERMANY_MAX_LAT &&
            longitude in GERMANY_MIN_LON..GERMANY_MAX_LON
    }

    @JvmStatic
    fun isCurrentlyInGermany(app: OsmandApplication): Boolean {
        val lastLoc = app.locationProvider.lastKnownLocation ?: return false
        return isInsideGermany(lastLoc.latitude, lastLoc.longitude)
    }

    @JvmStatic
    fun shouldSuppressSpeedCameraAlerts(
        latitude: Double,
        longitude: Double,
        userSettingEnabled: Boolean
    ): Boolean {
        if (!userSettingEnabled) return true
        return isInsideGermany(latitude, longitude)
    }

    @JvmStatic
    fun enforceOsmAndCompliance(app: OsmandApplication, latitude: Double?, longitude: Double?) {
        val resolvedLat = latitude ?: app.locationProvider.lastKnownLocation?.latitude
        val resolvedLon = longitude ?: app.locationProvider.lastKnownLocation?.longitude
        val hasGps = resolvedLat != null && resolvedLon != null
        val insideGermany = hasGps && isInsideGermany(resolvedLat!!, resolvedLon!!)

        val desiredShow = AchourPreferences.isUserShowCameras(app)
        val desiredSpeak = AchourPreferences.isUserSpeakCameras(app)
        val mode = app.settings.applicationMode ?: ApplicationMode.CAR

        // Apply only to active mode + CAR/DEFAULT so switching modes keeps consistent policy.
        val modes = listOf(mode, ApplicationMode.CAR, ApplicationMode.DEFAULT).distinct()
        if (insideGermany) {
            // Active audible radar warnings are prohibited while driving in Germany (StVO §23 Abs. 1c).
            // Static map icon visibility follows the user's explicit setting.
            modes.forEach { m ->
                app.settings.SHOW_CAMERAS.setModeValue(m, desiredShow)
                if (app.settings.SPEAK_SPEED_CAMERA.getModeValue(m)) {
                    app.settings.SPEAK_SPEED_CAMERA.setModeValue(m, false)
                }
            }
        } else {
            // Outside Germany (or when GPS is unavailable): honor the user's saved preferences directly.
            modes.forEach { m ->
                app.settings.SHOW_CAMERAS.setModeValue(m, desiredShow)
                app.settings.SPEAK_SPEED_CAMERA.setModeValue(m, desiredSpeak)
            }
        }
    }
}
