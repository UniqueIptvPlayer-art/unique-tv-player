package com.jyan.nebulatv.data

import android.content.Context
import com.jyan.nebulatv.data.db.ChannelGroup
import com.jyan.nebulatv.data.db.VodCategory
import com.jyan.nebulatv.data.model.AppSettings
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.VodItem
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

@Serializable
data class SnapGroup(
    val name: String,
    val rawGroups: List<String> = emptyList(),
    val country: String = "",
    val count: Int = 0,
    val kind: String = "",
    val ids: List<String> = emptyList(),
) {
    fun toGroup() = ChannelGroup(name, rawGroups, country, count, kind, ids)
}

fun ChannelGroup.toSnap() = SnapGroup(name, rawGroups, country, count, kind, ids)

@Serializable
data class SnapCategory(
    val name: String,
    val rawCategories: List<String> = emptyList(),
    val country: String = "",
    val count: Int = 0,
) {
    fun toCategory() = VodCategory(name, rawCategories, country, count)
}

fun VodCategory.toSnap() = SnapCategory(name, rawCategories, country, count)

@Serializable
data class LiveSnapshot(
    val signature: String,
    val groups: List<SnapGroup>,
    val groupIndex: Int,
    val channelIndex: Int,
    val channels: List<Channel>,
    val total: Int,
)

@Serializable
data class SnapSection(val id: String, val name: String, val total: Int = 0, val items: List<VodItem> = emptyList())

@Serializable
data class VodSnapshot(
    val signature: String,
    val category: String,
    val playlistFilter: String,
    val categories: List<SnapCategory>,
    val lists: List<SnapSection>,
    val sections: List<SnapSection>,
    val items: List<VodItem>,
    val total: Int,
)

/**
 * Foto de lo último que se vio en TV en vivo, Películas y Series. Se lee al arrancar la app y se
 * pinta en el primer fotograma; después Room refresca los datos en segundo plano. Vive en el
 * almacenamiento privado de la app.
 */
class UiSnapshotStore(context: Context) {
    private val dir = context.filesDir
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val io = Executors.newSingleThreadExecutor()

    @Volatile var live: LiveSnapshot? = read("ui_live", LiveSnapshot.serializer())
        private set
    @Volatile var movies: VodSnapshot? = read("ui_movies", VodSnapshot.serializer())
        private set
    @Volatile var series: VodSnapshot? = read("ui_series", VodSnapshot.serializer())
        private set

    /** Perfil y grupos ocultos: si cambian, la foto deja de valer. */
    fun signature(s: AppSettings): String =
        "${s.activeProfileId}|${s.hiddenLiveGroups}|${s.hiddenGroups}|${s.hiddenMovieGroups}|${s.hiddenSeriesGroups}"

    fun saveLive(value: LiveSnapshot) {
        if (value == live) return
        live = value
        write("ui_live", LiveSnapshot.serializer(), value)
    }

    fun saveVod(isSeries: Boolean, value: VodSnapshot) {
        if (value == (if (isSeries) series else movies)) return
        if (isSeries) series = value else movies = value
        write(if (isSeries) "ui_series" else "ui_movies", VodSnapshot.serializer(), value)
    }

    /** Bloqueos o listas activas distintos: no se enseña nada antiguo. */
    fun clear() {
        live = null
        movies = null
        series = null
        io.execute {
            listOf("ui_live", "ui_movies", "ui_series").forEach { runCatching { File(dir, "$it.json").delete() } }
        }
    }

    private fun <T> read(name: String, serializer: KSerializer<T>): T? = runCatching {
        val file = File(dir, "$name.json")
        if (file.exists()) json.decodeFromString(serializer, file.readText()) else null
    }.getOrNull()

    private fun <T> write(name: String, serializer: KSerializer<T>, value: T) {
        io.execute {
            runCatching {
                val tmp = File(dir, "$name.tmp")
                tmp.writeText(json.encodeToString(serializer, value))
                val file = File(dir, "$name.json")
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                    tmp.delete()
                }
            }
        }
    }
}
