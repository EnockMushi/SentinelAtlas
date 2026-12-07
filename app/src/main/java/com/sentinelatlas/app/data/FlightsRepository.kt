package com.sentinelatlas.app.data

import android.content.Context
import com.sentinelatlas.app.core.DiskCache
import com.sentinelatlas.app.core.Loaded
import com.sentinelatlas.app.core.Net
import org.json.JSONObject

class FlightsRepository(private val context: Context) {

    suspend fun fetch(lat: Double, lon: Double, radiusNm: Int): Loaded<List<Flight>> {
        val radius = radiusNm.coerceIn(10, 250)
        val url = "https://api.adsb.lol/v2/lat/$lat/lon/$lon/dist/$radius"
        return try {
            val body = Net.get(url)
            DiskCache.write(context, KEY, body)
            val parsed = parse(body)
            if (parsed.isEmpty()) {
                // adsb.lol is honest when it has no coverage. Fall back to the
                // last good picture rather than blanking the layer.
                val cached = DiskCache.read(context, KEY)
                if (cached != null) Loaded(parse(cached.body), true, cached.timestamp)
                else Loaded(emptyList(), false, System.currentTimeMillis())
            } else {
                Loaded(parsed, false, System.currentTimeMillis())
            }
        } catch (t: Throwable) {
            val cached = DiskCache.read(context, KEY)
            if (cached != null) Loaded(parse(cached.body), true, cached.timestamp)
            else throw t
        }
    }

    /**
     * Best-effort global lookup for a callsign/registration/ICAO hex.
     * Uses adsb.lol's public endpoints; returns empty on miss.
     */
    suspend fun search(query: String): List<Flight> {
        val q = query.trim().uppercase().replace(" ", "")
        if (q.length < 2) return emptyList()
        val urls = ArrayList<String>(3)
        if (q.all { it.isDigit() || it in 'A'..'F' } && q.length <= 6) {
            urls += "https://api.adsb.lol/v2/icao/$q"
        }
        if (q.any { it.isDigit() } && q.length in 3..10) {
            urls += "https://api.adsb.lol/v2/reg/$q"
        }
        if (q.length in 2..10) {
            urls += "https://api.adsb.lol/v2/callsign/$q"
        }
        val seen = LinkedHashSet<String>()
        val out = ArrayList<Flight>()
        for (url in urls.distinct()) {
            val body = runCatching { Net.get(url) }.getOrNull() ?: continue
            for (flight in parse(body)) {
                val key = flight.hex.ifBlank { flight.callsign + flight.registration }
                if (seen.add(key)) out += flight
            }
            if (out.isNotEmpty()) break
        }
        return out.take(8)
    }

    private fun parse(body: String): List<Flight> {
        val root = JSONObject(body)
        val array = root.optJSONArray("ac") ?: return emptyList()
        val out = ArrayList<Flight>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val lat = o.optDouble("lat", Double.NaN)
            val lon = o.optDouble("lon", Double.NaN)
            if (!lat.isFinite() || !lon.isFinite()) continue

            val altRaw = o.opt("alt_baro")
            val onGround = altRaw is String && altRaw.equals("ground", ignoreCase = true)
            val altitude = when (altRaw) {
                is Number -> altRaw.toDouble()
                is String -> altRaw.toDoubleOrNull() ?: 0.0
                else -> null
            }
            val squawk = o.optString("squawk", "").ifBlank { null }
            val emergencyFlag = o.optString("emergency", "none") != "none" ||
                squawk == "7700" || squawk == "7600" || squawk == "7500"

            out += Flight(
                hex = o.optString("hex", "").trim(),
                callsign = o.optString("flight", "").trim(),
                registration = o.optString("r", "").trim(),
                lat = lat,
                lon = lon,
                altitudeFt = if (onGround) 0.0 else altitude,
                groundSpeedKt = o.optDouble("gs", Double.NaN).takeIf { it.isFinite() },
                trackDeg = o.optDouble("track", Double.NaN).takeIf { it.isFinite() },
                verticalRateFpm = o.optDouble("baro_rate", Double.NaN).takeIf { it.isFinite() },
                squawk = squawk,
                aircraftType = o.optString("t", "").ifBlank { null },
                category = o.optString("category", "").ifBlank { null },
                seenSeconds = o.optDouble("seen_pos", Double.NaN).takeIf { it.isFinite() },
                emergency = emergencyFlag
            )
        }
        return out
    }

    private companion object {
        const val KEY = "flights"
    }
}
