package com.jyan.nebulatv.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Fila de catálogo. La identidad estable para la interfaz es [itemKey] (el id
 * de Channel/VodItem). Cada actualización escribe una generación distinta:
 * (playlist, generación, tipo, elemento). La generación activa se resuelve con
 * la tabla catalog_active, de modo que activar una descarga es solo cambiar un
 * puntero y la generación anterior sigue intacta hasta ese instante.
 */
@Entity(
    tableName = "catalog_items",
    primaryKeys = ["playlist_id", "generation_id", "type", "item_key"],
    indices = [
        Index("playlist_id", "generation_id", "type"),
        Index("playlist_id", "generation_id", "country_name"),
        Index("playlist_id", "generation_id", "group_name"),
        Index("playlist_id", "generation_id", "name"),
        Index("category_id"),
        Index("item_key"),
    ],
)
data class CatalogEntity(
    /** Id estable del modelo (Channel.id / VodItem.id), usado por favoritos y el reproductor. */
    @ColumnInfo(name = "item_key")
    val itemKey: String,
    @ColumnInfo(name = "playlist_id")
    val playlistId: String,
    @ColumnInfo(name = "generation_id")
    val generationId: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "stream_id")
    val streamId: String,
    @ColumnInfo(name = "category_id")
    val categoryId: String,
    @ColumnInfo(name = "category_name")
    val categoryName: String,
    /** live | movie | series. Nunca null. */
    @ColumnInfo(name = "type")
    val type: String,
    @ColumnInfo(name = "logo")
    val logo: String,
    @ColumnInfo(name = "epg_id")
    val epgId: String,
    /** tvg-name / nombre alternativo del EPG. */
    @ColumnInfo(name = "epg_name")
    val epgName: String,
    @ColumnInfo(name = "url")
    val url: String,
    @ColumnInfo(name = "country")
    val country: String,
    @ColumnInfo(name = "country_code")
    val countryCode: String,
    @ColumnInfo(name = "country_name")
    val countryName: String,
    @ColumnInfo(name = "group_name")
    val groupName: String,
    @ColumnInfo(name = "genre")
    val genre: String,
    @ColumnInfo(name = "year")
    val year: String,
    /** Texto indexable para búsquedas sin cargar el payload completo. */
    @ColumnInfo(name = "description")
    val description: String,
    /** Marca de la lista para saber si Room está más actualizado que el respaldo JSON. */
    @ColumnInfo(name = "playlist_updated")
    val playlistUpdated: Long,
    /** Posición original dentro del listado del proveedor (0 = primero). */
    @ColumnInfo(name = "source_order", defaultValue = "0")
    val sourceOrder: Int = 0,
    /** Momento en que esta generación incorporó el elemento; orden «Añadidos». */
    @ColumnInfo(name = "added_at", defaultValue = "0")
    val addedAt: Long = 0L,
    /** Channel o VodItem serializado con kotlinx.serialization. */
    @ColumnInfo(name = "payload")
    val payload: String,
)

/** Metadatos de una descarga. El estado terminal se escribe ANTES de activar. */
@Entity(
    tableName = "catalog_generations",
    indices = [
        Index("playlist_id"),
        Index("status"),
    ],
)
data class CatalogGenerationEntity(
    @PrimaryKey
    @ColumnInfo(name = "generation_id")
    val generationId: String,
    @ColumnInfo(name = "playlist_id")
    val playlistId: String,
    /** live | movie | series. */
    @ColumnInfo(name = "content_type")
    val contentType: String,
    /** PENDING, DOWNLOADING, VALIDATING, COMPLETED, FAILED o CANCELLED. */
    @ColumnInfo(name = "status")
    val status: String,
    @ColumnInfo(name = "started_at")
    val startedAt: Long,
    @ColumnInfo(name = "finished_at")
    val finishedAt: Long,
    @ColumnInfo(name = "items_received")
    val itemsReceived: Long,
    @ColumnInfo(name = "items_saved")
    val itemsSaved: Long,
    @ColumnInfo(name = "batches")
    val batches: Int,
    @ColumnInfo(name = "error")
    val error: String,
    @ColumnInfo(name = "validation")
    val validation: String,
)

/** Puntero atómico a la generación visible de un tipo de contenido. */
@Entity(tableName = "catalog_active", primaryKeys = ["playlist_id", "content_type"])
data class CatalogActiveEntity(
    @ColumnInfo(name = "playlist_id")
    val playlistId: String,
    @ColumnInfo(name = "content_type")
    val contentType: String,
    @ColumnInfo(name = "generation_id")
    val generationId: String,
    @ColumnInfo(name = "activated_at")
    val activatedAt: Long,
)

@Entity(
    tableName = "epg_programs",
    primaryKeys = ["program_id"],
    indices = [
        Index("channel_id"),
        Index("epg_id"),
        Index("start_time"),
    ],
)
data class EpgEntity(
    @ColumnInfo(name = "program_id")
    val programId: String,
    @ColumnInfo(name = "channel_id")
    val channelId: String,
    @ColumnInfo(name = "epg_id")
    val epgId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "start_time")
    val startTime: Long,
    @ColumnInfo(name = "end_time")
    val endTime: Long,
    @ColumnInfo(name = "description")
    val description: String,
    @ColumnInfo(name = "payload")
    val payload: String,
)

/** Proyecciones ligeras: no materializan el payload. */
data class CatalogNameCount(
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "count") val count: Int,
)

data class CatalogGroupCount(
    @ColumnInfo(name = "group_name") val groupName: String,
    @ColumnInfo(name = "country_name") val countryName: String,
    @ColumnInfo(name = "count") val count: Int,
)

data class CatalogCategoryCount(
    @ColumnInfo(name = "category_name") val categoryName: String,
    @ColumnInfo(name = "country_name") val countryName: String,
    @ColumnInfo(name = "count") val count: Int,
)

data class CatalogEpgKey(
    @ColumnInfo(name = "item_key") val itemKey: String,
    @ColumnInfo(name = "epg_id") val epgId: String,
    @ColumnInfo(name = "epg_name") val epgName: String,
    @ColumnInfo(name = "name") val name: String,
)
