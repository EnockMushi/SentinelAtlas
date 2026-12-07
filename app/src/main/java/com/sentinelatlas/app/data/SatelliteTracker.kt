package com.sentinelatlas.app.data

import com.neosensory.tlepredictionengine.TemeGeodeticConverter
import com.neosensory.tlepredictionengine.Tle
import com.sentinelatlas.app.core.LatLon
import java.util.Date
import kotlin.math.sqrt

/**
 * Wraps the vendored Vallado SGP4 implementation. TLEs are parsed once and
 * reused for every frame; only the propagation math runs per tick.
 */
class SatelliteTracker {
    private data class Loaded(val set: TleSet, val tle: Tle)

    @Volatile
    private var loaded: List<Loaded> = emptyList()

    fun update(tleSets: List<TleSet>) {
        val parsed = ArrayList<Loaded>(tleSets.size)
        for (set in tleSets) {
            runCatching {
                if (set.line1.startsWith("1 ") && set.line2.startsWith("2 ")) {
                    parsed += Loaded(set, Tle(set.line1, set.line2))
                }
            }
        }
        loaded = parsed
    }

    val count: Int get() = loaded.size

    fun snapshot(epochMillis: Long = System.currentTimeMillis()): List<Satellite> {
        val date = Date(epochMillis)
        val out = ArrayList<Satellite>(loaded.size)
        for (entry in loaded) {
            runCatching {
                val rv = entry.tle.getRV(date)
                if (entry.tle.sgp4Error != 0) return@runCatching
                val lla = TemeGeodeticConverter.getLatLonAlt(rv[0][0], rv[0][1], rv[0][2], date)
                if (!lla[0].isFinite() || !lla[1].isFinite() || !lla[2].isFinite()) return@runCatching
                val v = sqrt(rv[1][0] * rv[1][0] + rv[1][1] * rv[1][1] + rv[1][2] * rv[1][2])
                out += Satellite(
                    noradId = entry.set.noradId,
                    name = entry.set.name,
                    group = entry.set.group,
                    lat = lla[0],
                    lon = lla[1],
                    altitudeKm = lla[2],
                    velocityKmS = v,
                    inclinationDeg = entry.set.inclinationDeg,
                    periodMinutes = entry.set.periodMinutes
                )
            }
        }
        return out
    }

    fun orbitPath(
        set: TleSet,
        centerMillis: Long = System.currentTimeMillis(),
        minutesBefore: Int = 45,
        minutesAfter: Int = 45,
        stepMinutes: Int = 2
    ): List<LatLon> {
        val tle = runCatching { Tle(set.line1, set.line2) }.getOrNull() ?: return emptyList()
        val points = ArrayList<LatLon>()
        var offset = -minutesBefore
        while (offset <= minutesAfter) {
            val millis = centerMillis + offset * 60_000L
            val date = Date(millis)
            runCatching {
                val rv = tle.getRV(date)
                if (tle.sgp4Error == 0) {
                    val lla = TemeGeodeticConverter.getLatLonAlt(rv[0][0], rv[0][1], rv[0][2], date)
                    if (lla[0].isFinite() && lla[1].isFinite()) {
                        points += LatLon(lla[0], lla[1])
                    }
                }
            }
            offset += stepMinutes.coerceAtLeast(1)
        }
        return points
    }
}
