package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.Playlist
import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.util.CountryResolver

/** Un bloque = un país con sus canales, películas y series. */
data class CountryBlock(
    val country: String,
    val code: String,
    val flag: String,
    val channels: List<Channel>,
    val movies: List<VodItem>,
    val series: List<VodItem>,
)

data class CatalogIndex(
    val blocks: List<CountryBlock>,
    val channels: List<Channel>,
    val epgIdByChannel: Map<String, String>,
    val channelById: Map<String, Channel>,
) {
    companion object {
        val EMPTY = CatalogIndex(emptyList(), emptyList(), emptyMap(), emptyMap())
    }
}

/** Un "paquete" es una categoría del proveedor. Clave: TV|, PEL| o SER| + nombre original de la categoría. */
fun tvKey(ch: Channel): String = "TV|" + ch.group.ifBlank { ch.genre.ifBlank { "General" } }
fun movieKey(item: VodItem): String = "PEL|" + item.category.ifBlank { item.genre.ifBlank { "General" } }
fun seriesKey(item: VodItem): String = "SER|" + item.category.ifBlank { item.genre.ifBlank { "General" } }

fun isBlockedChannel(blocked: Set<String>, ch: Channel): Boolean =
    blocked.any { it.isNotBlank() } && tvKey(ch) in blocked

fun isBlockedVod(blocked: Set<String>, item: VodItem, series: Boolean): Boolean =
    blocked.any { it.isNotBlank() } && (if (series) seriesKey(item) else movieKey(item)) in blocked

/** Construye los bloques por país; se calcula una sola vez cuando cambian las listas. */
fun buildCatalogIndex(playlists: List<Playlist>, activeIds: List<String>): CatalogIndex {
    val ids = activeIds.toSet()
    val enabled = playlists.filter { it.enabled }
    val selected = enabled.filter { ids.isEmpty() || it.id in ids }
    // Misma red de seguridad que AppRepository.activePlaylists(): IDs viejos
    // no deben convertir todas las pestañas en "0 resultados".
    val active = selected.ifEmpty { enabled }
    val channels = ArrayList<Channel>()
    val movies = ArrayList<VodItem>()
    val series = ArrayList<VodItem>()
    active.forEach { p ->
        val blocked = p.blockedBlocks.toSet()
        p.channels.forEach { if (!isBlockedChannel(blocked, it)) channels += it }
        p.movies.forEach { if (!isBlockedVod(blocked, it, false)) movies += it }
        p.series.forEach { if (!isBlockedVod(blocked, it, true)) series += it }
    }
    val other = CountryResolver.OTHER
    val chByCountry = channels.groupBy { it.country.ifBlank { other } }
    val mvByCountry = movies.groupBy { it.country.ifBlank { other } }
    val seByCountry = series.groupBy { it.country.ifBlank { other } }
    val names = (chByCountry.keys + mvByCountry.keys + seByCountry.keys)
        .sortedWith(compareBy<String>({ it == other }, { it != "España" }, { it.lowercase() }))

    val ci = String.CASE_INSENSITIVE_ORDER
    val blocks = names.map { country ->
        CountryBlock(
            country = country,
            code = CountryResolver.codeOf(country),
            flag = CountryResolver.flagOf(country),
            // sortedWith es estable: dentro de cada género se respeta el orden del proveedor
            channels = chByCountry[country].orEmpty().sortedWith(compareBy(ci) { it: Channel -> it.genre.ifBlank { it.group } }),
            movies = mvByCountry[country].orEmpty().sortedWith(compareBy(ci) { it: VodItem -> it.category }),
            series = seByCountry[country].orEmpty().sortedWith(compareBy(ci) { it: VodItem -> it.category }),
        )
    }
    val ordered = blocks.flatMap { it.channels }
    val epg = HashMap<String, String>()
    val byId = HashMap<String, Channel>(ordered.size)
    ordered.forEach {
        byId[it.id] = it
        if (it.epgId.isNotBlank()) epg[it.id] = it.epgId
    }
    return CatalogIndex(blocks, ordered, epg, byId)
}
