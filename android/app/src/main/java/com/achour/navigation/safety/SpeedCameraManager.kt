package com.achour.navigation.safety

import android.content.Context
import android.util.Log

data class SpeedCameraPoint(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val speedLimitKmh: Int,
    val streetName: String,
    val country: String
)

/**
 * Speed Camera Manager with German StVO § 23 Abs. 1c Compliance.
 *
 * In Germany, using or having active alerts/visuals for speed enforcement cameras
 * while actively driving is illegal. This manager enforces:
 * 1. Zero acoustic / voice warnings for speed cameras anywhere in Germany.
 * 2. Complete suppression of camera markers during active navigation in Germany.
 * 3. Static exploration outside active navigation mode for planning only.
 */
class SpeedCameraManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("achour_nav_settings", Context.MODE_PRIVATE)

    private val offlineCameras = listOf(
        SpeedCameraPoint("de_1", 51.0965, 6.8344, 50, "Kölner Straße / B9, Dormagen", "Germany"),
        SpeedCameraPoint("de_2", 51.1042, 6.8211, 70, "Provinzialstraße, Dormagen", "Germany"),
        SpeedCameraPoint("de_3", 51.2217, 6.7762, 60, "Rheinufertunnel, Düsseldorf", "Germany"),
        SpeedCameraPoint("de_4", 52.5085, 13.3328, 50, "Kurfürstendamm, Berlin", "Germany"),
        SpeedCameraPoint("de_5", 52.5134, 13.3888, 30, "Unter den Linden, Berlin", "Germany"),
        SpeedCameraPoint("dz_1", 36.7538, 3.0588, 80, "Rocade Nord, Alger", "Algeria"),
        SpeedCameraPoint("dz_2", 36.7214, 3.1245, 100, "Autoroute A1, Dar El Beïda", "Algeria"),
        SpeedCameraPoint("tr_1", 41.0082, 28.9784, 70, "Kennedy Caddesi, İstanbul", "Turkey")
    )

    fun isLayerEnabled(): Boolean {
        return prefs.getBoolean("pref_speed_camera_layer", false)
    }

    fun setLayerEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("pref_speed_camera_layer", enabled).apply()
    }

    /**
     * Checks if coordinates fall within Germany.
     */
    fun isInsideGermany(lat: Double, lon: Double): Boolean {
        return lat in 47.27..55.06 && lon in 5.86..15.04
    }

    /**
     * Returns cameras permitted to be displayed on the map.
     * Strictly returns an empty list if currently actively navigating inside Germany.
     */
    fun getVisibleCameras(currentLat: Double, currentLon: Double, isActiveNavigation: Boolean): List<SpeedCameraPoint> {
        if (!isLayerEnabled()) return emptyList()

        if (isInsideGermany(currentLat, currentLon) && isActiveNavigation) {
            // Legal restriction: suppress completely during driving in Germany
            return emptyList()
        }

        return offlineCameras
    }
}
