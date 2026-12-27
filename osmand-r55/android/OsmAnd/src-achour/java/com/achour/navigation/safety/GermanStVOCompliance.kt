package com.achour.navigation.safety

import net.osmand.plus.OsmandApplication
import net.osmand.plus.settings.backend.ApplicationMode

/**
 * German Road Traffic Regulations (StVO § 23 Abs. 1c) Compliance Engine.
 *
 * Ensures speed trap / radar warnings (Blitzer) are disabled automatically
 * when driving inside Germany or when strict StVO enforcement is active.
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
    fun shouldSuppressSpeedCameraAlerts(
        latitude: Double,
        longitude: Double,
        userSettingEnabled: Boolean
    ): Boolean {
        if (userSettingEnabled) return true
        return isInsideGermany(latitude, longitude)
    }

    @JvmStatic
    fun enforceOsmAndCompliance(app: OsmandApplication, latitude: Double?, longitude: Double?) {
        val insideGermany = latitude != null && longitude != null && isInsideGermany(latitude, longitude)
        val localeDe = app.settings.PREFERRED_LOCALE.get().orEmpty().startsWith("de")
        if (insideGermany || localeDe) {
            val mode = app.settings.applicationMode ?: ApplicationMode.CAR
            if (app.settings.SHOW_CAMERAS.getModeValue(mode)) {
                app.settings.SHOW_CAMERAS.setModeValue(mode, false)
            }
            if (app.settings.SPEAK_SPEED_CAMERA.getModeValue(mode)) {
                app.settings.SPEAK_SPEED_CAMERA.setModeValue(mode, false)
            }
        }
    }
}
