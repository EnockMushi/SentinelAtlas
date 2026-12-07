package com.sentinelatlas.app

import android.app.Application
import com.sentinelatlas.app.alerts.Alerts
import com.sentinelatlas.app.core.Prefs
import org.maplibre.android.MapLibre

class SentinelAtlasApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // MapView throws MapLibreConfigurationException unless the singleton is
        // created first. This must happen on the main thread, before Compose
        // constructs the MapView.
        MapLibre.getInstance(this)
        Alerts.ensureChannel(this)
        if (Prefs(this).load().alertsEnabled) {
            Alerts.schedule(this, true)
        }
    }
}
