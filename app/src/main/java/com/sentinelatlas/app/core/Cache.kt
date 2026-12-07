package com.sentinelatlas.app.core

import android.content.Context
import java.io.File

data class Cached(val body: String, val timestamp: Long)

/**
 * Small file cache. Sentinel Atlas is useful on a plane and on bad mobile
 * networks, so every feed keeps its last good payload and the UI marks data
 * that came from disk.
 */
object DiskCache {
    private fun bodyFile(context: Context, key: String) =
        File(context.cacheDir, "sentinel_$key.json")

    private fun stampFile(context: Context, key: String) =
        File(context.cacheDir, "sentinel_$key.stamp")

    fun write(context: Context, key: String, body: String) {
        runCatching {
            bodyFile(context, key).writeText(body)
            stampFile(context, key).writeText(System.currentTimeMillis().toString())
        }
    }

    fun read(context: Context, key: String, maxAgeMillis: Long = Long.MAX_VALUE): Cached? {
        return runCatching {
            val body = bodyFile(context, key)
            val stamp = stampFile(context, key)
            if (!body.exists() || !stamp.exists()) return null
            val time = stamp.readText().trim().toLongOrNull() ?: return null
            if (maxAgeMillis != Long.MAX_VALUE && System.currentTimeMillis() - time > maxAgeMillis) {
                return null
            }
            Cached(body.readText(), time)
        }.getOrNull()
    }

    fun ageMillis(context: Context, key: String): Long? {
        return runCatching {
            val stamp = stampFile(context, key)
            if (!stamp.exists()) null
            else System.currentTimeMillis() - stamp.readText().trim().toLong()
        }.getOrNull()
    }
}
