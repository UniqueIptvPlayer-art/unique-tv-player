package com.jyan.nebulatv.data

import android.content.Context
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.VodItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class QuickCard(
    val id: String,
    val name: String,
    val poster: String = "",
    val logo: String = "",
    val description: String = "",
    val genre: String = "",
    val group: String = "",
    /** Identificador estable del flujo dentro de la lista; nunca guarda la URL. */
    val streamId: String = "",
    val kind: String = "", // live|movie|series
    val isSeries: Boolean = false,
    val year: String = "",
    val rating: String = "",
)

@Serializable
private data class QuickCardSnapshot(
    val version: Long = 0L,
    val cards: Map<String, List<QuickCard>> = emptyMap(),
)

/**
 * Caché ligera para pintar Favoritos/Visto recientemente al instante.
 * En memoria por proceso y snapshot en disco solo con metadatos de UI (sin URLs/credenciales).
 */
class QuickCardCache(context: Context) {
    private val file = File(context.filesDir, "quick_cards.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mem = ConcurrentHashMap<String, List<QuickCard>>()
    @Volatile private var diskLoaded = false
    @Volatile var version: Long = 0L
        private set

    @Synchronized
    private fun ensureLoaded() {
        if (diskLoaded) return
        diskLoaded = true
        runCatching {
            if (!file.exists()) return
            val snap = json.decodeFromString<QuickCardSnapshot>(file.readText())
            version = snap.version
            mem.putAll(snap.cards)
        }
    }

    fun get(key: String): List<QuickCard> {
        ensureLoaded()
        return mem[key].orEmpty()
    }

    fun put(key: String, cards: List<QuickCard>) {
        ensureLoaded()
        mem[key] = cards
    }

    fun invalidatePrefix(prefix: String) {
        ensureLoaded()
        mem.keys.filter { it.startsWith(prefix) }.forEach { mem.remove(it) }
    }

    fun clear() {
        mem.clear()
        version = 0L
        runCatching { if (file.exists()) file.delete() }
    }

    @Synchronized
    fun persist(newVersion: Long = version) {
        ensureLoaded()
        version = newVersion
        val snap = QuickCardSnapshot(version = version, cards = mem.toMap())
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(snap))
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    companion object {
        fun vod(item: VodItem): QuickCard = QuickCard(
            id = item.id,
            name = item.name,
            poster = item.poster,
            description = item.description,
            genre = item.genre,
            group = item.category,
            kind = if (item.isSeries) "series" else "movie",
            isSeries = item.isSeries,
            year = item.year,
            rating = item.rating,
        )

        fun channel(item: Channel): QuickCard = QuickCard(
            id = item.id,
            name = item.name,
            poster = item.logo,
            logo = item.logo,
            description = "",
            genre = "",
            group = item.group,
            streamId = item.streamId,
            kind = "live",
        )

        fun toVod(card: QuickCard): VodItem = VodItem(
            id = card.id,
            name = card.name,
            poster = card.poster,
            backdrop = "",
            description = card.description,
            genre = card.genre,
            category = card.group,
            year = card.year,
            rating = card.rating,
            isSeries = card.isSeries,
            streamUrl = "",
        )

        fun toChannel(card: QuickCard): Channel = Channel(
            id = card.id,
            name = card.name,
            logo = card.logo.ifBlank { card.poster },
            group = card.group,
            streamId = card.streamId,
            streamUrl = "",
        )
    }
}
