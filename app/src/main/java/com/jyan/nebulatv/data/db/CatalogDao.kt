package com.jyan.nebulatv.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface CatalogDao {
    // ---------------------------------------------------------------------
    // Staging / generaciones
    // ---------------------------------------------------------------------

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<CatalogEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGeneration(generation: CatalogGenerationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActive(active: CatalogActiveEntity)

    @Query("SELECT * FROM catalog_generations WHERE generation_id = :generationId LIMIT 1")
    suspend fun generation(generationId: String): CatalogGenerationEntity?

    @Query("SELECT * FROM catalog_generations WHERE status IN (:statuses)")
    suspend fun generationsByStatus(statuses: List<String>): List<CatalogGenerationEntity>

    @Query("SELECT * FROM catalog_generations WHERE playlist_id = :playlistId ORDER BY started_at DESC")
    suspend fun generationsForPlaylist(playlistId: String): List<CatalogGenerationEntity>

    @Query("SELECT * FROM catalog_generations WHERE playlist_id = :playlistId AND content_type = :type ORDER BY started_at DESC LIMIT 1")
    suspend fun lastGeneration(playlistId: String, type: String): CatalogGenerationEntity?

    @Query(
        "UPDATE catalog_generations SET status = :status, finished_at = :finishedAt, " +
            "items_received = :received, items_saved = :saved, batches = :batches, " +
            "error = :error, validation = :validation WHERE generation_id = :generationId",
    )
    suspend fun updateGeneration(
        generationId: String,
        status: String,
        finishedAt: Long,
        received: Long,
        saved: Long,
        batches: Int,
        error: String,
        validation: String,
    )

    @Query("DELETE FROM catalog_items WHERE generation_id = :generationId")
    suspend fun deleteGenerationItems(generationId: String)

    @Query("DELETE FROM catalog_generations WHERE generation_id = :generationId")
    suspend fun deleteGeneration(generationId: String)

    @Query("DELETE FROM catalog_items WHERE playlist_id = :playlistId AND generation_id <> :keep")
    suspend fun deleteOtherGenerationItems(playlistId: String, keep: String)

    @Query(
        "DELETE FROM catalog_items WHERE playlist_id = :playlistId AND type = :type " +
            "AND generation_id <> :keep",
    )
    suspend fun deleteOtherGenerationItems(playlistId: String, type: String, keep: String)

    @Query("DELETE FROM catalog_items WHERE playlist_id = :playlistId")
    suspend fun deletePlaylistItems(playlistId: String)

    @Query("DELETE FROM catalog_generations WHERE playlist_id = :playlistId")
    suspend fun deletePlaylistGenerations(playlistId: String)

    @Query("DELETE FROM catalog_active WHERE playlist_id = :playlistId")
    suspend fun deleteActive(playlistId: String)

    @Query("DELETE FROM catalog_active WHERE playlist_id = :playlistId AND content_type = :type")
    suspend fun deleteActive(playlistId: String, type: String)

    @Query("SELECT COUNT(*) FROM catalog_items WHERE generation_id = :generationId")
    suspend fun countGeneration(generationId: String): Int

    @Query("SELECT COUNT(*) FROM catalog_items WHERE playlist_id = :playlistId AND generation_id = :generationId AND type = :type")
    suspend fun countGeneration(playlistId: String, generationId: String, type: String): Int

    @Query("SELECT * FROM catalog_active WHERE playlist_id = :playlistId AND content_type = :type LIMIT 1")
    suspend fun active(playlistId: String, type: String): CatalogActiveEntity?

    @Query("SELECT * FROM catalog_active")
    suspend fun activeAll(): List<CatalogActiveEntity>

    @Query("SELECT DISTINCT playlist_id FROM catalog_active")
    suspend fun activePlaylistIds(): List<String>

    @Query("SELECT COUNT(*) FROM catalog_items i INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id")
    suspend fun countActive(): Int

    @Query("SELECT COUNT(*) FROM catalog_items i INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id WHERE i.type = :type")
    suspend fun countActiveType(type: String): Int

    @Query("SELECT COUNT(*) FROM catalog_items i INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id WHERE i.playlist_id = :playlistId")
    suspend fun countActivePlaylist(playlistId: String): Int

    @Query("SELECT COUNT(*) FROM catalog_items i INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id WHERE i.playlist_id = :playlistId AND i.type = :type")
    suspend fun countActivePlaylistType(playlistId: String, type: String): Int

    @Query("SELECT DISTINCT playlist_id FROM catalog_items")
    suspend fun playlistIds(): List<String>

    // ---------------------------------------------------------------------
    // Consultas de la interfaz (solo generación activa, con LIMIT/OFFSET)
    // ---------------------------------------------------------------------

    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live' " +
            "AND (:filterGroups = 0 OR i.group_name IN (:groups)) " +
            "ORDER BY i.name COLLATE NOCASE, i.item_key LIMIT :limit OFFSET :offset",
    )
    suspend fun pageLive(
        playlistIds: List<String>,
        filterGroups: Int,
        groups: List<String>,
        offset: Int,
        limit: Int,
    ): List<CatalogEntity>

    @Query(
        "SELECT COUNT(*) FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live' " +
            "AND (:filterGroups = 0 OR i.group_name IN (:groups))",
    )
    suspend fun countLive(
        playlistIds: List<String>,
        filterGroups: Int,
        groups: List<String>,
    ): Int

    /**
     * Orden estable y paginado en SQL (nunca en memoria):
     * NAME = nombre, LIST = orden original del proveedor, ADDED = fecha de
     * incorporación descendente. El item_key desempata para que las páginas no
     * salten ni repitan cartulinas.
     */
    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = :type " +
            "AND (:country = '' OR i.country_name = :country) " +
            "AND (:filterCategories = 0 OR i.category_name IN (:categories)) " +
            CatalogSortSql.ORDER_BY + " LIMIT :limit OFFSET :offset",
    )
    suspend fun pageVod(
        playlistIds: List<String>,
        type: String,
        country: String,
        filterCategories: Int,
        categories: List<String>,
        sort: String,
        offset: Int,
        limit: Int,
    ): List<CatalogEntity>

    @Query(
        "SELECT COUNT(*) FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = :type " +
            "AND (:country = '' OR i.country_name = :country) " +
            "AND (:filterCategories = 0 OR i.category_name IN (:categories))",
    )
    suspend fun countVod(
        playlistIds: List<String>,
        type: String,
        country: String,
        filterCategories: Int,
        categories: List<String>,
    ): Int

    @Query(
        "SELECT i.country_name AS name, COUNT(*) AS count FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = :type " +
            "GROUP BY i.country_name ORDER BY i.country_name COLLATE NOCASE",
    )
    suspend fun countryCounts(playlistIds: List<String>, type: String): List<CatalogNameCount>

    @Query(
        "SELECT i.group_name AS group_name, i.country_name AS country_name, COUNT(*) AS count " +
            "FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live' " +
            "GROUP BY i.group_name, i.country_name",
    )
    suspend fun liveGroupCounts(playlistIds: List<String>): List<CatalogGroupCount>

    @Query(
        "SELECT i.group_name AS group_name, i.country_name AS country_name, COUNT(*) AS count " +
            "FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id = :playlistId AND i.type = 'live' " +
            "GROUP BY i.group_name, i.country_name",
    )
    suspend fun liveGroupCountsForPlaylist(playlistId: String): List<CatalogGroupCount>

    @Query(
        "SELECT i.category_name AS category_name, i.country_name AS country_name, COUNT(*) AS count " +
            "FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = :type " +
            "AND (:country = '' OR i.country_name = :country) " +
            "GROUP BY i.category_name, i.country_name",
    )
    suspend fun categoryCounts(
        playlistIds: List<String>,
        type: String,
        country: String,
    ): List<CatalogCategoryCount>

    @Query(
        "SELECT i.category_name AS category_name, i.country_name AS country_name, COUNT(*) AS count " +
            "FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id = :playlistId AND i.type = :type " +
            "GROUP BY i.category_name, i.country_name",
    )
    suspend fun categoryCountsForPlaylist(playlistId: String, type: String): List<CatalogCategoryCount>

    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.item_key = :key LIMIT 1",
    )
    suspend fun activeByKey(playlistIds: List<String>, key: String): CatalogEntity?

    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.item_key IN (:keys)",
    )
    suspend fun activeByKeys(playlistIds: List<String>, keys: List<String>): List<CatalogEntity>

    @Query(
        "SELECT i.item_key, i.epg_id, i.epg_name, i.name FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live'",
    )
    suspend fun activeEpgKeys(playlistIds: List<String>): List<CatalogEpgKey>

    @Query(
        "SELECT DISTINCT i.epg_id AS name, 0 AS count FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live' AND i.epg_id <> ''",
    )
    suspend fun distinctEpgIds(playlistIds: List<String>): List<CatalogNameCount>

    @Query(
        "SELECT DISTINCT i.epg_name AS name, 0 AS count FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live' AND i.epg_name <> ''",
    )
    suspend fun distinctEpgNames(playlistIds: List<String>): List<CatalogNameCount>

    @Query(
        "SELECT DISTINCT i.name AS name, 0 AS count FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live'",
    )
    suspend fun distinctLiveNames(playlistIds: List<String>): List<CatalogNameCount>

    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live' " +
            "AND (:query = '' OR i.name LIKE '%' || :query || '%' OR i.group_name LIKE '%' || :query || '%') " +
            "ORDER BY i.name COLLATE NOCASE LIMIT :limit",
    )
    suspend fun searchLive(playlistIds: List<String>, query: String, limit: Int): List<CatalogEntity>

    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live' AND i.name = :name COLLATE NOCASE",
    )
    suspend fun activeLiveByName(playlistIds: List<String>, name: String): List<CatalogEntity>

    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live' " +
            "AND (:filterGroups = 0 OR i.group_name IN (:groups)) " +
            "AND (i.name LIKE '%' || :query || '%' OR i.group_name LIKE '%' || :query || '%') " +
            "ORDER BY i.name COLLATE NOCASE LIMIT :limit",
    )
    suspend fun searchLiveFiltered(
        playlistIds: List<String>,
        filterGroups: Int,
        groups: List<String>,
        query: String,
        limit: Int,
    ): List<CatalogEntity>

    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type IN (:types) " +
            "AND (:query = '' OR i.name LIKE '%' || :query || '%' OR i.description LIKE '%' || :query || '%') " +
            "AND (:genre = '' OR i.genre = :genre OR i.category_name = :genre) " +
            "AND (:year = '' OR i.year = :year) " +
            "ORDER BY i.name COLLATE NOCASE LIMIT :limit OFFSET :offset",
    )
    suspend fun searchVod(
        playlistIds: List<String>,
        types: List<String>,
        query: String,
        genre: String,
        year: String,
        offset: Int,
        limit: Int,
    ): List<CatalogEntity>

    @Query(
        "SELECT DISTINCT i.genre AS name, 0 AS count FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type IN (:types) AND i.genre <> '' " +
            "ORDER BY i.genre COLLATE NOCASE LIMIT :limit",
    )
    suspend fun distinctGenres(playlistIds: List<String>, types: List<String>, limit: Int): List<CatalogNameCount>

    @Query(
        "SELECT DISTINCT i.year AS name, 0 AS count FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type IN (:types) AND i.year <> '' " +
            "ORDER BY i.year DESC LIMIT :limit",
    )
    suspend fun distinctYears(playlistIds: List<String>, types: List<String>, limit: Int): List<CatalogNameCount>

    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live' " +
            "ORDER BY i.name COLLATE NOCASE LIMIT :limit",
    )
    suspend fun previewLive(playlistIds: List<String>, limit: Int): List<CatalogEntity>

    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live' " +
            "AND (:filterGroups = 0 OR i.group_name IN (:groups)) " +
            "ORDER BY i.name COLLATE NOCASE LIMIT :limit",
    )
    suspend fun previewLiveFiltered(
        playlistIds: List<String>,
        filterGroups: Int,
        groups: List<String>,
        limit: Int,
    ): List<CatalogEntity>

    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = :type " +
            "ORDER BY i.name COLLATE NOCASE LIMIT :limit",
    )
    suspend fun previewVod(playlistIds: List<String>, type: String, limit: Int): List<CatalogEntity>

    @Query(
        "SELECT COUNT(*) FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live' " +
            "AND (:filterGroups = 0 OR i.group_name IN (:groups)) " +
            "AND (i.name < :name COLLATE NOCASE OR (i.name = :name COLLATE NOCASE AND i.item_key < :key))",
    )
    suspend fun liveBefore(
        playlistIds: List<String>,
        filterGroups: Int,
        groups: List<String>,
        name: String,
        key: String,
    ): Int

    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id IN (:playlistIds) AND i.type = 'live' " +
            "AND (:filterGroups = 0 OR i.group_name IN (:groups)) " +
            "ORDER BY i.name COLLATE NOCASE, i.item_key LIMIT 1 OFFSET :offset",
    )
    suspend fun liveAt(
        playlistIds: List<String>,
        filterGroups: Int,
        groups: List<String>,
        offset: Int,
    ): CatalogEntity?

    @Query(
        "SELECT i.* FROM catalog_items i " +
            "INNER JOIN catalog_active a ON a.playlist_id = i.playlist_id AND a.content_type = i.type AND a.generation_id = i.generation_id " +
            "WHERE i.playlist_id = :playlistId " +
            "ORDER BY i.type, i.name COLLATE NOCASE LIMIT :limit OFFSET :offset",
    )
    suspend fun exportPage(playlistId: String, offset: Int, limit: Int): List<CatalogEntity>

    @Query("SELECT i.* FROM catalog_items i WHERE i.playlist_id = :playlistId AND i.generation_id = :generationId ORDER BY i.type, i.name COLLATE NOCASE LIMIT :limit OFFSET :offset")
    suspend fun generationPage(playlistId: String, generationId: String, offset: Int, limit: Int): List<CatalogEntity>

    // ---------------------------------------------------------------------
    // Mantenimiento
    // ---------------------------------------------------------------------

    @Query("DELETE FROM catalog_items")
    suspend fun clearItems()

    @Query("DELETE FROM catalog_active")
    suspend fun clearActive()

    @Query("DELETE FROM catalog_generations")
    suspend fun clearGenerations()

    @Query("DELETE FROM catalog_generations WHERE status IN ('FAILED','CANCELLED') AND finished_at < :cutoff")
    suspend fun deleteOldGenerations(cutoff: Long)

    @Transaction
    suspend fun deletePlaylist(playlistId: String) {
        deleteActive(playlistId)
        deletePlaylistItems(playlistId)
        deletePlaylistGenerations(playlistId)
    }

    @Transaction
    suspend fun clear() {
        clearActive()
        clearItems()
        clearGenerations()
    }
}

@Dao
interface EpgDao {
    @Query("SELECT * FROM epg_programs ORDER BY start_time")
    suspend fun all(): List<EpgEntity>

    @Query("SELECT * FROM epg_programs WHERE epg_id = :key OR channel_id = :key ORDER BY start_time")
    suspend fun forKey(key: String): List<EpgEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<EpgEntity>)

    @Query("DELETE FROM epg_programs")
    suspend fun clear()

    @Query("DELETE FROM epg_programs WHERE end_time < :cutoff")
    suspend fun prune(cutoff: Long)

    @Transaction
    suspend fun replaceAll(items: List<EpgEntity>) {
        clear()
        if (items.isNotEmpty()) items.chunked(300).forEach { insertAll(it) }
    }
}
