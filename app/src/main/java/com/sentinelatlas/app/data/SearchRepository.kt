package com.sentinelatlas.app.data

import com.sentinelatlas.app.core.Net
import org.json.JSONArray
import java.net.URLEncoder

class SearchRepository {

    private val coordinatePattern =
        Regex("""^\s*(-?\d{1,3}(?:\.\d+)?)\s*[, ]\s*(-?\d{1,3}(?:\.\d+)?)\s*$""")

    suspend fun search(query: String): List<Place> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()

        coordinatePattern.matchEntire(trimmed)?.let { match ->
            val lat = match.groupValues[1].toDoubleOrNull()
            val lon = match.groupValues[2].toDoubleOrNull()
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                return listOf(
                    Place(
                        name = "%.4f, %.4f".format(lat, lon),
                        lat = lat,
                        lon = lon,
                        kind = "coordinate"
                    )
                )
            }
        }

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&q=$encoded"
        val body = Net.get(url)
        val array = JSONArray(body)
        val out = ArrayList<Place>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val lat = o.optString("lat").toDoubleOrNull() ?: continue
            val lon = o.optString("lon").toDoubleOrNull() ?: continue
            val display = o.optString("display_name", trimmed)
            out += Place(
                name = display.split(',').take(3).joinToString(", ").trim(),
                lat = lat,
                lon = lon,
                kind = o.optString("type").ifBlank { null }
            )
        }
        return out
    }
}
