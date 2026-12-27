package com.jyan.nebulatv.data.db

import java.io.IOException

/**
 * Implementación en memoria del almacenamiento de generaciones. Reproduce las
 * garantías que importan para el motor: upsert por clave, borrado por
 * generación y activación de un solo puntero. Permite probar lotes, fallos y
 * recuperación sin Room ni un dispositivo.
 */
class FakeGenerationStore : CatalogGenerationStore {
    data class RowKey(
        val playlistId: String,
        val generationId: String,
        val type: String,
        val itemKey: String,
    )

    val rows = LinkedHashMap<RowKey, CatalogEntity>()
    val generations = LinkedHashMap<String, CatalogGenerationEntity>()
    val active = LinkedHashMap<Pair<String, String>, CatalogActiveEntity>()
    val playlists = LinkedHashSet<String>()

    var insertCalls = 0
    val batchSizes = mutableListOf<Int>()
    var failNextBatches = 0
    var countCalls = 0

    override suspend fun insertBatch(items: List<CatalogEntity>) {
        insertCalls++
        batchSizes += items.size
        if (failNextBatches > 0) {
            failNextBatches--
            throw IOException("Disco lleno (simulado)")
        }
        items.forEach { row ->
            rows[RowKey(row.playlistId, row.generationId, row.type, row.itemKey)] = row
        }
        items.forEach { playlists += it.playlistId }
    }

    override suspend fun countGeneration(playlistId: String, generationId: String, contentType: String): Int {
        countCalls++
        return rows.values.count {
            it.playlistId == playlistId && it.generationId == generationId && it.type == contentType
        }
    }

    override suspend fun finishGeneration(
        generationId: String,
        status: String,
        finishedAt: Long,
        received: Long,
        saved: Long,
        batches: Int,
        error: String,
        validation: String,
        activate: CatalogActiveEntity?,
        deleteItems: Boolean,
    ) {
        if (deleteItems) rows.keys.removeIf { it.generationId == generationId }
        generations[generationId]?.let { generation ->
            generations[generationId] = generation.copy(
                status = status,
                finishedAt = finishedAt,
                itemsReceived = received,
                itemsSaved = saved,
                batches = batches,
                error = error,
                validation = validation,
            )
        }
        if (activate != null) {
            active[activate.playlistId to activate.contentType] = activate
            playlists += activate.playlistId
        }
    }

    override suspend fun deleteOtherGenerationItems(playlistId: String, contentType: String, keep: String) {
        rows.keys.removeIf {
            it.playlistId == playlistId && it.type == contentType && it.generationId != keep
        }
    }

    override suspend fun generationsForPlaylist(playlistId: String): List<CatalogGenerationEntity> =
        generations.values.filter { it.playlistId == playlistId }.sortedByDescending { it.startedAt }

    override suspend fun deleteGeneration(generationId: String) {
        generations.remove(generationId)
        rows.keys.removeIf { it.generationId == generationId }
    }

    override suspend fun generationsByStatus(statuses: List<String>): List<CatalogGenerationEntity> =
        generations.values.filter { it.status in statuses }

    override suspend fun activeAll(): List<CatalogActiveEntity> = active.values.toList()

    override suspend fun generation(generationId: String): CatalogGenerationEntity? = generations[generationId]

    override suspend fun deleteActive(playlistId: String, contentType: String) {
        active.remove(playlistId to contentType)
    }

    override suspend fun playlistIds(): List<String> = (playlists + rows.values.map { it.playlistId }).distinct()

    override suspend fun active(playlistId: String, contentType: String): CatalogActiveEntity? =
        active[playlistId to contentType]

    override suspend fun lastGeneration(playlistId: String, contentType: String): CatalogGenerationEntity? =
        generations.values
            .filter { it.playlistId == playlistId && it.contentType == contentType }
            .maxByOrNull { it.startedAt }

    override suspend fun upsertActive(active: CatalogActiveEntity) {
        this.active[active.playlistId to active.contentType] = active
        playlists += active.playlistId
    }

    fun itemsOf(generationId: String): List<CatalogEntity> =
        rows.values.filter { it.generationId == generationId }

    fun activateExisting(generation: CatalogGenerationEntity, type: String = generation.contentType) {
        generations[generation.generationId] = generation
        playlists += generation.playlistId
        active[generation.playlistId to type] = CatalogActiveEntity(
            playlistId = generation.playlistId,
            contentType = type,
            generationId = generation.generationId,
            activatedAt = generation.startedAt,
        )
    }
}
