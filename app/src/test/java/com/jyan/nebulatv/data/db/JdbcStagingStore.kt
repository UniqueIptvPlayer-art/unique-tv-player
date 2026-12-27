package com.jyan.nebulatv.data.db

import com.jyan.nebulatv.data.engine.GenerationState
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Almacenamiento SQLite real para la prueba de carga. Usa las mismas claves,
 * índices y lotes que Room, pero sin Android. Sirve para medir escrituras en
 * disco en este contenedor ARM64, donde Room no puede ejecutarse sin un
 * dispositivo o Robolectric (que solo trae binarios x86_64).
 */
class JdbcStagingStore(databaseFile: File) : CatalogGenerationStore, AutoCloseable {
    private val connection: Connection
    private val generations = LinkedHashMap<String, CatalogGenerationEntity>()
    private val active = LinkedHashMap<Pair<String, String>, CatalogActiveEntity>()
    private val playlists = LinkedHashSet<String>()

    var insertCalls = 0
        private set
    var insertNanos = 0L
        private set
    val batchSizes = mutableListOf<Int>()
    var savedRows = 0L
        private set

    init {
        Class.forName("org.sqlite.JDBC")
        connection = DriverManager.getConnection("jdbc:sqlite:${databaseFile.absolutePath}")
        connection.createStatement().use { st ->
            st.execute("PRAGMA journal_mode=WAL")
            st.execute("PRAGMA synchronous=NORMAL")
            st.execute(
                """
                CREATE TABLE IF NOT EXISTS catalog_items (
                    item_key TEXT NOT NULL,
                    playlist_id TEXT NOT NULL,
                    generation_id TEXT NOT NULL,
                    name TEXT NOT NULL,
                    stream_id TEXT NOT NULL,
                    category_id TEXT NOT NULL,
                    category_name TEXT NOT NULL,
                    type TEXT NOT NULL,
                    logo TEXT NOT NULL,
                    epg_id TEXT NOT NULL,
                    epg_name TEXT NOT NULL,
                    url TEXT NOT NULL,
                    country TEXT NOT NULL,
                    country_code TEXT NOT NULL,
                    country_name TEXT NOT NULL,
                    group_name TEXT NOT NULL,
                    genre TEXT NOT NULL,
                    year TEXT NOT NULL,
                    description TEXT NOT NULL,
                    playlist_updated INTEGER NOT NULL,
                    source_order INTEGER NOT NULL DEFAULT 0,
                    added_at INTEGER NOT NULL DEFAULT 0,
                    payload TEXT NOT NULL,
                    PRIMARY KEY (playlist_id, generation_id, type, item_key)
                )
                """.trimIndent(),
            )
            st.execute("CREATE INDEX IF NOT EXISTS idx_items_gen ON catalog_items(playlist_id, generation_id, type)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_items_name ON catalog_items(playlist_id, generation_id, name)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_items_country ON catalog_items(playlist_id, generation_id, country_name)")
        }
    }

    override suspend fun insertBatch(items: List<CatalogEntity>) {
        if (items.isEmpty()) return
        val start = System.nanoTime()
        connection.autoCommit = false
        try {
            connection.prepareStatement(
                """
                INSERT OR REPLACE INTO catalog_items (
                    item_key, playlist_id, generation_id, name, stream_id, category_id, category_name,
                    type, logo, epg_id, epg_name, url, country, country_code, country_name,
                    group_name, genre, year, description, playlist_updated, source_order, added_at, payload
                ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """.trimIndent(),
            ).use { ps ->
                items.forEach { row ->
                    ps.setString(1, row.itemKey)
                    ps.setString(2, row.playlistId)
                    ps.setString(3, row.generationId)
                    ps.setString(4, row.name)
                    ps.setString(5, row.streamId)
                    ps.setString(6, row.categoryId)
                    ps.setString(7, row.categoryName)
                    ps.setString(8, row.type)
                    ps.setString(9, row.logo)
                    ps.setString(10, row.epgId)
                    ps.setString(11, row.epgName)
                    ps.setString(12, row.url)
                    ps.setString(13, row.country)
                    ps.setString(14, row.countryCode)
                    ps.setString(15, row.countryName)
                    ps.setString(16, row.groupName)
                    ps.setString(17, row.genre)
                    ps.setString(18, row.year)
                    ps.setString(19, row.description)
                    ps.setLong(20, row.playlistUpdated)
                    ps.setInt(21, row.sourceOrder)
                    ps.setLong(22, row.addedAt)
                    ps.setString(23, row.payload)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
            connection.commit()
            items.forEach { playlists += it.playlistId }
        } finally {
            connection.autoCommit = true
        }
        insertCalls++
        batchSizes += items.size
        savedRows += items.size
        insertNanos += System.nanoTime() - start
    }

    override suspend fun countGeneration(playlistId: String, generationId: String, contentType: String): Int =
        connection.prepareStatement(
            "SELECT COUNT(*) FROM catalog_items WHERE playlist_id=? AND generation_id=? AND type=?",
        ).use { ps ->
            ps.setString(1, playlistId)
            ps.setString(2, generationId)
            ps.setString(3, contentType)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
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
        connection.autoCommit = false
        try {
            if (deleteItems) {
                connection.prepareStatement("DELETE FROM catalog_items WHERE generation_id=?").use { ps ->
                    ps.setString(1, generationId)
                    ps.executeUpdate()
                }
            }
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
            connection.commit()
        } finally {
            connection.autoCommit = true
        }
    }

    override suspend fun deleteOtherGenerationItems(playlistId: String, contentType: String, keep: String) {
        connection.prepareStatement(
            "DELETE FROM catalog_items WHERE playlist_id=? AND type=? AND generation_id<>?",
        ).use { ps ->
            ps.setString(1, playlistId)
            ps.setString(2, contentType)
            ps.setString(3, keep)
            ps.executeUpdate()
        }
    }

    override suspend fun generationsForPlaylist(playlistId: String): List<CatalogGenerationEntity> =
        generations.values.filter { it.playlistId == playlistId }.sortedByDescending { it.startedAt }

    override suspend fun deleteGeneration(generationId: String) {
        generations.remove(generationId)
        connection.prepareStatement("DELETE FROM catalog_items WHERE generation_id=?").use { ps ->
            ps.setString(1, generationId)
            ps.executeUpdate()
        }
    }

    override suspend fun generationsByStatus(statuses: List<String>): List<CatalogGenerationEntity> =
        generations.values.filter { it.status in statuses }

    override suspend fun activeAll(): List<CatalogActiveEntity> = active.values.toList()

    override suspend fun generation(generationId: String): CatalogGenerationEntity? = generations[generationId]

    override suspend fun deleteActive(playlistId: String, contentType: String) {
        active.remove(playlistId to contentType)
    }

    override suspend fun playlistIds(): List<String> = playlists.toList()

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

    fun addGeneration(generation: CatalogGenerationEntity) {
        generations[generation.generationId] = generation
    }

    fun rowCount(): Long =
        connection.createStatement().use { st ->
            st.executeQuery("SELECT COUNT(*) FROM catalog_items").use { rs -> if (rs.next()) rs.getLong(1) else 0L }
        }

    override fun close() {
        runCatching { connection.close() }
    }

    companion object {
        fun newGeneration(id: String, playlist: String = "pl-load", type: String = "live") =
            CatalogGenerationEntity(
                generationId = id,
                playlistId = playlist,
                contentType = type,
                status = GenerationState.DOWNLOADING.name,
                startedAt = System.currentTimeMillis(),
                finishedAt = 0L,
                itemsReceived = 0L,
                itemsSaved = 0L,
                batches = 0,
                error = "",
                validation = "",
            )
    }
}
