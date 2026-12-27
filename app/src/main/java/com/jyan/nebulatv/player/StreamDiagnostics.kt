package com.jyan.nebulatv.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Diagnóstico de reproducción con evidencia real: tipo de flujo detectado,
 * código HTTP, Content-Type, error Media3 y cadena de causas. Nunca se guarda
 * ni se registra la URL completa, credenciales, tokens ni cabeceras sensibles.
 */
data class PlaybackDiagnostics(
    val title: String = "",
    val urlRedacted: String = "",
    val protocol: String = "",
    val kind: String = "",
    val state: String = "IDLE",
    val httpCode: Int = 0,
    val contentType: String = "",
    val errorCode: Int = 0,
    val errorCodeName: String = "",
    val cause: String = "",
    val decoder: String = "",
    val startedAt: Long = 0L,
    val readyAt: Long = 0L,
    val firstFrameAt: Long = 0L,
    val errorAt: Long = 0L,
    val retries: Int = 0,
    val probeDetail: String = "",
) {
    val timeToReadyMs: Long get() = if (readyAt > 0 && startedAt > 0) readyAt - startedAt else 0L
    val timeToErrorMs: Long get() = if (errorAt > 0 && startedAt > 0) errorAt - startedAt else 0L

    /** Texto corto para la interfaz; el detalle técnico completo queda en el diagnóstico. */
    val summary: String
        get() = buildList {
            if (state.isNotBlank()) add(state)
            if (kind.isNotBlank()) add(kind)
            if (httpCode > 0) add("HTTP $httpCode")
            if (errorCodeName.isNotBlank()) add(errorCodeName)
            if (cause.isNotBlank()) add(cause)
        }.joinToString(" · ")
}

enum class StreamKind(val label: String) {
    HLS("HLS"),
    DASH("DASH"),
    MPEG_TS("MPEG-TS"),
    PROGRESSIVE("Progresivo"),
    RTSP("RTSP"),
    RTMP("RTMP"),
    ERROR_BODY("Respuesta no válida"),
    UNKNOWN("Desconocido"),
}

data class StreamProbeResult(
    val kind: StreamKind = StreamKind.UNKNOWN,
    val httpCode: Int = 0,
    val contentType: String = "",
    val detail: String = "",
) {
    val httpError: Boolean get() = httpCode >= 400
    val usable: Boolean get() = !httpError && kind != StreamKind.ERROR_BODY && kind != StreamKind.UNKNOWN
}

/**
 * Sonda HTTP mínima para URLs sin extensión reconocible o para enriquecer un
 * error. Lee solo unos kilobytes y cierra la conexión. Se ejecuta fuera del
 * hilo principal.
 */
object StreamProbe {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun probe(url: String, headers: Map<String, String>, maxBytes: Int = 2048): StreamProbeResult {
        if (!url.startsWith("http", ignoreCase = true)) {
            return StreamProbeResult(kind = if (url.startsWith("rtsp", true)) StreamKind.RTSP else StreamKind.RTMP)
        }
        return runCatching {
            val builder = Request.Builder().url(url).header("Range", "bytes=0-$maxBytes")
            headers.forEach { (k, v) -> if (v.isNotBlank() && !k.equals("Range", true)) builder.header(k, v) }
            // Mismo agente que el reproductor interno (VLC): la sonda no debe
            // recibir un 403 que el reproductor real no tendría.
            if (headers.keys.none { it.equals("User-Agent", true) }) {
                builder.header("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
            }
            client.newCall(builder.build()).execute().use { response ->
                val contentType = response.header("Content-Type").orEmpty()
                val bytes = response.body?.byteStream()?.let { input ->
                    val buffer = ByteArray(maxBytes)
                    var total = 0
                    try {
                        while (total < maxBytes) {
                            val read = input.read(buffer, total, maxBytes - total)
                            if (read <= 0) break
                            total += read
                        }
                    } catch (_: java.io.IOException) {
                        // Respuesta cortada: se conserva lo leído para identificarla.
                    }
                    buffer.copyOf(total)
                } ?: ByteArray(0)
                val kind = detectKind(contentType, bytes)
                StreamProbeResult(
                    kind = kind,
                    httpCode = response.code,
                    contentType = contentType.substringBefore(';').trim(),
                    detail = describe(kind, response.code, bytes),
                )
            }
        }.getOrElse { error ->
            StreamProbeResult(detail = sanitizeMessage(error.message ?: error.javaClass.simpleName))
        }
    }

    private fun detectKind(contentType: String, bytes: ByteArray): StreamKind {
        val ct = contentType.lowercase()
        val head = String(bytes, 0, minOf(bytes.size, 512), Charsets.ISO_8859_1).trimStart('\uFEFF', ' ', '\r', '\n', '\t')
        return when {
            head.startsWith("#EXTM3U") -> StreamKind.HLS
            head.contains("<MPD") || (ct.contains("dash") && head.startsWith("<")) -> StreamKind.DASH
            ct.contains("mpegurl") -> StreamKind.HLS
            ct.contains("dash+xml") -> StreamKind.DASH
            ct.contains("mpeg2t") || ct.contains("mp2t") -> StreamKind.MPEG_TS
            bytes.size >= 376 && bytes[0] == 0x47.toByte() && bytes[188] == 0x47.toByte() && bytes[376] == 0x47.toByte() -> StreamKind.MPEG_TS
            bytes.size >= 8 && String(bytes, 4, 4, Charsets.ISO_8859_1) == "ftyp" -> StreamKind.PROGRESSIVE
            bytes.size >= 3 && bytes[0] == 'F'.code.toByte() && bytes[1] == 'L'.code.toByte() && bytes[2] == 'V'.code.toByte() -> StreamKind.PROGRESSIVE
            ct.startsWith("video/") || ct.startsWith("audio/") -> StreamKind.PROGRESSIVE
            head.startsWith("<") || head.startsWith("{") || head.startsWith("[") -> StreamKind.ERROR_BODY
            ct.contains("html") || ct.contains("json") -> StreamKind.ERROR_BODY
            else -> StreamKind.UNKNOWN
        }
    }

    private fun describe(kind: StreamKind, code: Int, bytes: ByteArray): String = buildString {
        append("HTTP $code")
        if (kind == StreamKind.ERROR_BODY) append(" · el servidor devolvió texto/HTML/JSON en lugar de vídeo")
        if (bytes.isEmpty()) append(" · cuerpo vacío")
    }

    /** Oculta credenciales y query strings: solo esquema, host y último segmento de ruta. */
    fun redactUrl(raw: String): String = runCatching {
        val uri = URI(raw)
        val host = uri.host ?: return@runCatching "(URL sin host)"
        val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
        val safePath = when {
            segments.isEmpty() -> ""
            segments.size == 1 -> "/${segments[0]}"
            else -> "/…/${segments.last()}"
        }
        val port = if (uri.port > 0) ":${uri.port}" else ""
        "${uri.scheme ?: "url"}://$host$port$safePath"
    }.getOrDefault("(URL no válida)")

    private val urlRegex = Regex("""[A-Za-z][A-Za-z0-9+.-]*://\S+""")

    /** Sustituye cualquier URL por su versión redactada dentro de un mensaje de error. */
    fun sanitizeMessage(message: String): String =
        urlRegex.replace(message) { match -> redactUrl(match.value.trimEnd('.', ',', ')', ']', '\'', '"')) }
            .take(300)
}

/**
 * Clasifica un error de Media3: permanente (no reintentar) o transitorio
 * (reintento limitado con backoff).
 */
data class PlaybackFailure(
    val permanent: Boolean,
    val httpCode: Int = 0,
    val contentType: String = "",
    val label: String = "",
    val detail: String = "",
)

fun classifyPlaybackError(error: PlaybackException): PlaybackFailure {
    var httpCode = 0
    var contentType = ""
    val causes = mutableListOf<String>()
    var cause: Throwable? = error
    var depth = 0
    while (cause != null && depth < 8) {
        if (cause is HttpDataSource.InvalidResponseCodeException) {
            httpCode = cause.responseCode
            contentType = cause.headerFields?.entries
                ?.firstOrNull { it.key.equals("Content-Type", true) }
                ?.value?.firstOrNull().orEmpty()
        }
        val name = cause.javaClass.simpleName
        val message = cause.message?.takeIf { it.isNotBlank() }?.let(StreamProbe::sanitizeMessage)
        if (message != null) causes += "$name: $message" else causes += name
        cause = cause.cause
        depth++
    }
    val code = error.errorCode
    val permanent = when (code) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        -> false
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> httpCode !in 500..599 && httpCode != 408 && httpCode != 429
        else -> true
    }
    val label = when {
        httpCode == 401 || httpCode == 403 -> "Acceso denegado (HTTP $httpCode). Comprueba usuario, contraseña o la lista."
        httpCode == 404 -> "El servidor no encuentra el stream (HTTP 404)."
        httpCode >= 500 -> "El servidor falla (HTTP $httpCode)."
        code == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            code == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
            "Formato no reconocido: el servidor no devuelve un stream válido."
        code == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
            code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
            "El equipo no puede decodificar este stream."
        error.isTransientNetworkError() -> "Error de red al conectar con el servidor."
        else -> error.getErrorCodeName()
    }
    return PlaybackFailure(
        permanent = permanent,
        httpCode = httpCode,
        contentType = contentType,
        label = label,
        detail = causes.joinToString(" ← "),
    )
}

private fun PlaybackException.isTransientNetworkError(): Boolean = when (errorCode) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
    -> true
    else -> false
}
