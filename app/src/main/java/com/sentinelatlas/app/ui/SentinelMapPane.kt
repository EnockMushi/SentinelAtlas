package com.sentinelatlas.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sentinelatlas.app.core.LatLon
import com.sentinelatlas.app.map.MapController
import org.maplibre.android.maps.MapView

/**
 * Hosts the MapLibre view and keeps it in sync with the UI state. MapView has
 * its own lifecycle contract, so events are forwarded explicitly.
 */
@Composable
fun SentinelMapPane(
    state: SentinelUiState,
    autoRotate: Boolean,
    onAutoRotateChanged: (Boolean) -> Unit,
    onControllerReady: (MapController) -> Unit,
    onSelect: (kind: String, id: String) -> Unit,
    onCameraIdle: (lat: Double, lon: Double, zoom: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mapView = remember {
        MapView(context).apply { onCreate(null) }
    }

    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnCameraIdle by rememberUpdatedState(onCameraIdle)
    val currentOnAutoRotateChanged by rememberUpdatedState(onAutoRotateChanged)

    val controller = remember(mapView) {
        MapController(
            mapView = mapView,
            initialCenter = LatLon(state.observer.lat, state.observer.lon),
            onReady = { },
            onHit = { kind, id -> currentOnSelect(kind, id) },
            onCameraIdle = { lat, lon, zoom -> currentOnCameraIdle(lat, lon, zoom) },
            onAutoRotateChanged = { currentOnAutoRotateChanged(it) }
        )
    }

    LaunchedEffect(controller) {
        onControllerReady(controller)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onStart()
        mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.destroy()
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    AndroidView(factory = { mapView }, modifier = modifier)

    LaunchedEffect(state.flights) { controller.setFlights(state.flights) }
    LaunchedEffect(state.satellites) { controller.setSatellites(state.satellites) }
    LaunchedEffect(state.quakes) { controller.setQuakes(state.quakes) }
    LaunchedEffect(state.ships) { controller.setShips(state.ships) }
    LaunchedEffect(state.cameras) { controller.setCameras(state.cameras) }
    LaunchedEffect(state.orbit) { controller.setOrbit(state.orbit) }
    LaunchedEffect(state.observer) { controller.setObserver(state.observer.lat, state.observer.lon) }
    LaunchedEffect(state.selection) {
        controller.setSelection(state.selection?.kind, state.selection?.id)
    }
    LaunchedEffect(state.follow) { controller.setFollow(state.follow) }
    LaunchedEffect(state.weather, state.radarIndex) {
        controller.setRadar(state.weather, state.radarIndex)
    }
    LaunchedEffect(state.settings.terrain) { controller.setReliefVisible(state.settings.terrain) }
    LaunchedEffect(state.focus?.token) {
        state.focus?.let { controller.flyTo(it.lat, it.lon, it.zoom) }
    }
    LaunchedEffect(autoRotate) { controller.setAutoRotate(autoRotate) }
}
