package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.AccountType
import com.jyan.nebulatv.data.model.Playlist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Resultado de la prueba del SERVIDOR del proveedor (no de la conexión general):
 * DNS, ping TCP, tiempo de respuesta HTTP, velocidad de transferencia real y
 * parámetros del servidor. Nunca incluye usuario, contraseña ni la URL completa;
 * solo host, puerto, IP y cabeceras públicas.
 */
data class ProviderSpeedResult(
    val playlistName: String = "",
    val host: String = "",
    val port: Int = 0,
    val scheme: String = "http",
    val ip: String = "",
    val tls: Boolean = false,
    val dnsMs: Long = -1L,
    val tcpMs: Long = -1L,
    val responseMs: Long = -1L,
    val downloadMbps: Float = 0f,
    val bytes: Long = 0L,
    val httpCode: Int = 0,
    val serverHeader: String = "",
    val contentType: String = "",
    val error: String = "",
) {
    val ok: Boolean get() = error.isBlank()

    /** Clasificación propia de esta prueba, calculada solo con sus datos. */
    val rating: ConnectionRating get() = rateProvider(tcpMs, responseMs, downloadMbps)

    /** Resumen corto para la fila de ajustes. */
    fun summary(): String {
        if (error.isNotBlank()) return error
        val parts = ArrayList<String>(5)
        if (tcpMs >= 0L) parts += "ping $tcpMs ms"
        if (responseMs >= 0L) parts += "respuesta $responseMs ms"
        parts += String.format(Locale.US, "%.1f Mbps", downloadMbps)
        if (httpCode > 0) parts += "HTTP $httpCode"
        if (serverHeader.isNotBlank()) parts += serverHeader
        return parts.joinToString(" · ")
    }

    /** Detalle completo con los parámetros clave del servidor. */
    fun detail(): String {
        if (error.isNotBlank()) return "Proveedor ${host.ifBlank { "—" }}: $error"
        return buildString {
            append("$scheme://$host:$port")
            if (ip.isNotBlank()) append(" ($ip)")
            append(if (tls) " · TLS" else " · sin TLS")
            if (dnsMs >= 0L) append(" · DNS $dnsMs ms")
            if (tcpMs >= 0L) append(" · ping $tcpMs ms")
            if (responseMs >= 0L) append(" · respuesta $responseMs ms")
            append(String.format(Locale.US, " · %.1f Mbps", downloadMbps))
            append(" · ${bytes / 1024} KB")
            if (httpCode > 0) append(" · HTTP $httpCode")
            if (serverHeader.isNotBlank()) append(" · $serverHeader")
            if (contentType.isNotBlank()) append(" · $contentType")
        }
    }
}

/**
 * Mide el servidor del proveedor de una lista: DNS, conexión TCP, primera
 * respuesta HTTP y velocidad de descarga real (hasta 4 MB). Para Xtream se
 * sondea `player_api.php`, para M3U su URL y para Stalker su portal. Las
 * credenciales nunca se envían ni se muestran.
 */
object ProviderSpeedTest {
    private const val MAX_BYTES = 4_000_000L

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /** URL que se sondea según el tipo de lista. "" = no hay servidor que medir. */
    fun probeUrl(playlist: Playlist): String = when (playlist.type) {
        AccountType.XTREAM -> base(playlist.server)?.plus("/player_api.php").orEmpty()
        AccountType.M3U_URL -> playlist.m3uUrl.trim()
        AccountType.STALKER -> base(playlist.portalUrl).orEmpty()
        AccountType.M3U_FILE -> ""
    }

    private fun base(raw: String): String? {
        val t = raw.trim().trimEnd('/')
        if (t.isBlank()) return null
        return if (t.startsWith("http://", true) || t.startsWith("https://", true)) t else "http://$t"
    }

    suspend fun measure(playlist: Playlist?): ProviderSpeedResult = withContext(Dispatchers.IO) {
        if (playlist == null) {
            return@withContext ProviderSpeedResult(error = "No hay ninguna lista guardada que medir")
        }
        val url = probeUrl(playlist)
        if (url.isBlank()) {
            return@withContext ProviderSpeedResult(
                playlistName = playlist.name,
                error = "La lista es un archivo local: no hay servidor del proveedor que medir",
            )
        }
        val uri = runCatching { URI(url) }.getOrNull()
        val host = uri?.host.orEmpty()
        if (host.isBlank()) {
            return@withContext ProviderSpeedResult(
                playlistName = playlist.name,
                error = "La dirección del servidor no es válida",
            )
        }
        val scheme = uri?.scheme?.lowercase(Locale.US) ?: "http"
        val port = when {
            (uri?.port ?: -1) > 0 -> uri!!.port
            scheme == "https" -> 443
            else -> 80
        }
        var result = ProviderSpeedResult(
            playlistName = playlist.name,
            host = host,
            port = port,
            scheme = scheme,
            tls = scheme == "https",
        )

        // 1) Resolución de nombre.
        val dnsStart = System.nanoTime()
        val ip = runCatching { InetAddress.getByName(host).hostAddress }.getOrNull()
        val dnsMs = (System.nanoTime() - dnsStart) / 1_000_000L
        result = result.copy(ip = ip.orEmpty(), dnsMs = dnsMs)

        // 2) Latencia de conexión TCP al puerto real del proveedor.
        val tcpStart = System.nanoTime()
        val tcpOk = runCatching {
            Socket().use { socket -> socket.connect(InetSocketAddress(host, port), 5000) }
        }.isSuccess
        result = result.copy(tcpMs = if (tcpOk) (System.nanoTime() - tcpStart) / 1_000_000L else -1L)

        // 3) Primera respuesta HTTP y velocidad real de transferencia.
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
            .get()
            .build()
        try {
            val httpStart = System.nanoTime()
            client.newCall(request).execute().use { response ->
                val responseMs = (System.nanoTime() - httpStart) / 1_000_000L
                var bytes = 0L
                val readStart = System.nanoTime()
                response.body?.byteStream()?.use { input ->
                    val buffer = ByteArray(32 * 1024)
                    while (bytes < MAX_BYTES) {
                        val want = minOf(buffer.size.toLong(), MAX_BYTES - bytes).toInt()
                        val read = input.read(buffer, 0, want)
                        if (read < 0) break
                        bytes += read
                    }
                }
                val seconds = (System.nanoTime() - readStart).coerceAtLeast(1L) / 1_000_000_000.0
                val mbps = if (seconds > 0.0) (bytes * 8.0 / 1_000_000.0 / seconds).toFloat() else 0f
                result = result.copy(
                    responseMs = responseMs,
                    downloadMbps = mbps,
                    bytes = bytes,
                    httpCode = response.code,
                    serverHeader = response.header("Server").orEmpty(),
                    contentType = response.header("Content-Type").orEmpty(),
                )
            }
        } catch (e: Exception) {
            result = result.copy(error = e.message?.take(160) ?: "El servidor no respondió")
        }
        result
    }
}
