package com.sentinelatlas.app

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.sentinelatlas.app.ui.SentinelScreen
import com.sentinelatlas.app.ui.SentinelTheme
import com.sentinelatlas.app.ui.SentinelViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: SentinelViewModel by viewModels()

    private val permissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val locationGranted =
            result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val hasPermission = hasLocationPermission()
        if (locationGranted || hasPermission) {
            locate()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            SentinelTheme {
                SentinelScreen(
                    viewModel = viewModel,
                    onRequestLocation = { requestLocation() },
                    onLocate = { requestLocation() }
                )
            }
        }

        if (savedInstanceState == null) {
            requestStartupPermissions()
        }
    }

    private fun requestStartupPermissions() {
        val needed = ArrayList<String>()
        if (!hasLocationPermission()) {
            needed += Manifest.permission.ACCESS_FINE_LOCATION
            needed += Manifest.permission.ACCESS_COARSE_LOCATION
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }
        if (needed.isNotEmpty()) {
            permissions.launch(needed.toTypedArray())
        } else {
            locate()
        }
    }

    private fun requestLocation() {
        if (hasLocationPermission()) {
            locate()
        } else {
            permissions.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun locate() {
        if (!hasLocationPermission()) return
        val manager = getSystemService(LocationManager::class.java) ?: return

        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        var best: Location? = null
        for (provider in providers) {
            val location = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            if (location != null && (best == null || location.time > best.time)) {
                best = location
            }
        }
        if (best != null) {
            applyLocation(best)
            return
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                applyLocation(location)
                runCatching { manager.removeUpdates(this) }
            }

            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.getCurrentLocation(
                    LocationManager.NETWORK_PROVIDER,
                    null,
                    mainExecutor
                ) { location: Location? ->
                    if (location != null) applyLocation(location)
                }
            } else {
                @Suppress("DEPRECATION")
                manager.requestSingleUpdate(
                    LocationManager.NETWORK_PROVIDER,
                    listener,
                    Looper.getMainLooper()
                )
            }
        }
    }

    private fun applyLocation(location: Location) {
        viewModel.setObserver(location.latitude, location.longitude, "My location")
    }
}
