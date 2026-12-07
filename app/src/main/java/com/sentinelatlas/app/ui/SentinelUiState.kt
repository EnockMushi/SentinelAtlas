package com.sentinelatlas.app.ui

import com.sentinelatlas.app.core.LatLon
import com.sentinelatlas.app.core.Prefs
import com.sentinelatlas.app.core.SettingsState
import com.sentinelatlas.app.data.Camera
import com.sentinelatlas.app.data.Flight
import com.sentinelatlas.app.data.Quake
import com.sentinelatlas.app.data.Satellite
import com.sentinelatlas.app.data.SearchResult
import com.sentinelatlas.app.data.Vessel
import com.sentinelatlas.app.data.WeatherMap

enum class LayerKey { FLIGHTS, SATELLITES, QUAKES, WEATHER, SHIPS, CAMERAS }

data class Selection(val kind: String, val id: String)

data class MapFocus(
    val token: Long,
    val lat: Double,
    val lon: Double,
    val zoom: Double
)

data class SentinelUiState(
    val settings: SettingsState = SettingsState(),
    val flights: List<Flight> = emptyList(),
    val satellites: List<Satellite> = emptyList(),
    val quakes: List<Quake> = emptyList(),
    val ships: List<Vessel> = emptyList(),
    val cameras: List<Camera> = emptyList(),
    val weather: WeatherMap? = null,
    val radarIndex: Int = 0,
    val orbit: List<LatLon> = emptyList(),
    val observer: LatLon = LatLon(-6.7924, 39.2083),
    val observerName: String = "Dar es Salaam",
    val updated: Map<String, Long> = emptyMap(),
    val offline: Set<String> = emptySet(),
    val status: Map<String, String> = emptyMap(),
    val selection: Selection? = null,
    val follow: Boolean = false,
    val focus: MapFocus? = null,
    val searchResults: List<SearchResult> = emptyList(),
    val searching: Boolean = false,
    val message: String? = null
) {
    val selectedFlight: Flight?
        get() = selection?.takeIf { it.kind == "flight" }?.let { sel -> flights.firstOrNull { it.hex == sel.id } }

    val selectedSatellite: Satellite?
        get() = selection?.takeIf { it.kind == "satellite" }
            ?.let { sel -> satellites.firstOrNull { it.noradId.toString() == sel.id } }

    val selectedQuake: Quake?
        get() = selection?.takeIf { it.kind == "quake" }?.let { sel -> quakes.firstOrNull { it.id == sel.id } }

    val selectedShip: Vessel?
        get() = selection?.takeIf { it.kind == "ship" }?.let { sel -> ships.firstOrNull { it.mmsi == sel.id } }

    val selectedCamera: Camera?
        get() = selection?.takeIf { it.kind == "camera" }?.let { sel -> cameras.firstOrNull { it.id == sel.id } }

    val activeRadarFrames: Int get() = weather?.radarFrames?.size ?: 0

    fun updatedLabel(feed: String): String? {
        val millis = updated[feed] ?: return null
        val minutes = ((System.currentTimeMillis() - millis) / 60_000L).coerceAtLeast(0)
        val suffix = if (feed in offline) " · cached" else ""
        return when {
            minutes < 1 -> "now$suffix"
            minutes < 60 -> "${minutes}m$suffix"
            else -> "${minutes / 60}h$suffix"
        }
    }

    fun isLayerOn(layer: LayerKey): Boolean = when (layer) {
        LayerKey.FLIGHTS -> settings.flights
        LayerKey.SATELLITES -> settings.satellites
        LayerKey.QUAKES -> settings.quakes
        LayerKey.WEATHER -> settings.weather
        LayerKey.SHIPS -> settings.ships
        LayerKey.CAMERAS -> settings.cameras
    }
}

fun Prefs.toUiState(): SentinelUiState {
    val loaded = load()
    return SentinelUiState(
        settings = loaded,
        observer = LatLon(loaded.observerLat, loaded.observerLon),
        observerName = loaded.observerName
    )
}
