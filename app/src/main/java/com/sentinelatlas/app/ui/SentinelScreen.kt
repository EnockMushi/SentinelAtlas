package com.sentinelatlas.app.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsBoat
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.SatelliteAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sentinelatlas.app.ar.SkyArActivity
import com.sentinelatlas.app.core.Geo
import com.sentinelatlas.app.core.Net
import com.sentinelatlas.app.data.Camera
import com.sentinelatlas.app.data.Flight
import com.sentinelatlas.app.data.Quake
import com.sentinelatlas.app.data.Satellite
import com.sentinelatlas.app.data.SatelliteGroup
import com.sentinelatlas.app.data.Vessel
import com.sentinelatlas.app.map.MapController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val utcTime = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US).withZone(ZoneOffset.UTC)
private val utcShort = DateTimeFormatter.ofPattern("HH:mm", Locale.US).withZone(ZoneOffset.UTC)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SentinelScreen(
    viewModel: SentinelViewModel,
    onRequestLocation: () -> Unit,
    onLocate: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var controller by remember { mutableStateOf<MapController?>(null) }
    var spinning by remember { mutableStateOf(false) }
    var showLayers by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        if (state.message != null) {
            delay(4600)
            viewModel.clearMessage()
        }
    }

    Box(Modifier.fillMaxSize().background(Hud.Space)) {
        SentinelMapPane(
            state = state,
            autoRotate = spinning,
            onAutoRotateChanged = { spinning = it },
            onControllerReady = { controller = it },
            onSelect = { kind, id -> viewModel.select(kind, id) },
            onCameraIdle = viewModel::onCameraIdle
        )

        Box(
            Modifier
                .fillMaxWidth()
                .height(190.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Hud.Space.copy(alpha = 0.94f), Hud.Space.copy(alpha = 0.0f))
                    )
                )
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(260.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Hud.Space.copy(alpha = 0.0f), Hud.Space.copy(alpha = 0.95f))
                    )
                )
        )

        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            TopBar(
                state = state,
                onSearch = { showSearch = true },
                onLayers = { showLayers = true },
                onSettings = { showSettings = true }
            )
            Spacer(Modifier.weight(1f))
            BottomConsole(
                state = state,
                onToggleLayer = viewModel::setLayer,
                onFlyCamera = { controller?.focusSelection() },
                onFollow = { viewModel.setFollow(!state.follow) },
                onCloseSelection = viewModel::clearSelection,
                onAr = { context.startActivity(Intent(context, SkyArActivity::class.java)) },
                onRefresh = viewModel::refreshAll
            )
        }

        StatsRail(
            state = state,
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 14.dp, top = 84.dp)
        )

        MapControls(
            spinning = spinning,
            hasSelection = state.selection != null,
            onReset = {
                spinning = false
                controller?.resetView()
            },
            onZoomIn = { controller?.zoomBy(1.0) },
            onZoomOut = { controller?.zoomBy(-1.0) },
            onSpin = { spinning = !spinning },
            onLocate = {
                onLocate()
                viewModel.focusObserver()
            },
            onCenter = { controller?.focusSelection() },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(end = 12.dp)
        )

        AnimatedVisibility(
            visible = state.message != null,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 82.dp, start = 18.dp, end = 18.dp)
        ) {
            MessageBanner(text = state.message.orEmpty(), onClose = viewModel::clearMessage)
        }
    }

    if (showLayers) {
        LayersSheet(state = state, viewModel = viewModel, onDismiss = { showLayers = false })
    }
    if (showSettings) {
        SettingsSheet(
            state = state,
            viewModel = viewModel,
            onDismiss = { showSettings = false },
            onRequestLocation = onRequestLocation
        )
    }
    if (showSearch) {
        SearchSheet(
            state = state,
            onQuery = viewModel::search,
            onPick = {
                viewModel.chooseSearchResult(it)
                showSearch = false
            },
            onDismiss = {
                showSearch = false
                viewModel.clearSearch()
            }
        )
    }
}

// ---------------------------------------------------------------------------
// Header / instruments
// ---------------------------------------------------------------------------

@Composable
private fun TopBar(
    state: SentinelUiState,
    onSearch: () -> Unit,
    onLayers: () -> Unit,
    onSettings: () -> Unit
) {
    val now by produceState(Instant.now()) {
        while (true) {
            value = Instant.now()
            delay(1000)
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandMark()
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "SENTINEL ATLAS",
                    style = MaterialTheme.typography.titleLarge,
                    color = Hud.Text
                )
                Text(
                    "${state.observerName.uppercase(Locale.US)} · ${utcTime.format(now)} UTC",
                    style = MaterialTheme.typography.labelSmall,
                    color = Hud.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusPill(state)
            IconButton(onClick = onSearch) {
                Icon(Icons.Outlined.Search, contentDescription = "Search", tint = Hud.Text)
            }
            IconButton(onClick = onLayers) {
                Icon(Icons.Outlined.Layers, contentDescription = "Layers", tint = Hud.Text)
            }
            IconButton(onClick = onSettings) {
                Icon(Icons.Outlined.Tune, contentDescription = "Settings", tint = Hud.Text)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(5.dp).background(Hud.Cyan, CircleShape))
            Spacer(Modifier.width(6.dp))
            Text(
                "GLOBAL OBSERVATION GRID",
                style = MaterialTheme.typography.labelSmall,
                color = Hud.CyanDim
            )
            Spacer(Modifier.weight(1f))
            Text(
                "NO FACIAL RECOGNITION · NO INDIVIDUAL TRACKING",
                style = MaterialTheme.typography.labelSmall,
                color = Hud.Muted.copy(alpha = 0.7f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BrandMark() {
    Canvas(Modifier.size(36.dp)) {
        val center = Offset(size.width / 2, size.height / 2)
        drawCircle(color = Hud.Cyan.copy(alpha = 0.16f), radius = size.minDimension / 2)
        drawCircle(color = Hud.Cyan, radius = size.minDimension / 2 - 1.5f, style = Stroke(1.4f))
        drawCircle(color = Hud.Amber, radius = 3.4f, center = center)
        drawLine(Hud.Cyan, Offset(center.x, 2f), Offset(center.x, 9f), 1.2f)
        drawLine(Hud.Cyan, Offset(center.x, size.height - 9f), Offset(center.x, size.height - 2f), 1.2f)
        drawLine(Hud.Cyan, Offset(2f, center.y), Offset(9f, center.y), 1.2f)
        drawLine(Hud.Cyan, Offset(size.width - 9f, center.y), Offset(size.width - 2f, center.y), 1.2f)
    }
}

@Composable
private fun StatusPill(state: SentinelUiState) {
    val errors = state.status.values.count { it == "error" }
    val live = state.status.values.count { it == "live" || it == "connecting" || it == "loading" }
    val (label, color) = when {
        errors > 0 -> "PARTIAL" to Hud.Amber
        live > 0 -> "LIVE" to Hud.Green
        else -> "STANDBY" to Hud.Muted
    }
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(6.dp).background(color, CircleShape))
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = color
            )
        }
    }
}

@Composable
private fun StatsRail(state: SentinelUiState, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        StatChip(Icons.Outlined.Flight, "AIR", state.flights.size, Hud.Cyan, state.settings.flights)
        StatChip(Icons.Outlined.SatelliteAlt, "ORBIT", state.satellites.size, Hud.Cyan, state.settings.satellites)
        StatChip(Icons.Outlined.Public, "QUAKE", state.quakes.size, Hud.Amber, state.settings.quakes)
        if (state.settings.ships) {
            StatChip(Icons.Outlined.DirectionsBoat, "SEA", state.ships.size, Hud.Green, true)
        }
        if (state.settings.cameras) {
            StatChip(Icons.Outlined.CameraAlt, "CAM", state.cameras.size, Hud.Amber, true)
        }
        if (state.settings.weather) {
            StatChip(
                Icons.Outlined.Public,
                "RADAR",
                state.activeRadarFrames,
                Hud.CyanDim,
                state.settings.weather
            )
        }
    }
}

@Composable
private fun StatChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: Int,
    color: Color,
    active: Boolean
) {
    val tone = if (active) color else Hud.Muted.copy(alpha = 0.45f)
    Surface(
        color = Hud.Panel,
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(1.dp, tone.copy(alpha = 0.24f))
    ) {
        Row(
            Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tone, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = Hud.Muted)
            Spacer(Modifier.width(7.dp))
            Text(
                value.toString().padStart(3, '0'),
                style = MaterialTheme.typography.labelSmall,
                color = tone,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun MapControls(
    spinning: Boolean,
    hasSelection: Boolean,
    onReset: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onSpin: () -> Unit,
    onLocate: () -> Unit,
    onCenter: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        HudButton(Icons.Outlined.Public, "Reset globe", onReset)
        HudButton(Icons.Outlined.Add, "Zoom in", onZoomIn)
        HudButton(Icons.Outlined.Remove, "Zoom out", onZoomOut)
        HudButton(Icons.Outlined.Sync, "Auto rotate", onSpin, active = spinning)
        HudButton(Icons.Outlined.MyLocation, "Observer", onLocate)
        if (hasSelection) {
            HudButton(Icons.Outlined.Explore, "Center target", onCenter, active = true)
        }
    }
}

@Composable
private fun HudButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    active: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) Hud.Cyan.copy(alpha = 0.18f) else Hud.Panel,
        border = BorderStroke(
            1.dp,
            if (active) Hud.Cyan.copy(alpha = 0.7f) else Hud.Stroke
        ),
        modifier = Modifier.size(42.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = description,
                tint = if (active) Hud.Cyan else Hud.Text,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Bottom console
// ---------------------------------------------------------------------------

@Composable
private fun BottomConsole(
    state: SentinelUiState,
    onToggleLayer: (LayerKey, Boolean) -> Unit,
    onFlyCamera: () -> Unit,
    onFollow: () -> Unit,
    onCloseSelection: () -> Unit,
    onAr: () -> Unit,
    onRefresh: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        AnimatedVisibility(
            visible = state.selection != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            SelectionCard(
                state = state,
                onFly = onFlyCamera,
                onFollow = onFollow,
                onClose = onCloseSelection
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            LayerPill("AIR", state.flights.size, state.settings.flights, Hud.Cyan) {
                onToggleLayer(LayerKey.FLIGHTS, !state.settings.flights)
            }
            LayerPill("ORBIT", state.satellites.size, state.settings.satellites, Hud.Cyan) {
                onToggleLayer(LayerKey.SATELLITES, !state.settings.satellites)
            }
            LayerPill("QUAKE", state.quakes.size, state.settings.quakes, Hud.Amber) {
                onToggleLayer(LayerKey.QUAKES, !state.settings.quakes)
            }
            LayerPill(
                "RADAR",
                state.activeRadarFrames,
                state.settings.weather,
                Hud.CyanDim
            ) {
                onToggleLayer(LayerKey.WEATHER, !state.settings.weather)
            }
            LayerPill("SEA", state.ships.size, state.settings.ships, Hud.Green) {
                onToggleLayer(LayerKey.SHIPS, !state.settings.ships)
            }
            LayerPill("CAMS", state.cameras.size, state.settings.cameras, Hud.Amber) {
                onToggleLayer(LayerKey.CAMERAS, !state.settings.cameras)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = onAr,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Hud.Cyan.copy(alpha = 0.14f),
                    contentColor = Hud.Cyan
                ),
                border = BorderStroke(1.dp, Hud.Cyan.copy(alpha = 0.55f)),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 14.dp,
                    vertical = 9.dp
                )
            ) {
                Icon(Icons.Outlined.Explore, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text("SKY FINDER", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onRefresh,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Hud.Panel,
                    contentColor = Hud.Text
                ),
                border = BorderStroke(1.dp, Hud.Stroke),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 12.dp,
                    vertical = 9.dp
                )
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("REFRESH", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.weight(1f))
            Text(
                "BUILT BY ENOCK MUSHI",
                style = MaterialTheme.typography.labelSmall,
                color = Hud.Muted.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
private fun LayerPill(
    label: String,
    count: Int,
    active: Boolean,
    color: Color,
    onClick: () -> Unit
) {
    val tone = if (active) color else Hud.Muted
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (active) color.copy(alpha = 0.15f) else Hud.Panel,
        border = BorderStroke(
            1.dp,
            if (active) color.copy(alpha = 0.6f) else Hud.Stroke.copy(alpha = 0.5f)
        )
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(5.dp)
                    .background(if (active) color else Hud.Muted.copy(alpha = 0.5f), CircleShape)
            )
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = tone)
            if (count > 0) {
                Spacer(Modifier.width(6.dp))
                Text(
                    count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = tone.copy(alpha = 0.8f)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Selection card
// ---------------------------------------------------------------------------

@Composable
private fun SelectionCard(
    state: SentinelUiState,
    onFly: () -> Unit,
    onFollow: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val selection = state.selection
    val target = selectedTarget(state)
    Surface(
        color = Hud.Panel,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Hud.Cyan.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            when {
                state.selectedFlight != null -> FlightDetail(state, state.selectedFlight!!, onClose)
                state.selectedSatellite != null -> SatelliteDetail(state, state.selectedSatellite!!, onClose)
                state.selectedQuake != null -> QuakeDetail(state, state.selectedQuake!!, onClose)
                state.selectedShip != null -> ShipDetail(state, state.selectedShip!!, onClose)
                state.selectedCamera != null -> CameraDetail(state, state.selectedCamera!!, onClose)
            }

            if (selection != null) {
                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selection.kind != "quake") {
                        TextButton(onClick = onFollow) {
                            Text(
                                if (state.follow) "STOP FOLLOW" else "FOLLOW",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.follow) Hud.Amber else Hud.Cyan
                            )
                        }
                    }
                    TextButton(onClick = onFly) {
                        Text("CENTER", style = MaterialTheme.typography.labelSmall, color = Hud.Cyan)
                    }
                    if (target != null) {
                        TextButton(onClick = { openDirections(context, target.lat, target.lon, target.label) }) {
                            Text("DIRECTIONS", style = MaterialTheme.typography.labelSmall, color = Hud.Green)
                        }
                    }
                    if (state.selectedQuake != null) {
                        TextButton(onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(state.selectedQuake!!.url))) }
                        }) {
                            Text("USGS", style = MaterialTheme.typography.labelSmall, color = Hud.Amber)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onClose) {
                        Text("CLOSE", style = MaterialTheme.typography.labelSmall, color = Hud.Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailHeader(tag: String, title: String, subtitle: String?, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            color = Hud.Cyan.copy(alpha = 0.14f),
            shape = RoundedCornerShape(4.dp)
        ) {
            Text(
                tag,
                style = MaterialTheme.typography.labelSmall,
                color = Hud.Cyan,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = Hud.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Hud.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Hud.Muted, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun MetricRow(vararg metrics: Pair<String, String>) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        metrics.forEach { (label, value) ->
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = Hud.Muted)
                Text(
                    value,
                    style = MaterialTheme.typography.titleMedium,
                    color = Hud.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FlightDetail(state: SentinelUiState, flight: Flight, onClose: () -> Unit) {
    val metric = state.settings.unitsMetric
    DetailHeader(
        tag = if (flight.emergency) "EMERGENCY" else "AIRCRAFT",
        title = flight.label,
        subtitle = listOfNotNull(
            flight.aircraftType,
            flight.hex.uppercase(Locale.US),
            flight.category?.let { "CAT $it" }
        ).joinToString(" · "),
        onClose = onClose
    )
    MetricRow(
        "ALTITUDE" to altitudeLabel(flight.altitudeFt, metric),
        "GROUND SPEED" to speedLabel(flight.groundSpeedKt, metric),
        "HEADING" to (flight.trackDeg?.let { "%.0f°".format(Locale.US, it) } ?: "—")
    )
    MetricRow(
        "VERTICAL RATE" to verticalLabel(flight.verticalRateFpm, metric),
        "SQUAWK" to (flight.squawk ?: "—"),
        "DISTANCE" to distanceLabel(state, flight.lat, flight.lon, metric)
    )
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (flight.emergency) {
            Icon(Icons.Outlined.Warning, contentDescription = null, tint = Hud.Red, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text("EMERGENCY SQUAWK", style = MaterialTheme.typography.labelSmall, color = Hud.Red)
        } else {
            Text(
                "SEEN ${flight.seenSeconds?.let { "%.0fs".format(Locale.US, it) } ?: "—"} AGO",
                style = MaterialTheme.typography.labelSmall,
                color = Hud.Muted
            )
        }
    }
}

@Composable
private fun SatelliteDetail(state: SentinelUiState, satellite: Satellite, onClose: () -> Unit) {
    val group = SatelliteGroup.entries.firstOrNull { it.id == satellite.group }?.label ?: satellite.group
    DetailHeader(
        tag = "SATELLITE",
        title = satellite.name,
        subtitle = "$group · NORAD ${satellite.noradId}",
        onClose = onClose
    )
    MetricRow(
        "ALTITUDE" to "%.0f km".format(Locale.US, satellite.altitudeKm),
        "VELOCITY" to "%.2f km/s".format(Locale.US, satellite.velocityKmS),
        "INCLINATION" to "%.1f°".format(Locale.US, satellite.inclinationDeg)
    )
    MetricRow(
        "PERIOD" to "%.0f min".format(Locale.US, satellite.periodMinutes),
        "DISTANCE" to distanceLabel(state, satellite.lat, satellite.lon, state.settings.unitsMetric),
        "ORBIT PATH" to (if (state.orbit.size > 2) "PLOTTED" else "…")
    )
}

@Composable
private fun QuakeDetail(state: SentinelUiState, quake: Quake, onClose: () -> Unit) {
    DetailHeader(
        tag = if (quake.tsunami) "TSUNAMI FLAG" else "EARTHQUAKE",
        title = "M%.1f — %s".format(Locale.US, quake.magnitude, quake.place),
        subtitle = timeAgo(quake.timeMillis),
        onClose = onClose
    )
    MetricRow(
        "MAGNITUDE" to "%.1f".format(Locale.US, quake.magnitude),
        "DEPTH" to "%.0f km".format(Locale.US, quake.depthKm),
        "COORDINATES" to "%.2f, %.2f".format(Locale.US, quake.lat, quake.lon)
    )
}

@Composable
private fun ShipDetail(state: SentinelUiState, ship: Vessel, onClose: () -> Unit) {
    val metric = state.settings.unitsMetric
    DetailHeader(
        tag = "VESSEL",
        title = ship.label,
        subtitle = "MMSI ${ship.mmsi} · ${ship.status}",
        onClose = onClose
    )
    MetricRow(
        "SPEED" to speedLabel(ship.speedKnots, metric),
        "COURSE" to (ship.courseDeg?.let { "%.0f°".format(Locale.US, it) } ?: "—"),
        "HEADING" to (ship.headingDeg?.let { "$it°" } ?: "—")
    )
    Text(
        "AIS position updated ${timeAgo(ship.updatedMillis)}",
        style = MaterialTheme.typography.labelSmall,
        color = Hud.Muted,
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
private fun CameraDetail(state: SentinelUiState, camera: Camera, onClose: () -> Unit) {
    val context = LocalContext.current
    var refreshTick by remember(camera.id) { mutableStateOf(0) }
    LaunchedEffect(camera.id) {
        while (true) {
            delay(10_000)
            refreshTick++
        }
    }
    DetailHeader(
        tag = "PUBLIC CAMERA",
        title = camera.name,
        subtitle = listOfNotNull(camera.source, camera.view).joinToString(" · "),
        onClose = onClose
    )
    Spacer(Modifier.height(8.dp))
    CameraSnapshot(camera.imageUrl, refreshTick)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Auto-refreshing snapshot · ${camera.source}",
            style = MaterialTheme.typography.labelSmall,
            color = Hud.Muted,
            modifier = Modifier.weight(1f)
        )
        if (!camera.videoUrl.isNullOrBlank()) {
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(camera.videoUrl))) }
            }) {
                Text("OPEN CLIP", style = MaterialTheme.typography.labelSmall, color = Hud.Cyan)
            }
        }
    }
}

@Composable
private fun CameraSnapshot(url: String, refreshTick: Int = 0) {
    val bitmap by produceState<Bitmap?>(initialValue = null, url, refreshTick) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bust = if (url.contains("?")) "$url&_r=$refreshTick" else "$url?_r=$refreshTick"
                val request = Request.Builder().url(bust).header("User-Agent", Net.USER_AGENT).build()
                Net.client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        BitmapFactory.decodeStream(response.body?.byteStream())
                    } else {
                        null
                    }
                }
            }.getOrNull()
        }
    }
    val image = bitmap
    val shape = RoundedCornerShape(10.dp)
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(170.dp).clip(shape),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(shape)
                .background(Hud.PanelSolid),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = Hud.Cyan, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// Sheets
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LayersSheet(
    state: SentinelUiState,
    viewModel: SentinelViewModel,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Hud.PanelSolid,
        contentColor = Hud.Text
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp)
        ) {
            Text("OBSERVATION LAYERS", style = MaterialTheme.typography.titleMedium, color = Hud.Text)
            Text(
                "Toggle live feeds. Every layer keeps its last good payload for offline use.",
                style = MaterialTheme.typography.bodySmall,
                color = Hud.Muted,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
            )
            SwitchRow(
                title = "Live aircraft",
                subtitle = "adsb.lol community ADS-B network",
                checked = state.settings.flights
            ) { viewModel.setLayer(LayerKey.FLIGHTS, it) }
            SwitchRow(
                title = "Orbit track",
                subtitle = "CelesTrak TLEs · SGP4 propagation",
                checked = state.settings.satellites
            ) { viewModel.setLayer(LayerKey.SATELLITES, it) }
            SwitchRow(
                title = "Earthquakes",
                subtitle = "USGS M2.5+ past 24 hours",
                checked = state.settings.quakes
            ) { viewModel.setLayer(LayerKey.QUAKES, it) }
            SwitchRow(
                title = "Weather radar",
                subtitle = "RainViewer global mosaic",
                checked = state.settings.weather
            ) { viewModel.setLayer(LayerKey.WEATHER, it) }
            SwitchRow(
                title = "Live ships",
                subtitle = "AISStream.io · free API key required",
                checked = state.settings.ships
            ) { viewModel.setLayer(LayerKey.SHIPS, it) }
            SwitchRow(
                title = "Street cameras",
                subtitle = "Transport for London JamCams",
                checked = state.settings.cameras
            ) { viewModel.setLayer(LayerKey.CAMERAS, it) }

            if (state.settings.satellites) {
                Text(
                    "ORBIT GROUPS",
                    style = MaterialTheme.typography.labelSmall,
                    color = Hud.Muted,
                    modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SatelliteGroup.entries.forEach { group ->
                        val selected = group.id in state.settings.satelliteGroups
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) {
                                    state.settings.satelliteGroups - group.id
                                } else {
                                    state.settings.satelliteGroups + group.id
                                }
                                viewModel.setSatelliteGroups(next)
                            },
                            label = { Text(group.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Hud.Cyan.copy(alpha = 0.16f),
                                selectedLabelColor = Hud.Cyan
                            )
                        )
                    }
                }
            }

            if (state.settings.weather) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = viewModel::toggleRadarPlaying) {
                        Icon(
                            if (state.settings.radarPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = "Play radar",
                            tint = Hud.Cyan
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text("RADAR LOOP", style = MaterialTheme.typography.labelSmall, color = Hud.Text)
                        val frame = state.weather?.radarFrames?.getOrNull(state.radarIndex)
                        Text(
                            if (state.settings.radarPlaying) {
                                "Playing · ${frame?.let { utcShort.format(Instant.ofEpochSecond(it.timeSeconds)) } ?: "—"} UTC"
                            } else {
                                "Paused · strongest recent frame"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Hud.Muted
                        )
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Hud.Stroke)

            Text("FEED STATUS", style = MaterialTheme.typography.labelSmall, color = Hud.Muted)
            FeedStatusRow("Flights", state, "flights")
            FeedStatusRow("Orbit", state, "satellites")
            FeedStatusRow("Quakes", state, "quakes")
            FeedStatusRow("Weather", state, "weather")
            FeedStatusRow("Ships", state, "ships")
            FeedStatusRow("Cameras", state, "cameras")

            TextButton(onClick = viewModel::refreshAll, modifier = Modifier.padding(vertical = 4.dp)) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("REFRESH ALL FEEDS", style = MaterialTheme.typography.labelSmall)
            }
            Text(
                "Data: adsb.lol · CelesTrak · USGS · RainViewer · TfL · AISStream · OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = Hud.Muted.copy(alpha = 0.75f),
                modifier = Modifier.padding(bottom = 24.dp)
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Hud.Text)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Hud.Muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = Hud.Space,
                checkedTrackColor = Hud.Cyan,
                uncheckedThumbColor = Hud.Muted,
                uncheckedTrackColor = Hud.PanelSolid
            )
        )
    }
}

@Composable
private fun FeedStatusRow(label: String, state: SentinelUiState, key: String) {
    val status = state.status[key]
    val color = statusColor(status)
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(5.dp).background(color, CircleShape))
        Spacer(Modifier.width(7.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = Hud.Text, modifier = Modifier.weight(1f))
        Text(
            (status ?: "idle").uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
        Spacer(Modifier.width(8.dp))
        Text(
            state.updatedLabel(key) ?: "—",
            style = MaterialTheme.typography.labelSmall,
            color = Hud.Muted
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSheet(
    state: SentinelUiState,
    viewModel: SentinelViewModel,
    onDismiss: () -> Unit,
    onRequestLocation: () -> Unit
) {
    var latitude by remember(state.observer) { mutableStateOf("%.4f".format(Locale.US, state.observer.lat)) }
    var longitude by remember(state.observer) { mutableStateOf("%.4f".format(Locale.US, state.observer.lon)) }
    var name by remember(state.observerName) { mutableStateOf(state.observerName) }
    var aisKey by remember(state.settings.aisKey) { mutableStateOf(state.settings.aisKey) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Hud.PanelSolid,
        contentColor = Hud.Text
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp)
        ) {
            Text("CONSOLE SETTINGS", style = MaterialTheme.typography.titleMedium, color = Hud.Text)
            Text(
                "Observer position drives the sky finder, pass alerts and local flight queries.",
                style = MaterialTheme.typography.bodySmall,
                color = Hud.Muted,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
            )
            Text("OBSERVER", style = MaterialTheme.typography.labelSmall, color = Hud.Muted)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            )
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = latitude,
                    onValueChange = { latitude = it },
                    label = { Text("Latitude") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = longitude,
                    onValueChange = { longitude = it },
                    label = { Text("Longitude") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = {
                    val lat = latitude.toDoubleOrNull()
                    val lon = longitude.toDoubleOrNull()
                    if (lat != null && lon != null && lat in -85.0..85.0 && lon in -180.0..180.0) {
                        viewModel.setObserver(lat, lon, name.ifBlank { "Observer" })
                        viewModel.focusObserver()
                        viewModel.clearMessage()
                    }
                }) {
                    Text("APPLY", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = onRequestLocation) {
                    Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("USE MY LOCATION", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = {
                    viewModel.focusObserver()
                    onDismiss()
                }) {
                    Text("CENTER", style = MaterialTheme.typography.labelSmall)
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Hud.Stroke)

            SwitchRow(
                title = "Metric units",
                subtitle = "Altitude, speed and distance",
                checked = state.settings.unitsMetric
            ) { viewModel.setUnitsMetric(it) }
            SwitchRow(
                title = "Terrain relief",
                subtitle = "Hillshade from global elevation tiles",
                checked = state.settings.terrain
            ) { viewModel.setTerrain(it) }
            SwitchRow(
                title = "Overhead pass alerts",
                subtitle = "ISS passes above 25° · checks every 15 min",
                checked = state.settings.alertsEnabled
            ) { viewModel.setAlertsEnabled(it) }

            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Aircraft refresh", style = MaterialTheme.typography.bodyMedium, color = Hud.Text)
                    Text(
                        "Every ${state.settings.refreshSeconds} seconds",
                        style = MaterialTheme.typography.bodySmall,
                        color = Hud.Muted
                    )
                }
                Slider(
                    value = state.settings.refreshSeconds.toFloat(),
                    onValueChange = { viewModel.setRefreshSeconds(it.toInt()) },
                    valueRange = 5f..60f,
                    modifier = Modifier.width(150.dp)
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Hud.Stroke)

            Text("AISSTREAM KEY", style = MaterialTheme.typography.labelSmall, color = Hud.Muted)
            Text(
                "Optional. Free at aisstream.io. The key is stored only on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = Hud.Muted,
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
            )
            OutlinedTextField(
                value = aisKey,
                onValueChange = { aisKey = it },
                label = { Text("API key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            TextButton(onClick = {
                viewModel.setAisKey(aisKey)
                viewModel.clearMessage()
            }) {
                Text("SAVE KEY", style = MaterialTheme.typography.labelSmall)
            }

            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Hud.Stroke)

            Text("SENTINEL ATLAS 1.0.2", style = MaterialTheme.typography.labelSmall, color = Hud.Cyan)
            Text(
                "An independent mobile observation console built by Enock Mushi. Inspired by God's Eye View (MIT © 2026 Bilawal Sidhu); this project shares no branding with it.",
                style = MaterialTheme.typography.bodySmall,
                color = Hud.Muted,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                "Ethical line: no named-person search, no facial recognition, no tracking of individuals. Public feeds only.",
                style = MaterialTheme.typography.bodySmall,
                color = Hud.Amber.copy(alpha = 0.85f),
                modifier = Modifier.padding(top = 6.dp, bottom = 24.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchSheet(
    state: SentinelUiState,
    onQuery: (String) -> Unit,
    onPick: (com.sentinelatlas.app.data.SearchResult) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(query) {
        if (query.isBlank()) return@LaunchedEffect
        delay(380)
        onQuery(query)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Hud.PanelSolid,
        contentColor = Hud.Text
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text("LOCATE", style = MaterialTheme.typography.titleMedium, color = Hud.Text)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Place, flight number, callsign, hex, or 6.79, 39.21") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            if (state.searching) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    color = Hud.Cyan,
                    trackColor = Hud.Panel
                )
            }
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 380.dp).padding(top = 8.dp)
            ) {
                items(state.searchResults) { result ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                keyboard?.hide()
                                onPick(result)
                            }
                            .padding(vertical = 9.dp)
                    ) {
                        Text(
                            (if (result.kind == "flight") "✈ " else "📍 ") + result.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Hud.Text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            result.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (result.kind == "flight") Hud.Cyan else Hud.Muted
                        )
                    }
                }
            }
            if (state.searchResults.isEmpty() && !state.searching) {
                Text(
                    "Type at least two characters. Search works for places, coordinates, and aircraft (callsign / registration / ICAO hex).",
                    style = MaterialTheme.typography.bodySmall,
                    color = Hud.Muted,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
            Text(
                "Public places and aircraft only. Names of private individuals are never queried or tracked.",
                style = MaterialTheme.typography.labelSmall,
                color = Hud.Muted.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
            )
        }
    }
}

private data class TargetPoint(val lat: Double, val lon: Double, val label: String)

private fun selectedTarget(state: SentinelUiState): TargetPoint? {
    state.selectedFlight?.let { return TargetPoint(it.lat, it.lon, it.label) }
    state.selectedSatellite?.let { return TargetPoint(it.lat, it.lon, it.name) }
    state.selectedQuake?.let { return TargetPoint(it.lat, it.lon, "M%.1f %s".format(Locale.US, it.magnitude, it.place)) }
    state.selectedShip?.let { return TargetPoint(it.lat, it.lon, it.label) }
    state.selectedCamera?.let { return TargetPoint(it.lat, it.lon, it.name) }
    if (state.selection?.kind == "observer") return TargetPoint(state.observer.lat, state.observer.lon, state.observerName)
    return null
}

private fun openDirections(context: android.content.Context, lat: Double, lon: Double, label: String) {
    val encoded = Uri.encode(label)
    val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$lat,$lon&destination_place_id=&travelmode=driving")
    val intent = Intent(Intent.ACTION_VIEW, uri)
    runCatching { context.startActivity(intent) }.onFailure {
        val geo = Uri.parse("geo:$lat,$lon?q=$lat,$lon($encoded)")
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, geo)) }
    }
}

// ---------------------------------------------------------------------------
// Small pieces
// ---------------------------------------------------------------------------

@Composable
private fun MessageBanner(text: String, onClose: () -> Unit) {
    Surface(
        color = Hud.PanelSolid,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Hud.Amber.copy(alpha = 0.45f))
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = Hud.Amber, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = Hud.Text,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Outlined.Close, contentDescription = null, tint = Hud.Muted, modifier = Modifier.size(15.dp))
            }
        }
    }
}

private fun statusColor(status: String?): Color = when (status) {
    "live" -> Hud.Green
    "cached" -> Hud.Amber
    "error" -> Hud.Red
    "loading", "connecting" -> Hud.Cyan
    "key required" -> Hud.Amber
    "off" -> Hud.Muted.copy(alpha = 0.6f)
    else -> Hud.Muted.copy(alpha = 0.6f)
}

private fun altitudeLabel(feet: Double?, metric: Boolean): String {
    val value = feet ?: return "—"
    return if (metric) {
        "%.0f m".format(Locale.US, value * 0.3048)
    } else {
        "%,.0f ft".format(Locale.US, value)
    }
}

private fun speedLabel(knots: Double?, metric: Boolean): String {
    val value = knots ?: return "—"
    return if (metric) {
        "%.0f km/h".format(Locale.US, value * 1.852)
    } else {
        "%.0f kt".format(Locale.US, value)
    }
}

private fun verticalLabel(fpm: Double?, metric: Boolean): String {
    val value = fpm ?: return "—"
    return if (metric) {
        "%+.1f m/s".format(Locale.US, value * 0.00508)
    } else {
        "%+.0f fpm".format(Locale.US, value)
    }
}

private fun distanceLabel(state: SentinelUiState, lat: Double, lon: Double, metric: Boolean): String {
    val km = Geo.distanceKm(state.observer.lat, state.observer.lon, lat, lon)
    return if (metric) {
        "%.0f km".format(Locale.US, km)
    } else {
        "%.0f mi".format(Locale.US, km * 0.621371)
    }
}

private fun timeAgo(millis: Long): String {
    if (millis <= 0L) return "time unknown"
    val minutes = ((System.currentTimeMillis() - millis) / 60_000L).coerceAtLeast(0)
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 24 * 60 -> "${minutes / 60}h ago"
        else -> "${minutes / (24 * 60)}d ago"
    }
}
