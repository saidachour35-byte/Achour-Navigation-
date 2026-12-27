package com.achour.navigation.routing

/**
 * Navigation Profile and Routing Settings for Achour Navigation.
 * Persists user vehicle type, avoidance rules, and route optimization.
 */
enum class VehicleType {
    CAR,
    TRUCK,
    MOTORCYCLE,
    BICYCLE,
    PEDESTRIAN
}

enum class RouteOptimization {
    FASTEST,
    SHORTEST
}

data class NavigationPreferences(
    val vehicleType: VehicleType = VehicleType.CAR,
    val avoidHighways: Boolean = false,
    val avoidTolls: Boolean = false,
    val avoidFerries: Boolean = false,
    val avoidUnpaved: Boolean = false,
    val optimization: RouteOptimization = RouteOptimization.FASTEST
)
