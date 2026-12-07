package com.sentinelatlas.app.data

import com.sentinelatlas.app.core.Net
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

/**
 * AISStream is a free, key-gated websocket. We only subscribe to the box the
 * camera is looking at, which keeps bandwidth and battery use reasonable.
 */
class ShipsRepository(
    private val apiKey: String,
    private val onVessel: (Vessel) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private var socket: WebSocket? = null
    private var closed = false
    private val names = HashMap<String, String>()
    private val lastEmit = HashMap<String, Long>()

    fun connect(centerLat: Double, centerLon: Double, spanDegrees: Double) {
        close()
        if (apiKey.isBlank()) {
            onStatus("AISStream key required")
            return
        }
        closed = false
        onStatus("connecting")
        val request = Request.Builder()
            .url("wss://stream.aisstream.io/v0/stream")
            .build()
        socket = Net.client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val latSpan = spanDegrees.coerceIn(0.5, 20.0)
                val lonSpan = spanDegrees.coerceIn(0.5, 20.0)
                val box = JSONArray().apply {
                    put(JSONArray().put(centerLat - latSpan).put(centerLon - lonSpan))
                    put(JSONArray().put(centerLat + latSpan).put(centerLon + lonSpan))
                }
                val subscription = JSONObject().apply {
                    put("APIKey", apiKey)
                    put("BoundingBoxes", JSONArray().put(box))
                    put(
                        "FilterMessageTypes",
                        JSONArray().put("PositionReport").put("ShipStaticData")
                    )
                }
                webSocket.send(subscription.toString())
                onStatus("live")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { parse(text) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!closed) onStatus("error: ${t.message ?: "stream failed"}")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!closed) onStatus("closed")
            }
        })
    }

    private fun parse(text: String) {
        val root = JSONObject(text)
        val type = root.optString("MessageType")
        val meta = root.optJSONObject("MetaData") ?: return
        val mmsi = meta.optLong("MMSI", 0L).toString()
        if (mmsi == "0") return
        val message = root.optJSONObject("Message") ?: return

        if (type == "ShipStaticData") {
            val name = message.optJSONObject("ShipStaticData")?.optString("Name").orEmpty().trim()
            if (name.isNotBlank()) names[mmsi] = name
            return
        }

        val position = message.optJSONObject("PositionReport") ?: return
        val lat = meta.optDouble("latitude", Double.NaN)
        val lon = meta.optDouble("longitude", Double.NaN)
        if (!lat.isFinite() || !lon.isFinite()) return
        // Some feeds report the null island while a GPS is still acquiring.
        if (lat == 0.0 && lon == 0.0) return

        val now = System.currentTimeMillis()
        val last = lastEmit[mmsi] ?: 0L
        if (now - last < 1_500L) return
        lastEmit[mmsi] = now

        val metaName = meta.optString("ShipName").orEmpty().trim()
        val statusCode = position.optInt("NavigationalStatus", 15)
        onVessel(
            Vessel(
                mmsi = mmsi,
                name = metaName.ifBlank { names[mmsi] ?: "" },
                lat = lat,
                lon = lon,
                speedKnots = position.optDouble("Sog", Double.NaN).takeIf { it.isFinite() },
                courseDeg = position.optDouble("Cog", Double.NaN).takeIf { it.isFinite() },
                headingDeg = position.optInt("TrueHeading", 511).takeIf { it in 0..359 },
                status = statusLabel(statusCode),
                updatedMillis = now
            )
        )
    }

    private fun statusLabel(code: Int): String = when (code) {
        0 -> "Under way (engine)"
        1 -> "At anchor"
        2 -> "Not under command"
        3 -> "Restricted manoeuvrability"
        4 -> "Constrained by draught"
        5 -> "Moored"
        6 -> "Aground"
        7 -> "Fishing"
        8 -> "Under way (sailing)"
        9 -> "Reserved"
        10 -> "Reserved"
        11 -> "Towing astern"
        12 -> "Pushing ahead"
        13 -> "Reserved"
        14 -> "AIS-SART"
        else -> "Unknown"
    }

    fun close() {
        closed = true
        socket?.close(1000, "layer off")
        socket = null
    }
}
