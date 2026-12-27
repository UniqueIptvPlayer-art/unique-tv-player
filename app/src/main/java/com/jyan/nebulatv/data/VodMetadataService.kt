package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.AccountType
import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.data.model.displayGenre
import com.jyan.nebulatv.data.model.hasRealGenre
import com.jyan.nebulatv.data.model.isLanguageTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Completa la ficha de una película/serie bajo demanda.
 *
 * Orden de prioridad:
 *  1. Datos que ya trajo el M3U en sus atributos o la ficha Xtream.
 *  2. get_vod_info / get_series_info del panel Xtream.
 *  3. TMDB (si hay API key en Ajustes).
 *  4. OMDb (si hay API key y sigue faltando la sinopsis).
 *
 * Nunca lanza excepciones hacia la interfaz: si no hay datos, el panel se abre
 * igual y muestra "Sin descripción disponible".
 */
class VodMetadataService(
    private val repository: AppRepository,
    private val settings: SettingsStore,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val cache = HashMap<String, VodItem>()

    /** Género ya consultado por película (id -> género; "" = el proveedor no lo da: no se reintenta). */
    private val genreCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Género real de una PELÍCULA para la cartulina del listado, con una sola consulta ligera
     * (get_vod_info del panel Xtream): no usa TMDB/OMDb ni pide sinopsis. El resultado se guarda
     * en la base SIN avisar a la interfaz, para que el listado no se recargue ni salte de sitio y
     * la próxima vez el género ya esté ahí. Devuelve "" si no hay un género real.
     */
    suspend fun quickGenre(item: VodItem): String = withContext(Dispatchers.IO) {
        val own = item.displayGenre()
        if (own.isNotBlank()) return@withContext own
        genreCache[item.id]?.let { return@withContext it }
        cache["${item.id}|m"]?.displayGenre()?.takeIf { it.isNotBlank() }?.let {
            genreCache[item.id] = it
            return@withContext it
        }
        val playlist = playlistFor(item)
        val raw = rawIdFor(item).orEmpty()
        if (playlist == null || playlist.type != AccountType.XTREAM || raw.isBlank()) {
            genreCache[item.id] = ""
            return@withContext ""
        }
        val details = runCatching { XtreamApi.vodDetails(playlist, raw) }.getOrNull()
            ?: return@withContext "" // fallo de red: se podrá reintentar al volver a verla
        val found = item.copy(genre = details.genre).displayGenre()
        genreCache[item.id] = found
        if (found.isNotBlank()) repository.saveVodGenreQuietly(item.copy(genre = details.genre))
        found
    }

    suspend fun enrich(item: VodItem, series: Boolean): VodItem = withContext(Dispatchers.IO) {
        val cacheKey = "${item.id}|${if (series) "s" else "m"}"
        cache[cacheKey]?.let { return@withContext it }

        var result = item
        val playlist = playlistFor(item)
        if (playlist?.type == AccountType.XTREAM) {
            val raw = rawIdFor(item) ?: ""
            val details = runCatching {
                if (series) XtreamApi.seriesDetails(playlist, raw) else XtreamApi.vodDetails(playlist, raw)
            }.getOrNull()
            if (details != null) result = merge(result, details, series)
        }

        val tmdbKey = settings.current.tmdbApiKey.trim()
        if (tmdbKey.isNotBlank() && needsMetadata(result)) {
            runCatching { tmdb(result, tmdbKey, series) }.getOrNull()?.let { result = it }
        }

        val omdbKey = settings.current.omdbApiKey.trim()
        if (omdbKey.isNotBlank() && result.description.isBlank()) {
            runCatching { omdb(result, omdbKey, series) }.getOrNull()?.let { result = it }
        }

        cache[cacheKey] = result
        result
    }

    private fun needsMetadata(item: VodItem): Boolean =
        item.description.isBlank() || item.poster.isBlank() || item.director.isBlank() ||
            item.cast.isBlank() || !item.hasRealGenre()

    private fun playlistFor(item: VodItem): com.jyan.nebulatv.data.model.Playlist? {
        val rest = when {
            item.id.startsWith("xvod-") -> item.id.removePrefix("xvod-")
            item.id.startsWith("xser-") -> item.id.removePrefix("xser-")
            else -> return null
        }
        return repository.playlists.value.firstOrNull { rest.startsWith(it.id + "-") }
    }

    private fun rawIdFor(item: VodItem): String? {
        val rest = when {
            item.id.startsWith("xvod-") -> item.id.removePrefix("xvod-")
            item.id.startsWith("xser-") -> item.id.removePrefix("xser-")
            else -> return null
        }
        val playlist = playlistFor(item) ?: return null
        return rest.removePrefix(playlist.id + "-")
    }

    private fun merge(item: VodItem, d: XtreamApi.Details, series: Boolean): VodItem = item.copy(
        name = item.name.ifBlank { d.name },
        description = item.description.ifBlank { d.description },
        poster = item.poster.ifBlank { d.poster },
        backdrop = item.backdrop.ifBlank { d.backdrop },
        year = item.year.ifBlank { d.year },
        duration = item.duration.ifBlank { d.duration },
        quality = item.quality.ifBlank { d.quality },
        genre = when {
            item.hasRealGenre() -> item.genre
            d.genre.isNotBlank() -> d.genre
            else -> item.genre
        },
        director = item.director.ifBlank { d.director },
        cast = item.cast.ifBlank { d.cast },
        // Se prefiere una puntuación REAL y válida: un "N/A" del proveedor no
        // debe impedir usar la de TMDb/OMDb.
        rating = bestRating(item.rating, d.rating),
        trailer = item.trailer.ifBlank { d.trailer },
        isSeries = series || item.isSeries,
    )

    private suspend fun tmdb(item: VodItem, apiKey: String, series: Boolean): VodItem? {
        val query = cleanTitle(item.name)
        if (query.isBlank()) return null
        val type = if (series) "tv" else "movie"
        val yearParam = if (series) "first_air_date_year" else "year"
        val year = Regex("""\b(19|20)\d{2}\b""").find(item.year.ifBlank { item.name })?.value.orEmpty()
        val encoded = URLEncoder.encode(query, "UTF-8")
        suspend fun search(includeYear: Boolean): JsonArray? {
            val url = "https://api.themoviedb.org/3/search/$type?api_key=$apiKey&language=es-ES&include_adult=false&query=$encoded" +
                if (includeYear && year.isNotBlank()) "&$yearParam=$year" else ""
            return runCatching { getJson(url) }.getOrNull()?.get("results") as? JsonArray
        }
        val results = search(true)?.takeIf { it.isNotEmpty() } ?: search(false) ?: return null
        val first = results.firstOrNull()?.jsonObject ?: return null
        val tmdbId = first.str("id")
        if (tmdbId.isBlank()) return null
        val detailsUrl = "https://api.themoviedb.org/3/$type/$tmdbId?api_key=$apiKey&language=es-ES&append_to_response=credits,videos"
        val details = runCatching { getJson(detailsUrl) }.getOrNull() ?: first
        val genres = (details["genres"] as? JsonArray).orEmpty()
            .mapNotNull { it.jsonObject.str("name").takeIf(String::isNotBlank) }
            .joinToString(", ")
        val crew = ((details["credits"] as? JsonObject)?.get("crew") as? JsonArray).orEmpty()
        val directors = crew.mapNotNull { element ->
            val o = element.jsonObject
            if (o.str("job").equals("Director", true)) o.str("name").takeIf(String::isNotBlank) else null
        }.distinct().take(3).joinToString(", ")
        val cast = ((details["credits"] as? JsonObject)?.get("cast") as? JsonArray).orEmpty()
            .mapNotNull { it.jsonObject.str("name").takeIf(String::isNotBlank) }
            .distinct().take(8).joinToString(", ")
        val createdBy = (details["created_by"] as? JsonArray).orEmpty()
            .mapNotNull { it.jsonObject.str("name").takeIf(String::isNotBlank) }
            .distinct().take(3).joinToString(", ")
        val trailer = ((details["videos"] as? JsonObject)?.get("results") as? JsonArray).orEmpty()
            .map { it.jsonObject }
            .firstOrNull { it.str("site").equals("YouTube", true) && it.str("type").equals("Trailer", true) }
            ?.str("key").orEmpty()
        val runtime = details["runtime"]?.jsonPrimitive?.content.orEmpty()
            .ifBlank {
                ((details["episode_run_time"] as? JsonArray).orEmpty().firstOrNull()?.jsonPrimitive?.content.orEmpty())
            }
            .let { if (it.toIntOrNull() != null) "$it min" else it }
        val rating = details["vote_average"]?.jsonPrimitive?.content.orEmpty()
            .let { value -> value.toDoubleOrNull()?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: value }
        val yearValue = (details.str("release_date").ifBlank { details.str("first_air_date") })
            .let { Regex("""\b(19|20)\d{2}\b""").find(it)?.value.orEmpty() }
        return item.copy(
            description = item.description.ifBlank { details.str("overview") },
            poster = item.poster.ifBlank { tmdbImage(details.str("poster_path")) },
            backdrop = item.backdrop.ifBlank { tmdbImage(details.str("backdrop_path")) },
            year = item.year.ifBlank { yearValue },
            duration = item.duration.ifBlank { runtime },
            quality = item.quality,
            genre = if (item.hasRealGenre()) item.genre else genres.ifBlank { item.genre },
            director = item.director.ifBlank { directors.ifBlank { createdBy } },
            cast = item.cast.ifBlank { cast },
            rating = bestRating(item.rating, rating),
            trailer = item.trailer.ifBlank { trailer },
        )
    }

    private suspend fun omdb(item: VodItem, apiKey: String, series: Boolean): VodItem? {
        val title = cleanTitle(item.name)
        if (title.isBlank()) return null
        val encoded = URLEncoder.encode(title, "UTF-8")
        val year = Regex("""\b(19|20)\d{2}\b""").find(item.year.ifBlank { item.name })?.value.orEmpty()
        val type = if (series) "series" else "movie"
        val url = "https://www.omdbapi.com/?apikey=$apiKey&plot=full&t=$encoded&type=$type" +
            if (year.isNotBlank()) "&y=$year" else ""
        val body = runCatching { getJson(url) }.getOrNull() ?: return null
        if (body.str("Response").equals("False", true)) return null
        return item.copy(
            description = item.description.ifBlank { body.str("Plot").takeIf { it != "N/A" }.orEmpty() },
            poster = item.poster.ifBlank { body.str("Poster").takeIf { it != "N/A" }.orEmpty() },
            year = item.year.ifBlank { body.str("Year").take(4) },
            duration = item.duration.ifBlank { body.str("Runtime").takeIf { it != "N/A" }.orEmpty() },
            genre = if (item.hasRealGenre()) item.genre else body.str("Genre").takeIf { it != "N/A" }.orEmpty().ifBlank { item.genre },
            director = item.director.ifBlank { body.str("Director").takeIf { it != "N/A" }.orEmpty() },
            cast = item.cast.ifBlank { body.str("Actors").takeIf { it != "N/A" }.orEmpty() },
            rating = bestRating(item.rating, body.str("imdbRating")),
        )
    }

    /** Primera puntuación real y válida (0..10) de las disponibles; "" si no hay. */
    private fun bestRating(vararg values: String): String =
        values.firstNotNullOfOrNull { raw -> com.jyan.nebulatv.util.cleanRating(raw).takeIf { it.isNotBlank() } }.orEmpty()

    private fun getJson(url: String): JsonObject {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "NebulaTV/1.5 (Android)")
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) throw IllegalStateException("Respuesta vacía")
            return json.parseToJsonElement(body).jsonObject
        }
    }

    private fun cleanTitle(value: String): String {
        // "EN - Unholy Night" -> "Unholy Night": solo se quita si el prefijo es un código de idioma.
        val prefix = Regex("""^([A-Za-z]{2,3})\s*[-|:]\s*""").find(value)
        val withoutLang = if (prefix != null && isLanguageTag(prefix.groupValues[1])) {
            value.removeRange(prefix.range)
        } else value
        return withoutLang
            .replace(Regex("""[\[\(]\s*(19|20)\d{2}\s*[\]\)]"""), " ")
            .replace(Regex("""\b(4K|UHD|FHD|HD|SD|720p|1080p|2160p|latino|castellano|español|subtitulado|vose)\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim(' ', '-', '|', ':', '_')
    }

    private fun JsonObject.str(key: String): String =
        this[key]?.jsonPrimitive?.content.orEmpty()

    private fun tmdbImage(value: String): String = when {
        value.isBlank() -> ""
        value.startsWith("http://", true) || value.startsWith("https://", true) -> value
        value.startsWith("/") -> "https://image.tmdb.org/t/p/w780$value"
        else -> ""
    }
}
