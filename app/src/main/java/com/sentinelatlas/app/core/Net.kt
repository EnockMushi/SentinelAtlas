package com.sentinelatlas.app.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * One shared HTTP client for every feed. All endpoints used by the keyless
 * layers are HTTPS; the client deliberately has tight timeouts so a flaky
 * mobile connection never blocks the map for long.
 */
object Net {
    const val USER_AGENT = "SentinelAtlas/1.0 (Android; +https://github.com/)"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
            headers.forEach { (key, value) -> builder.header(key, value) }
            client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code} from ${response.request.url}")
                }
                response.body?.string() ?: error("Empty response from $url")
            }
        }
}
