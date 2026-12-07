package com.sentinelatlas.app.ar

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sentinelatlas.app.core.Geo
import com.sentinelatlas.app.core.SkyData
import com.sentinelatlas.app.core.SkyTarget
import com.sentinelatlas.app.ui.Hud
import com.sentinelatlas.app.ui.SentinelTheme
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

class SkyArActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SentinelTheme {
                SkyFinderScreen(onClose = { finish() })
            }
        }
    }
}

@Composable
private fun SkyFinderScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }

    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }

    if (granted) {
        CameraSkyView(onClose = onClose)
    } else {
        PermissionPanel(
            onClose = onClose,
            onRequest = { launcher.launch(Manifest.permission.CAMERA) }
        )
    }
}

@Composable
private fun CameraSkyView(onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val observer by SkyData.observer.collectAsStateWithLifecycle()
    val satellites by SkyData.satellites.collectAsStateWithLifecycle()
    val aircraft by SkyData.aircraft.collectAsStateWithLifecycle()
    val orientation = rememberDeviceOrientation()

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview
                )
            }
        }, executor)
        onDispose {
            runCatching { future.get().unbindAll() }
        }
    }

    val targets = remember(satellites, aircraft) {
        (satellites.filter { it.altitudeDeg > 1.0 } + aircraft.filter { it.altitudeDeg > 0.5 })
            .sortedByDescending { it.altitudeDeg }
    }

    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 11f * context.resources.displayMetrics.scaledDensity
            typeface = Typeface.MONOSPACE
            setShadowLayer(6f, 0f, 2f, android.graphics.Color.BLACK)
        }
    }
    val smallPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 9f * context.resources.displayMetrics.scaledDensity
            typeface = Typeface.MONOSPACE
            setShadowLayer(4f, 0f, 1f, android.graphics.Color.BLACK)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        Canvas(Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            val hFov = 52.0
            val vFov = 70.0
            val centerX = width / 2f
            val centerY = height / 2f

            // Horizon
            val horizontalOffset = ((0.0 - orientation.altitude) / (vFov / 2.0)) * (height / 2.0)
            val horizonY = centerY - horizontalOffset.toFloat()
            if (horizonY in -height..height * 2) {
                val slope = tan(Math.toRadians(orientation.roll))
                val dx = width / 2f
                val dy = (dx * slope).toFloat()
                drawLine(
                    color = Hud.Cyan.copy(alpha = 0.20f),
                    start = Offset(centerX - dx, horizonY - dy),
                    end = Offset(centerX + dx, horizonY + dy),
                    strokeWidth = 1.2f
                )
            }

            // Compass ribbon
            for (degree in 0 until 360 step 30) {
                val delta = shortestDelta(degree.toDouble(), orientation.azimuth)
                if (abs(delta) > hFov / 2.0) continue
                val x = centerX + (delta / (hFov / 2.0) * (width / 2.0)).toFloat()
                val major = degree % 90 == 0
                drawLine(
                    color = Hud.Cyan.copy(alpha = if (major) 0.7f else 0.3f),
                    start = Offset(x, 0f),
                    end = Offset(x, if (major) 18f else 10f),
                    strokeWidth = if (major) 2f else 1f
                )
                if (major) {
                    val label = when (degree) {
                        0 -> "N"
                        90 -> "E"
                        180 -> "S"
                        270 -> "W"
                        else -> degree.toString()
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        x - 4f,
                        32f,
                        smallPaint
                    )
                }
            }

            // Targets
            var labelled = 0
            for (target in targets) {
                val deltaAz = shortestDelta(target.azimuthDeg, orientation.azimuth)
                val deltaAlt = target.altitudeDeg - orientation.altitude
                if (abs(deltaAz) > hFov / 2.0 - 2.0) continue
                if (abs(deltaAlt) > vFov / 2.0 - 1.0) continue
                val x = centerX + (deltaAz / (hFov / 2.0) * (width / 2.0)).toFloat()
                val y = centerY - (deltaAlt / (vFov / 2.0) * (height / 2.0)).toFloat()
                if (x < 14f || x > width - 14f || y < 40f || y > height - 40f) continue

                val color = if (target.kind == "flight") Hud.Amber else Hud.Cyan
                drawCircle(color.copy(alpha = 0.18f), radius = 20f, center = Offset(x, y))
                drawCircle(color, radius = 4.2f, center = Offset(x, y))
                drawCircle(color.copy(alpha = 0.7f), radius = 14f, center = Offset(x, y), style = Stroke(1f))
                drawLine(color.copy(alpha = 0.8f), Offset(x - 20f, y), Offset(x - 9f, y), 1.2f)
                drawLine(color.copy(alpha = 0.8f), Offset(x + 9f, y), Offset(x + 20f, y), 1.2f)
                drawLine(color.copy(alpha = 0.8f), Offset(x, y - 20f), Offset(x, y - 9f), 1.2f)
                drawLine(color.copy(alpha = 0.8f), Offset(x, y + 9f), Offset(x, y + 20f), 1.2f)

                if (labelled < 6) {
                    labelled += 1
                    drawContext.canvas.nativeCanvas.drawText(
                        target.label.take(22),
                        x + 12f,
                        y - 16f,
                        labelPaint
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        "${target.altitudeDeg.toInt()}° · ${target.detail}",
                        x + 12f,
                        y - 3f,
                        smallPaint
                    )
                }
            }

            // Reticle
            drawCircle(Hud.Text.copy(alpha = 0.65f), 16f, Offset(centerX, centerY), style = Stroke(1.2f))
            drawCircle(Hud.Text, 2.2f, Offset(centerX, centerY))
            drawLine(Hud.Text.copy(alpha = 0.4f), Offset(centerX, centerY - 30f), Offset(centerX, centerY - 20f), 1f)
            drawLine(Hud.Text.copy(alpha = 0.4f), Offset(centerX, centerY + 20f), Offset(centerX, centerY + 30f), 1f)
            drawLine(Hud.Text.copy(alpha = 0.4f), Offset(centerX - 30f, centerY), Offset(centerX - 20f, centerY), 1f)
            drawLine(Hud.Text.copy(alpha = 0.4f), Offset(centerX + 20f, centerY), Offset(centerX + 30f, centerY), 1f)
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(200.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                    )
                )
        )

        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Hud.Text)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "SKY FINDER",
                        color = Hud.Text,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                    Text(
                        "${observer.name.uppercase()} · ${"%.3f".format(observer.lat)}, ${"%.3f".format(observer.lon)}",
                        color = Hud.Muted,
                        fontSize = 9.sp,
                        letterSpacing = 0.8.sp
                    )
                }
                Surface(
                    color = Hud.Cyan.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Row(
                        Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val cyan = if (satellites.any { it.altitudeDeg > 0 }) Hud.Green else Hud.Muted
                        Box(Modifier.size(5.dp).background(cyan, CircleShape))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "${satellites.count { it.altitudeDeg > 0 }} UP",
                            color = cyan,
                            fontSize = 9.sp,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Explore,
                            contentDescription = null,
                            tint = Hud.Cyan,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            "MOVE YOUR PHONE ACROSS THE SKY",
                            color = Hud.Text,
                            fontSize = 10.sp,
                            letterSpacing = 1.1.sp
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Cyan markers are satellites above your horizon. Amber markers are nearby aircraft. " +
                            "Positions come from live orbital propagation and ADS-B, not from camera analysis.",
                        color = Hud.Muted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        LegendDot("SATELLITES", Hud.Cyan, satellites.count { it.altitudeDeg > 0 })
                        LegendDot("AIRCRAFT", Hud.Amber, aircraft.size)
                        LegendDot(
                            "LOOKING",
                            Hud.Text,
                            null,
                            "${orientation.azimuth.toInt()}° / ${orientation.altitude.toInt()}°"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color, count: Int?, value: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Spacer(Modifier.width(5.dp))
        Column {
            Text(label, color = Hud.Muted, fontSize = 8.sp, letterSpacing = 1.sp)
            Text(
                value ?: (count?.toString() ?: "—"),
                color = color,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PermissionPanel(onClose: () -> Unit, onRequest: () -> Unit) {
    Surface(color = Hud.Space, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Outlined.CameraAlt,
                contentDescription = null,
                tint = Hud.Cyan,
                modifier = Modifier.size(42.dp)
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "CAMERA ACCESS NEEDED",
                color = Hud.Text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Sky Finder uses the camera only as a background so satellite and aircraft labels can be " +
                    "lined up with the real sky. No images are stored, analysed, or uploaded.",
                color = Hud.Muted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onRequest,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Hud.Cyan.copy(alpha = 0.16f),
                    contentColor = Hud.Cyan
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("ALLOW CAMERA", fontSize = 11.sp, letterSpacing = 1.sp)
            }
            Spacer(Modifier.height(6.dp))
            androidx.compose.material3.TextButton(onClick = onClose) {
                Text("BACK TO MAP", color = Hud.Muted, fontSize = 10.sp, letterSpacing = 1.sp)
            }
        }
    }
}

private data class DeviceOrientation(
    val azimuth: Double,
    val altitude: Double,
    val roll: Double
)

@Composable
private fun rememberDeviceOrientation(): DeviceOrientation {
    val context = LocalContext.current
    var orientation by remember { mutableStateOf(DeviceOrientation(0.0, 0.0, 0.0)) }

    DisposableEffect(context) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            private val rotation = FloatArray(9)

            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                // The rear camera looks along the device -Z axis. The rotation
                // matrix maps device axes into the world's east/north/up frame.
                val east = -rotation[2].toDouble()
                val north = -rotation[5].toDouble()
                val up = -rotation[8].toDouble()
                val azimuth = (Math.toDegrees(atan2(east, north)) + 360.0) % 360.0
                val altitude = Math.toDegrees(asin(up.coerceIn(-1.0, 1.0)))
                val roll = Math.toDegrees(atan2(rotation[6].toDouble(), rotation[7].toDouble()))
                orientation = DeviceOrientation(azimuth, altitude, roll)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null) {
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose { manager?.unregisterListener(listener) }
    }
    return orientation
}

private fun shortestDelta(target: Double, reference: Double): Double {
    var delta = (target - reference) % 360.0
    if (delta > 180.0) delta -= 360.0
    if (delta < -180.0) delta += 360.0
    return delta
}

@Suppress("unused")
private fun angularDistance(target: SkyTarget, reference: DeviceOrientation): Double =
    Geo.angularDistanceDeg(target.azimuthDeg, reference.azimuth)
