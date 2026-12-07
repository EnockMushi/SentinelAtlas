package com.sentinelatlas.app.data

data class Flight(
    val hex: String,
    val callsign: String,
    val registration: String = "",
    val lat: Double,
    val lon: Double,
    val altitudeFt: Double?,
    val groundSpeedKt: Double?,
    val trackDeg: Double?,
    val verticalRateFpm: Double?,
    val squawk: String?,
    val aircraftType: String?,
    val category: String?,
    val seenSeconds: Double?,
    val emergency: Boolean
) {
    val label: String get() = callsign.ifBlank { registration.ifBlank { hex.uppercase() } }
}

data class Satellite(
    val noradId: Int,
    val name: String,
    val group: String,
    val lat: Double,
    val lon: Double,
    val altitudeKm: Double,
    val velocityKmS: Double,
    val inclinationDeg: Double,
    val periodMinutes: Double
) {
    val altitudeMeters: Double get() = altitudeKm * 1000.0
}

data class Quake(
    val id: String,
    val magnitude: Double,
    val place: String,
    val lat: Double,
    val lon: Double,
    val depthKm: Double,
    val timeMillis: Long,
    val url: String,
    val tsunami: Boolean
)

data class Vessel(
    val mmsi: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val speedKnots: Double?,
    val courseDeg: Double?,
    val headingDeg: Int?,
    val status: String,
    val updatedMillis: Long
) {
    val label: String get() = name.ifBlank { mmsi }
}

data class Camera(
    val id: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val imageUrl: String,
    val videoUrl: String?,
    val view: String?,
    val source: String
)

data class Place(
    val name: String,
    val lat: Double,
    val lon: Double,
    val kind: String?
)

data class SearchResult(
    val kind: String, // "place" or "flight"
    val title: String,
    val subtitle: String,
    val lat: Double,
    val lon: Double,
    val flight: Flight? = null
)

data class TleSet(
    val name: String,
    val group: String,
    val line1: String,
    val line2: String,
    val noradId: Int,
    val inclinationDeg: Double,
    val periodMinutes: Double
)

enum class SatelliteGroup(
    val id: String,
    val label: String,
    val celestrak: String,
    val cap: Int,
    val color: String
) {
    STATIONS("stations", "Stations", "stations", 60, "#4FE3FF"),
    GPS("gps", "GPS", "gps-ops", 80, "#7CFFB2"),
    WEATHER("weather", "Weather", "weather", 80, "#FFD166"),
    SCIENCE("science", "Science", "science", 80, "#C792EA"),
    STARLINK("starlink", "Starlink", "starlink", 900, "#7AA2FF")
}

data class RadarFrame(val timeSeconds: Long, val path: String)

data class WeatherMap(
    val host: String,
    val radarFrames: List<RadarFrame>,
    val cloudFrames: List<RadarFrame>
)

data class FeedStatus(
    val flights: String = "idle",
    val satellites: String = "idle",
    val quakes: String = "idle",
    val ships: String = "idle",
    val cameras: String = "idle",
    val weather: String = "idle"
)
