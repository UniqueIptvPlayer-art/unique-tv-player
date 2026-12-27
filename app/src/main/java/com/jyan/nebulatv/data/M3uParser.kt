package com.jyan.nebulatv.data

import android.content.Context
import android.net.Uri
import com.jyan.nebulatv.data.db.CatalogDbStore
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.util.CountryResolver
import com.jyan.nebulatv.util.isAdult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.BufferedReader
import java.io.Reader
import java.util.UUID
import java.util.concurrent.TimeUnit

object M3uParser {
    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        // El endpoint M3U de un panel puede tardar minutos en generar la lista:
        // con 60 s se cortaba y parecía que el servidor no respondía.
        .readTimeout(180, TimeUnit.SECONDS)
        // Listas enormes (cientos de MB) pueden tardar mucho: sin corte a los 10 minutos.
        .callTimeout(30, TimeUnit.MINUTES)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /** Misma User-Agent que usa la conexión Xtream (que sí funciona con estos servidores). */
    private const val UA_APP = "NebulaTVBox/1.0 (X88 PRO 13)"
    private const val UA_VLC = "VLC/3.0.20 LibVLC/3.0.20"

    /**
     * Petición M3U. Si la URL trae usuario y contraseña (`http://u:p@host:puerto/...`)
     * se quitan de la URL y se envían como cabecera Authorization: OkHttp no las
     * manda solo y el servidor podía rechazar (o dejar sin respuesta) la petición.
     */
    internal fun requestFor(url: String, userAgent: String): Request {
        val trimmed = M3uUrl.normalize(url)
        val parsed = trimmed.toHttpUrlOrNull()
        val builder = Request.Builder().header("User-Agent", userAgent)
        if (parsed != null && (parsed.username.isNotEmpty() || parsed.password.isNotEmpty())) {
            builder.url(parsed.newBuilder().username("").password("").build())
            builder.header("Authorization", Credentials.basic(parsed.username, parsed.password))
        } else {
            builder.url(trimmed)
        }
        return builder.build()
    }

    /** Abre la URL; si el servidor rechaza la User-Agent de la app se reintenta con la de VLC. */
    private fun open(url: String): Response {
        val first = client.newCall(requestFor(url, UA_APP)).execute()
        if (first.code == 401 || first.code == 403) {
            first.close()
            return client.newCall(requestFor(url, UA_VLC)).execute()
        }
        return first
    }

    /** Resultado de una lista M3U: canales en vivo y, si el M3U los trae, películas y series. */
    data class Result(
        val channels: List<Channel>,
        val movies: List<VodItem>,
        val series: List<VodItem>,
        /** URL XMLTV declarada en la cabecera #EXTM3U (url-tvg / x-tvg-url). */
        val epgUrl: String = "",
    )

    suspend fun parseUrl(url: String, playlistId: String = ""): List<Channel> = fetchUrl(url, playlistId).channels

    suspend fun fetchUrl(url: String, playlistId: String = ""): Result = withContext(Dispatchers.IO) {
        open(url).use { response: Response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code, "HTTP ${response.code}")
            val body = response.body?.charStream() ?: throw EmptyListException("El servidor devolvió una respuesta vacía.")
            parseReader(checkedM3u(body), playlistId)
        }
    }

    suspend fun parseUri(context: Context, uri: Uri, playlistId: String = ""): List<Channel> = fetchUri(context, uri, playlistId).channels

    suspend fun fetchUri(context: Context, uri: Uri, playlistId: String = ""): Result = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("No se pudo leer el archivo M3U")
        stream.bufferedReader().use { parseReader(checkedM3u(it), playlistId) }
    }

    /** Comprueba la cabecera: una página HTML de error o un JSON no son una lista M3U. */
    private fun checkedM3u(reader: Reader): java.io.BufferedReader {
        val br = reader as? java.io.BufferedReader ?: java.io.BufferedReader(reader, 64 * 1024)
        br.mark(65536)
        var head = ""
        while (head.isBlank()) head = br.readLine() ?: break
        br.reset()
        val h = head.trimStart('\uFEFF', ' ')
        if (h.isBlank()) throw EmptyListException("El servidor devolvió una respuesta vacía.")
        if (!h.startsWith("#EXTM3U", true) && !h.startsWith("#EXTINF", true)) {
            throw InvalidFormatException("El contenido no es una lista M3U válida (¿URL equivocada o página de error?).")
        }
        return br
    }

    fun parse(content: String, playlistId: String = ""): List<Channel> = parseReader(content.reader(), playlistId).channels

    /** Lee línea a línea: una lista de 100 MB no se carga entera en memoria. */
    fun parseReader(reader: Reader, playlistId: String = ""): Result {
        val channels = ArrayList<Channel>(2048)
        val movies = ArrayList<VodItem>()
        val series = ArrayList<VodItem>()
        val seen = HashSet<String>()
        var attrs = emptyMap<String, String>()
        var displayName = ""
        var group = ""
        var properties = emptyMap<String, String>()
        var headerEpgUrl = ""

        fun reset() {
            attrs = emptyMap(); displayName = ""; group = ""; properties = emptyMap()
        }

        fun flush(url: String) {
            val lower = url.lowercase()
            if (!(lower.startsWith("http") || lower.startsWith("rtmp") || lower.startsWith("rtsp") || lower.startsWith("file"))) {
                return
            }
            val name = displayName.ifBlank { attrs["tvg-name"] ?: url.substringAfterLast('/') }
            val groupName = group.ifBlank { attrs["group-title"] ?: "General" }
            val tvgId = attrs["tvg-id"].orEmpty()
            // La PK de Room es global. Incluir el ID de lista evita que dos
            // listas M3U con el mismo canal se sobrescriban entre sí.
            val uniqueId = UUID.nameUUIDFromBytes((playlistId + "|" + tvgId + "|" + name + "|" + url).toByteArray()).toString()
            if (!seen.add(uniqueId)) { reset(); return }

            // El tipo NUNCA queda nulo: primero manda la ruta (/movie/, /series/)
            // y después las palabras del group-title (PELI, CINE, VOD, SERIE…).
            val kind = CatalogDbStore.classifyVod(groupName, url)
            if (kind != "live") {
                val countryHint = attrs["tvg-country"].orEmpty().ifBlank { attrs["country"].orEmpty() }
                val countryInfo = CountryResolver.detect(countryHint, groupName, name, tvgId, useNameKeywords = false)
                val item = VodItem(
                    id = if (kind == "series") "m3user-$uniqueId" else "m3uvod-$uniqueId",
                    name = name,
                    streamId = CatalogDbStore.streamIdFrom(url, uniqueId),
                    categoryId = CatalogDbStore.categoryKey(groupName),
                    poster = attr(attrs, "tvg-logo", "logo", "poster", "cover"),
                    backdrop = attr(attrs, "backdrop", "backdrop-path", "fanart", "tvg-backdrop"),
                    description = attr(attrs, "description", "plot", "overview", "synopsis", "tvg-description"),
                    year = attr(attrs, "year", "release-year", "releasedate", "release_date"),
                    duration = attr(attrs, "duration", "runtime", "tvg-duration"),
                    quality = attr(attrs, "quality", "tvg-quality", "resolution"),
                    rating = attr(attrs, "rating", "tvg-rating", "vote-average"),
                    category = groupName,
                    streamUrl = url,
                    isSeries = kind == "series",
                    country = countryInfo.name,
                    countryCode = countryInfo.code,
                    countryName = countryInfo.name,
                    genre = attr(attrs, "tvg-genre", "genre").ifBlank { CountryResolver.cleanGroup(groupName) },
                    director = attr(attrs, "director", "tvg-director"),
                    cast = attr(attrs, "cast", "actors", "tvg-cast"),
                    trailer = attr(attrs, "trailer", "youtube-trailer", "tvg-trailer"),
                )
                if (kind == "series") series += item else movies += item
                reset()
                return
            }

            val headers = properties.filterKeys { it.startsWith("http-") || it.contains("header") }
                .mapKeys { if (it.key == "http-user-agent") "User-Agent" else it.key.removePrefix("http-") }
            val channelId = "m3u-$uniqueId"
            val channelCountry = CountryResolver.detect(
                attrs["tvg-country"].orEmpty().ifBlank { attrs["country"].orEmpty() },
                groupName,
                name,
                tvgId,
            )
            channels += Channel(
                id = channelId,
                name = name,
                streamId = CatalogDbStore.streamIdFrom(url, uniqueId),
                categoryId = CatalogDbStore.categoryKey(groupName),
                logo = attr(attrs, "tvg-logo", "logo"),
                group = groupName,
                streamUrl = url,
                epgId = tvgId,
                epgName = attrs["tvg-name"].orEmpty(),
                userAgent = properties["http-user-agent"].orEmpty(),
                headers = headers,
                catchup = !attrs["catchup"].isNullOrBlank(),
                mirrorUrls = properties["mirror"]?.split("|")?.filter { it.isNotBlank() } ?: emptyList(),
                adult = isAdult(name) || isAdult(groupName),
                country = channelCountry.name,
                countryCode = channelCountry.code,
                countryName = channelCountry.name,
                genre = CountryResolver.cleanGroup(groupName),
            )
            reset()
        }

        BufferedReader(reader).useLines { sequence ->
            for (raw in sequence) {
                val line = raw.trim()
                if (line.isEmpty()) continue
                when {
                    line.startsWith("#EXTM3U", true) -> {
                        val header = attrRegex.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                        headerEpgUrl = header["url-tvg"].orEmpty().ifBlank { header["x-tvg-url"].orEmpty() }
                            .split(',', ' ', ';')
                            .map { it.trim() }
                            .firstOrNull { it.startsWith("http", true) }
                            .orEmpty()
                    }
                    line.startsWith("#EXTINF") -> {
                        val comma = nameComma(line)
                        displayName = if (comma >= 0) line.substring(comma + 1).trim() else ""
                        val head = if (comma >= 0) line.substring(0, comma) else line
                        attrs = attrRegex.findAll(head).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                        group = attrs["group-title"] ?: group
                    }
                    line.startsWith("#EXTGRP:") -> group = line.removePrefix("#EXTGRP:").trim()
                    line.startsWith("#KODIPROP:") || line.startsWith("#EXTVLCOPT:") -> {
                        val body = line.substringAfter(':').trim()
                        val idx = body.indexOf('=')
                        if (idx > 0) properties = properties + (body.take(idx).trim() to body.substring(idx + 1).trim())
                    }
                    line.startsWith("#") -> Unit
                    else -> flush(line)
                }
            }
        }
        return Result(channels, movies, series, headerEpgUrl)
    }

    private fun attr(attrs: Map<String, String>, vararg keys: String): String =
        keys.firstNotNullOfOrNull { key -> attrs[key]?.takeIf { it.isNotBlank() } }.orEmpty()

    // ------------------------------------------------------------------
    // Motor progresivo V2: un elemento cada vez, sin listas completas
    // ------------------------------------------------------------------

    /**
     * Lee la lista línea a línea y entrega cada elemento en cuanto se completa.
     * El motor lo escribe en lotes de 300; aquí no se acumula el catálogo.
     * Una línea inválida se registra y se continúa con el resto.
     */
    suspend fun streamUrl(
        url: String,
        playlistId: String,
        onItem: suspend (type: String, item: Any) -> Unit,
        onWarning: (String) -> Unit = {},
        onEpgUrl: (String) -> Unit = {},
        onBytes: (read: Long, total: Long) -> Unit = { _, _ -> },
    ): Int = withContext(Dispatchers.IO) {
        // La cancelación de la corrutina corta la descarga en curso.
        val holder = arrayOfNulls<okhttp3.Call>(1)
        val cancellation = currentCoroutineContext().job.invokeOnCompletion { holder[0]?.cancel() }
        try {
            fun execute(userAgent: String): Response {
                val call = client.newCall(requestFor(url, userAgent))
                holder[0] = call
                return call.execute()
            }
            var first = execute(UA_APP)
            // Algunos paneles rechazan get.php según la User-Agent: segundo intento como VLC.
            if (!first.isSuccessful && first.code !in 500..599) {
                first.close()
                first = execute(UA_VLC)
            }
            first.use { response ->
                if (!response.isSuccessful) throw HttpStatusException(response.code, "HTTP ${response.code}")
                val body = response.body ?: throw EmptyListException("El servidor devolvió una respuesta vacía.")
                // Se cuentan los bytes leídos para que la barra de progreso muestre
                // un porcentaje real cuando el servidor informa del tamaño.
                val charset = body.contentType()?.charset() ?: Charsets.UTF_8
                val total = body.contentLength()
                val counting = CountingInputStream(body.byteStream()) { read -> onBytes(read, total) }
                val reader = java.io.BufferedReader(java.io.InputStreamReader(counting, charset), 64 * 1024)
                streamReader(checkedM3u(reader), playlistId, onItem, onWarning, onEpgUrl)
            }
        } finally {
            cancellation.dispose()
        }
    }

    suspend fun streamUri(
        context: Context,
        uri: Uri,
        playlistId: String,
        onItem: suspend (type: String, item: Any) -> Unit,
        onWarning: (String) -> Unit = {},
        onEpgUrl: (String) -> Unit = {},
        onBytes: (read: Long, total: Long) -> Unit = { _, _ -> },
    ): Int = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("No se pudo leer el archivo M3U")
        val total = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: -1L
        val counting = CountingInputStream(stream) { read -> onBytes(read, total) }
        counting.bufferedReader().use { streamReader(checkedM3u(it), playlistId, onItem, onWarning, onEpgUrl) }
    }

    /** Cuenta los bytes consumidos sin retener nada: solo notifica el total leído. */
    private class CountingInputStream(
        input: java.io.InputStream,
        private val onProgress: (Long) -> Unit,
    ) : java.io.FilterInputStream(input) {
        private var count = 0L
        override fun read(): Int {
            val b = super.read()
            if (b >= 0) { count++; onProgress(count) }
            return b
        }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) { count += n; onProgress(count) }
            return n
        }
    }

    suspend fun streamReader(
        reader: Reader,
        playlistId: String,
        onItem: suspend (type: String, item: Any) -> Unit,
        onWarning: (String) -> Unit = {},
        onEpgUrl: (String) -> Unit = {},
    ): Int {
        var attrs = emptyMap<String, String>()
        var displayName = ""
        var group = ""
        var properties = emptyMap<String, String>()
        var headerEpgUrl = ""
        var emitted = 0
        var failedLines = 0

        fun reset() {
            attrs = emptyMap(); displayName = ""; group = ""; properties = emptyMap()
        }

        suspend fun flush(url: String) {
            val lower = url.lowercase()
            if (!(lower.startsWith("http") || lower.startsWith("rtmp") || lower.startsWith("rtsp") || lower.startsWith("file"))) {
                reset(); return
            }
            try {
                val name = displayName.ifBlank { attrs["tvg-name"] ?: url.substringAfterLast('/') }
                val groupName = group.ifBlank { attrs["group-title"] ?: "General" }
                val tvgId = attrs["tvg-id"].orEmpty()
                val uniqueId = UUID.nameUUIDFromBytes((playlistId + "|" + tvgId + "|" + name + "|" + url).toByteArray()).toString()
                val kind = CatalogDbStore.classifyVod(groupName, url)
                if (kind != "live") {
                    val countryHint = attrs["tvg-country"].orEmpty().ifBlank { attrs["country"].orEmpty() }
                    val countryInfo = CountryResolver.detect(countryHint, groupName, name, tvgId, useNameKeywords = false)
                    val item = VodItem(
                        id = if (kind == "series") "m3user-$uniqueId" else "m3uvod-$uniqueId",
                        name = name,
                        streamId = CatalogDbStore.streamIdFrom(url, uniqueId),
                        categoryId = CatalogDbStore.categoryKey(groupName),
                        poster = attr(attrs, "tvg-logo", "logo", "poster", "cover"),
                        backdrop = attr(attrs, "backdrop", "backdrop-path", "fanart", "tvg-backdrop"),
                        description = attr(attrs, "description", "plot", "overview", "synopsis", "tvg-description"),
                        year = attr(attrs, "year", "release-year", "releasedate", "release_date"),
                        duration = attr(attrs, "duration", "runtime", "tvg-duration"),
                        quality = attr(attrs, "quality", "tvg-quality", "resolution"),
                        rating = attr(attrs, "rating", "tvg-rating", "vote-average"),
                        category = groupName,
                        streamUrl = url,
                        isSeries = kind == "series",
                        country = countryInfo.name,
                        countryCode = countryInfo.code,
                        countryName = countryInfo.name,
                        genre = attr(attrs, "tvg-genre", "genre").ifBlank { CountryResolver.cleanGroup(groupName) },
                        director = attr(attrs, "director", "tvg-director"),
                        cast = attr(attrs, "cast", "actors", "tvg-cast"),
                        trailer = attr(attrs, "trailer", "youtube-trailer", "tvg-trailer"),
                    )
                    onItem(kind, item)
                    emitted++
                    reset()
                    return
                }

                val headers = properties.filterKeys { it.startsWith("http-") || it.contains("header") }
                    .mapKeys { if (it.key == "http-user-agent") "User-Agent" else it.key.removePrefix("http-") }
                val channelCountry = CountryResolver.detect(
                    attrs["tvg-country"].orEmpty().ifBlank { attrs["country"].orEmpty() },
                    groupName,
                    name,
                    tvgId,
                )
                onItem(
                    "live",
                    Channel(
                        id = "m3u-$uniqueId",
                        name = name,
                        streamId = CatalogDbStore.streamIdFrom(url, uniqueId),
                        categoryId = CatalogDbStore.categoryKey(groupName),
                        logo = attr(attrs, "tvg-logo", "logo"),
                        group = groupName,
                        streamUrl = url,
                        epgId = tvgId,
                        epgName = attrs["tvg-name"].orEmpty(),
                        userAgent = properties["http-user-agent"].orEmpty(),
                        headers = headers,
                        catchup = !attrs["catchup"].isNullOrBlank(),
                        mirrorUrls = properties["mirror"]?.split("|")?.filter { it.isNotBlank() } ?: emptyList(),
                        adult = isAdult(name) || isAdult(groupName),
                        country = channelCountry.name,
                        countryCode = channelCountry.code,
                        countryName = channelCountry.name,
                        genre = CountryResolver.cleanGroup(groupName),
                    ),
                )
                emitted++
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                failedLines++
                onWarning("Línea ${emitted + failedLines}: ${e.message}")
            } finally {
                reset()
            }
        }

        BufferedReader(reader).useLines { sequence ->
            for (raw in sequence) {
                currentCoroutineContext().ensureActive()
                val line = raw.trim()
                if (line.isEmpty()) continue
                when {
                    line.startsWith("#EXTM3U", true) -> {
                        val header = attrRegex.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                        headerEpgUrl = header["url-tvg"].orEmpty().ifBlank { header["x-tvg-url"].orEmpty() }
                            .split(',', ' ', ';')
                            .map { it.trim() }
                            .firstOrNull { it.startsWith("http", true) }
                            .orEmpty()
                        if (headerEpgUrl.isNotBlank()) onEpgUrl(headerEpgUrl)
                    }
                    line.startsWith("#EXTINF") -> {
                        val comma = nameComma(line)
                        displayName = if (comma >= 0) line.substring(comma + 1).trim() else ""
                        val head = if (comma >= 0) line.substring(0, comma) else line
                        attrs = attrRegex.findAll(head).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                        group = attrs["group-title"] ?: group
                    }
                    line.startsWith("#EXTGRP:") -> group = line.removePrefix("#EXTGRP:").trim()
                    line.startsWith("#KODIPROP:") || line.startsWith("#EXTVLCOPT:") -> {
                        val body = line.substringAfter(':').trim()
                        val idx = body.indexOf('=')
                        if (idx > 0) properties = properties + (body.take(idx).trim() to body.substring(idx + 1).trim())
                    }
                    line.startsWith("#") -> Unit
                    else -> flush(line)
                }
            }
        }
        if (emitted == 0) {
            throw EmptyListException("La lista M3U no contiene ningún elemento reproducible")
        }
        return emitted
    }

    /** Primera coma que no está dentro de comillas: separa los atributos del nombre. */
    private fun nameComma(line: String): Int {
        var inQuotes = false
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }
}
