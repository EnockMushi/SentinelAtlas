package com.sentinelatlas.app.data

import android.content.Context
import com.sentinelatlas.app.core.DiskCache
import com.sentinelatlas.app.core.Loaded
import com.sentinelatlas.app.core.Net

class SatellitesRepository(private val context: Context) {

    suspend fun fetch(groups: Set<String>): Loaded<List<TleSet>> {
        val selected = SatelliteGroup.entries.filter { it.id in groups }.ifEmpty {
            listOf(SatelliteGroup.STATIONS, SatelliteGroup.GPS)
        }
        val all = ArrayList<TleSet>()
        var anyFromCache = false
        var newest = 0L
        var lastError: Throwable? = null

        for (group in selected) {
            try {
                val loaded = fetchGroup(group)
                all += loaded.data
                anyFromCache = anyFromCache || loaded.fromCache
                newest = maxOf(newest, loaded.updatedMillis)
            } catch (t: Throwable) {
                lastError = t
            }
        }

        if (all.isEmpty()) {
            lastError?.let { throw it }
        }
        return Loaded(all, anyFromCache, if (newest == 0L) System.currentTimeMillis() else newest)
    }

    private suspend fun fetchGroup(group: SatelliteGroup): Loaded<List<TleSet>> {
        val key = "tle_${group.id}"
        val fresh = DiskCache.read(context, key, TLE_TTL_MILLIS)
        if (fresh != null) {
            val parsed = parse(fresh.body, group)
            if (parsed.isNotEmpty()) return Loaded(parsed, false, fresh.timestamp)
        }

        return try {
            val body = Net.get(
                "https://celestrak.org/NORAD/elements/gp.php?GROUP=${group.celestrak}&FORMAT=tle"
            )
            DiskCache.write(context, key, body)
            Loaded(parse(body, group), false, System.currentTimeMillis())
        } catch (t: Throwable) {
            val stale = DiskCache.read(context, key)
            if (stale != null) {
                val parsed = parse(stale.body, group)
                if (parsed.isNotEmpty()) return Loaded(parsed, true, stale.timestamp)
            }
            throw t
        }
    }

    private fun parse(body: String, group: SatelliteGroup): List<TleSet> {
        val lines = body.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
        val out = ArrayList<TleSet>()
        var i = 0
        while (i + 2 < lines.size) {
            val name = lines[i].trim()
            val line1 = lines[i + 1]
            val line2 = lines[i + 2]
            if (line1.startsWith("1 ") && line2.startsWith("2 ")) {
                val norad = line1.substring(2, 7).trim().toIntOrNull() ?: 0
                val inclination = line2.substring(8, 16).trim().toDoubleOrNull() ?: 0.0
                val revsPerDay = line2.substring(52, 63).trim().toDoubleOrNull() ?: 0.0
                val period = if (revsPerDay > 0.0) 1440.0 / revsPerDay else 0.0
                out += TleSet(
                    name = name,
                    group = group.id,
                    line1 = line1,
                    line2 = line2,
                    noradId = norad,
                    inclinationDeg = inclination,
                    periodMinutes = period
                )
                i += 3
            } else {
                i += 1
            }
            if (out.size >= group.cap) break
        }
        return out
    }

    private companion object {
        const val TLE_TTL_MILLIS = 6L * 60L * 60L * 1000L
    }
}
