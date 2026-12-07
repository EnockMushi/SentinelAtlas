package com.sentinelatlas.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sentinelatlas.app.alerts.Alerts
import com.sentinelatlas.app.core.Geo
import com.sentinelatlas.app.core.LatLon
import com.sentinelatlas.app.core.Loaded
import com.sentinelatlas.app.core.Prefs
import com.sentinelatlas.app.core.SettingsState
import com.sentinelatlas.app.core.SkyData
import com.sentinelatlas.app.core.SkyObserver
import com.sentinelatlas.app.core.SkyTarget
import com.sentinelatlas.app.data.CamerasRepository
import com.sentinelatlas.app.data.Flight
import com.sentinelatlas.app.data.FlightsRepository
import com.sentinelatlas.app.data.QuakesRepository
import com.sentinelatlas.app.data.SatelliteGroup
import com.sentinelatlas.app.data.SatelliteTracker
import com.sentinelatlas.app.data.SatellitesRepository
import com.sentinelatlas.app.data.SearchRepository
import com.sentinelatlas.app.data.SearchResult
import com.sentinelatlas.app.data.ShipsRepository
import com.sentinelatlas.app.data.TleSet
import com.sentinelatlas.app.data.Vessel
import com.sentinelatlas.app.data.WeatherMap
import com.sentinelatlas.app.data.WeatherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

class SentinelViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = Prefs(application)
    private val flightsRepository = FlightsRepository(application)
    private val quakesRepository = QuakesRepository(application)
    private val satellitesRepository = SatellitesRepository(application)
    private val camerasRepository = CamerasRepository(application)
    private val weatherRepository = WeatherRepository(application)
    private val searchRepository = SearchRepository()
    private val tracker = SatelliteTracker()

    private val _state = MutableStateFlow(prefs.toUiState())
    val state: StateFlow<SentinelUiState> = _state.asStateFlow()

    private var flightsJob: Job? = null
    private var quakesJob: Job? = null
    private var weatherJob: Job? = null
    private var camerasJob: Job? = null
    private var satelliteJob: Job? = null
    private var satelliteTickJob: Job? = null
    private var radarAnimJob: Job? = null
    private var searchJob: Job? = null
    private var orbitJob: Job? = null
    private var shipsPruneJob: Job? = null

    private var shipsRepository: ShipsRepository? = null
    private val ships = LinkedHashMap<String, Vessel>()
    private var shipsCenter: LatLon? = null
    private var shipsSpan = 0.0
    private var lastShipsConnect = 0L

    private var cameraCenter = LatLon(_state.value.observer.lat, _state.value.observer.lon)
    private var cameraZoom = 1.55
    private var flightsCenter = cameraCenter
    private var flightsLoading = false
    private var lastFlightsTrigger = 0L
    private var tleSets: List<TleSet> = emptyList()
    private var focusToken = 0L

    init {
        syncSkyObserver()
        startSatelliteLoop()
        startSatelliteTick()
        restartFlights()
        restartQuakes()
        restartWeather()
        restartCameras()
        if (_state.value.settings.ships) startShips()
    }

    // ---------------------------------------------------------------------
    // Camera / selection
    // ---------------------------------------------------------------------

    fun onCameraIdle(lat: Double, lon: Double, zoom: Double) {
        cameraCenter = LatLon(lat, lon)
        cameraZoom = zoom
        val current = _state.value
        if (current.settings.flights) {
            val moved = Geo.distanceKm(flightsCenter, cameraCenter)
            val elapsed = System.currentTimeMillis() - lastFlightsTrigger
            val minMove = if (zoom >= 6.0) 35.0 else if (zoom >= 4.0) 90.0 else 180.0
            if (moved > minMove || elapsed > 45_000L) {
                flightsCenter = cameraCenter
                lastFlightsTrigger = System.currentTimeMillis()
                viewModelScope.launch { loadFlights(flightsCenter, radiusForZoom(zoom)) }
            }
        }
        if (current.settings.ships) connectShips(force = false)
    }

    fun select(kind: String, id: String) {
        if (kind.isBlank() || id.isBlank()) {
            clearSelection()
            return
        }
        _state.update { it.copy(selection = Selection(kind, id), follow = false) }
        orbitJob?.cancel()
        if (kind != "satellite") {
            _state.update { it.copy(orbit = emptyList()) }
            return
        }
        val norad = id.toIntOrNull() ?: return
        val set = tleSets.firstOrNull { it.noradId == norad }
        if (set == null) {
            _state.update { it.copy(orbit = emptyList()) }
            return
        }
        orbitJob = viewModelScope.launch {
            val path = withContext(Dispatchers.Default) { tracker.orbitPath(set) }
            if (_state.value.selection?.kind == "satellite" && _state.value.selection?.id == id) {
                _state.update { it.copy(orbit = path) }
            }
        }
    }

    fun clearSelection() {
        _state.update { it.copy(selection = null, follow = false, orbit = emptyList()) }
        orbitJob?.cancel()
    }

    fun setFollow(enabled: Boolean) {
        if (enabled && _state.value.selection == null) {
            _state.update { it.copy(message = "Tap a target on the map first") }
            return
        }
        _state.update { it.copy(follow = enabled) }
    }

    fun focusObserver() {
        val s = _state.value
        fly(s.observer.lat, s.observer.lon, 7.0)
    }

    fun fly(lat: Double, lon: Double, zoom: Double) {
        focusToken += 1
        _state.update { it.copy(focus = MapFocus(focusToken, lat, lon, zoom)) }
    }

    // ---------------------------------------------------------------------
    // Layers & settings
    // ---------------------------------------------------------------------

    fun setLayer(layer: LayerKey, enabled: Boolean) {
        val current = _state.value.settings
        val updated = when (layer) {
            LayerKey.FLIGHTS -> current.copy(flights = enabled)
            LayerKey.SATELLITES -> current.copy(satellites = enabled)
            LayerKey.QUAKES -> current.copy(quakes = enabled)
            LayerKey.WEATHER -> current.copy(weather = enabled)
            LayerKey.SHIPS -> current.copy(ships = enabled)
            LayerKey.CAMERAS -> current.copy(cameras = enabled)
        }
        persist(updated)
        when (layer) {
            LayerKey.FLIGHTS -> restartFlights()
            LayerKey.SATELLITES -> {
                if (enabled) {
                    val snapshot = tracker.snapshot()
                    _state.update { it.copy(satellites = snapshot) }
                } else {
                    _state.update { it.copy(satellites = emptyList()) }
                }
            }
            LayerKey.QUAKES -> restartQuakes()
            LayerKey.WEATHER -> restartWeather()
            LayerKey.SHIPS -> if (enabled) startShips() else stopShips()
            LayerKey.CAMERAS -> restartCameras()
        }
    }

    fun setSatelliteGroups(groups: Set<String>) {
        val valid = groups.filter { id -> SatelliteGroup.entries.any { it.id == id } }.toSet()
        val next = valid.ifEmpty { setOf(SatelliteGroup.STATIONS.id) }
        persist(_state.value.settings.copy(satelliteGroups = next))
        satelliteJob?.cancel()
        startSatelliteLoop()
    }

    fun setUnitsMetric(metric: Boolean) {
        persist(_state.value.settings.copy(unitsMetric = metric))
    }

    fun setRefreshSeconds(seconds: Int) {
        val value = seconds.coerceIn(5, 60)
        persist(_state.value.settings.copy(refreshSeconds = value))
        restartFlights()
    }

    fun setTerrain(enabled: Boolean) {
        persist(_state.value.settings.copy(terrain = enabled))
    }

    fun setAisKey(key: String) {
        persist(_state.value.settings.copy(aisKey = key.trim()))
        if (_state.value.settings.ships) startShips()
    }

    fun setAlertsEnabled(enabled: Boolean) {
        persist(_state.value.settings.copy(alertsEnabled = enabled))
        Alerts.schedule(getApplication(), enabled)
        _state.update {
            it.copy(
                message = if (enabled) "Pass alerts scheduled" else "Pass alerts off"
            )
        }
    }

    fun setRadarPlaying(playing: Boolean) {
        persist(_state.value.settings.copy(radarPlaying = playing))
        if (!playing) {
            val last = (_state.value.weather?.radarFrames?.size ?: 0) - 1
            if (last >= 0) _state.update { it.copy(radarIndex = last) }
        }
        startRadarAnimation()
    }

    fun toggleRadarPlaying() {
        setRadarPlaying(!_state.value.settings.radarPlaying)
    }

    fun setObserver(lat: Double, lon: Double, name: String) {
        lat.coerceIn(-85.0, 85.0)
        lon.coerceIn(-180.0, 180.0)
        prefs.setObserver(lat, lon, name)
        _state.update {
            it.copy(
                observer = LatLon(lat, lon),
                observerName = name,
                settings = it.settings.copy(observerLat = lat, observerLon = lon, observerName = name)
            )
        }
        syncSkyObserver()
        updateSky(tracker.snapshot())
    }

    fun refreshAll() {
        val s = _state.value
        _state.update {
            it.copy(
                message = "Refreshing live feeds",
                status = it.status + ("flights" to "loading") + ("quakes" to "loading")
            )
        }
        if (s.settings.flights) {
            viewModelScope.launch { loadFlights(flightsCenter, radiusForZoom(cameraZoom), manual = true) }
        }
        if (s.settings.quakes) viewModelScope.launch { loadQuakes(manual = true) }
        if (s.settings.weather) viewModelScope.launch { loadWeather(manual = true) }
        if (s.settings.cameras) viewModelScope.launch { loadCameras(manual = true) }
        if (s.settings.ships) connectShips(force = true)
        satelliteJob?.cancel()
        startSatelliteLoop(manual = true)
    }

    // ---------------------------------------------------------------------
    // Search
    // ---------------------------------------------------------------------

    fun search(query: String) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _state.update { it.copy(searchResults = emptyList(), searching = false) }
            return
        }
        _state.update { it.copy(searching = true, searchResults = emptyList()) }
        searchJob = viewModelScope.launch {
            val localFlights = matchFlights(trimmed)
            val remoteFlights = runCatching { flightsRepository.search(trimmed) }.getOrDefault(emptyList())
            val mergedFlights = LinkedHashMap<String, Flight>()
            (localFlights + remoteFlights).forEach { f ->
                val key = f.hex.ifBlank { f.callsign + f.registration }
                if (key.isNotBlank()) mergedFlights[key] = f
            }
            val flightResults = mergedFlights.values.take(8).map { f ->
                SearchResult(
                    kind = "flight",
                    title = f.label,
                    subtitle = listOfNotNull(
                        f.registration.takeIf { it.isNotBlank() },
                        f.hex.takeIf { it.isNotBlank() }?.let { "HEX ${it.uppercase()}" },
                        f.aircraftType,
                        f.altitudeFt?.let { "%.0f ft".format(it) }
                    ).joinToString(" · "),
                    lat = f.lat,
                    lon = f.lon,
                    flight = f
                )
            }

            val placeResults = runCatching { searchRepository.search(trimmed) }
                .getOrDefault(emptyList())
                .map { p ->
                    SearchResult(
                        kind = "place",
                        title = p.name,
                        subtitle = listOfNotNull(p.kind, "%.4f, %.4f".format(p.lat, p.lon)).joinToString(" · "),
                        lat = p.lat,
                        lon = p.lon
                    )
                }

            val results = (flightResults + placeResults).take(12)
            _state.update {
                it.copy(
                    searchResults = results,
                    searching = false,
                    message = if (results.isEmpty()) "No places or flights found for \"$trimmed\"" else it.message
                )
            }
        }
    }

    private fun matchFlights(query: String): List<Flight> {
        val q = query.trim().uppercase()
        if (q.length < 2) return emptyList()
        return _state.value.flights.filter { f ->
            f.callsign.uppercase().contains(q) ||
                f.hex.uppercase().contains(q) ||
                f.registration.uppercase().contains(q)
        }.take(8)
    }

    fun clearSearch() {
        searchJob?.cancel()
        _state.update { it.copy(searchResults = emptyList(), searching = false) }
    }

    fun chooseSearchResult(result: SearchResult) {
        _state.update { it.copy(searchResults = emptyList(), searching = false) }
        val flight = result.flight
        if (result.kind == "flight" && flight != null) {
            val key = flight.hex.ifBlank { flight.callsign + flight.registration }
            _state.update { state ->
                val exists = state.flights.any { (it.hex.ifBlank { it.callsign + it.registration }) == key }
                if (exists) state else state.copy(flights = listOf(flight) + state.flights)
            }
            select("flight", flight.hex)
            fly(flight.lat, flight.lon, 8.5)
            return
        }
        fly(result.lat, result.lon, 9.0)
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    // ---------------------------------------------------------------------
    // Feed loops
    // ---------------------------------------------------------------------

    private fun persist(updated: SettingsState) {
        prefs.save(updated)
        _state.update { it.copy(settings = updated) }
    }

    private fun restartFlights() {
        flightsJob?.cancel()
        if (!_state.value.settings.flights) {
            _state.update { it.copy(flights = emptyList()) }
            return
        }
        flightsCenter = cameraCenter
        flightsJob = viewModelScope.launch {
            while (isActive) {
                loadFlights(flightsCenter, radiusForZoom(cameraZoom))
                delay(_state.value.settings.refreshSeconds * 1000L)
            }
        }
    }

    private suspend fun loadFlights(center: LatLon, radiusNm: Int, manual: Boolean = false) {
        if (flightsLoading) return
        flightsLoading = true
        _state.update { it.copy(status = it.status + ("flights" to "loading")) }
        try {
            val loaded = flightsRepository.fetch(center.lat, center.lon, radiusNm)
            _state.update { mergeFeed(it, "flights", loaded) { state -> state.copy(flights = loaded.data) } }
        } catch (t: Throwable) {
            feedError("flights", t, manual)
        } finally {
            flightsLoading = false
        }
    }

    private fun restartQuakes() {
        quakesJob?.cancel()
        if (!_state.value.settings.quakes) {
            _state.update { it.copy(quakes = emptyList()) }
            return
        }
        quakesJob = viewModelScope.launch {
            while (isActive) {
                loadQuakes()
                delay(5 * 60_000L)
            }
        }
    }

    private suspend fun loadQuakes(manual: Boolean = false) {
        _state.update { it.copy(status = it.status + ("quakes" to "loading")) }
        try {
            val loaded = quakesRepository.fetch()
            _state.update { mergeFeed(it, "quakes", loaded) { state -> state.copy(quakes = loaded.data) } }
        } catch (t: Throwable) {
            feedError("quakes", t, manual)
        }
    }

    private fun restartWeather() {
        weatherJob?.cancel()
        radarAnimJob?.cancel()
        if (!_state.value.settings.weather) {
            _state.update { it.copy(weather = null, radarIndex = 0) }
            return
        }
        weatherJob = viewModelScope.launch {
            while (isActive) {
                loadWeather()
                delay(5 * 60_000L)
            }
        }
    }

    private suspend fun loadWeather(manual: Boolean = false) {
        _state.update { it.copy(status = it.status + ("weather" to "loading")) }
        try {
            val loaded = weatherRepository.fetch()
            _state.update { state ->
                val merged = mergeFeed(state, "weather", loaded) { target ->
                    target.copy(
                        weather = loaded.data,
                        radarIndex = (loaded.data.radarFrames.size - 1).coerceAtLeast(0)
                    )
                }
                merged
            }
            startRadarAnimation()
        } catch (t: Throwable) {
            feedError("weather", t, manual)
        }
    }

    private fun startRadarAnimation() {
        radarAnimJob?.cancel()
        val current = _state.value
        if (!current.settings.weather || !current.settings.radarPlaying) return
        radarAnimJob = viewModelScope.launch {
            while (isActive) {
                delay(700)
                val frames = _state.value.weather?.radarFrames?.size ?: 0
                if (frames <= 1) continue
                _state.update { it.copy(radarIndex = (it.radarIndex + 1) % frames) }
            }
        }
    }

    private fun restartCameras() {
        camerasJob?.cancel()
        if (!_state.value.settings.cameras) {
            _state.update { it.copy(cameras = emptyList()) }
            return
        }
        camerasJob = viewModelScope.launch {
            while (isActive) {
                loadCameras()
                delay(10 * 60_000L)
            }
        }
    }

    private suspend fun loadCameras(manual: Boolean = false) {
        _state.update { it.copy(status = it.status + ("cameras" to "loading")) }
        try {
            val loaded = camerasRepository.fetch()
            _state.update { mergeFeed(it, "cameras", loaded) { state -> state.copy(cameras = loaded.data) } }
        } catch (t: Throwable) {
            feedError("cameras", t, manual)
        }
    }

    private fun startSatelliteLoop(manual: Boolean = false) {
        satelliteJob = viewModelScope.launch {
            while (isActive) {
                loadSatellites(manual = manual)
                delay(6 * 60 * 60 * 1000L)
            }
        }
    }

    private suspend fun loadSatellites(manual: Boolean = false) {
        _state.update { it.copy(status = it.status + ("satellites" to "loading")) }
        try {
            val groups = _state.value.settings.satelliteGroups
            val loaded = satellitesRepository.fetch(groups)
            tleSets = loaded.data
            tracker.update(loaded.data)
            _state.update { mergeFeed(it, "satellites", loaded) { state -> state.copy(satellites = emptyList()) } }
            val snapshot = withContext(Dispatchers.Default) { tracker.snapshot() }
            if (_state.value.settings.satellites) {
                _state.update { it.copy(satellites = snapshot) }
            }
            updateSky(snapshot)
        } catch (t: Throwable) {
            feedError("satellites", t, manual)
        }
    }

    private fun startSatelliteTick() {
        satelliteTickJob = viewModelScope.launch {
            while (isActive) {
                if (tracker.count > 0) {
                    val snapshot = withContext(Dispatchers.Default) { tracker.snapshot() }
                    if (_state.value.settings.satellites) {
                        _state.update { it.copy(satellites = snapshot) }
                    }
                    updateSky(snapshot)
                }
                delay(3000)
            }
        }
    }

    private fun radiusForZoom(zoom: Double): Int = when {
        zoom >= 10.0 -> 30
        zoom >= 8.0 -> 60
        zoom >= 6.0 -> 120
        zoom >= 4.5 -> 180
        else -> 250
    }

    // ---------------------------------------------------------------------
    // Ships
    // ---------------------------------------------------------------------

    private fun startShips() {
        stopShips()
        if (!_state.value.settings.ships) return
        val key = _state.value.settings.aisKey
        if (key.isBlank()) {
            _state.update {
                it.copy(
                    status = it.status + ("ships" to "key required"),
                    message = "Add a free AISStream.io key in Settings to see live ships"
                )
            }
            return
        }
        shipsRepository = ShipsRepository(
            apiKey = key,
            onVessel = { vessel ->
                viewModelScope.launch(Dispatchers.Main.immediate) { addVessel(vessel) }
            },
            onStatus = { status ->
                _state.update { it.copy(status = it.status + ("ships" to status)) }
            }
        )
        shipsCenter = null
        connectShips(force = true)
        shipsPruneJob = viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                pruneShips()
            }
        }
    }

    private fun connectShips(force: Boolean) {
        val repository = shipsRepository ?: return
        val span = when {
            cameraZoom >= 9.0 -> 0.5
            cameraZoom >= 7.0 -> 1.2
            cameraZoom >= 5.0 -> 3.0
            else -> 7.0
        }
        val now = System.currentTimeMillis()
        val moved = shipsCenter?.let { Geo.distanceKm(it, cameraCenter) } ?: Double.MAX_VALUE
        val shouldReconnect = force || span != shipsSpan ||
            moved > span * 111.0 * 0.6 || now - lastShipsConnect > 120_000L
        if (!shouldReconnect) return
        shipsCenter = cameraCenter
        shipsSpan = span
        lastShipsConnect = now
        repository.connect(cameraCenter.lat, cameraCenter.lon, span)
    }

    private fun addVessel(vessel: Vessel) {
        ships[vessel.mmsi] = vessel
        if (ships.size > 900) {
            val oldest = ships.values.minByOrNull { it.updatedMillis } ?: return
            ships.remove(oldest.mmsi)
        }
        val values = ships.values.sortedByDescending { it.updatedMillis }
        _state.update {
            it.copy(
                ships = values,
                updated = it.updated + ("ships" to System.currentTimeMillis()),
                status = it.status + ("ships" to "live")
            )
        }
    }

    private fun pruneShips() {
        val cutoff = System.currentTimeMillis() - 10 * 60_000L
        val stale = ships.values.filter { it.updatedMillis < cutoff }.map { it.mmsi }
        if (stale.isEmpty()) return
        stale.forEach { ships.remove(it) }
        _state.update { it.copy(ships = ships.values.sortedByDescending { v -> v.updatedMillis }) }
    }

    private fun stopShips() {
        shipsRepository?.close()
        shipsRepository = null
        shipsPruneJob?.cancel()
        shipsPruneJob = null
        ships.clear()
        shipsCenter = null
        shipsSpan = 0.0
        _state.update {
            it.copy(
                ships = emptyList(),
                status = it.status + ("ships" to if (it.settings.ships) "off" else "off")
            )
        }
    }

    // ---------------------------------------------------------------------
    // AR bridge
    // ---------------------------------------------------------------------

    private fun syncSkyObserver() {
        val current = _state.value
        SkyData.observer.value = SkyObserver(current.observer.lat, current.observer.lon, current.observerName)
    }

    private fun updateSky(snapshot: List<com.sentinelatlas.app.data.Satellite>) {
        val current = _state.value
        val observer = current.observer

        val satelliteTargets = snapshot.mapNotNull { sat ->
            val look = Geo.azAlt(observer.lat, observer.lon, sat.lat, sat.lon, sat.altitudeMeters)
            if (look.altitudeDeg < -8.0) return@mapNotNull null
            val ground = Geo.distanceKm(observer.lat, observer.lon, sat.lat, sat.lon)
            val distance = sqrt(ground * ground + sat.altitudeKm * sat.altitudeKm)
            SkyTarget(
                id = sat.noradId.toString(),
                kind = "satellite",
                label = sat.name,
                azimuthDeg = look.azimuthDeg,
                altitudeDeg = look.altitudeDeg,
                distanceKm = distance,
                detail = "%.0f km up · %.2f km/s".format(sat.altitudeKm, sat.velocityKmS)
            )
        }
        SkyData.satellites.value = satelliteTargets

        val aircraftTargets = current.flights.mapNotNull { flight ->
            val altitudeFt = flight.altitudeFt ?: return@mapNotNull null
            val ground = Geo.distanceKm(observer.lat, observer.lon, flight.lat, flight.lon)
            if (ground > 150.0) return@mapNotNull null
            val look = Geo.azAlt(
                observer.lat,
                observer.lon,
                flight.lat,
                flight.lon,
                altitudeFt * 0.3048
            )
            if (look.altitudeDeg < 0.0) return@mapNotNull null
            SkyTarget(
                id = flight.hex,
                kind = "flight",
                label = flight.label,
                azimuthDeg = look.azimuthDeg,
                altitudeDeg = look.altitudeDeg,
                distanceKm = ground,
                detail = "%.0f ft · %s".format(
                    altitudeFt,
                    flight.groundSpeedKt?.let { "%.0f kt".format(it) } ?: "airborne"
                )
            )
        }
        SkyData.aircraft.value = aircraftTargets
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private fun statusOf(loaded: Loaded<*>): String = if (loaded.fromCache) "cached" else "live"

    private fun <T> mergeFeed(
        state: SentinelUiState,
        feed: String,
        loaded: Loaded<T>,
        apply: (SentinelUiState) -> SentinelUiState
    ): SentinelUiState {
        val withData = apply(state)
        return withData.copy(
            updated = withData.updated + (feed to loaded.updatedMillis),
            offline = if (loaded.fromCache) withData.offline + feed else withData.offline - feed,
            status = withData.status + (feed to statusOf(loaded))
        )
    }

    private fun feedError(feed: String, error: Throwable, manual: Boolean) {
        _state.update {
            it.copy(
                status = it.status + (feed to "error"),
                message = if (manual) {
                    "$feed feed failed: ${error.message ?: "network error"}"
                } else {
                    it.message
                }
            )
        }
    }

    override fun onCleared() {
        shipsRepository?.close()
        super.onCleared()
    }
}
