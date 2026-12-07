package com.sentinelatlas.app.data

import android.content.Context
import com.sentinelatlas.app.core.DiskCache
import com.sentinelatlas.app.core.Loaded
import com.sentinelatlas.app.core.Net
import org.json.JSONObject

class QuakesRepository(private val context: Context) {

    suspend fun fetch(feed: String = "2.5_day"): Loaded<List<Quake>> {
        val url = "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/$feed.geojson"
        return try {
            val body = Net.get(url)
            DiskCache.write(context, KEY, body)
            Loaded(parse(body), false, System.currentTimeMillis())
        } catch (t: Throwable) {
            val cached = DiskCache.read(context, KEY)
            if (cached != null) Loaded(parse(cached.body), true, cached.timestamp)
            else throw t
        }
    }

    private fun parse(body: String): List<Quake> {
        val root = JSONObject(body)
        val features = root.optJSONArray("features") ?: return emptyList()
        val out = ArrayList<Quake>(features.length())
        for (i in 0 until features.length()) {
            val f = features.optJSONObject(i) ?: continue
            val properties = f.optJSONObject("properties") ?: continue
            val geometry = f.optJSONObject("geometry") ?: continue
            val coordinates = geometry.optJSONArray("coordinates") ?: continue
            if (coordinates.length() < 2) continue
            val lon = coordinates.optDouble(0, Double.NaN)
            val lat = coordinates.optDouble(1, Double.NaN)
            if (!lat.isFinite() || !lon.isFinite()) continue
            out += Quake(
                id = f.optString("id", ""),
                magnitude = properties.optDouble("mag", 0.0).takeIf { it.isFinite() } ?: 0.0,
                place = properties.optString("place", "Unknown location"),
                lat = lat,
                lon = lon,
                depthKm = coordinates.optDouble(2, 0.0).takeIf { it.isFinite() } ?: 0.0,
                timeMillis = properties.optLong("time", 0L),
                url = properties.optString("url", ""),
                tsunami = properties.optInt("tsunami", 0) == 1
            )
        }
        return out.sortedByDescending { it.timeMillis }
    }

    private companion object {
        const val KEY = "quakes"
    }
}
