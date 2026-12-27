package com.jyan.nebulatv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Socket

data class SpeedResult(val downloadMbps: Float, val uploadMbps: Float, val pingMs: Long) {
    /** Clasificación propia de esta prueba, calculada solo con sus datos. */
    val rating: ConnectionRating get() = rateConnection(downloadMbps, pingMs)
}

object SpeedTest {
    private val client = OkHttpClient.Builder().build()

    suspend fun measure(): SpeedResult = withContext(Dispatchers.IO) {
        var bytes = 0L
        val started = System.currentTimeMillis()
        try {
            val request = Request.Builder().url("https://speed.cloudflare.com/__down?bytes=8000000").build()
            client.newCall(request).execute().use { response ->
                response.body?.byteStream()?.use { input ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        bytes += read
                    }
                }
            }
        } catch (_: Exception) {}
        val seconds = ((System.currentTimeMillis() - started).coerceAtLeast(1)) / 1000f
        val down = (bytes * 8f) / 1_000_000f / seconds

        val ping = try {
            val t = System.currentTimeMillis()
            Socket().use { it.connect(InetSocketAddress("1.1.1.1", 53), 1200) }
            System.currentTimeMillis() - t
        } catch (_: Exception) {
            -1L
        }
        SpeedResult(down, 0f, ping)
    }
}
