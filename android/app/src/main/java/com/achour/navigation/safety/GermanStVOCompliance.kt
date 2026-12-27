package com.achour.navigation.safety

/**
 * German Road Traffic Regulations (StVO § 23 Abs. 1c) Compliance Engine.
 *
 * According to German law, devices showing or alerting to speed enforcement
 * cameras (radar traps / Blitzer) are strictly prohibited while driving.
 *
 * This module ensures speed trap warnings are completely disabled:
 * 1. When geographical position is detected within the Federal Republic of Germany.
 * 2. When German locale or safety enforcement preference is enabled.
 */
object GermanStVOCompliance {

    // Bounding box approximate limits for the Federal Republic of Germany
    private const val GERMANY_MIN_LAT = 47.27
    private const val GERMANY_MAX_LAT = 55.06
    private const val GERMANY_MIN_LON = 5.86
    private const val GERMANY_MAX_LON = 15.04

    /**
     * Checks if current GPS coordinates fall within German territory.
     */
    fun isInsideGermany(latitude: Double, longitude: Double): Boolean {
        return latitude in GERMANY_MIN_LAT..GERMANY_MAX_LAT &&
               longitude in GERMANY_MIN_LON..GERMANY_MAX_LON
    }

    /**
     * Determines whether speed camera / radar alerts must be suppressed.
     * Always returns true if within Germany or if the compliance setting is active.
     */
    fun shouldSuppressSpeedCameraAlerts(latitude: Double, longitude: Double, userSettingEnabled: Boolean): Boolean {
        if (userSettingEnabled) return true
        return isInsideGermany(latitude, longitude)
    }
}
