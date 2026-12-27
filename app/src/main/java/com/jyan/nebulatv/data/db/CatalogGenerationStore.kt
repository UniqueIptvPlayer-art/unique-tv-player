package com.jyan.nebulatv.data.db

import androidx.room.withTransaction
import com.jyan.nebulatv.data.engine.GenerationState

/**
 * Contrato mínimo que necesita el motor de generaciones. Room lo implementa en
 * [RoomCatalogGenerationStore]; las pruebas usan una implementación en memoria
 * para verificar por separado la lógica de lotes, activación y rollback.
 *
 * La transacción de cierre incluye el cambio de estado y, solo cuando la
 * generación es válida, el cambio de puntero. Nunca abarca la descarga.
 */
internal interface CatalogGenerationStore {
    suspend fun insertBatch(items: List<CatalogEntity>)

    suspend fun countGeneration(playlistId: String, generationId: String, contentType: String): Int

    suspend fun finishGeneration(
        generationId: String,
        status: String,
        finishedAt: Long,
        received: Long,
        saved: Long,
        batches: Int,
        error: String,
        validation: String,
        activate: CatalogActiveEntity? = null,
        deleteItems: Boolean = false,
    )

    suspend fun deleteOtherGenerationItems(playlistId: String, contentType: String, keep: String)

    suspend fun generationsForPlaylist(playlistId: String): List<CatalogGenerationEntity>

    suspend fun deleteGeneration(generationId: String)

    suspend fun generationsByStatus(statuses: List<String>): List<CatalogGenerationEntity>

    suspend fun activeAll(): List<CatalogActiveEntity>

    suspend fun generation(generationId: String): CatalogGenerationEntity?

    suspend fun deleteActive(playlistId: String, contentType: String)

    suspend fun playlistIds(): List<String>

    suspend fun active(playlistId: String, contentType: String): CatalogActiveEntity?

    suspend fun lastGeneration(playlistId: String, contentType: String): CatalogGenerationEntity?

    suspend fun upsertActive(active: CatalogActiveEntity)
}

/** Implementación real sobre Room. Cada lote y cada cierre son transacciones cortas. */
internal class RoomCatalogGenerationStore(
    private val database: NebulaDatabase,
    private val dao: CatalogDao,
) : CatalogGenerationStore {

    override suspend fun insertBatch(items: List<CatalogEntity>) {
        if (items.isEmpty()) return
        database.withTransaction { dao.insertItems(items) }
    }

    override suspend fun countGeneration(playlistId: String, generationId: String, contentType: String): Int =
        dao.countGeneration(playlistId, generationId, contentType)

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
        database.withTransaction {
            if (deleteItems) dao.deleteGenerationItems(generationId)
            dao.updateGeneration(
                generationId = generationId,
                status = status,
                finishedAt = finishedAt,
                received = received,
                saved = saved,
                batches = batches,
                error = error,
                validation = validation,
            )
            if (activate != null) dao.upsertActive(activate)
        }
    }

    override suspend fun deleteOtherGenerationItems(playlistId: String, contentType: String, keep: String) =
        dao.deleteOtherGenerationItems(playlistId, contentType, keep)

    override suspend fun generationsForPlaylist(playlistId: String): List<CatalogGenerationEntity> =
        dao.generationsForPlaylist(playlistId)

    override suspend fun deleteGeneration(generationId: String) = dao.deleteGeneration(generationId)

    override suspend fun generationsByStatus(statuses: List<String>): List<CatalogGenerationEntity> =
        dao.generationsByStatus(statuses)

    override suspend fun activeAll(): List<CatalogActiveEntity> = dao.activeAll()

    override suspend fun generation(generationId: String): CatalogGenerationEntity? = dao.generation(generationId)

    override suspend fun deleteActive(playlistId: String, contentType: String) =
        dao.deleteActive(playlistId, contentType)

    override suspend fun playlistIds(): List<String> = dao.playlistIds()

    override suspend fun active(playlistId: String, contentType: String): CatalogActiveEntity? =
        dao.active(playlistId, contentType)

    override suspend fun lastGeneration(playlistId: String, contentType: String): CatalogGenerationEntity? =
        dao.lastGeneration(playlistId, contentType)

    override suspend fun upsertActive(active: CatalogActiveEntity) = dao.upsertActive(active)
}

/**
 * Recuperación al arrancar. Un staging a medias se marca como fallido y se
 * borra; el puntero activo solo se repara si apunta a una generación que ya no
 * existe o si falta y la última generación terminó correctamente.
 */
internal object CatalogRecovery {
    private val unfinished = listOf(
        GenerationState.PENDING.name,
        GenerationState.DOWNLOADING.name,
        GenerationState.VALIDATING.name,
    )

    suspend fun run(store: CatalogGenerationStore, now: Long = System.currentTimeMillis()): Int {
        val stale = store.generationsByStatus(unfinished)
        stale.forEach { generation ->
            runCatching {
                store.finishGeneration(
                    generationId = generation.generationId,
                    status = GenerationState.FAILED.name,
                    finishedAt = now,
                    received = generation.itemsReceived,
                    saved = 0,
                    batches = generation.batches,
                    error = "Descarga interrumpida; se conserva la generación activa",
                    validation = "Recuperación al arrancar",
                    activate = null,
                    deleteItems = true,
                )
            }
        }

        // Punteros huérfanos: la generación referenciada ya no existe.
        store.activeAll().forEach { active ->
            if (store.generation(active.generationId) == null) {
                store.deleteActive(active.playlistId, active.contentType)
            }
        }

        // Si falta el puntero pero hay una generación completa, se activa la
        // última válida. Nunca se activa una generación incompleta.
        store.playlistIds().forEach { playlistId ->
            listOf("live", "movie", "series").forEach { type ->
                if (store.active(playlistId, type) == null) {
                    store.lastGeneration(playlistId, type)
                        ?.takeIf { it.status == GenerationState.COMPLETED.name }
                        ?.let { generation ->
                            store.upsertActive(
                                CatalogActiveEntity(
                                    playlistId = playlistId,
                                    contentType = type,
                                    generationId = generation.generationId,
                                    activatedAt = now,
                                ),
                            )
                        }
                }
            }
        }
        return stale.size
    }
}
