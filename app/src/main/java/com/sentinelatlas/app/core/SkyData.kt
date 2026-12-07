package com.sentinelatlas.app.core

import kotlinx.coroutines.flow.MutableStateFlow

data class SkyObserver(val lat: Double, val lon: Double, val name: String)

/** A satellite or aircraft resolved into the observer's local sky. */
data class SkyTarget(
    val id: String,
    val kind: String,
    val label: String,
    val azimuthDeg: Double,
    val altitudeDeg: Double,
    val distanceKm: Double,
    val detail: String
)

/**
 * Process-wide bridge between the live map view model and the AR camera
 * activity. Flows are cheap and let the AR screen keep rendering positions
 * while the map activity is paused.
 */
object SkyData {
    val observer = MutableStateFlow(SkyObserver(-6.7924, 39.2083, "Dar es Salaam"))
    val satellites = MutableStateFlow<List<SkyTarget>>(emptyList())
    val aircraft = MutableStateFlow<List<SkyTarget>>(emptyList())
}
