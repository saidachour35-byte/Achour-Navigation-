package com.achour.navigation.routing

import android.location.Location
import kotlin.math.*

/**
 * Route calculation and guidance engine.
 * Computes road itineraries, manages turn maneuver cues,
 * and detects route deviation to trigger automatic recalculation.
 */
class AchourRoutingEngine {

    enum class ManeuverType {
        START,
        STRAIGHT,
        TURN_SLIGHT_LEFT,
        TURN_LEFT,
        TURN_SHARP_LEFT,
        TURN_SLIGHT_RIGHT,
        TURN_RIGHT,
        TURN_SHARP_RIGHT,
        ROUNDABOUT_ENTER,
        HIGHWAY_EXIT,
        U_TURN,
        ARRIVE
    }

    data class ManeuverStep(
        val type: ManeuverType,
        val instructionText: String,
        val streetName: String,
        val distanceToNextMeters: Double,
        val targetLat: Double,
        val targetLon: Double
    )

    data class ActiveRoute(
        val polylinePoints: List<Pair<Double, Double>>,
        val steps: List<ManeuverStep>,
        val totalDistanceMeters: Double,
        val totalDurationSeconds: Int,
        val destinationName: String
    )

    private var currentRoute: ActiveRoute? = null
    private var currentStepIndex: Int = 0

    // Threshold in meters to consider the vehicle off-route and trigger recalculation
    private val offRouteThresholdMeters = 35.0

    fun setActiveRoute(route: ActiveRoute) {
        this.currentRoute = route
        this.currentStepIndex = 0
    }

    fun clearRoute() {
        this.currentRoute = null
        this.currentStepIndex = 0
    }

    fun hasActiveRoute(): Boolean = currentRoute != null

    /**
     * Evaluates current car position against the active route.
     * Returns:
     * - needsRecalculation: Boolean if deviated from path
     * - nextManeuver: Upcoming turn instruction
     * - distanceToManeuver: Meters until next turn
     * - remainingDistanceMeters
     * - remainingSeconds
     */
    data class NavigationProgress(
        val needsRecalculation: Boolean,
        val currentStep: ManeuverStep?,
        val distanceToStepMeters: Double,
        val remainingDistanceMeters: Double,
        val remainingDurationSeconds: Int,
        val isArrived: Boolean
    )

    fun updateVehicleProgress(carLat: Double, carLon: Double): NavigationProgress {
        val route = currentRoute ?: return NavigationProgress(
            needsRecalculation = false,
            currentStep = null,
            distanceToStepMeters = 0.0,
            remainingDistanceMeters = 0.0,
            remainingDurationSeconds = 0,
            isArrived = false
        )

        // 1. Check minimum distance to route polyline
        var minDistanceToPolyline = Double.MAX_VALUE
        for (point in route.polylinePoints) {
            val dist = distanceMeters(carLat, carLon, point.first, point.second)
            if (dist < minDistanceToPolyline) {
                minDistanceToPolyline = dist
            }
        }

        // Off-route detected!
        if (minDistanceToPolyline > offRouteThresholdMeters) {
            return NavigationProgress(
                needsRecalculation = true,
                currentStep = null,
                distanceToStepMeters = 0.0,
                remainingDistanceMeters = route.totalDistanceMeters,
                remainingDurationSeconds = route.totalDurationSeconds,
                isArrived = false
            )
        }

        // 2. Check advance through steps
        if (currentStepIndex < route.steps.size) {
            val step = route.steps[currentStepIndex]
            val distToStep = distanceMeters(carLat, carLon, step.targetLat, step.targetLon)

            // If within 15 meters of maneuver point, advance to next instruction
            if (distToStep < 18.0 && currentStepIndex < route.steps.size - 1) {
                currentStepIndex++
            }

            val isArrived = currentStepIndex >= route.steps.size - 1 && distToStep < 20.0

            return NavigationProgress(
                needsRecalculation = false,
                currentStep = route.steps[currentStepIndex],
                distanceToStepMeters = distToStep,
                remainingDistanceMeters = max(0.0, distToStep),
                remainingDurationSeconds = max(0, (distToStep / 13.8).toInt()), // approx 50 km/h average
                isArrived = isArrived
            )
        }

        return NavigationProgress(
            needsRecalculation = false,
            currentStep = null,
            distanceToStepMeters = 0.0,
            remainingDistanceMeters = 0.0,
            remainingDurationSeconds = 0,
            isArrived = true
        )
    }

    private fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }
}
