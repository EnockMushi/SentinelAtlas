package com.sentinelatlas.app.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(val lat: Double, val lon: Double)

data class AzAlt(val azimuthDeg: Double, val altitudeDeg: Double)

object Geo {
    const val EARTH_RADIUS_KM = 6371.0088
    private const val DEG = PI / 180.0

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = (lat2 - lat1) * DEG
        val dLon = (lon2 - lon1) * DEG
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1 * DEG) * cos(lat2 * DEG) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_KM * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun distanceKm(a: LatLon, b: LatLon): Double =
        distanceKm(a.lat, a.lon, b.lat, b.lon)

    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLon = (lon2 - lon1) * DEG
        val y = sin(dLon) * cos(lat2 * DEG)
        val x = cos(lat1 * DEG) * sin(lat2 * DEG) -
            sin(lat1 * DEG) * cos(lat2 * DEG) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun destination(lat: Double, lon: Double, bearing: Double, distanceKm: Double): LatLon {
        val brng = bearing * DEG
        val d = distanceKm / EARTH_RADIUS_KM
        val lat1 = lat * DEG
        val lon1 = lon * DEG
        val lat2 = asin(sin(lat1) * cos(d) + cos(lat1) * sin(d) * cos(brng))
        val lon2 = lon1 + atan2(
            sin(brng) * sin(d) * cos(lat1),
            cos(d) - sin(lat1) * sin(lat2)
        )
        return LatLon(Math.toDegrees(lat2), normalizeLon(Math.toDegrees(lon2)))
    }

    fun normalizeLon(lon: Double): Double {
        var value = lon
        while (value > 180.0) value -= 360.0
        while (value < -180.0) value += 360.0
        return value
    }

    /**
     * Topocentric azimuth/altitude of a target above an observer.
     * Target altitude is metres above the WGS84 ellipsoid.
     */
    fun azAlt(
        observerLat: Double,
        observerLon: Double,
        targetLat: Double,
        targetLon: Double,
        targetAltitudeMeters: Double
    ): AzAlt {
        val obs = ecef(observerLat, observerLon, 0.0)
        val target = ecef(targetLat, targetLon, targetAltitudeMeters)

        val dx = target[0] - obs[0]
        val dy = target[1] - obs[1]
        val dz = target[2] - obs[2]

        val lat = observerLat * DEG
        val lon = observerLon * DEG
        val sinLat = sin(lat)
        val cosLat = cos(lat)
        val sinLon = sin(lon)
        val cosLon = cos(lon)

        val east = -sinLon * dx + cosLon * dy
        val north = -sinLat * cosLon * dx - sinLat * sinLon * dy + cosLat * dz
        val up = cosLat * cosLon * dx + cosLat * sinLon * dy + sinLat * dz
        val range = sqrt(east * east + north * north + up * up)
        if (range < 1.0) return AzAlt(0.0, 90.0)
        val az = (Math.toDegrees(atan2(east, north)) + 360.0) % 360.0
        val alt = Math.toDegrees(asin(up / range))
        return AzAlt(az, alt)
    }

    fun ecef(lat: Double, lon: Double, altitudeMeters: Double): DoubleArray {
        val a = 6378137.0
        val e2 = 6.69437999014e-3
        val phi = lat * DEG
        val lambda = lon * DEG
        val sinPhi = sin(phi)
        val cosPhi = cos(phi)
        val n = a / sqrt(1.0 - e2 * sinPhi * sinPhi)
        val x = (n + altitudeMeters) * cosPhi * cos(lambda)
        val y = (n + altitudeMeters) * cosPhi * sin(lambda)
        val z = (n * (1.0 - e2) + altitudeMeters) * sinPhi
        return doubleArrayOf(x, y, z)
    }

    fun angularDistanceDeg(az1: Double, az2: Double): Double {
        var delta = abs(az1 - az2) % 360.0
        if (delta > 180.0) delta = 360.0 - delta
        return delta
    }
}
