package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.Episode
import com.jyan.nebulatv.data.model.Playlist
import com.jyan.nebulatv.data.model.Program
import com.jyan.nebulatv.data.model.Season
import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.util.CountryResolver
import com.jyan.nebulatv.util.isAdult
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeToSequence
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
object XtreamApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS) // tiempo máximo SIN recibir datos (no limita la descarga total)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES) // tope total: evita quedarse cargando eternamente
        .build()
    /** Cliente corto solo para "Probar conexión": no espera listas completas. */
    private val testClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    data class Result(
        val channels: List<Channel>,
        val movies: List<VodItem>,
        val series: List<VodItem>,
        val categories: List<String>,
        val programs: Map<String, List<Program>>,
        val warnings: List<String> = emptyList(),
        val expiresAt: Long? = null,
    )

    /** Prueba rápida: solo valida la cuenta. Contar streams es lo que hacía creer que no respondía. */
    suspend fun testConnection(playlist: Playlist): String = withContext(Dispatchers.IO) {
        val base = baseUrl(playlist.server)
        val auth = mapOf("username" to playlist.username, "password" to playlist.password)
        val obj = getJson(base, "player_api.php", auth, testClient).obj()
            ?: return@withContext "Conexión correcta (respuesta inesperada del servidor)"
        val info = obj["user_info"] as? JsonObject
        val status = info?.str("status").orEmpty()
        if (!status.equals("Active", true)) {
            return@withContext "Usuario incorrecto (estado: ${status.ifBlank { "desconocido" }})"
        }
        "Conexión correcta · cuenta activa"
    }

    private data class Section<T>(val items: List<T>, val error: Exception?)

    /** Reintenta una sección: algunos面板 cortan la primera conexión; la segunda suele entrar. */
    private fun <T> section(times: Int = 2, block: () -> List<T>): Section<T> {
        var last: Exception? = null
        repeat(times) { attempt ->
            try {
                return Section(block(), null)
            } catch (e: Exception) {
                last = e
                // No repetir errores de formato/datos: solo fallos transitorios
                // de red. Repetir un JSON roto duplicaba minutos de espera sin
                // posibilidad real de corregir la respuesta.
                if (attempt + 1 < times && NetErrors.isTransient(e)) {
                    Thread.sleep(1500)
                } else {
                    return Section(emptyList(), e)
                }
            }
        }
        return Section(emptyList(), last)
    }

    /** Nombre de categoría: los listados de Xtream solo traen category_id, el nombre sale del mapa. */
    private fun JsonObject.categoryOf(names: Map<String, String>, fallback: String): String =
        str("category_name").ifBlank { names[str("category_id")].orEmpty() }.ifBlank { fallback }

    /** URL del EPG completo (XMLTV) que ofrece cualquier panel Xtream. */
    fun xmltvUrl(playlist: Playlist): String = baseUrl(playlist.server).newBuilder()
        .addPathSegment("xmltv.php")
        .addQueryParameter("username", playlist.username)
        .addQueryParameter("password", playlist.password)
        .build().toString()

    suspend fun fetch(playlist: Playlist, progress: (String) -> Unit = {}): Result = coroutineScope {
        val base = baseUrl(playlist.server)
        val auth = mapOf("username" to playlist.username, "password" to playlist.password)

        // Comprobación previa: con credenciales malas el panel devuelve un objeto en vez de la lista y el error salía ilegible.
        val account = getJson(base, "player_api.php", auth, testClient).obj()?.get("user_info") as? JsonObject
        if (account != null) {
            val status = account.str("status")
            if (account.str("auth") == "0" || (status.isNotBlank() && !status.equals("Active", true))) {
                throw IllegalStateException("Usuario o contraseña incorrectos, o cuenta ${status.lowercase().ifBlank { "inactiva" }}")
            }
        }

        progress("Descargando canales en directo desde Xtream…")
        val (liveNames, live) = run {
            val names = categoryMap(base, auth, "get_live_categories")
            val items = section {
                actionStream(base, auth, "get_live_streams", "get_live_categories", "category_id") { o ->
                    val id = o.str("stream_id").takeIf { it.isNotBlank() }
                    id?.let {
                        val name = o.str("name").ifBlank { it }
                        val group = o.categoryOf(names, "General")
                        val countryInfo = CountryResolver.detect(
                            o.str("country"), group, name, o.str("epg_channel_id"),
                        )
                        Channel(
                            id = "xtream-${playlist.id}-$it",
                            name = name,
                            streamId = it,
                            categoryId = o.str("category_id"),
                            logo = o.str("stream_icon"),
                            group = group,
                            streamUrl = base.newBuilder()
                                .addPathSegment("live").addPathSegment(playlist.username).addPathSegment(playlist.password)
                                .addPathSegment("$it.ts").build().toString(),
                            epgId = o.str("epg_channel_id"),
                            epgName = name,
                            headers = mapOf("Referer" to base.toString()),
                            catchup = o.str("tv_archive") == "1",
                            adult = isAdult(name) || isAdult(group),
                            country = countryInfo.name,
                            countryCode = countryInfo.code,
                            countryName = countryInfo.name,
                            genre = CountryResolver.cleanGroup(group),
                        )
                    }
                }
            }
            names to items
        }

        progress("Canales procesados: ${live.items.size}. Descargando películas…")
        val (vodNames, vod) = run {
            val names = categoryMap(base, auth, "get_vod_categories")
            val items = section {
                actionStream(base, auth, "get_vod_streams", "get_vod_categories", "category_id") { o ->
                    val id = o.str("stream_id").takeIf { it.isNotBlank() }
                    id?.let {
                        val ext = o.str("container_extension").ifBlank { "mp4" }
                        val name = o.str("name").ifBlank { it }
                        val category = o.categoryOf(names, "Películas")
                        val countryInfo = CountryResolver.detect(
                            o.str("country"), category, name, useNameKeywords = false,
                        )
                        VodItem(
                            id = "xvod-${playlist.id}-$it",
                            name = name,
                            streamId = it,
                            categoryId = o.str("category_id"),
                            poster = o.str("stream_icon").ifBlank { o.str("cover_big") },
                            backdrop = o.str("backdrop_path"),
                            description = o.str("plot").ifBlank { o.str("description") }.take(4000),
                            year = o.str("year"),
                            duration = o.str("duration"),
                            quality = o.str("quality"),
                            rating = o.str("rating"),
                            category = category,
                            streamUrl = base.newBuilder().addPathSegment("movie").addPathSegment(playlist.username)
                                .addPathSegment(playlist.password).addPathSegment("$it.$ext").build().toString(),
                            headers = mapOf("Referer" to base.toString()),
                            country = countryInfo.name,
                            countryCode = countryInfo.code,
                            countryName = countryInfo.name,
                            genre = o.str("genre").trim(),
                            director = o.str("director"),
                            cast = o.str("cast").ifBlank { o.str("actors") },
                            trailer = o.str("trailer").ifBlank { o.str("youtube_trailer") },
                        )
                    }
                }
            }
            names to items
        }

        progress("Películas procesadas: ${vod.items.size}. Descargando series…")
        val (seriesNames, series) = run {
            val names = categoryMap(base, auth, "get_series_categories")
            val items = section {
                actionStream(base, auth, "get_series", "get_series_categories", "category_id") { o ->
                    val sid = o.str("series_id").takeIf { it.isNotBlank() }
                    sid?.let {
                        val name = o.str("name").ifBlank { it }
                        val category = o.categoryOf(names, "Series")
                        val countryInfo = CountryResolver.detect(
                            o.str("country"), category, name, useNameKeywords = false,
                        )
                        VodItem(
                            id = "xser-${playlist.id}-$it",
                            name = name,
                            streamId = it,
                            categoryId = o.str("category_id"),
                            poster = o.str("cover").ifBlank { o.str("poster") }.ifBlank { o.str("stream_icon") },
                            backdrop = o.str("backdrop_path"),
                            description = o.str("plot").ifBlank { o.str("description") }.take(4000),
                            year = o.str("year"),
                            duration = o.str("duration"),
                            quality = o.str("quality"),
                            rating = o.str("rating"),
                            category = category,
                            isSeries = true,
                            country = countryInfo.name,
                            countryCode = countryInfo.code,
                            countryName = countryInfo.name,
                            genre = o.str("genre").trim(),
                            director = o.str("director"),
                            cast = o.str("cast").ifBlank { o.str("actors") },
                            trailer = o.str("trailer").ifBlank { o.str("youtube_trailer") },
                        )
                    }
                }
            }
            names to items
        }

        progress("${live.items.size} canales descargados… cargando películas y series")
        progress("${vod.items.size} películas descargadas… cargando series")
        val warnings = listOfNotNull(
            live.error?.let { "Canales: ${it.message}" },
            vod.error?.let { "Películas: ${it.message}" },
            series.error?.let { "Series: ${it.message}" },
        )

        // Solo es un fallo de la lista si no se pudo descargar nada y hubo un error real.
        if (live.items.isEmpty() && vod.items.isEmpty() && series.items.isEmpty()) {
            (live.error ?: vod.error ?: series.error)?.let { throw it }
        }

        val derived = live.items.map { it.group } + vod.items.map { it.category } + series.items.map { it.category }
        Result(
            live.items,
            vod.items,
            series.items,
            (liveNames.values + vodNames.values + seriesNames.values + derived)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct(),
            emptyMap(),
            warnings,
            parseExpiration(account),
        )
    }

    private fun categoryMap(base: HttpUrl, auth: Map<String, String>, action: String): Map<String, String> = try {
        arr(getJson(base, "player_api.php", auth + ("action" to action))).mapNotNull { el ->
            val o = el.obj() ?: return@mapNotNull null
            val id = o.str("category_id")
            val name = o.str("category_name")
            if (id.isBlank() || name.isBlank()) null else id to name
        }.toMap()
    } catch (_: Exception) {
        emptyMap()
    }

    /**
     * Guía corta de un canal concreto. Se usa como respaldo cuando el XMLTV del
     * panel no trae ese canal; no se llama para toda la lista de golpe.
     */
    suspend fun shortEpg(playlist: Playlist, streamId: String, limit: Int = 24): List<Program> =
        withContext(Dispatchers.IO) {
            if (streamId.isBlank()) return@withContext emptyList()
            val base = baseUrl(playlist.server)
            val auth = mapOf(
                "username" to playlist.username,
                "password" to playlist.password,
            )
            val body = runCatching {
                getJson(
                    base,
                    "player_api.php",
                    auth + ("action" to "get_short_epg") + ("stream_id" to streamId) + ("limit" to limit.toString()),
                )
            }.getOrNull() ?: return@withContext emptyList()
            val listings = (body as? JsonObject)?.let { obj ->
                obj["epg_listings"] as? JsonArray
                    ?: obj["data"] as? JsonArray
            } ?: return@withContext emptyList()
            listings.mapNotNull { element ->
                val o = element.obj() ?: return@mapNotNull null
                val start = o.str("start_timestamp").toLongOrNull()?.times(1000L)
                    ?: parseEpgDate(o.str("start"))
                val end = o.str("stop_timestamp").toLongOrNull()?.times(1000L)
                    ?: parseEpgDate(o.str("end"))
                if (start <= 0L || end <= start) return@mapNotNull null
                Program(
                    channelId = streamId,
                    title = decodeEpgText(o.str("title")).ifBlank { "Programa" },
                    description = decodeEpgText(o.str("description")),
                    start = start,
                    end = end,
                )
            }.sortedBy { it.start }
        }

    /** Variante usada por algunos paneles que solo implementan get_simple_data_table. */
    suspend fun simpleDataTable(playlist: Playlist, streamId: String): List<Program> =
        withContext(Dispatchers.IO) {
            if (streamId.isBlank()) return@withContext emptyList()
            val base = baseUrl(playlist.server)
            val auth = mapOf("username" to playlist.username, "password" to playlist.password)
            val body = runCatching {
                getJson(base, "player_api.php", auth + ("action" to "get_simple_data_table") + ("stream_id" to streamId))
            }.getOrNull() ?: return@withContext emptyList()
            val listings = (body as? JsonObject)?.let { obj ->
                obj["epg_listings"] as? JsonArray ?: obj["data"] as? JsonArray
            } ?: return@withContext emptyList()
            listings.mapNotNull { element ->
                val o = element.obj() ?: return@mapNotNull null
                val start = o.str("start_timestamp").toLongOrNull()?.times(1000L)
                    ?: parseEpgDate(o.str("start"))
                val end = o.str("stop_timestamp").toLongOrNull()?.times(1000L)
                    ?: parseEpgDate(o.str("end"))
                if (start <= 0L || end <= start) return@mapNotNull null
                Program(
                    channelId = streamId,
                    title = decodeEpgText(o.str("title")).ifBlank { "Programa" },
                    description = decodeEpgText(o.str("description")),
                    start = start,
                    end = end,
                )
            }.sortedBy { it.start }
        }

    private fun parseEpgDate(value: String): Long {
        if (value.isBlank()) return 0L
        val patterns = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss")
        patterns.forEach { pattern ->
            runCatching {
                val parser = java.text.SimpleDateFormat(pattern, java.util.Locale.US)
                parser.isLenient = false
                return parser.parse(value)?.time ?: 0L
            }
        }
        return value.toLongOrNull()?.let { if (it > 10_000_000_000L) it else it * 1000L } ?: 0L
    }

    /** Algunos paneles entregan título/descripción de EPG en Base64. */
    private fun decodeEpgText(value: String): String {
        val trimmed = value.trim()
        if (trimmed.length < 8 || trimmed.contains(' ')) return trimmed
        return runCatching {
            val decoded = String(android.util.Base64.decode(trimmed, android.util.Base64.DEFAULT))
            if (decoded.any { it.isLetterOrDigit() }) decoded.trim() else trimmed
        }.getOrDefault(trimmed)
    }

    /** Carga los episodios de una serie bajo demanda (evita cientos de peticiones al sincronizar). */
    suspend fun seriesSeasons(playlist: Playlist, rawSeriesId: String): List<Season> = withContext(Dispatchers.IO) {
        buildSeasons(baseUrl(playlist.server), mapOf(
            "username" to playlist.username,
            "password" to playlist.password,
        ), rawSeriesId)
    }

    private fun buildSeasons(base: HttpUrl, auth: Map<String, String>, sid: String): List<Season> {
        val info = try {
            getJson(base, "player_api.php", auth + ("action" to "get_series_info") + ("series_id" to sid)).obj()
                ?: JsonObject(emptyMap())
        } catch (_: Exception) {
            JsonObject(emptyMap())
        }
        val episodesObj = info["episodes"] as? JsonObject ?: JsonObject(emptyMap())
        return episodesObj.entries.mapNotNull { (seasonKey, episodesEl) ->
            val number = seasonKey.toIntOrNull() ?: return@mapNotNull null
            val episodes = (episodesEl as? JsonArray).orEmpty().mapIndexed { index, epEl ->
                val ep = epEl.obj() ?: return@mapIndexed null
                val epId = ep.str("id").takeIf { it.isNotBlank() } ?: return@mapIndexed null
                val ext = ep.str("container_extension").ifBlank { "mp4" }
                Episode(
                    id = "xeps-$sid-$epId",
                    name = ep.str("title").ifBlank { "Episodio ${ep.str("episode_num").ifBlank { "${index + 1}" }}" },
                    number = ep.str("episode_num").toIntOrNull() ?: index + 1,
                    description = ep.str("description"),
                    streamUrl = base.newBuilder()
                        .addPathSegment("series").addPathSegment(auth.getValue("username"))
                        .addPathSegment(auth.getValue("password")).addPathSegment("$epId.$ext").build().toString(),
                    poster = ep.str("thumbnail"),
                    duration = ep.str("duration"),
                )
            }.filterNotNull()
            Season(number, episodes)
        }.sortedBy { it.number }
    }

    /** Datos completos que solo se piden al abrir la ficha de una película o serie. */
    data class Details(
        val name: String = "",
        val description: String = "",
        val poster: String = "",
        val backdrop: String = "",
        val year: String = "",
        val duration: String = "",
        val quality: String = "",
        val genre: String = "",
        val director: String = "",
        val cast: String = "",
        val rating: String = "",
        val trailer: String = "",
    )

    suspend fun vodDetails(playlist: Playlist, rawVodId: String): Details? = withContext(Dispatchers.IO) {
        if (rawVodId.isBlank()) return@withContext null
        val body = runCatching {
            getJson(
                baseUrl(playlist.server),
                "player_api.php",
                mapOf(
                    "username" to playlist.username,
                    "password" to playlist.password,
                    "action" to "get_vod_info",
                    "vod_id" to rawVodId,
                ),
            )
        }.getOrNull() as? JsonObject ?: return@withContext null
        val info = body["info"] as? JsonObject ?: body["movie_data"] as? JsonObject ?: return@withContext null
        val movie = body["movie_data"] as? JsonObject
        Details(
            name = info.strAny("name", "o_name").ifBlank { movie?.str("name").orEmpty() },
            description = info.strAny("plot", "description", "overview").take(4000),
            poster = tmdbImage(info.strAny("movie_image", "cover_big", "stream_icon"))
                .ifBlank { tmdbImage(movie?.str("stream_icon").orEmpty()) },
            backdrop = tmdbImage(info.strAny("backdrop_path", "backdrop")),
            year = yearOf(info.strAny("releasedate", "release_date", "releaseDate")),
            duration = info.strAny("duration", "runtime"),
            quality = info.strAny("quality", "resolution"),
            genre = info.strGenre(),
            director = info.strAny("director"),
            cast = info.strAny("cast", "actors"),
            rating = info.strAny("rating", "vote_average"),
            trailer = info.strAny("youtube_trailer", "trailer"),
        ).takeIf { it.hasData() }
    }

    suspend fun seriesDetails(playlist: Playlist, rawSeriesId: String): Details? = withContext(Dispatchers.IO) {
        if (rawSeriesId.isBlank()) return@withContext null
        val body = runCatching {
            getJson(
                baseUrl(playlist.server),
                "player_api.php",
                mapOf(
                    "username" to playlist.username,
                    "password" to playlist.password,
                    "action" to "get_series_info",
                    "series_id" to rawSeriesId,
                ),
            )
        }.getOrNull() as? JsonObject ?: return@withContext null
        val info = body["info"] as? JsonObject ?: return@withContext null
        Details(
            name = info.strAny("name"),
            description = info.strAny("plot", "description", "overview").take(4000),
            poster = tmdbImage(info.strAny("cover", "poster", "movie_image", "stream_icon")),
            backdrop = tmdbImage(info.strAny("backdrop_path", "backdrop")),
            year = yearOf(info.strAny("releaseDate", "releasedate", "release_date")),
            duration = info.strAny("episode_run_time", "duration").let { if (it.toIntOrNull() != null) "$it min" else it },
            quality = info.strAny("quality", "resolution"),
            genre = info.strGenre(),
            director = info.strAny("director"),
            cast = info.strAny("cast", "actors"),
            rating = info.strAny("rating", "vote_average"),
            trailer = info.strAny("youtube_trailer", "trailer"),
        ).takeIf { it.hasData() }
    }

    private fun Details.hasData(): Boolean = listOf(
        description, poster, backdrop, year, duration, quality, genre, director, cast, rating, trailer,
    ).any { it.isNotBlank() }

    private fun JsonObject.strAny(vararg keys: String): String =
        keys.firstNotNullOfOrNull { key -> str(key).takeIf { it.isNotBlank() } }.orEmpty()

    /** Género que puede llegar como texto o como arreglo JSON (["Horror","Thriller"]). */
    private fun JsonObject.strGenre(): String =
        listOf("genre", "genres").firstNotNullOfOrNull { key ->
            when (val element = this[key]) {
                is JsonArray -> element.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.takeIf(String::isNotBlank) }
                    .joinToString(", ").takeIf { it.isNotBlank() }
                else -> str(key).takeIf { it.isNotBlank() }
            }
        }.orEmpty()

    private fun yearOf(value: String): String =
        Regex("""\b(19|20)\d{2}\b""").find(value)?.value.orEmpty()

    private fun tmdbImage(value: String): String = when {
        value.isBlank() -> ""
        value.startsWith("http://", true) || value.startsWith("https://", true) -> value
        value.startsWith("/") -> "https://image.tmdb.org/t/p/w780$value"
        else -> value
    }

    /** Fecha de caducidad Xtream: epoch segundos (o fecha legible). null si no informado. */
    fun parseExpiration(account: JsonObject?): Long? {
        val raw = account?.str("exp_date")?.trim()?.takeIf { it.isNotBlank() && it != "0" && !it.equals("null", true) } ?: return null
        val seconds = raw.toLongOrNull()
        if (seconds != null && seconds > 0L) return seconds * 1000L
        val patterns = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd",
        )
        for (pat in patterns) {
            try {
                val fmt = java.time.format.DateTimeFormatter.ofPattern(pat, java.util.Locale.US)
                val ms = if (pat == "yyyy-MM-dd") {
                    java.time.LocalDate.parse(raw, fmt).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                } else {
                    java.time.LocalDateTime.parse(raw, fmt).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
                }
                if (ms > 0L) return ms
            } catch (_: Exception) {}
        }
        return try { java.time.OffsetDateTime.parse(raw).toInstant().toEpochMilli() } catch (_: Exception) { null }
    }

    private fun baseUrl(server: String): HttpUrl {
        var value = server.trim()
        if (!value.contains("://")) value = "http://$value"
        return value.trimEnd('/').toHttpUrl()
    }

    private fun buildUrl(base: HttpUrl, path: String, params: Map<String, String>): HttpUrl {
        val builder = base.newBuilder().addPathSegments(path.trimStart('/'))
        params.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build()
    }

    private fun request(url: HttpUrl): Request = Request.Builder()
        .url(url)
        .header("User-Agent", "NebulaTVBox/1.0 (X88 PRO 13)")
        .header("Accept", "application/json")
        .build()

    /** Solo para respuestas pequeñas (user_info, category, series_info). */
    private fun getJson(
        base: HttpUrl,
        path: String,
        params: Map<String, String>,
        httpClient: OkHttpClient = client,
    ): JsonElement {
        httpClient.newCall(request(buildUrl(base, path, params))).execute().use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code, "HTTP ${response.code} en ${path}")
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) throw IllegalStateException("Respuesta vacía de ${path}")
            return json.parseToJsonElement(body)
        }
    }

    /**
     * Procesa un array JSON elemento a elemento desde el stream de red. Nunca
     * construye el árbol completo, evitando OOM con listas de 10.000+ canales.
     */
    private fun <T> streamArray(
        base: HttpUrl,
        params: Map<String, String>,
        transform: (JsonObject) -> T?,
    ): List<T> {
        client.newCall(request(buildUrl(base, "player_api.php", params))).execute().use { response ->
            if (!response.isSuccessful) throw HttpStatusException(response.code, "HTTP ${response.code} en player_api.php")
            val stream = response.body?.byteStream() ?: throw IllegalStateException("Respuesta vacía de player_api.php")
            val out = ArrayList<T>(1024)
            stream.use { input ->
                try {
                    json.decodeToSequence<JsonObject>(input, DecodeSequenceMode.ARRAY_WRAPPED).forEach { obj ->
                        transform(obj)?.let { out.add(it) }
                    }
                } catch (oom: OutOfMemoryError) {
                    // No convertir OOM en un error recuperable: el llamador debe
                    // conservar la lista anterior y registrar el fallo real.
                    throw oom
                } catch (e: Exception) {
                    // Una respuesta JSON truncada NO es una descarga correcta.
                    // Antes se devolvía silenciosamente el prefijo recibido y se
                    // podía sobrescribir el catálogo completo con una lista parcial.
                    throw IllegalStateException(
                        "Respuesta Xtream incompleta o JSON no válido; se descarta esta sección para conservar la copia anterior.",
                        e,
                    )
                }
            }
            return out
        }
    }

    private fun arr(element: JsonElement): JsonArray = when (element) {
        is JsonArray -> element
        is JsonObject -> listOf("data", "streams", "channels", "series", "result", "items")
            .firstNotNullOfOrNull { key -> element[key] as? JsonArray }
            ?: JsonArray(emptyList())
        else -> JsonArray(emptyList())
    }

    /**
     * Pide todos los elementos de una vez; si el proveedor solo responde por
     * categoría, repite la petición streaming por cada category_id.
     */
    private fun <T> actionStream(
        base: HttpUrl,
        auth: Map<String, String>,
        action: String,
        categoryAction: String? = null,
        categoryIdKey: String? = null,
        extra: Map<String, String> = emptyMap(),
        transform: (JsonObject) -> T?,
    ): List<T> {
        val direct = streamArray(base, auth + ("action" to action) + extra, transform)
        if (direct.isNotEmpty() || categoryAction == null || categoryIdKey == null) return direct
        val categories = arr(getJson(base, "player_api.php", auth + ("action" to categoryAction)))
        val merged = mutableListOf<T>()
        categories.forEach { category ->
            val id = category.obj()?.str("category_id")?.takeIf { it.isNotBlank() } ?: return@forEach
            merged.addAll(streamArray(base, auth + ("action" to action) + (categoryIdKey to id) + extra, transform))
        }
        return merged
    }

    private fun JsonElement.obj(): JsonObject? = this as? JsonObject
    private fun JsonObject.str(key: String): String =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()

    // ------------------------------------------------------------------
    // Motor progresivo V2: escritura por elemento, sin listas completas
    // ------------------------------------------------------------------

    /**
     * Descarga el catálogo Xtream elemento a elemento. [onItem] recibe
     * ("live"|"movie"|"series", Channel|VodItem) y escribe el staging.
     *
     * - Nunca se construye una lista con todo el catálogo.
     * - El JSON se decodifica como secuencia y se valida su final; una respuesta
     *   truncada lanza y el motor conserva la generación anterior.
     * - La cancelación cierra la conexión HTTP en curso.
     * - Solo se reintentan fallos transitorios de red, con espera exponencial.
     */
    suspend fun streamCatalog(
        playlist: Playlist,
        scope: Set<String> = setOf("live", "movie", "series"),
        onSection: suspend (String, Long) -> Unit = { _, _ -> },
        onSectionEnd: suspend (String, Boolean, String) -> Unit = { _, _, _ -> },
        onBytes: (Long, Long) -> Unit = { _, _ -> },
        onItem: suspend (String, Any) -> Unit,
        onExpiration: (Long) -> Unit = {},
    ): List<String> = withContext(Dispatchers.IO) {
        val base = baseUrl(playlist.server)
        val auth = mapOf("username" to playlist.username, "password" to playlist.password)

        val account = getJson(base, "player_api.php", auth, testClient).obj()?.get("user_info") as? JsonObject
        if (account != null) {
            val status = account.str("status")
            if (account.str("auth") == "0" || (status.isNotBlank() && !status.equals("Active", true))) {
                throw IllegalStateException("Usuario o contraseña incorrectos, o cuenta ${status.lowercase().ifBlank { "inactiva" }}")
            }
        }

        val warnings = ArrayList<String>()

        suspend fun runSection(
            type: String,
            action: String,
            categoryAction: String,
            categoryKey: String,
            transform: (JsonObject) -> Any?,
        ) {
            onSection(type, -1L)
            var lastError: Exception? = null
            repeat(3) { attempt ->
                try {
                    val direct = streamArrayInto(base, auth + ("action" to action), onBytes) { obj ->
                        transform(obj)?.let { onItem(type, it) }
                    }
                    if (direct == 0L) {
                        // Algunos paneles solo responden por categoría.
                        val categories = arr(getJson(base, "player_api.php", auth + ("action" to categoryAction)))
                        categories.forEach { category ->
                            currentCoroutineContext().ensureActive()
                            val id = category.obj()?.str("category_id")?.takeIf { it.isNotBlank() } ?: return@forEach
                            streamArrayInto(base, auth + ("action" to action) + (categoryKey to id), onBytes) { obj ->
                                transform(obj)?.let { onItem(type, it) }
                            }
                        }
                    }
                    return
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    if (attempt < 2 && NetErrors.isTransient(e)) {
                        kotlinx.coroutines.delay(1500L shl attempt)
                    } else {
                        throw e
                    }
                }
            }
            lastError?.let { throw it }
        }

        suspend fun safeSection(
            type: String,
            action: String,
            categoryAction: String,
            categoryKey: String,
            transform: (JsonObject) -> Any?,
        ): Boolean {
            var error = ""
            val ok = try {
                runSection(type, action, categoryAction, categoryKey, transform)
                true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message.orEmpty()
                warnings += "$type: $error"
                false
            }
            onSectionEnd(type, ok, error)
            return ok
        }

        val wantLive = "live" in scope
        val wantMovie = "movie" in scope
        val wantSeries = "series" in scope

        val liveNames = if (wantLive) categoryMap(base, auth, "get_live_categories") else emptyMap()
        val movieNames = if (wantMovie) categoryMap(base, auth, "get_vod_categories") else emptyMap()
        val seriesNames = if (wantSeries) categoryMap(base, auth, "get_series_categories") else emptyMap()

        val liveOk = !wantLive || safeSection("live", "get_live_streams", "get_live_categories", "category_id") { o ->
            val id = o.str("stream_id").takeIf { it.isNotBlank() } ?: return@safeSection null
            val name = o.str("name").ifBlank { id }
            val group = o.categoryOf(liveNames, "General")
            val countryInfo = CountryResolver.detect(
                o.str("country"), group, name, o.str("epg_channel_id"),
            )
            Channel(
                id = "xtream-${playlist.id}-$id",
                name = name,
                streamId = id,
                categoryId = o.str("category_id"),
                logo = o.str("stream_icon"),
                group = group,
                streamUrl = base.newBuilder()
                    .addPathSegment("live").addPathSegment(playlist.username).addPathSegment(playlist.password)
                    .addPathSegment("$id.ts").build().toString(),
                epgId = o.str("epg_channel_id"),
                epgName = name,
                headers = mapOf("Referer" to base.toString()),
                catchup = o.str("tv_archive") == "1",
                adult = isAdult(name) || isAdult(group),
                country = countryInfo.name,
                countryCode = countryInfo.code,
                countryName = countryInfo.name,
                genre = CountryResolver.cleanGroup(group),
            )
        }

        val movieOk = !wantMovie || safeSection("movie", "get_vod_streams", "get_vod_categories", "category_id") { o ->
            val id = o.str("stream_id").takeIf { it.isNotBlank() } ?: return@safeSection null
            val ext = o.str("container_extension").ifBlank { "mp4" }
            val name = o.str("name").ifBlank { id }
            val category = o.categoryOf(movieNames, "Películas")
            val countryInfo = CountryResolver.detect(o.str("country"), category, name, useNameKeywords = false)
            VodItem(
                id = "xvod-${playlist.id}-$id",
                name = name,
                streamId = id,
                categoryId = o.str("category_id"),
                poster = o.str("stream_icon").ifBlank { o.str("cover_big") },
                backdrop = o.str("backdrop_path"),
                description = o.str("plot").ifBlank { o.str("description") }.take(4000),
                year = o.str("year"),
                duration = o.str("duration"),
                quality = o.str("quality"),
                rating = o.str("rating"),
                category = category,
                streamUrl = base.newBuilder().addPathSegment("movie").addPathSegment(playlist.username)
                    .addPathSegment(playlist.password).addPathSegment("$id.$ext").build().toString(),
                headers = mapOf("Referer" to base.toString()),
                country = countryInfo.name,
                countryCode = countryInfo.code,
                countryName = countryInfo.name,
                genre = o.str("genre").trim(),
                director = o.str("director"),
                cast = o.str("cast").ifBlank { o.str("actors") },
                trailer = o.str("trailer").ifBlank { o.str("youtube_trailer") },
            )
        }

        val seriesOk = !wantSeries || safeSection("series", "get_series", "get_series_categories", "category_id") { o ->
            val id = o.str("series_id").takeIf { it.isNotBlank() } ?: return@safeSection null
            val name = o.str("name").ifBlank { id }
            val category = o.categoryOf(seriesNames, "Series")
            val countryInfo = CountryResolver.detect(o.str("country"), category, name, useNameKeywords = false)
            VodItem(
                id = "xser-${playlist.id}-$id",
                name = name,
                streamId = id,
                categoryId = o.str("category_id"),
                poster = o.str("cover").ifBlank { o.str("poster") }.ifBlank { o.str("stream_icon") },
                backdrop = o.str("backdrop_path"),
                description = o.str("plot").ifBlank { o.str("description") }.take(4000),
                year = o.str("year"),
                duration = o.str("duration"),
                quality = o.str("quality"),
                rating = o.str("rating"),
                category = category,
                isSeries = true,
                country = countryInfo.name,
                countryCode = countryInfo.code,
                countryName = countryInfo.name,
                genre = o.str("genre").trim(),
                director = o.str("director"),
                cast = o.str("cast").ifBlank { o.str("actors") },
                trailer = o.str("trailer").ifBlank { o.str("youtube_trailer") },
            )
        }

        val requestedOk = listOfNotNull(
            liveOk.takeIf { wantLive },
            movieOk.takeIf { wantMovie },
            seriesOk.takeIf { wantSeries },
        )
        if (requestedOk.isNotEmpty() && requestedOk.none { it }) {
            throw IllegalStateException(warnings.joinToString(" · ").ifBlank { "El servidor no devolvió catálogo" })
        }
        parseExpiration(account)?.let { onExpiration(it) }
        warnings
    }

    /**
     * Decodifica un array JSON directamente desde la red. Devuelve cuántos
     * elementos leyó. Valida el final del JSON y que el flujo termine.
     */
    private suspend fun streamArrayInto(
        base: HttpUrl,
        params: Map<String, String>,
        onBytes: (Long, Long) -> Unit,
        consume: suspend (JsonObject) -> Unit,
    ): Long {
        val call = client.newCall(request(buildUrl(base, "player_api.php", params)))
        val cancellation = currentCoroutineContext().job.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw HttpStatusException(response.code, "HTTP ${response.code} en player_api.php")
                }
                val body = response.body ?: throw IllegalStateException("Respuesta vacía de player_api.php")
                val total = body.contentLength()
                val counting = CountingInputStream(body.byteStream())
                val buffered = java.io.BufferedInputStream(counting, 64 * 1024)
                buffered.mark(1)
                val first = buffered.read()
                buffered.reset()
                if (first == -1) throw EmptyListException("El servidor devolvió una respuesta vacía")
                var count = 0L
                if (first == '{'.code) {
                    // Respuesta envuelta en objeto: se parsea el elemento (los
                    // paneles que lo usan no devuelven catálogos de 100k filas).
                    val text = buffered.readBytes().toString(Charsets.UTF_8)
                    onBytes(counting.count, total)
                    val element = runCatching { json.parseToJsonElement(text) }
                        .getOrElse { throw IllegalStateException("JSON Xtream no válido o truncado", it) }
                    arr(element).forEach { el ->
                        currentCoroutineContext().ensureActive()
                        el.obj()?.let { consume(it); count++ }
                    }
                } else if (first == '['.code) {
                    try {
                        json.decodeToSequence<JsonObject>(
                            buffered,
                            DecodeSequenceMode.ARRAY_WRAPPED,
                        ).forEach { obj ->
                            currentCoroutineContext().ensureActive()
                            consume(obj)
                            count++
                            if (count % 200L == 0L) onBytes(counting.count, total)
                        }
                    } catch (oom: OutOfMemoryError) {
                        throw oom
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        throw IllegalStateException(
                            "Respuesta Xtream incompleta o JSON no válido; se descarta esta sección.",
                            e,
                        )
                    }
                    // El cierre ']' ya se consumió. Cualquier byte extra que no
                    // sea espacio en blanco indica una respuesta corrupta.
                    while (true) {
                        val extra = buffered.read()
                        if (extra == -1) break
                        if (!extra.toChar().isWhitespace()) {
                            throw IllegalStateException("La respuesta Xtream contiene datos después del JSON")
                        }
                    }
                } else {
                    throw InvalidFormatException("La respuesta Xtream no es un array JSON (¿página de error?)")
                }
                onBytes(counting.count, total)
                if (total > 0 && counting.count < total) {
                    throw IllegalStateException("Descarga Xtream incompleta (${counting.count}/$total bytes)")
                }
                return count
            }
        } finally {
            cancellation.dispose()
        }
    }

    private class CountingInputStream(input: java.io.InputStream) : java.io.FilterInputStream(input) {
        var count: Long = 0L
            private set

        override fun read(): Int = super.read().also { if (it >= 0) count++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) count += it }
        override fun skip(n: Long): Long = super.skip(n).also { count += it }
    }
}

