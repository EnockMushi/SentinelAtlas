package com.sentinelatlas.app.data

import android.content.Context
import com.sentinelatlas.app.core.DiskCache
import com.sentinelatlas.app.core.Loaded
import com.sentinelatlas.app.core.Net
import org.json.JSONObject

class WeatherRepository(private val context: Context) {

    suspend fun fetch(): Loaded<WeatherMap> {
        val url = "https://api.rainviewer.com/public/weather-maps.json"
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

    private fun parse(body: String): WeatherMap {
        val root = JSONObject(body)
        val host = root.optString("host", "https://tilecache.rainviewer.com")
        val radar = root.optJSONObject("radar")
        val satellite = root.optJSONObject("satellite")

        fun frames(obj: JSONObject?): List<RadarFrame> {
            val array = obj?.optJSONArray("past") ?: return emptyList()
            val out = ArrayList<RadarFrame>(array.length())
            for (i in 0 until array.length()) {
                val f = array.optJSONObject(i) ?: continue
                val path = f.optString("path", "")
                if (path.isNotBlank()) out += RadarFrame(f.optLong("time", 0L), path)
            }
            return out
        }

        return WeatherMap(
            host = host,
            radarFrames = frames(radar),
            cloudFrames = frames(satellite)
        )
    }

    fun radarTileUrl(weather: WeatherMap, frame: RadarFrame, colorScheme: Int = 2): String =
        "${weather.host}${frame.path}/256/{z}/{x}/{y}/$colorScheme/1_1.png"

    fun cloudTileUrl(weather: WeatherMap, frame: RadarFrame): String =
        "${weather.host}${frame.path}/256/{z}/{x}/{y}/0/0_0.png"

    private companion object {
        const val KEY = "weather"
    }
}
