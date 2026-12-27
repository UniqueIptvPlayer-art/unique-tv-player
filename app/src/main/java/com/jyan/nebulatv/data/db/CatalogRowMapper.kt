package com.jyan.nebulatv.data.db

import android.util.Log
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.VodItem
import kotlinx.serialization.json.Json

/**
 * Serialización de filas de catálogo. Se usa desde el motor de generaciones y
 * desde las pruebas unitarias, sin necesitar una base Room.
 *
 * Un error de serialización se propaga: el motor marca la generación como
 * fallida y conserva la anterior. Nunca se descarta una fila en silencio.
 */
internal object CatalogRowMapper {
    private const val TAG = "NebulaTV-Catalog"

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun rowFor(
        playlistId: String,
        generationId: String,
        type: String,
        item: Any,
        updated: Long,
        sourceOrder: Int = 0,
        addedAt: Long = 0L,
    ): CatalogEntity = when (item) {
        is Channel -> CatalogEntity(
            itemKey = item.id,
            playlistId = playlistId,
            generationId = generationId,
            name = item.name,
            streamId = item.streamId.ifBlank { streamIdFrom(item.streamUrl, item.id) },
            categoryId = item.categoryId.ifBlank { categoryKey(item.group) },
            categoryName = item.group.ifBlank { "TV en vivo" },
            type = "live",
            logo = item.logo,
            epgId = item.epgId,
            epgName = item.epgName,
            url = item.streamUrl,
            country = item.country,
            countryCode = item.countryCode,
            countryName = item.countryName.ifBlank { item.country },
            groupName = item.group,
            genre = item.genre,
            year = "",
            description = "",
            playlistUpdated = updated,
            sourceOrder = sourceOrder,
            addedAt = addedAt,
            payload = json.encodeToString(Channel.serializer(), item),
        )
        is VodItem -> CatalogEntity(
            itemKey = item.id,
            playlistId = playlistId,
            generationId = generationId,
            name = item.name,
            streamId = item.streamId.ifBlank { streamIdFrom(item.streamUrl, item.id) },
            categoryId = item.categoryId.ifBlank { categoryKey(item.category) },
            categoryName = item.category.ifBlank { if (type == "series") "Series" else "Películas" },
            type = if (type == "series") "series" else "movie",
            logo = item.poster,
            epgId = "",
            epgName = "",
            url = item.streamUrl,
            country = item.country,
            countryCode = item.countryCode,
            countryName = item.countryName.ifBlank { item.country },
            groupName = item.category,
            genre = item.genre,
            year = item.year,
            description = item.description.take(4000),
            playlistUpdated = updated,
            sourceOrder = sourceOrder,
            addedAt = addedAt,
            payload = json.encodeToString(VodItem.serializer(), item),
        )
        else -> throw IllegalArgumentException("Tipo de catálogo no soportado: ${item::class.java.name}")
    }

    fun decodeChannel(payload: String): Channel? =
        runCatching { json.decodeFromString(Channel.serializer(), payload) }
            .onFailure { Log.e(TAG, "Payload de canal ilegible", it) }
            .getOrNull()

    fun decodeVod(payload: String): VodItem? =
        runCatching { json.decodeFromString(VodItem.serializer(), payload) }
            .onFailure { Log.e(TAG, "Payload VOD ilegible", it) }
            .getOrNull()

    fun streamIdFrom(url: String, fallback: String): String {
        val clean = url.substringBefore('?').substringBefore('#').trimEnd('/')
        if (clean.isBlank()) return fallback
        val last = clean.substringAfterLast('/')
        val withoutExt = last.substringBeforeLast('.', last)
        return withoutExt.ifBlank { last.ifBlank { fallback } }
    }

    fun categoryKey(value: String): String {
        val normalized = value.lowercase()
            .replace('á', 'a').replace('é', 'e').replace('í', 'i')
            .replace('ó', 'o').replace('ú', 'u').replace('ñ', 'n')
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
        return normalized.ifBlank { "sin-categoria" }
    }

    fun classifyVod(group: String, url: String, seriesHint: Boolean = false): String {
        val g = group.lowercase()
        if (seriesHint || listOf("serie", "series", "temporada", "episodio").any { it in g }) return "series"
        if (listOf("peli", "pelicula", "película", "cine", "movie", "vod", "film").any { it in g }) return "movie"
        val path = url.lowercase().substringBefore('?')
        if ("/series/" in path || "/serie/" in path) return "series"
        if ("/movie/" in path || "/vod/" in path || "/pelicula" in path) return "movie"
        val ext = path.substringAfterLast('.', "")
        return when (ext) {
            "mkv", "avi", "wmv", "flv", "mov", "m4v" -> "movie"
            else -> "live"
        }
    }
}
