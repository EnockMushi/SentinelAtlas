package com.sentinelatlas.app.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import com.sentinelatlas.app.core.Geo
import com.sentinelatlas.app.core.LatLon
import com.sentinelatlas.app.data.Camera
import com.sentinelatlas.app.data.Flight
import com.sentinelatlas.app.data.Quake
import com.sentinelatlas.app.data.Satellite
import com.sentinelatlas.app.data.Vessel
import com.sentinelatlas.app.data.WeatherMap
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression as E
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory as P
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/**
 * Owns every map layer. The Compose layer stays declarative: it pushes plain
 * domain lists in, and this class turns them into GeoJSON + MapLibre layers.
 *
 * Only 0..60 satellites / a few hundred aircraft are ever on screen at once,
 * so rebuilding the GeoJSON per refresh is cheap and much simpler than trying
 * to reconcile feature diffs.
 */
class MapController(
    private val mapView: MapView,
    private val initialCenter: LatLon,
    private val onReady: () -> Unit,
    private val onHit: (kind: String, id: String) -> Unit,
    private val onCameraIdle: (lat: Double, lon: Double, zoom: Double) -> Unit,
    private val onAutoRotateChanged: (Boolean) -> Unit
) {
    private var map: MapLibreMap? = null
    private var style: Style? = null
    private var ready = false

    private var flights: List<Flight> = emptyList()
    private var satellites: List<Satellite> = emptyList()
    private var quakes: List<Quake> = emptyList()
    private var ships: List<Vessel> = emptyList()
    private var cameras: List<Camera> = emptyList()
    private var orbit: List<LatLon> = emptyList()
    private var observer: LatLon? = null

    private var selection: Pair<String, String>? = null
    private var follow = false
    private var autoRotating = false

    private var weather: WeatherMap? = null
    private var radarIndex = -1
    private var radarLayerIds: MutableList<String> = ArrayList()
    private var radarSourceIds: MutableList<String> = ArrayList()

    private val handler = Handler(Looper.getMainLooper())
    private val spinRunnable = object : Runnable {
        override fun run() {
            val m = map ?: return
            if (!autoRotating) return
            val position = m.cameraPosition
            m.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder(position)
                        .bearing((position.bearing + 0.18) % 360.0)
                        .build()
                )
            )
            handler.postDelayed(this, 40L)
        }
    }

    init {
        mapView.getMapAsync { map ->
            this.map = map
            configureMap(map)
        }
    }

    private fun configureMap(map: MapLibreMap) {
        map.uiSettings.apply {
            isCompassEnabled = false
            isRotateGesturesEnabled = true
            isTiltGesturesEnabled = true
            isAttributionEnabled = true
            isLogoEnabled = true
        }
        map.setMinZoomPreference(0.4)
        map.setMaxZoomPreference(18.5)
        map.moveCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(initialCenter.lat, initialCenter.lon))
                    .zoom(1.55)
                    .tilt(0.0)
                    .bearing(0.0)
                    .build()
            )
        )
        map.addOnMapClickListener { latLng -> handleClick(latLng); true }
        map.addOnCameraIdleListener {
            val position = map.cameraPosition
            val target = position.target
            if (target != null) {
                onCameraIdle(target.latitude, target.longitude, position.zoom)
            }
        }
        map.addOnCameraMoveStartedListener { reason ->
            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE && autoRotating) {
                autoRotating = false
                handler.removeCallbacks(spinRunnable)
                onAutoRotateChanged(false)
            }
        }
        map.setStyle(Style.Builder().fromJson(MapStyle.JSON)) { loaded ->
            style = loaded
            installIcons(loaded)
            installSources(loaded)
            ready = true
            pushFlights()
            pushSatellites()
            pushQuakes()
            pushShips()
            pushCameras()
            pushObserver()
            pushSelection()
            pushOrbit()
            if (weather != null) rebuildRadar(weather)
            onReady()
        }
    }

    // ---------------------------------------------------------------------
    // Public API
    // ---------------------------------------------------------------------

    fun setFlights(value: List<Flight>) {
        flights = value
        pushFlights()
    }

    fun setSatellites(value: List<Satellite>) {
        satellites = value
        pushSatellites()
        if (follow) followSelection(false)
    }

    fun setQuakes(value: List<Quake>) {
        quakes = value
        pushQuakes()
    }

    fun setShips(value: List<Vessel>) {
        ships = value
        pushShips()
    }

    fun setCameras(value: List<Camera>) {
        cameras = value
        pushCameras()
    }

    fun setOrbit(value: List<LatLon>) {
        orbit = value
        pushOrbit()
    }

    fun setObserver(lat: Double, lon: Double) {
        observer = LatLon(lat, lon)
        pushObserver()
    }

    /** The style always carries terrain data; this only fades the relief shading. */
    fun setReliefVisible(visible: Boolean) {
        val layer = style?.getLayer("hillshade") ?: return
        layer.setProperties(P.visibility(if (visible) "visible" else "none"))
    }

    fun setSelection(kind: String?, id: String?) {
        selection = if (kind.isNullOrBlank() || id.isNullOrBlank()) null else kind to id
        pushSelection()
        if (follow) followSelection(true)
    }

    fun setFollow(enabled: Boolean) {
        follow = enabled
        if (follow) followSelection(true)
    }

    fun setAutoRotate(enabled: Boolean) {
        if (autoRotating == enabled) return
        autoRotating = enabled
        onAutoRotateChanged(enabled)
        handler.removeCallbacks(spinRunnable)
        if (enabled) handler.post(spinRunnable)
    }

    fun focusSelection() = followSelection(true)

    fun flyTo(lat: Double, lon: Double, zoom: Double) {
        val m = map ?: return
        m.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(lat, lon))
                    .zoom(zoom)
                    .tilt(0.0)
                    .bearing(0.0)
                    .build()
            ),
            1100
        )
    }

    fun zoomBy(delta: Double) {
        val m = map ?: return
        val target = (m.cameraPosition.zoom + delta).coerceIn(0.4, 18.5)
        m.animateCamera(CameraUpdateFactory.zoomTo(target), 250)
    }

    fun resetView() {
        follow = false
        map?.animateCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(10.0, 18.0))
                    .zoom(1.5)
                    .tilt(0.0)
                    .bearing(0.0)
                    .build()
            ),
            900
        )
    }

    fun setRadar(mapValue: WeatherMap?, frameIndex: Int) {
        val weatherChanged = mapValue != weather
        weather = mapValue
        if (weatherChanged) {
            rebuildRadar(mapValue)
        }
        applyRadarIndex(frameIndex)
    }

    fun destroy() {
        autoRotating = false
        handler.removeCallbacks(spinRunnable)
        radarLayerIds.clear()
        radarSourceIds.clear()
        ready = false
        style = null
        map = null
    }

    // ---------------------------------------------------------------------
    // Style installation
    // ---------------------------------------------------------------------

    private fun installIcons(style: Style) {
        style.addImage("flight", flightIcon(Color.parseColor("#4FE3FF")))
        style.addImage("flight-emergency", flightIcon(Color.parseColor("#FF5A5F")))
        style.addImage("flight-ground", flightIcon(Color.parseColor("#8FA8B8")))
        style.addImage("satellite", satelliteIcon(Color.parseColor("#4FE3FF")))
        style.addImage("ship", shipIcon(Color.parseColor("#7CFFB2")))
        style.addImage("camera", cameraIcon(Color.parseColor("#FFD166")))
        style.addImage("observer", observerIcon(Color.parseColor("#FFB547")))
    }

    private fun installSources(style: Style) {
        style.addSource(geoSource("flight-src"))
        style.addSource(geoSource("trail-src"))
        style.addSource(geoSource("satellite-src"))
        style.addSource(geoSource("quake-src"))
        style.addSource(geoSource("ship-src"))
        style.addSource(geoSource("camera-src"))
        style.addSource(geoSource("orbit-src"))
        style.addSource(geoSource("grid-src"))
        style.addSource(geoSource("equator-src"))
        style.addSource(geoSource("observer-src"))
        style.addSource(geoSource("selection-src"))

        style.addLayer(
            LineLayer("grid-layer", "grid-src").withProperties(
                P.lineColor("#8FD8FF"),
                P.lineOpacity(0.09f),
                P.lineWidth(0.6f)
            )
        )
        style.addLayer(
            LineLayer("equator-layer", "equator-src").withProperties(
                P.lineColor("#FFB547"),
                P.lineOpacity(0.18f),
                P.lineWidth(0.8f)
            )
        )
        style.addLayer(
            LineLayer("trail-layer", "trail-src").withProperties(
                P.lineColor("#4FE3FF"),
                P.lineOpacity(0.24f),
                P.lineWidth(1.1f)
            )
        )
        style.addLayer(
            SymbolLayer("flights-symbol", "flight-src").withProperties(
                P.iconImage(E.get("icon")),
                P.iconSize(
                    E.interpolate(
                        E.linear(), E.zoom(),
                        E.stop(0, 0.38f), E.stop(4, 0.5f), E.stop(10, 0.72f)
                    )
                ),
                P.iconRotate(E.get("track")),
                P.iconRotationAlignment("map"),
                P.iconAllowOverlap(true),
                P.iconIgnorePlacement(true)
            )
        )
        style.addLayer(
            SymbolLayer("flights-label", "flight-src").apply { setMinZoom(6.2f) }.withProperties(
                P.textField(E.get("label")),
                P.textFont(arrayOf("Open Sans Semibold")),
                P.textSize(10.5f),
                P.textColor("#E7F7FF"),
                P.textHaloColor("#05070E"),
                P.textHaloWidth(1.6f),
                P.textOffset(arrayOf(0f, 1.35f)),
                P.textAllowOverlap(false),
                P.textOptional(true)
            )
        )
        style.addLayer(
            SymbolLayer("satellites-symbol", "satellite-src").withProperties(
                P.iconImage(E.get("icon")),
                P.iconSize(
                    E.interpolate(
                        E.linear(), E.zoom(),
                        E.stop(0, 0.42f), E.stop(4, 0.56f), E.stop(10, 0.8f)
                    )
                ),
                P.iconAllowOverlap(true),
                P.iconIgnorePlacement(true)
            )
        )
        style.addLayer(
            SymbolLayer("satellites-label", "satellite-src").apply { setMinZoom(4.6f) }.withProperties(
                P.textField(E.get("label")),
                P.textFont(arrayOf("Open Sans Semibold")),
                P.textSize(9.5f),
                P.textColor("#BDF3FF"),
                P.textHaloColor("#05070E"),
                P.textHaloWidth(1.4f),
                P.textOffset(arrayOf(0f, 1.3f)),
                P.textOptional(true)
            )
        )
        style.addLayer(
            CircleLayer("quakes-circle", "quake-src").withProperties(
                P.circleRadius(
                    E.interpolate(
                        E.linear(), E.get("mag"),
                        E.stop(1.0f, 3.0f),
                        E.stop(3.5f, 5.5f),
                        E.stop(5.0f, 9.0f),
                        E.stop(7.5f, 17.0f)
                    )
                ),
                P.circleColor(
                    E.interpolate(
                        E.linear(), E.get("mag"),
                        E.stop(1.0f, "#FFD166"),
                        E.stop(4.0f, "#FF8A3D"),
                        E.stop(7.0f, "#FF4D4D")
                    )
                ),
                P.circleOpacity(0.74f),
                P.circleStrokeWidth(1.1f),
                P.circleStrokeColor("#FFF3D6")
            )
        )
        style.addLayer(
            SymbolLayer("ships-symbol", "ship-src").withProperties(
                P.iconImage(E.get("icon")),
                P.iconSize(E.interpolate(E.linear(), E.zoom(), E.stop(0, 0.34f), E.stop(10, 0.6f))),
                P.iconRotate(E.get("track")),
                P.iconRotationAlignment("map"),
                P.iconAllowOverlap(true),
                P.iconIgnorePlacement(true)
            )
        )
        style.addLayer(
            SymbolLayer("cameras-symbol", "camera-src").withProperties(
                P.iconImage(E.get("icon")),
                P.iconSize(E.interpolate(E.linear(), E.zoom(), E.stop(0, 0.4f), E.stop(12, 0.62f))),
                P.iconAllowOverlap(true),
                P.iconIgnorePlacement(true)
            )
        )
        style.addLayer(
            LineLayer("orbit-layer", "orbit-src").withProperties(
                P.lineColor("#4FE3FF"),
                P.lineOpacity(0.9f),
                P.lineWidth(1.6f),
                P.lineDasharray(arrayOf(2f, 1.4f))
            )
        )
        style.addLayer(
            SymbolLayer("observer-symbol", "observer-src").withProperties(
                P.iconImage(E.get("icon")),
                P.iconSize(0.62f),
                P.iconAllowOverlap(true)
            )
        )
        style.addLayer(
            CircleLayer("selection-ring", "selection-src").withProperties(
                P.circleRadius(17f),
                P.circleColor("#00000000"),
                P.circleOpacity(0f),
                P.circleStrokeColor("#FFB547"),
                P.circleStrokeWidth(2.2f)
            )
        )

        style.getSourceAs<GeoJsonSource>("grid-src")?.setGeoJson(graticule())
        style.getSourceAs<GeoJsonSource>("equator-src")?.setGeoJson(equator())
    }

    // ---------------------------------------------------------------------
    // Data -> GeoJSON
    // ---------------------------------------------------------------------

    private fun pushFlights() {
        val style = style ?: return
        val cells = ArrayList<Feature>(flights.size)
        val trails = ArrayList<Feature>()
        for (flight in flights) {
            val point = Point.fromLngLat(flight.lon, flight.lat)
            val feature = Feature.fromGeometry(point)
            val icon = when {
                flight.emergency -> "flight-emergency"
                flight.altitudeFt == 0.0 -> "flight-ground"
                else -> "flight"
            }
            feature.addStringProperty("kind", "flight")
            feature.addStringProperty("id", flight.hex)
            feature.addStringProperty("icon", icon)
            feature.addStringProperty("label", flight.label)
            feature.addNumberProperty("track", flight.trackDeg ?: 0.0)
            feature.addBooleanProperty("emergency", flight.emergency)
            cells += feature

            val speed = flight.groundSpeedKt ?: 0.0
            val track = flight.trackDeg
            if (track != null && speed > 40.0) {
                val km = speed * 1.852 * (3.0 / 60.0)
                val tail = Geo.destination(flight.lat, flight.lon, (track + 180.0) % 360.0, km)
                trails += Feature.fromGeometry(
                    LineString.fromLngLats(
                        listOf(
                            Point.fromLngLat(tail.lon, tail.lat),
                            Point.fromLngLat(flight.lon, flight.lat)
                        )
                    )
                )
            }
        }
        style.getSourceAs<GeoJsonSource>("flight-src")
            ?.setGeoJson(FeatureCollection.fromFeatures(cells))
        style.getSourceAs<GeoJsonSource>("trail-src")
            ?.setGeoJson(FeatureCollection.fromFeatures(trails))
    }

    private fun pushSatellites() {
        val style = style ?: return
        val cells = ArrayList<Feature>(satellites.size)
        for (sat in satellites) {
            val feature = Feature.fromGeometry(Point.fromLngLat(sat.lon, sat.lat))
            feature.addStringProperty("kind", "satellite")
            feature.addStringProperty("id", sat.noradId.toString())
            feature.addStringProperty("icon", "satellite")
            feature.addStringProperty("label", sat.name)
            cells += feature
        }
        style.getSourceAs<GeoJsonSource>("satellite-src")
            ?.setGeoJson(FeatureCollection.fromFeatures(cells))
    }

    private fun pushQuakes() {
        val style = style ?: return
        val cells = ArrayList<Feature>(quakes.size)
        for (quake in quakes) {
            val feature = Feature.fromGeometry(Point.fromLngLat(quake.lon, quake.lat))
            feature.addStringProperty("kind", "quake")
            feature.addStringProperty("id", quake.id)
            feature.addNumberProperty("mag", quake.magnitude)
            cells += feature
        }
        style.getSourceAs<GeoJsonSource>("quake-src")
            ?.setGeoJson(FeatureCollection.fromFeatures(cells))
    }

    private fun pushShips() {
        val style = style ?: return
        val cells = ArrayList<Feature>(ships.size)
        for (ship in ships) {
            val feature = Feature.fromGeometry(Point.fromLngLat(ship.lon, ship.lat))
            feature.addStringProperty("kind", "ship")
            feature.addStringProperty("id", ship.mmsi)
            feature.addStringProperty("icon", "ship")
            feature.addNumberProperty("track", ship.courseDeg ?: ship.headingDeg?.toDouble() ?: 0.0)
            cells += feature
        }
        style.getSourceAs<GeoJsonSource>("ship-src")
            ?.setGeoJson(FeatureCollection.fromFeatures(cells))
    }

    private fun pushCameras() {
        val style = style ?: return
        val cells = ArrayList<Feature>(cameras.size)
        for (camera in cameras) {
            val feature = Feature.fromGeometry(Point.fromLngLat(camera.lon, camera.lat))
            feature.addStringProperty("kind", "camera")
            feature.addStringProperty("id", camera.id)
            feature.addStringProperty("icon", "camera")
            cells += feature
        }
        style.getSourceAs<GeoJsonSource>("camera-src")
            ?.setGeoJson(FeatureCollection.fromFeatures(cells))
    }

    private fun pushObserver() {
        val style = style ?: return
        val position = observer ?: return
        val feature = Feature.fromGeometry(Point.fromLngLat(position.lon, position.lat))
        feature.addStringProperty("kind", "observer")
        feature.addStringProperty("id", "observer")
        feature.addStringProperty("icon", "observer")
        style.getSourceAs<GeoJsonSource>("observer-src")
            ?.setGeoJson(FeatureCollection.fromFeatures(listOf(feature)))
    }

    private fun pushOrbit() {
        val style = style ?: return
        val source = style.getSourceAs<GeoJsonSource>("orbit-src") ?: return
        if (orbit.size < 2) {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
            return
        }
        val points = orbit.map { Point.fromLngLat(it.lon, it.lat) }
        source.setGeoJson(FeatureCollection.fromFeatures(listOf(Feature.fromGeometry(LineString.fromLngLats(points)))))
    }

    private fun pushSelection() {
        val style = style ?: return
        val source = style.getSourceAs<GeoJsonSource>("selection-src") ?: return
        val position = selectionPoint() ?: run {
            source.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
            return
        }
        source.setGeoJson(
            FeatureCollection.fromFeatures(
                listOf(Feature.fromGeometry(Point.fromLngLat(position.lon, position.lat)))
            )
        )
    }

    private fun selectionPoint(): LatLon? {
        val (kind, id) = selection ?: return null
        return when (kind) {
            "flight" -> flights.firstOrNull { it.hex == id }?.let { LatLon(it.lat, it.lon) }
            "satellite" -> satellites.firstOrNull { it.noradId.toString() == id }?.let { LatLon(it.lat, it.lon) }
            "quake" -> quakes.firstOrNull { it.id == id }?.let { LatLon(it.lat, it.lon) }
            "ship" -> ships.firstOrNull { it.mmsi == id }?.let { LatLon(it.lat, it.lon) }
            "camera" -> cameras.firstOrNull { it.id == id }?.let { LatLon(it.lat, it.lon) }
            "observer" -> observer
            else -> null
        }
    }

    private fun followSelection(force: Boolean) {
        val m = map ?: return
        val position = selectionPoint() ?: return
        val kind = selection?.first ?: return
        val currentZoom = m.cameraPosition.zoom
        val targetZoom = when {
            currentZoom >= 4.0 && !force -> currentZoom
            kind == "flight" -> 7.2
            kind == "satellite" -> 3.2
            kind == "camera" -> 12.5
            kind == "ship" -> 8.0
            else -> 5.5
        }
        val update = CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder()
                .target(LatLng(position.lat, position.lon))
                .zoom(targetZoom)
                .tilt(0.0)
                .bearing(0.0)
                .build()
        )
        if (force) m.animateCamera(update, 900) else m.moveCamera(update)
    }

    // ---------------------------------------------------------------------
    // Radar
    // ---------------------------------------------------------------------

    private fun rebuildRadar(mapValue: WeatherMap?) {
        val style = style ?: return
        for (id in radarLayerIds) style.removeLayer(id)
        for (id in radarSourceIds) style.removeSource(id)
        radarLayerIds = ArrayList()
        radarSourceIds = ArrayList()
        radarIndex = -1
        if (mapValue == null) return

        val frames = mapValue.radarFrames
        if (frames.isEmpty()) return

        frames.forEachIndexed { index, frame ->
            val url = "${mapValue.host}${frame.path}/256/{z}/{x}/{y}/2/1_1.png"
            val sourceId = "radar-src-$index"
            val layerId = "radar-layer-$index"
            runCatching {
                style.addSource(RasterSource(sourceId, url, 256))
                style.addLayerBelow(
                    RasterLayer(layerId, sourceId).withProperties(
                        P.rasterOpacity(0f),
                        P.rasterFadeDuration(0f)
                    ),
                    "labels"
                )
                radarSourceIds += sourceId
                radarLayerIds += layerId
            }
        }
    }

    private fun applyRadarIndex(index: Int) {
        val style = style ?: return
        if (radarLayerIds.isEmpty()) {
            radarIndex = index
            return
        }
        if (index == radarIndex) return
        radarIndex = index
        radarLayerIds.forEachIndexed { i, id ->
            val layer = style.getLayerAs<RasterLayer>(id) ?: return@forEachIndexed
            layer.setProperties(P.rasterOpacity(if (i == index) 0.68f else 0f))
        }
    }

    // ---------------------------------------------------------------------
    // Interaction
    // ---------------------------------------------------------------------

    private fun handleClick(latLng: LatLng) {
        val m = map ?: return
        val point = m.projection.toScreenLocation(latLng)
        val features = m.queryRenderedFeatures(
            point,
            "flights-symbol",
            "flights-label",
            "satellites-symbol",
            "satellites-label",
            "quakes-circle",
            "ships-symbol",
            "cameras-symbol",
            "observer-symbol"
        )
        val hit = features.firstOrNull()
        if (hit == null) {
            onHit("", "")
            return
        }
        onHit(hit.getStringProperty("kind") ?: "", hit.getStringProperty("id") ?: "")
    }

    // ---------------------------------------------------------------------
    // Icons & static geometry
    // ---------------------------------------------------------------------

    private fun flightIcon(color: Int): Bitmap {
        val size = 64
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        val path = Path().apply {
            moveTo(size / 2f, size * 0.05f)
            lineTo(size * 0.9f, size * 0.92f)
            lineTo(size * 0.5f, size * 0.74f)
            lineTo(size * 0.1f, size * 0.92f)
            close()
        }
        canvas.drawPath(path, paint)
        paint.color = Color.parseColor("#05070E")
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3.0f
        canvas.drawPath(path, paint)
        return bitmap
    }

    private fun satelliteIcon(color: Int): Bitmap {
        val size = 64
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        canvas.drawRect(size * 0.08f, size * 0.4f, size * 0.32f, size * 0.6f, paint)
        canvas.drawRect(size * 0.68f, size * 0.4f, size * 0.92f, size * 0.6f, paint)
        canvas.drawRect(size * 0.4f, size * 0.36f, size * 0.6f, size * 0.64f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2.5f
        paint.color = Color.parseColor("#05070E")
        canvas.drawRect(size * 0.08f, size * 0.4f, size * 0.32f, size * 0.6f, paint)
        canvas.drawRect(size * 0.68f, size * 0.4f, size * 0.92f, size * 0.6f, paint)
        return bitmap
    }

    private fun shipIcon(color: Int): Bitmap {
        val size = 64
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        val path = Path().apply {
            moveTo(size / 2f, size * 0.08f)
            lineTo(size * 0.78f, size * 0.86f)
            lineTo(size / 2f, size * 0.7f)
            lineTo(size * 0.22f, size * 0.86f)
            close()
        }
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = Color.parseColor("#05070E")
        canvas.drawPath(path, paint)
        return bitmap
    }

    private fun cameraIcon(color: Int): Bitmap {
        val size = 64
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.parseColor("#05070E")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(6f, 12f, 58f, 54f), 10f, 10f, paint)
        paint.color = color
        canvas.drawCircle(32f, 33f, 16f, paint)
        paint.color = Color.parseColor("#05070E")
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        canvas.drawCircle(32f, 33f, 16f, paint)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(32f, 33f, 6f, paint)
        return bitmap
    }

    private fun observerIcon(color: Int): Bitmap {
        val size = 64
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 3.4f
        }
        canvas.drawCircle(32f, 32f, 19f, paint)
        canvas.drawCircle(32f, 32f, 4.5f, paint)
        canvas.drawLine(32f, 6f, 32f, 20f, paint)
        canvas.drawLine(32f, 44f, 32f, 58f, paint)
        canvas.drawLine(6f, 32f, 20f, 32f, paint)
        canvas.drawLine(44f, 32f, 58f, 32f, paint)
        return bitmap
    }

    private fun graticule(): FeatureCollection {
        val features = ArrayList<Feature>()
        var lon = -180
        while (lon < 180) {
            val points = ArrayList<Point>()
            var lat = -80
            while (lat <= 80) {
                points += Point.fromLngLat(lon.toDouble(), lat.toDouble())
                lat += 4
            }
            features += Feature.fromGeometry(LineString.fromLngLats(points))
            lon += 15
        }
        var lat = -75
        while (lat < 75) {
            val points = ArrayList<Point>()
            var longitude = -180
            while (longitude <= 180) {
                points += Point.fromLngLat(longitude.toDouble(), lat.toDouble())
                longitude += 4
            }
            features += Feature.fromGeometry(LineString.fromLngLats(points))
            lat += 15
        }
        return FeatureCollection.fromFeatures(features)
    }

    private fun equator(): FeatureCollection {
        val points = ArrayList<Point>()
        var lon = -180
        while (lon <= 180) {
            points += Point.fromLngLat(lon.toDouble(), 0.0)
            lon += 2
        }
        return FeatureCollection.fromFeatures(
            listOf(Feature.fromGeometry(LineString.fromLngLats(points)))
        )
    }

    private fun geoSource(id: String): GeoJsonSource =
        GeoJsonSource(id).apply { setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>())) }
}
