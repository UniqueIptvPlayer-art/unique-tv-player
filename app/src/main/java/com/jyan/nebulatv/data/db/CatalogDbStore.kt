package com.jyan.nebulatv.data.db

import android.content.Context
import android.util.Log
import com.jyan.nebulatv.data.engine.GenerationState
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.Playlist
import com.jyan.nebulatv.data.model.Program
import com.jyan.nebulatv.data.model.VodItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.UUID

/** Proyección de grupo de TV ya normalizada para la interfaz. */
data class ChannelGroup(
    val name: String,
    val rawGroups: List<String>,
    val country: String,
    val count: Int,
    /** "FAV" o "RECENT" para las filas sintéticas del historial; "" = grupo real. */
    val kind: String = "",
    /** Ids estables que forman la fila sintética (nunca URLs ni credenciales). */
    val ids: List<String> = emptyList(),
)

/** Proyección de categoría VOD ya normalizada para la interfaz. */
data class VodCategory(val name: String, val rawCategories: List<String>, val country: String, val count: Int)

data class CatalogCounts(val live: Int, val movies: Int, val series: Int)

/** Paquete que el editor de bloques puede activar o bloquear. */
data class CatalogPackage(
    val key: String,
    val kind: String,
    val name: String,
    val country: String,
    val count: Int,
)

/**
 * Puente entre los modelos de la app y Room.
 *
 * El catálogo se escribe SIEMPRE en una generación de staging y solo se hace
 * visible cuando la generación termina de validarse. La generación anterior
 * permanece activa durante toda la descarga; un fallo o cancelación elimina
 * únicamente el staging.
 */
class CatalogDbStore(context: Context) {
    private val database = NebulaDatabase.get(context)
    private val dao = database.catalogDao()
    private val epgDao = database.epgDao()
    private val generationStore = RoomCatalogGenerationStore(database, dao)
    val json: Json = CatalogRowMapper.json
    private val epgLock = Mutex()

    // ------------------------------------------------------------------
    // Generaciones
    // ------------------------------------------------------------------

    /** Recupera cierres inesperados: staging a medias nunca se activa. */
    suspend fun recoverInterrupted() = withContext(Dispatchers.IO) {
        val recovered = runCatching { CatalogRecovery.run(generationStore) }
            .onFailure { Log.e(TAG, "No se pudo recuperar el catálogo interrumpido", it) }
            .getOrDefault(0)
        if (recovered > 0) Log.i(TAG, "Recuperadas $recovered generación(es) interrumpidas")
    }

    suspend fun beginGeneration(
        playlistId: String,
        contentType: String,
        now: Long = System.currentTimeMillis(),
    ): GenerationWriter = withContext(Dispatchers.IO) {
        val generation = CatalogGenerationEntity(
            generationId = UUID.randomUUID().toString(),
            playlistId = playlistId,
            contentType = contentType,
            status = GenerationState.DOWNLOADING.name,
            startedAt = now,
            finishedAt = 0L,
            itemsReceived = 0L,
            itemsSaved = 0L,
            batches = 0,
            error = "",
            validation = "",
        )
        dao.upsertGeneration(generation)
        GenerationWriter(generationStore, generation)
    }

    /**
     * Escritor de staging con lote de 300 y transacciones cortas. No acumula el
     * catálogo completo: como máximo mantiene [batchSize] filas en memoria.
     */
    class GenerationWriter internal constructor(
        private val store: CatalogGenerationStore,
        val generation: CatalogGenerationEntity,
        private val batchSize: Int = BATCH_SIZE,
        private val onBatch: (saved: Long, batches: Int) -> Unit = { _, _ -> },
    ) {
        private val buffer = ArrayList<CatalogEntity>(batchSize)
        @Volatile private var received = 0L
        @Volatile private var saved = 0L
        @Volatile private var batches = 0
        @Volatile private var finished = false

        val contentType: String get() = generation.contentType
        val playlistId: String get() = generation.playlistId
        val generationId: String get() = generation.generationId
        val isFinished: Boolean get() = finished

        suspend fun flush() {
            if (buffer.isEmpty()) return
            val batch = ArrayList(buffer)
            buffer.clear()
            // Si la escritura falla, la excepción sube al motor: la generación
            // se marca fallida y la lista activa anterior no se toca.
            store.insertBatch(batch)
            saved += batch.size
            batches++
            onBatch(saved, batches)
        }

        suspend fun addSuspend(row: CatalogEntity) {
            check(!finished) { "El escritor de la generación ya terminó" }
            received++
            buffer += row
            if (buffer.size >= batchSize) flush()
        }

        /**
         * Cierra la generación. Solo se activa si la base confirma filas. La
         * transacción que publica el puntero es corta: nunca incluye la descarga.
         */
        suspend fun complete(validationNote: String = "OK"): Boolean {
            if (finished) return false
            flush()
            finished = true
            val count = store.countGeneration(playlistId, generationId, contentType)
            if (count <= 0) {
                store.finishGeneration(
                    generationId = generationId,
                    status = GenerationState.COMPLETED.name,
                    finishedAt = System.currentTimeMillis(),
                    received = received,
                    saved = 0,
                    batches = batches,
                    error = "",
                    validation = "Sin elementos; no se activa",
                    activate = null,
                    deleteItems = true,
                )
                return false
            }
            val note = "$validationNote · verificados $count elementos"
            store.finishGeneration(
                generationId = generationId,
                status = GenerationState.COMPLETED.name,
                finishedAt = System.currentTimeMillis(),
                received = received,
                saved = count.toLong(),
                batches = batches,
                error = "",
                validation = note,
                activate = CatalogActiveEntity(
                    playlistId = playlistId,
                    contentType = contentType,
                    generationId = generationId,
                    activatedAt = System.currentTimeMillis(),
                ),
                deleteItems = false,
            )
            saved = count.toLong()
            // Limpieza fuera de la transacción de activación: nunca alarga el
            // instante en que el usuario ve el catálogo nuevo.
            runCatching { store.deleteOtherGenerationItems(playlistId, contentType, generationId) }
            runCatching {
                store.generationsForPlaylist(playlistId)
                    .filter { it.contentType == contentType && it.generationId != generationId }
                    .forEach { store.deleteGeneration(it.generationId) }
            }
            return true
        }

        /** Falla: elimina SOLO las filas del staging y conserva el estado del fallo. */
        suspend fun fail(message: String) {
            if (finished) return
            finished = true
            runCatching {
                store.finishGeneration(
                    generationId = generationId,
                    status = GenerationState.FAILED.name,
                    finishedAt = System.currentTimeMillis(),
                    received = received,
                    saved = 0,
                    batches = batches,
                    error = message.take(900),
                    validation = "Fallida; se conserva la generación activa",
                    activate = null,
                    deleteItems = true,
                )
            }.onFailure { Log.e(TAG, "No se pudo registrar el fallo de $generationId", it) }
        }

        suspend fun cancel() {
            if (finished) return
            finished = true
            runCatching {
                store.finishGeneration(
                    generationId = generationId,
                    status = GenerationState.CANCELLED.name,
                    finishedAt = System.currentTimeMillis(),
                    received = received,
                    saved = 0,
                    batches = batches,
                    error = "Cancelada por el usuario",
                    validation = "Cancelada; se conserva la generación activa",
                    activate = null,
                    deleteItems = true,
                )
            }.onFailure { Log.e(TAG, "No se pudo registrar la cancelación de $generationId", it) }
        }

        fun stats(): Triple<Long, Long, Int> = Triple(received, saved, batches)
    }

    // ------------------------------------------------------------------
    // Estado / mantenimiento
    // ------------------------------------------------------------------

    suspend fun hasCatalog(): Boolean = withContext(Dispatchers.IO) { dao.countActive() > 0 }

    suspend fun playlistIds(): Set<String> = withContext(Dispatchers.IO) { dao.playlistIds().toSet() }

    suspend fun activePlaylistIds(): Set<String> = withContext(Dispatchers.IO) { dao.activePlaylistIds().toSet() }

    suspend fun counts(): CatalogCounts = withContext(Dispatchers.IO) {
        CatalogCounts(dao.countActiveType("live"), dao.countActiveType("movie"), dao.countActiveType("series"))
    }

    suspend fun countsFor(playlistId: String): CatalogCounts = withContext(Dispatchers.IO) {
        CatalogCounts(
            dao.countActivePlaylistType(playlistId, "live"),
            dao.countActivePlaylistType(playlistId, "movie"),
            dao.countActivePlaylistType(playlistId, "series"),
        )
    }

    suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) { dao.deletePlaylist(playlistId) }

    suspend fun clear() = withContext(Dispatchers.IO) { dao.clear() }

    /** Guarda una fila en la generación activa (metadatos de una ficha). */
    suspend fun saveVod(playlistId: String, item: VodItem, type: String) = withContext(Dispatchers.IO) {
        val content = if (type == "series") "series" else "movie"
        val active = dao.active(playlistId, content) ?: return@withContext
        // Al completar metadatos se conserva el orden y la fecha originales.
        val previous = dao.activeByKey(listOf(playlistId), item.id)
            ?.takeIf { it.generationId == active.generationId }
        val row = rowFor(
            playlistId,
            active.generationId,
            content,
            item,
            item.playlistUpdatedOrZero(),
            sourceOrder = previous?.sourceOrder ?: 0,
            addedAt = previous?.addedAt ?: System.currentTimeMillis(),
        )
        dao.insertItems(listOf(row))
    }

    // ------------------------------------------------------------------
    // Consultas paginadas (nunca cargan el catálogo completo)
    // ------------------------------------------------------------------

    suspend fun channelsPage(playlistIds: List<String>, rawGroups: List<String>?, offset: Int, limit: Int): List<Channel> =
        withContext(Dispatchers.IO) {
            if (playlistIds.isEmpty() || limit <= 0) return@withContext emptyList()
            val groups = rawGroups.orEmpty()
            dao.pageLive(playlistIds, if (rawGroups == null) 0 else 1, groups, offset, limit)
                .mapNotNull { row -> decodeChannel(row.payload) }
        }

    suspend fun channelCount(playlistIds: List<String>, rawGroups: List<String>?): Int = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) return@withContext 0
        dao.countLive(playlistIds, if (rawGroups == null) 0 else 1, rawGroups.orEmpty())
    }

    suspend fun activeGroups(playlistIds: List<String>): List<CatalogGroupCount> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) emptyList() else dao.liveGroupCounts(playlistIds)
    }

    suspend fun groupsForPlaylist(playlistId: String): List<CatalogGroupCount> = withContext(Dispatchers.IO) {
        dao.liveGroupCountsForPlaylist(playlistId)
    }

    suspend fun vodPage(
        playlistIds: List<String>,
        type: String,
        country: String,
        rawCategories: List<String>?,
        offset: Int,
        limit: Int,
        sort: String = "LIST",
    ): List<VodItem> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty() || limit <= 0) return@withContext emptyList()
        dao.pageVod(
            playlistIds, type, country,
            if (rawCategories == null) 0 else 1,
            rawCategories.orEmpty(), sort, offset, limit,
        ).mapNotNull { row -> decodeVod(row.payload) }
    }

    suspend fun vodCount(
        playlistIds: List<String>,
        type: String,
        country: String,
        rawCategories: List<String>?,
    ): Int = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) return@withContext 0
        dao.countVod(playlistIds, type, country, if (rawCategories == null) 0 else 1, rawCategories.orEmpty())
    }

    suspend fun countryCounts(playlistIds: List<String>, type: String): List<CatalogNameCount> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) emptyList() else dao.countryCounts(playlistIds, type)
    }

    suspend fun categoryCounts(
        playlistIds: List<String>,
        type: String,
        country: String,
    ): List<CatalogCategoryCount> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) emptyList() else dao.categoryCounts(playlistIds, type, country)
    }

    suspend fun categoriesForPlaylist(playlistId: String, type: String): List<CatalogCategoryCount> = withContext(Dispatchers.IO) {
        dao.categoryCountsForPlaylist(playlistId, type)
    }

    suspend fun activeByKey(playlistIds: List<String>, key: String): CatalogEntity? = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) null else dao.activeByKey(playlistIds, key)
    }

    suspend fun activeByKeys(playlistIds: List<String>, keys: List<String>): List<CatalogEntity> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty() || keys.isEmpty()) emptyList() else dao.activeByKeys(playlistIds, keys)
    }

    suspend fun epgKeys(playlistIds: List<String>): List<CatalogEpgKey> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) emptyList() else dao.activeEpgKeys(playlistIds)
    }

    suspend fun searchLive(playlistIds: List<String>, query: String, limit: Int): List<Channel> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) emptyList() else dao.searchLive(playlistIds, query, limit).mapNotNull { decodeChannel(it.payload) }
    }

    suspend fun liveByName(playlistIds: List<String>, name: String): List<Channel> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty() || name.isBlank()) emptyList()
        else dao.activeLiveByName(playlistIds, name).mapNotNull { decodeChannel(it.payload) }
    }

    suspend fun searchLiveFiltered(
        playlistIds: List<String>,
        rawGroups: List<String>?,
        query: String,
        limit: Int,
    ): List<Channel> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty() || limit <= 0) return@withContext emptyList()
        if (rawGroups != null && rawGroups.isEmpty()) return@withContext emptyList()
        dao.searchLiveFiltered(
            playlistIds,
            if (rawGroups == null) 0 else 1,
            rawGroups.orEmpty(),
            query,
            limit,
        ).mapNotNull { decodeChannel(it.payload) }
    }

    suspend fun searchVod(
        playlistIds: List<String>,
        types: List<String>,
        query: String,
        genre: String,
        year: String,
        offset: Int,
        limit: Int,
    ): List<VodItem> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) emptyList()
        else dao.searchVod(playlistIds, types, query, genre, year, offset, limit).mapNotNull { decodeVod(it.payload) }
    }

    suspend fun genres(playlistIds: List<String>, types: List<String>, limit: Int): List<String> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) emptyList() else dao.distinctGenres(playlistIds, types, limit).map { it.name }
    }

    suspend fun years(playlistIds: List<String>, types: List<String>, limit: Int): List<String> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) emptyList() else dao.distinctYears(playlistIds, types, limit).map { it.name }
    }

    suspend fun previewLive(playlistIds: List<String>, limit: Int): List<Channel> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) emptyList() else dao.previewLive(playlistIds, limit).mapNotNull { decodeChannel(it.payload) }
    }

    suspend fun previewLiveFiltered(
        playlistIds: List<String>,
        rawGroups: List<String>?,
        limit: Int,
    ): List<Channel> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty() || limit <= 0) return@withContext emptyList()
        if (rawGroups != null && rawGroups.isEmpty()) return@withContext emptyList()
        dao.previewLiveFiltered(
            playlistIds,
            if (rawGroups == null) 0 else 1,
            rawGroups.orEmpty(),
            limit,
        ).mapNotNull { decodeChannel(it.payload) }
    }

    suspend fun categoriesFor(playlistIds: List<String>, type: String): List<CatalogCategoryCount> =
        withContext(Dispatchers.IO) {
            if (playlistIds.isEmpty()) emptyList() else dao.categoryCounts(playlistIds, type, "")
        }

    /** Claves EPG distintas: no materializa una fila por canal. */
    suspend fun epgWanted(playlistIds: List<String>): Pair<Set<String>, Set<String>> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) return@withContext emptySet<String>() to emptySet<String>()
        val ids = dao.distinctEpgIds(playlistIds).map { it.name }.filter { it.isNotBlank() }.toSet()
        val names = (dao.distinctEpgNames(playlistIds).map { it.name } +
            dao.distinctLiveNames(playlistIds).map { it.name })
            .filter { it.isNotBlank() }
            .toSet()
        ids to names
    }

    /** Decodifica una fila de catálogo a su modelo real. */
    fun itemOf(row: CatalogEntity): Any? = when (row.type) {
        "live" -> decodeChannel(row.payload)
        "movie", "series" -> decodeVod(row.payload)
        else -> null
    }

    suspend fun previewVod(playlistIds: List<String>, type: String, limit: Int): List<VodItem> = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) emptyList() else dao.previewVod(playlistIds, type, limit).mapNotNull { decodeVod(it.payload) }
    }

    /** Vecino para zapping: usa el índice de nombres, sin cargar toda la lista. */
    suspend fun channelNeighbor(
        playlistIds: List<String>,
        rawGroups: List<String>?,
        key: String,
        delta: Int,
    ): Channel? = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) return@withContext null
        val row = dao.activeByKey(playlistIds, key) ?: return@withContext null
        val filter = if (rawGroups == null) 0 else 1
        val groups = rawGroups.orEmpty()
        val before = dao.liveBefore(playlistIds, filter, groups, row.name, row.itemKey)
        val target = (before + delta).coerceAtLeast(0)
        dao.liveAt(playlistIds, filter, groups, target)?.let { decodeChannel(it.payload) }
    }

    /** Posición real de un canal dentro del orden paginado (0..count-1). */
    suspend fun channelBefore(
        playlistIds: List<String>,
        rawGroups: List<String>?,
        name: String,
        key: String,
    ): Int = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) return@withContext 0
        dao.liveBefore(
            playlistIds,
            if (rawGroups == null) 0 else 1,
            rawGroups.orEmpty(),
            name,
            key,
        )
    }

    suspend fun channelAt(playlistIds: List<String>, rawGroups: List<String>?, offset: Int): Channel? =
        withContext(Dispatchers.IO) {
            if (playlistIds.isEmpty()) null
            else dao.liveAt(
                playlistIds,
                if (rawGroups == null) 0 else 1,
                rawGroups.orEmpty(),
                offset.coerceAtLeast(0),
            )?.let { decodeChannel(it.payload) }
        }

    suspend fun rowForType(playlistIds: List<String>, key: String): String? = withContext(Dispatchers.IO) {
        if (playlistIds.isEmpty()) null else dao.activeByKey(playlistIds, key)?.type
    }

    /** Paquetes reales de una lista para el editor de bloques, sin cargar el catálogo. */
    suspend fun packagesForPlaylist(playlistId: String): List<CatalogPackage> = withContext(Dispatchers.IO) {
        val out = ArrayList<CatalogPackage>()
        dao.liveGroupCountsForPlaylist(playlistId).forEach { row ->
            val raw = row.groupName
            out += CatalogPackage(
                key = "TV|" + raw.ifBlank { "General" },
                kind = "TV",
                name = com.jyan.nebulatv.util.CountryResolver.cleanGroup(raw).ifBlank { raw.ifBlank { "General" } },
                country = row.countryName.ifBlank { com.jyan.nebulatv.util.CountryResolver.OTHER },
                count = row.count,
            )
        }
        listOf("movie" to "PEL", "series" to "SER").forEach { (type, kind) ->
            dao.categoryCountsForPlaylist(playlistId, type).forEach { row ->
                val raw = row.categoryName
                out += CatalogPackage(
                    key = "$kind|" + raw.ifBlank { "General" },
                    kind = kind,
                    name = com.jyan.nebulatv.util.CountryResolver.cleanGroup(raw).ifBlank { raw.ifBlank { "General" } },
                    country = row.countryName.ifBlank { com.jyan.nebulatv.util.CountryResolver.OTHER },
                    count = row.count,
                )
            }
        }
        val other = com.jyan.nebulatv.util.CountryResolver.OTHER
        out.sortedWith(
            compareBy<CatalogPackage>(
                { it.country == other },
                { it.country != "España" },
                { it.country.lowercase() },
                { it.kind },
                { it.name.lowercase() },
            ),
        )
    }

    // ------------------------------------------------------------------
    // Exportación / importación / duplicado (explícitos, no arranque)
    // ------------------------------------------------------------------

    suspend fun loadPlaylistCatalog(playlistId: String): Triple<List<Channel>, List<VodItem>, List<VodItem>> =
        withContext(Dispatchers.IO) {
            val channels = ArrayList<Channel>()
            val movies = ArrayList<VodItem>()
            val series = ArrayList<VodItem>()
            var offset = 0
            while (true) {
                val page = dao.exportPage(playlistId, offset, 500)
                if (page.isEmpty()) break
                page.forEach { row ->
                    when (row.type) {
                        "live" -> decodeChannel(row.payload)?.let { channels += it }
                        "movie" -> decodeVod(row.payload)?.let { movies += it }
                        "series" -> decodeVod(row.payload)?.let { series += it }
                    }
                }
                offset += page.size
                if (page.size < 500) break
            }
            Triple(channels, movies, series)
        }

    /** Importación de un ZIP/copia antigua con listas completas: escribe generaciones. */
    suspend fun saveImportedPlaylist(playlist: Playlist) = withContext(Dispatchers.IO) {
        val addedAt = playlist.lastUpdated.takeIf { it > 0L } ?: System.currentTimeMillis()
        if (playlist.channels.isNotEmpty()) {
            writeList(playlist.id, "live", playlist.channels.size) { generationId, index ->
                rowFor(playlist.id, generationId, "live", playlist.channels[index], playlist.lastUpdated, index, addedAt)
            }
        }
        if (playlist.movies.isNotEmpty()) {
            writeList(playlist.id, "movie", playlist.movies.size) { generationId, index ->
                rowFor(playlist.id, generationId, "movie", playlist.movies[index], playlist.lastUpdated, index, addedAt)
            }
        }
        if (playlist.series.isNotEmpty()) {
            writeList(playlist.id, "series", playlist.series.size) { generationId, index ->
                rowFor(playlist.id, generationId, "series", playlist.series[index], playlist.lastUpdated, index, addedAt)
            }
        }
    }

    private suspend fun writeList(
        playlistId: String,
        type: String,
        size: Int,
        build: (generationId: String, index: Int) -> CatalogEntity,
    ) {
        val writer = beginGeneration(playlistId, type)
        try {
            var i = 0
            while (i < size) {
                writer.addSuspend(build(writer.generationId, i))
                i++
            }
            writer.complete("Importación")
        } catch (e: Exception) {
            writer.fail(e.message ?: "Error de importación")
            throw e
        }
    }

    /** Duplica el catálogo activo de una lista (para "Duplicar lista"). */
    suspend fun copyCatalog(sourceId: String, targetId: String) = withContext(Dispatchers.IO) {
        listOf("live", "movie", "series").forEach { type ->
            val writer = beginGeneration(targetId, type)
            var offset = 0
            var any = false
            try {
                while (true) {
                    val page = dao.exportPage(sourceId, offset, 500).filter { it.type == type }
                    if (page.isEmpty()) break
                    any = true
                    page.forEach { row -> writer.addSuspend(row.copy(playlistId = targetId, generationId = writer.generationId)) }
                    offset += 500
                    if (page.size < 500) break
                }
                if (any) writer.complete("Duplicado") else writer.cancel()
            } catch (e: Exception) {
                writer.fail(e.message ?: "Error al duplicar")
                throw e
            }
        }
    }

    // ------------------------------------------------------------------
    // EPG
    // ------------------------------------------------------------------

    suspend fun saveEpg(programs: Map<String, List<Program>>) = withContext(Dispatchers.IO) {
        epgLock.withLock {
            val now = System.currentTimeMillis()
            val rows = ArrayList<EpgEntity>()
            programs.forEach { (key, list) ->
                list.filter { it.end > now - 6 * 60 * 60_000L }.forEach { program ->
                    val payload = runCatching { json.encodeToString(Program.serializer(), program) }.getOrDefault("")
                    if (payload.isNotBlank()) {
                        rows += EpgEntity(
                            programId = "$key|${program.start}|${program.end}|${program.title}",
                            channelId = program.channelId,
                            epgId = key,
                            title = program.title,
                            startTime = program.start,
                            endTime = program.end,
                            description = program.description,
                            payload = payload,
                        )
                    }
                }
            }
            epgDao.replaceAll(rows)
        }
    }

    suspend fun loadEpg(): Map<String, List<Program>> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        epgDao.prune(now - 6 * 60 * 60_000L)
        epgDao.all()
            .mapNotNull { row ->
                val program = runCatching { json.decodeFromString(Program.serializer(), row.payload) }.getOrNull()
                    ?: return@mapNotNull null
                row.epgId to program
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, list) -> list.distinctBy { it.start to it.title }.sortedBy { it.start } }
    }

    suspend fun clearEpg() = withContext(Dispatchers.IO) {
        epgLock.withLock { epgDao.clear() }
    }

    // ------------------------------------------------------------------
    // Serialización
    // ------------------------------------------------------------------

    private fun decodeChannel(payload: String): Channel? = CatalogRowMapper.decodeChannel(payload)

    private fun decodeVod(payload: String): VodItem? = CatalogRowMapper.decodeVod(payload)

    fun rowFor(
        playlistId: String,
        generationId: String,
        type: String,
        item: Any,
        updated: Long,
        sourceOrder: Int = 0,
        addedAt: Long = 0L,
    ): CatalogEntity =
        CatalogRowMapper.rowFor(playlistId, generationId, type, item, updated, sourceOrder, addedAt)

    // ------------------------------------------------------------------
    // Compatibilidad estática (usada por los parsers)
    // ------------------------------------------------------------------
    companion object {
        private const val TAG = "NebulaTV-Catalog"
        const val BATCH_SIZE = 300

        fun streamIdFrom(url: String, fallback: String): String = CatalogRowMapper.streamIdFrom(url, fallback)

        fun categoryKey(value: String): String = CatalogRowMapper.categoryKey(value)

        fun classifyVod(group: String, url: String, seriesHint: Boolean = false): String =
            CatalogRowMapper.classifyVod(group, url, seriesHint)
    }
}

private fun VodItem.playlistUpdatedOrZero(): Long = 0L
