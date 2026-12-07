package com.sentinelatlas.app.core

import android.content.Context

data class SettingsState(
    val flights: Boolean = true,
    val satellites: Boolean = true,
    val quakes: Boolean = true,
    val weather: Boolean = false,
    val ships: Boolean = false,
    val cameras: Boolean = false,
    val satelliteGroups: Set<String> = setOf("stations", "gps"),
    val unitsMetric: Boolean = true,
    val refreshSeconds: Int = 10,
    val aisKey: String = "",
    val alertsEnabled: Boolean = false,
    val observerLat: Double = -6.7924,
    val observerLon: Double = 39.2083,
    val observerName: String = "Dar es Salaam",
    val radarPlaying: Boolean = false,
    val terrain: Boolean = true
)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("sentinel_atlas", Context.MODE_PRIVATE)

    fun load(): SettingsState = SettingsState(
        flights = sp.getBoolean("flights", true),
        satellites = sp.getBoolean("satellites", true),
        quakes = sp.getBoolean("quakes", true),
        weather = sp.getBoolean("weather", false),
        ships = sp.getBoolean("ships", false),
        cameras = sp.getBoolean("cameras", false),
        satelliteGroups = sp.getString("satellite_groups", "stations,gps")
            ?.split(',')?.filter { it.isNotBlank() }?.toSet() ?: setOf("stations", "gps"),
        unitsMetric = sp.getBoolean("units_metric", true),
        refreshSeconds = sp.getInt("refresh_seconds", 10).coerceIn(5, 60),
        aisKey = sp.getString("ais_key", "").orEmpty(),
        alertsEnabled = sp.getBoolean("alerts", false),
        observerLat = sp.getFloat("observer_lat", -6.7924f).toDouble(),
        observerLon = sp.getFloat("observer_lon", 39.2083f).toDouble(),
        observerName = sp.getString("observer_name", "Dar es Salaam").orEmpty(),
        radarPlaying = sp.getBoolean("radar_playing", false),
        terrain = sp.getBoolean("terrain", true)
    )

    fun save(state: SettingsState) {
        sp.edit()
            .putBoolean("flights", state.flights)
            .putBoolean("satellites", state.satellites)
            .putBoolean("quakes", state.quakes)
            .putBoolean("weather", state.weather)
            .putBoolean("ships", state.ships)
            .putBoolean("cameras", state.cameras)
            .putString("satellite_groups", state.satelliteGroups.joinToString(","))
            .putBoolean("units_metric", state.unitsMetric)
            .putInt("refresh_seconds", state.refreshSeconds)
            .putString("ais_key", state.aisKey)
            .putBoolean("alerts", state.alertsEnabled)
            .putFloat("observer_lat", state.observerLat.toFloat())
            .putFloat("observer_lon", state.observerLon.toFloat())
            .putString("observer_name", state.observerName)
            .putBoolean("radar_playing", state.radarPlaying)
            .putBoolean("terrain", state.terrain)
            .apply()
    }

    fun setObserver(lat: Double, lon: Double, name: String) {
        sp.edit()
            .putFloat("observer_lat", lat.toFloat())
            .putFloat("observer_lon", lon.toFloat())
            .putString("observer_name", name)
            .apply()
    }
}
