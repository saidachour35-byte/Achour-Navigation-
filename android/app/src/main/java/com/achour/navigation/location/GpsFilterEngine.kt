package com.achour.navigation.location

import android.location.Location
import android.os.SystemClock
import kotlin.math.*

/**
 * Advanced 2D Kalman Filter + Dead Reckoning Engine
 * Specially designed for Chinese Android Head Units (Allwinner, Rockchip, MTK, ESSGOO)
 * to eliminate:
 * 1. Shaky / jumping GPS pointer caused by cheap GPS dongles.
 * 2. Visual lag where voice announces turn before the car icon reaches the corner.
 * 3. 0-to-360 degree bearing glitch.
 */
class GpsFilterEngine {

    data class FilteredPosition(
        val latitude: Double,
        val longitude: Double,
        val bearing: Float,
        val speedKmh: Float,
        val accuracyMeters: Float,
        val isExtrapolated: Boolean, // Dead reckoning active
        val signalConfidence: Float // 0.0 to 1.0 (shows GPS strength accurately)
    )

    // Filter state
    private var lat: Double = 0.0
    private var lon: Double = 0.0
    private var variance: Double = -1.0 // -1 indicates uninitialized
    private var lastSpeedMps: Float = 0f
    private var smoothedBearing: Float = 0f
    private var lastUpdateTimeMs: Long = 0L
    private var lastRawLocationTimeMs: Long = 0L

    // Process noise Q: how quickly actual driving speed/position can change
    private val processNoise = 3.0 // meters^2 / sec

    // Maximum dead-reckoning extrapolation window before warning driver of GPS outage
    private val maxExtrapolationMs = 4000L

    // Maximum realistic car speed in m/s (approx 220 km/h = 61 m/s)
    private val maxSpeedMps = 65f

    /**
     * Ingests a new raw Android Location from GPS hardware.
     */
    fun processRawLocation(rawLocation: Location): FilteredPosition {
        val now = SystemClock.elapsedRealtime()
        val accuracy = if (rawLocation.hasAccuracy()) rawLocation.accuracy else 25f

        // Initial measurement
        if (variance < 0) {
            lat = rawLocation.latitude
            lon = rawLocation.longitude
            variance = accuracy.toDouble() * accuracy.toDouble()
            lastUpdateTimeMs = now
            lastRawLocationTimeMs = now
            smoothedBearing = if (rawLocation.hasBearing()) rawLocation.bearing else 0f
            lastSpeedMps = if (rawLocation.hasSpeed()) rawLocation.speed else 0f

            return FilteredPosition(
                latitude = lat,
                longitude = lon,
                bearing = smoothedBearing,
                speedKmh = lastSpeedMps * 3.6f,
                accuracyMeters = accuracy,
                isExtrapolated = false,
                signalConfidence = calculateConfidence(accuracy, 0L)
            )
        }

        val dtSec = (now - lastUpdateTimeMs) / 1000.0
        lastUpdateTimeMs = now
        lastRawLocationTimeMs = now

        // Check for sudden teleportation jumps (faulty GPS fix)
        val distToRaw = distanceBetween(lat, lon, rawLocation.latitude, rawLocation.longitude)
        val impliedSpeed = distToRaw / max(dtSec, 0.1)

        // If jump implies speed > 240 km/h with high uncertainty, reject jump to prevent pointer flying away
        if (impliedSpeed > maxSpeedMps && accuracy > 35f) {
            return extrapolatePosition(now)
        }

        // Kalman Prediction Step
        variance += dtSec * processNoise

        // Kalman Measurement Update Step
        val measurementVariance = (accuracy * accuracy).toDouble()
        val kalmanGain = variance / (variance + measurementVariance)

        // Update coordinates
        lat += kalmanGain * (rawLocation.latitude - lat)
        lon += kalmanGain * (rawLocation.longitude - lon)
        variance *= (1.0 - kalmanGain)

        // Speed update with moving average
        val currentSpeed = if (rawLocation.hasSpeed()) rawLocation.speed else (distToRaw / max(dtSec, 0.1)).toFloat()
        lastSpeedMps = (lastSpeedMps * 0.4f) + (currentSpeed.coerceIn(0f, maxSpeedMps) * 0.6f)

        // Smooth bearing transition (circular interpolation)
        if (rawLocation.hasBearing() && lastSpeedMps > 1.2f) { // only update bearing when car is actually moving
            smoothedBearing = smoothAngle(smoothedBearing, rawLocation.bearing, 0.35f)
        }

        return FilteredPosition(
            latitude = lat,
            longitude = lon,
            bearing = smoothedBearing,
            speedKmh = lastSpeedMps * 3.6f,
            accuracyMeters = sqrt(variance).toFloat(),
            isExtrapolated = false,
            signalConfidence = calculateConfidence(accuracy, 0L)
        )
    }

    /**
     * Generates a high-frequency (e.g., 60fps) smooth extrapolated frame between GPS ticks.
     * Prevents the pointer from lagging or stuttering on 1Hz head units.
     */
    fun extrapolatePosition(currentTimeMs: Long = SystemClock.elapsedRealtime()): FilteredPosition {
        if (variance < 0) {
            return FilteredPosition(0.0, 0.0, 0f, 0f, 999f, true, 0f)
        }

        val dtMs = currentTimeMs - lastUpdateTimeMs
        val gpsAgeMs = currentTimeMs - lastRawLocationTimeMs

        // If no raw GPS for longer than maxExtrapolationMs, stop dead reckoning and signal weak GPS
        if (gpsAgeMs > maxExtrapolationMs || lastSpeedMps < 0.5f) {
            return FilteredPosition(
                latitude = lat,
                longitude = lon,
                bearing = smoothedBearing,
                speedKmh = 0f,
                accuracyMeters = sqrt(variance).toFloat() + (gpsAgeMs / 1000f * 5f),
                isExtrapolated = true,
                signalConfidence = calculateConfidence(sqrt(variance).toFloat(), gpsAgeMs)
            )
        }

        val dtSec = dtMs / 1000.0
        lastUpdateTimeMs = currentTimeMs

        // Project latitude and longitude using current heading and velocity vector
        val distanceTraveledMeters = lastSpeedMps * dtSec
        val bearingRad = Math.toRadians(smoothedBearing.toDouble())
        val deltaLat = (distanceTraveledMeters * cos(bearingRad)) / 111139.0
        val deltaLon = (distanceTraveledMeters * sin(bearingRad)) / (111139.0 * cos(Math.toRadians(lat)))

        lat += deltaLat
        lon += deltaLon

        // Increase uncertainty slightly during extrapolation
        variance += dtSec * processNoise

        return FilteredPosition(
            latitude = lat,
            longitude = lon,
            bearing = smoothedBearing,
            speedKmh = lastSpeedMps * 3.6f,
            accuracyMeters = sqrt(variance).toFloat(),
            isExtrapolated = true,
            signalConfidence = calculateConfidence(sqrt(variance).toFloat(), gpsAgeMs)
        )
    }

    private fun calculateConfidence(accuracy: Float, ageMs: Long): Float {
        var conf = when {
            accuracy < 10f -> 1.0f
            accuracy < 25f -> 0.8f
            accuracy < 50f -> 0.5f
            else -> 0.2f
        }
        if (ageMs > 2000L) {
            conf *= 0.5f
        }
        return conf.coerceIn(0f, 1f)
    }

    private fun smoothAngle(current: Float, target: Float, alpha: Float): Float {
        var diff = (target - current) % 360f
        if (diff < -180f) diff += 360f
        if (diff > 180f) diff -= 360f
        return (current + diff * alpha + 360f) % 360f
    }

    private fun distanceBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0 // Earth radius in meters
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }
}
