package com.sentinelatlas.app.alerts

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sentinelatlas.app.core.Geo
import com.sentinelatlas.app.core.Prefs
import com.sentinelatlas.app.data.SatelliteTracker
import com.sentinelatlas.app.data.SatellitesRepository

/**
 * Periodically looks one ISS orbit ahead and posts a single alert when the
 * station will clear the horizon with a decent elevation. This runs at most
 * every 15 minutes and reuses the TLE cache, so it is very light.
 */
class IssPassWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = Prefs(applicationContext)
        val settings = prefs.load()
        if (!settings.alertsEnabled) return Result.success()

        val loaded = runCatching {
            SatellitesRepository(applicationContext).fetch(setOf("stations"))
        }.getOrNull() ?: return Result.success()

        val iss = loaded.data.firstOrNull { it.name.contains("ISS", ignoreCase = true) }
            ?: return Result.success()

        val tracker = SatelliteTracker()
        tracker.update(listOf(iss))

        val now = System.currentTimeMillis()
        var bestElevation = -90.0
        var bestAzimuth = 0.0
        var bestTime = now
        for (minute in 0..125) {
            val at = now + minute * 60_000L
            val position = tracker.snapshot(at).firstOrNull() ?: continue
            val look = Geo.azAlt(
                settings.observerLat,
                settings.observerLon,
                position.lat,
                position.lon,
                position.altitudeMeters
            )
            if (look.altitudeDeg > bestElevation) {
                bestElevation = look.altitudeDeg
                bestAzimuth = look.azimuthDeg
                bestTime = at
            }
        }

        if (bestElevation < 25.0) return Result.success()
        val leadMinutes = ((bestTime - now) / 60_000L).toInt()
        if (leadMinutes > 35) return Result.success()

        // One alert per pass is enough. ISS passes repeat about every 90 min.
        val store = applicationContext.getSharedPreferences("sentinel_atlas", Context.MODE_PRIVATE)
        val last = store.getLong("last_iss_notify", 0L)
        if (now - last < 75 * 60_000L) return Result.success()

        val title = if (leadMinutes <= 2) "ISS overhead now" else "ISS pass in $leadMinutes min"
        val body = "Look ${compass(bestAzimuth)}. Peak elevation ${bestElevation.toInt()}° · clear skies make it visible to the naked eye."
        Alerts.notifyPass(applicationContext, title, body)
        store.edit().putLong("last_iss_notify", now).apply()

        return Result.success()
    }

    private fun compass(azimuth: Double): String {
        val points = listOf("north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west")
        val index = (((azimuth % 360.0) + 360.0) % 360.0 / 45.0).toInt() % 8
        return points[index]
    }
}
