package com.sentinelatlas.app.data

import android.content.Context
import com.sentinelatlas.app.core.DiskCache
import com.sentinelatlas.app.core.Loaded
import com.sentinelatlas.app.core.Net
import org.json.JSONArray

/**
 * Transport for London publishes every JamCam as a snapshot + short MP4 with
 * no key. It is a small but genuinely live public-camera layer.
 */
class CamerasRepository(private val context: Context) {

    suspend fun fetch(): Loaded<List<Camera>> {
        val url = "https://api.tfl.gov.uk/Place/Type/JamCam"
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

    private fun parse(body: String): List<Camera> {
        val array = JSONArray(body)
        val out = ArrayList<Camera>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val lat = o.optDouble("lat", Double.NaN)
            val lon = o.optDouble("lon", Double.NaN)
            if (!lat.isFinite() || !lon.isFinite()) continue

            var image = ""
            var video: String? = null
            var view: String? = null
            var available = true
            val props = o.optJSONArray("additionalProperties")
            if (props != null) {
                for (j in 0 until props.length()) {
                    val p = props.optJSONObject(j) ?: continue
                    when (p.optString("key")) {
                        "imageUrl" -> image = p.optString("value")
                        "videoUrl" -> video = p.optString("value").ifBlank { null }
                        "view" -> view = p.optString("value").ifBlank { null }
                        "available" -> available = p.optString("value").toBoolean()
                    }
                }
            }
            if (!available || image.isBlank()) continue
            out += Camera(
                id = o.optString("id", "cam_$i"),
                name = o.optString("commonName", "London camera"),
                lat = lat,
                lon = lon,
                imageUrl = image,
                videoUrl = video,
                view = view,
                source = "Transport for London"
            )
        }
        return out
    }

    private companion object {
        const val KEY = "cameras"
    }
}
