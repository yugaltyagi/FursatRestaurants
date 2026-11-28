package com.example.fursatrestaurants.util

import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Current Fursat kitchen. Replace this point when a franchise is configured. */
object KitchenDelivery {
    const val LATITUDE = 28.595757
    const val LONGITUDE = 77.309802
    const val MAX_RADIUS_KM = 5.0
    const val AVERAGE_PREPARATION_MINUTES = 12

    // A road-distance factor and average urban speed provide an approximate ETA without live routing.
    private const val ROAD_DISTANCE_FACTOR = 1.3
    private const val AVERAGE_SPEED_KMH = 20.0

    fun distanceKm(latitude: Double, longitude: Double): Double {
        return distanceKm(latitude, longitude, LATITUDE, LONGITUDE)
    }

    fun distanceKm(latitude: Double, longitude: Double, originLatitude: Double, originLongitude: Double): Double {
        val earthRadiusKm = 6371.0
        val lat1 = Math.toRadians(originLatitude)
        val lat2 = Math.toRadians(latitude)
        val deltaLat = Math.toRadians(latitude - originLatitude)
        val deltaLon = Math.toRadians(longitude - originLongitude)
        val a = sin(deltaLat / 2) * sin(deltaLat / 2) +
            cos(lat1) * cos(lat2) * sin(deltaLon / 2) * sin(deltaLon / 2)
        return earthRadiusKm * 2 * kotlin.math.atan2(sqrt(a), sqrt(1 - a))
    }

    fun estimatedTravelMinutes(distanceKm: Double): Int =
        ceil((distanceKm * ROAD_DISTANCE_FACTOR / AVERAGE_SPEED_KMH) * 60)
            .toInt().coerceAtLeast(1)
}
