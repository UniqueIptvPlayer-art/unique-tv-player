package com.jyan.nebulatv.data

import com.jyan.nebulatv.util.GuideShift
import android.content.Context
import android.net.Uri
import android.util.Log
import com.jyan.nebulatv.data.db.CatalogCounts
import com.jyan.nebulatv.data.db.CatalogDbStore
import com.jyan.nebulatv.data.db.CatalogSortSql
import com.jyan.nebulatv.data.db.ChannelGroup
import com.jyan.nebulatv.data.db.VodCategory
import com.jyan.nebulatv.data.model.AppSettings
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.DefaultProfiles
import com.jyan.nebulatv.data.model.PlaybackProgress
import com.jyan.nebulatv.data.model.Playlist
import com.jyan.nebulatv.data.model.Profile
import com.jyan.nebulatv.data.model.Program
import com.jyan.nebulatv.data.model.Recording
import com.jyan.nebulatv.data.model.Season
import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.util.CountryMapper
import com.jyan.nebulatv.util.CountryResolver
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Datos pesados de una lista, usados SOLO al importar/exportar una copia. */
@kotlinx.serialization.Serializable
data class PlaylistData(
    val id: String,
    val channels: List<Channel> = emptyList(),
    val movies: List<VodItem> = emptyList(),
    val series: List<VodItem> = emptyList(),
    val categories: List<String> = emptyList(),
)

/** País con contenido VOD y su recuento real. */
data class CatalogCountry(val name: String, val count: Int)

@OptIn(ExperimentalSerializationApi::class)
/** Grupo real de una sección con su recuento, para los gestores de Ajustes. */
data class GroupEntry(val name: String, val count: Int)

class AppRepository(
    private val context: Context,
    private val store: JsonStore,
    private val settingsStore: SettingsStore,
    private val catalogDb: CatalogDbStore,
) {
    val quickCards = QuickCardCache(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val settings: AppSettings get() = settingsStore.current

    companion object {
        private const val TAG = "NebulaTV-Catalog"
        private const val PAGE = 300
        private const val KEY_CHUNK = 300
    }

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists = _playlists.asStateFlow()

    private val _activeIds = MutableStateFlow<List<String>>(emptyList())
    val activeIds = _activeIds.asStateFlow()

    private val _profiles = MutableStateFlow<List<Profile>>(DefaultProfiles)
    val profiles = _profiles.asStateFlow()

    private val _programs = MutableStateFlow<Map<String, List<Program>>>(emptyMap())
    val programs = _programs.asStateFlow()

    private val _progress = MutableStateFlow<List<PlaybackProgress>>(emptyList())
    val progress = _progress.asStateFlow()

    private val _recordings = MutableStateFlow<List<Recording>>(emptyList())
    val recordings = _recordings.asStateFlow()

    private val _message = MutableStateFlow("")
    val message = _message.asStateFlow()

    /** Estado visible de la caché: cargando desde disco, actualizando o mostrando la última lista válida. */
    private val _cacheStatus = MutableStateFlow("")
    val cacheStatus = _cacheStatus.asStateFlow()

    /** Sube cada vez que una generación se activa. Las pantallas paginadas vuelven a pedir su página. */
    private val _catalogVersion = MutableStateFlow(0)
    val catalogVersion = _catalogVersion.asStateFlow()

    // Orden manual (▲/▼) de TV en vivo y catálogo; se carga en loadAll y se
    // guarda en filesDir/manual_order.json.
    private val _manualOrder = MutableStateFlow(ManualOrder())
    val manualOrder = _manualOrder.asStateFlow()

    fun orderFor(section: OrderSection, key: String): List<String> = when (section) {
        OrderSection.LIVE_GROUPS -> _manualOrder.value.liveGroups[key]
        OrderSection.LIVE_CHANNELS -> _manualOrder.value.liveChannels[key]
        OrderSection.VOD_CATEGORIES -> _manualOrder.value.vodCategories[key]
        OrderSection.VOD_ITEMS -> _manualOrder.value.vodItems[key]
    }.orEmpty()

    fun setOrder(section: OrderSection, key: String, order: List<String>) {
        val current = _manualOrder.value
        val next = when (section) {
            OrderSection.LIVE_GROUPS -> current.copy(liveGroups = current.liveGroups + (key to order))
            OrderSection.LIVE_CHANNELS -> current.copy(liveChannels = current.liveChannels + (key to order))
            OrderSection.VOD_CATEGORIES -> current.copy(vodCategories = current.vodCategories + (key to order))
            OrderSection.VOD_ITEMS -> current.copy(vodItems = current.vodItems + (key to order))
        }
        _manualOrder.value = next
        scope.launch { runCatching { store.save("manual_order", next) } }
    }

    /** "Por defecto": borra el orden manual de esa sección y lista. */
    fun clearOrder(section: OrderSection, key: String) {
        val current = _manualOrder.value
        val next = when (section) {
            OrderSection.LIVE_GROUPS -> current.copy(liveGroups = current.liveGroups - key)
            OrderSection.LIVE_CHANNELS -> current.copy(liveChannels = current.liveChannels - key)
            OrderSection.VOD_CATEGORIES -> current.copy(vodCategories = current.vodCategories - key)
            OrderSection.VOD_ITEMS -> current.copy(vodItems = current.vodItems - key)
        }
        _manualOrder.value = next
        scope.launch { runCatching { store.save("manual_order", next) } }
    }

    /**
     * Sube ([delta] = -1) o baja (+1) un elemento. Si aún no hay orden manual
     * se crea a partir de [current] (el orden que ve el usuario ahora).
     */
    fun moveOrder(section: OrderSection, key: String, name: String, delta: Int, current: List<String>) {
        val saved = orderFor(section, key)
        val base = (saved + current.filter { it !in saved }).distinct()
        val list = base.toMutableList()
        val i = list.indexOf(name)
        if (i < 0) return
        val j = (i + delta).coerceIn(0, list.size - 1)
        if (i == j) return
        list.removeAt(i)
        list.add(j, name)
        setOrder(section, key, list)
    }

    // Caché en memoria de las consultas de navegación (grupos de TV y
    // categorías de Películas/Series): volver a una pantalla es instantáneo.
    // Se invalida sola al cambiar de generación del catálogo.
    private val navCache = java.util.concurrent.ConcurrentHashMap<String, Any>()
    @Volatile private var navCacheVersion = -1L

    private fun navCacheGet(key: String): Any? {
        val version = _catalogVersion.value.toLong()
        if (navCacheVersion != version) {
            navCache.clear()
            navCacheVersion = version
        }
        return navCache[key]
    }

    private fun navCachePut(key: String, value: Any) { navCache[key] = value }

    /** Los grupos ocultos forman parte de la clave: ocultar uno invalida la caché. */
    private fun hiddenLiveKey(): String = hiddenLive().sorted().joinToString(",")
    private fun hiddenVodKey(series: Boolean): String = hiddenVod(series).sorted().joinToString(",")

    /**
     * Precarga al arrancar las categorías que usan TV en vivo y Películas/Series,
     * para que el retorno desde un vídeo sea inmediato.
     */
    suspend fun warmNavigationCaches() {
        if (activeCatalogIds().isEmpty()) return
        runCatching { liveGroups() }
        val lists = activePlaylistList()
        if (lists.size >= 2) lists.forEach { p -> runCatching { liveGroupsForPlaylist(p.id) } }
        listOf(false, true).forEach { series ->
            runCatching { vodCategories(series, "") }
            lists.forEach { p -> runCatching { vodCategories(series, "", p.id) } }
        }
        runCatching { vodCountries(series = true) }
    }

    private val loadLock = Mutex()
    private val persistMutex = Mutex()
    @Volatile private var loaded = false
    @Volatile private var persistVersion = 0L
    @Volatile private var persistedVersion = 0L
    @Volatile private var epgSaveJob: Job? = null

    private val _ready = MutableStateFlow(false)
    /** true cuando la base guardada ya se leyó (antes de eso la pantalla muestra "Cargando"). */
    val ready = _ready.asStateFlow()

    private val _building = MutableStateFlow(true)
    /** true mientras se abre Room / se migra. Nunca construye el catálogo completo. */
    val catalogBuilding = _building.asStateFlow()

    /**
     * Pequeña caché de metadatos de canales ya visibles (id → EPG/nombre).
     * Evita cargar toda la tabla solo para resolver la guía de un canal.
     */
    private val channelMeta = ConcurrentHashMap<String, Channel>()

    private fun cacheChannel(channel: Channel): Channel {
        if (channelMeta.size > 5000) channelMeta.clear()
        channelMeta[channel.id] = channel
        return channel
    }

    // ------------------------------------------------------------------
    // Arranque y metadatos
    // ------------------------------------------------------------------

    suspend fun loadAll() {
        loadLock.withLock {
            if (loaded) return@withLock
            _building.value = true
            _cacheStatus.value = "Cargando lista guardada…"
            // Cualquier generación a medias de un cierre inesperado se descarta;
            // la generación activa anterior permanece visible.
            runCatching { catalogDb.recoverInterrupted() }
            _manualOrder.value = store.load("manual_order", ManualOrder())

            val manifest = store.load("playlists_manifest", emptyList<String>())
            val legacyAll = store.load("playlists", emptyList<Playlist>())
            val ids = LinkedHashSet<String>()
            ids += manifest
            ids += legacyAll.map { it.id }
            context.filesDir.listFiles().orEmpty().forEach { file ->
                val name = file.name
                val base = when {
                    name.endsWith(".json") -> name.removeSuffix(".json")
                    name.endsWith(".bak") -> name.removeSuffix(".bak").removeSuffix(".json")
                    else -> ""
                }
                when {
                    base.startsWith("plmeta_") -> ids += base.removePrefix("plmeta_")
                    base.startsWith("pl_") -> ids += base.removePrefix("pl_")
                    base.startsWith("pldata_") -> ids += base.removePrefix("pldata_")
                }
            }

            var metadataNeedsSave = manifest.isEmpty()
            var skeletons = ids.mapNotNull { id ->
                val meta = store.load("plmeta_$id", null as Playlist?)
                val legacy = if (meta == null) store.load("pl_$id", null as Playlist?) else null
                if (meta == null && legacy != null) metadataNeedsSave = true
                (meta ?: legacy)?.copy(
                    channels = emptyList(),
                    movies = emptyList(),
                    series = emptyList(),
                    categories = emptyList(),
                )
            }.ifEmpty {
                legacyAll.map {
                    it.copy(channels = emptyList(), movies = emptyList(), series = emptyList(), categories = emptyList())
                }
            }.filterNot { it.id == "nebula-demo" || it.name.contains("NebulaTV Demo", true) }
                .distinctBy { it.id }

            val hasDbCatalog = catalogDb.hasCatalog()
            if (hasDbCatalog) {
                // Red de seguridad: si el manifiesto se perdió pero Room tiene
                // filas, se crea una lista visible en vez de mostrar 0.
                val known = skeletons.map { it.id }.toSet()
                val missing = catalogDb.playlistIds() - known
                if (missing.isNotEmpty()) {
                    skeletons = skeletons + missing.map {
                        Playlist(id = it, name = "Lista guardada", enabled = true)
                    }
                    metadataNeedsSave = true
                    Log.i(TAG, "Room: recuperadas ${missing.size} listas sin metadatos")
                }
            }

            var migratedFromJson = false
            var hadLegacyBlocks = false
            if (!hasDbCatalog) {
                // Migración única desde instalaciones antiguas. El catálogo va a
                // generaciones; después los JSON gigantes se eliminan.
                migratedFromJson = true
                val raw = ids.mapNotNull { id ->
                    val meta = store.load("plmeta_$id", null as Playlist?)
                    val data = store.load("pldata_$id", null as PlaylistData?)
                    val legacy = store.load("pl_$id", null as Playlist?)
                    val base = meta ?: legacy
                    base?.copy(
                        channels = data?.channels ?: legacy?.channels.orEmpty(),
                        movies = data?.movies ?: legacy?.movies.orEmpty(),
                        series = data?.series ?: legacy?.series.orEmpty(),
                        categories = data?.categories ?: legacy?.categories.orEmpty(),
                    )
                }.ifEmpty { legacyAll }
                hadLegacyBlocks = raw.any { p -> p.blockedBlocks.any { it.startsWith("PAÍS|") || it.startsWith("GÉNERO|") } }
                val cleaned = raw.filterNot { it.id == "nebula-demo" || it.name.contains("NebulaTV Demo", true) }
                    .map { migrateBlocks(it) }
                    .distinctBy { it.id }
                if (cleaned.isNotEmpty()) {
                    _cacheStatus.value = "Migrando catálogo guardado a Room…"
                    cleaned.forEach { catalogDb.saveImportedPlaylist(it) }
                    Log.i(TAG, "Room: catálogo migrado (${cleaned.size} listas)")
                }
                skeletons = cleaned.map {
                    it.copy(channels = emptyList(), movies = emptyList(), series = emptyList(), categories = emptyList())
                }.ifEmpty { skeletons }
            } else {
                Log.i(TAG, "Room: catálogo disponible; se pagina bajo demanda")
                _cacheStatus.value = "Room: catálogo disponible"
            }

            var active = store.load("active_lists", emptyList<String>()).filterNot { it == "nebula-demo" }
            active = active.filter { id -> skeletons.any { it.id == id } }
            if (active.isEmpty()) active = skeletons.filter { it.enabled }.map { it.id }
            _profiles.value = store.load("profiles", DefaultProfiles).ifEmpty { DefaultProfiles }
            _progress.value = store.load("progress", emptyList<PlaybackProgress>())
            _recordings.value = store.load("recordings", emptyList<Recording>())
            _activeIds.value = active
            _playlists.value = skeletons
            _ready.value = true
            loaded = true
            _building.value = false
            if (metadataNeedsSave || hadLegacyBlocks || (migratedFromJson && skeletons.isNotEmpty())) {
                persistPlaylists(dataChanged = false)
            }

            // Precalienta solo los canales que la interfaz necesita al arrancar
            // (último canal y favoritos): nunca toda la lista.
            val warm = LinkedHashSet<String>()
            settings.lastChannelId.takeIf { it.isNotBlank() }?.let { warm += it }
            currentProfile().favorites.take(120).forEach { warm += it }
            runCatching {
                active.forEach { id ->
                    catalogDb.activeByKeys(listOf(id), warm.toList()).forEach { row ->
                        catalogDb.itemOf(row)?.let { if (it is Channel) cacheChannel(it) }
                    }
                }
            }

            val counts = runCatching { catalogDb.counts() }.getOrDefault(CatalogCounts(0, 0, 0))
            // Estado transitorio limpio: el banner inferior no debe quedar pegado.
            _cacheStatus.value = ""
            Log.i(TAG, "Catálogo en Room: ${counts.live} TV, ${counts.movies} películas, ${counts.series} series")

            // El EPG se lee después y su tamaño no bloquea la primera pantalla.
            val dbEpg = runCatching { catalogDb.loadEpg() }.getOrDefault(emptyMap())
            _programs.value = dbEpg.ifEmpty {
                store.load("epg_cache", emptyMap<String, List<Program>>()).also { legacy ->
                    if (legacy.isNotEmpty()) scope.launch { runCatching { catalogDb.saveEpg(legacy) } }
                }
            }
            scope.launch { purgeLegacyCatalogFiles() }
        }
    }

    private suspend fun purgeLegacyCatalogFiles() = withContext(Dispatchers.IO) {
        var deleted = 0
        context.filesDir.listFiles().orEmpty().forEach { file ->
            val name = file.name
            if (name.startsWith("pldata_") || name == "playlists.json" ||
                (name.startsWith("pl_") && (name.endsWith(".json") || name.endsWith(".json.bak")))
            ) {
                if (runCatching { file.delete() }.getOrDefault(false)) deleted++
            }
        }
        if (deleted > 0) Log.i(TAG, "Room: caché JSON antigua eliminada ($deleted archivos)")
    }

    suspend fun flush() {
        val target = persistVersion
        var waited = 0L
        while (persistedVersion < target && waited < 8_000L) {
            delay(50)
            waited += 50
        }
        runCatching { kotlinx.coroutines.withTimeoutOrNull(3_000L) { epgSaveJob?.join() } }
    }

    fun notify(text: String) { _message.value = text }

    fun setCacheStatus(text: String) { _cacheStatus.value = text }

    /** Se llama cuando cambia lo que puede verse (bloqueos, listas activas o borradas). */
    var onVisibilityChanged: (() -> Unit)? = null

    fun catalogChanged() {
        _catalogVersion.value = _catalogVersion.value + 1
        scope.launch { runCatching { quickCards.persist(_catalogVersion.value.toLong()) } }
    }

    fun markUpdated(playlistId: String, timestamp: Long) {
        _playlists.update { list ->
            list.map {
                if (it.id == playlistId) it.copy(lastUpdated = timestamp, dataVersion = 2) else it
            }
        }
        persistPlaylists(dataChanged = false)
        catalogChanged()
    }

    // ------------------------------------------------------------------
    // Generaciones (motor V2)
    // ------------------------------------------------------------------

    suspend fun beginGeneration(playlistId: String, contentType: String) =
        catalogDb.beginGeneration(playlistId, contentType)

    fun rowFor(
        playlistId: String,
        generationId: String,
        type: String,
        item: Any,
        sourceOrder: Int = 0,
        addedAt: Long = System.currentTimeMillis(),
    ) = catalogDb.rowFor(playlistId, generationId, type, item, System.currentTimeMillis(), sourceOrder, addedAt)

    suspend fun packagesForPlaylist(playlistId: String) =
        withContext(Dispatchers.IO) { catalogDb.packagesForPlaylist(playlistId) }

    suspend fun hasCatalog(playlistId: String): Boolean {
        val counts = runCatching { catalogDb.countsFor(playlistId) }.getOrDefault(CatalogCounts(0, 0, 0))
        return counts.live + counts.movies + counts.series > 0
    }

    /** Conteo real por lista leyendo Room (no depende de la UI ni de listas en memoria). */
    suspend fun countsForList(playlistId: String): CatalogCounts {
        val id = playlistId.trim()
        if (id.isBlank()) return CatalogCounts(0, 0, 0)
        return runCatching { catalogDb.countsFor(id) }.getOrDefault(CatalogCounts(0, 0, 0))
    }

    fun activePlaylists(): List<Playlist> {
        val ids = _activeIds.value.toSet()
        val enabled = _playlists.value.filter { it.enabled }
        val selected = enabled.filter { ids.isEmpty() || it.id in ids }
        return selected.ifEmpty { enabled }
    }

    fun activeCatalogIds(): List<String> = activePlaylists().map { it.id }

    private fun blockedLive(): Set<String> =
        activePlaylists().flatMap { p -> p.blockedBlocks.filter { it.startsWith("TV|") } }.toSet()

    /**
     * Bloques bloqueados (Editor de categorías) de UNA lista. Antes se unían los de todas
     * las listas activas y un bloqueo en una lista ocultaba el mismo nombre en las demás.
     */
    private fun blockedVodFor(series: Boolean, playlistId: String): Set<String> {
        val prefix = if (series) "SER|" else "PEL|"
        val lists = if (playlistId.isBlank()) activePlaylists() else _playlists.value.filter { it.id == playlistId }
        return lists.flatMap { p -> p.blockedBlocks.filter { it.startsWith(prefix) } }.toSet()
    }

    /** Unión de la preferencia nueva con la antigua para no perder la selección existente. */
    private fun hiddenLive(): Set<String> = settings.hiddenLiveGroups + settings.hiddenGroups

    private fun hiddenVod(series: Boolean): Set<String> =
        if (series) settings.hiddenSeriesGroups else settings.hiddenMovieGroups

    private fun isHidden(raw: String, hidden: Set<String>, playlistId: String = ""): Boolean =
        GroupFilter.isHidden(raw, hidden, playlistId)

    private fun liveGroupVisible(raw: String, playlistId: String = ""): Boolean {
        val hidden = hiddenLive()
        val display = CountryResolver.cleanGroup(raw).ifBlank { "General" }
        // Se respeta lo oculto tanto por nombre original como por nombre visible
        // (el gestor y la barra lateral muestran variantes distintas del mismo grupo).
        if (isHidden(raw, hidden, playlistId) || isHidden(display, hidden, playlistId)) return false
        if ("TV|$raw" in blockedLive()) return false
        if ("TV|$display" in blockedLive()) return false
        // Una categoría que solo es un país no es un paquete de canales.
        return !CountryMapper.isCountryOnly(display)
    }

    /**
     * Regla única de visibilidad de un bloque de Películas/Series: (categoría original, lista) -> visible.
     * Tiene en cuenta lo bloqueado en el Editor de categorías de ESA lista y lo oculto en
     * Gestionar grupos (global o «lista::grupo»). El cálculo de bloqueos se guarda por lista.
     */
    private fun vodVisibility(series: Boolean): (String, String) -> Boolean {
        val hidden = hiddenVod(series)
        val prefix = if (series) "SER|" else "PEL|"
        val blockedCache = HashMap<String, Set<String>>()
        return { raw, playlistId ->
            val blocked = blockedCache.getOrPut(playlistId) { blockedVodFor(series, playlistId) }
            val name = raw.ifBlank { "General" }
            val group = raw.ifBlank { "Sin grupo" }
            val hide = ("$prefix$name" in blocked) ||
                isHidden(raw, hidden, playlistId) ||
                isHidden(name, hidden, playlistId) ||
                isHidden(group, hidden, playlistId)
            !hide
        }
    }

    /**
     * Categorías originales VISIBLES de una lista. [requested] = las pedidas por la pantalla
     * (se filtran); null = todas las de la lista, y entonces devuelve null si no hay nada
     * oculto ni bloqueado (sin restricción) o la lista de las visibles. Nunca devuelve el
     * catálogo entero cuando hay reglas: antes «null» dejaba pasar lo oculto y lo bloqueado.
     */
    private suspend fun visibleVodRaw(
        playlistId: String,
        series: Boolean,
        requested: List<String>?,
        visible: (String, String) -> Boolean,
    ): List<String>? {
        if (requested != null) return requested.filter { visible(it, playlistId) }.distinct()
        val hasRules = hiddenVod(series).isNotEmpty() || blockedVodFor(series, playlistId).isNotEmpty()
        if (!hasRules) return null
        val type = if (series) "series" else "movie"
        return catalogDb.categoriesFor(listOf(playlistId), type)
            .map { it.categoryName }
            .filter { visible(it, playlistId) }
            .distinct()
    }

    private fun displayVodCategory(raw: String): String {
        val clean = CountryResolver.cleanGroup(raw).ifBlank { "General" }
        return if (CountryMapper.isCountryOnly(clean)) "General" else clean
    }

    // ------------------------------------------------------------------
    // Consultas paginadas: TV en vivo
    // ------------------------------------------------------------------

    /** Grupos de TV ya normalizados, con sus categorías originales para paginar. */
    suspend fun liveGroups(): List<ChannelGroup> {
        val key = "live:all:${hiddenLiveKey()}"
        @Suppress("UNCHECKED_CAST")
        (navCacheGet(key) as? List<ChannelGroup>)?.let { return it }
        val result = computeLiveGroups()
        navCachePut(key, result)
        return result
    }

    private suspend fun computeLiveGroups(): List<ChannelGroup> = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty()) return@withContext emptyList()
        val raw = runCatching { catalogDb.activeGroups(ids) }.getOrDefault(emptyList())
        val merged = LinkedHashMap<String, Pair<MutableList<String>, Int>>()
        raw.forEach { row ->
            val group = row.groupName.ifBlank { "Sin grupo" }
            if (!liveGroupVisible(group)) return@forEach
            val display = CountryResolver.cleanGroup(group).ifBlank { "General" }
            val current = merged[display]
            if (current == null) {
                merged[display] = mutableListOf(group) to row.count
            } else {
                if (group !in current.first) current.first += group
                merged[display] = current.first to (current.second + row.count)
            }
        }
        merged.map { (name, value) ->
            ChannelGroup(name = name, rawGroups = value.first.toList(), country = "", count = value.second)
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    /** Listas activas visibles para separar secciones (I). */
    fun activePlaylistList(): List<Playlist> = activePlaylists()

    /** Grupos reales de UNA sola lista: evita mezclar servidores al mostrar secciones. */
    suspend fun liveGroupsForPlaylist(playlistId: String): List<ChannelGroup> {
        if (playlistId.isBlank()) return emptyList()
        val key = "live:$playlistId:${hiddenLiveKey()}"
        @Suppress("UNCHECKED_CAST")
        (navCacheGet(key) as? List<ChannelGroup>)?.let { return it }
        val result = computeLiveGroupsForPlaylist(playlistId)
        navCachePut(key, result)
        return result
    }

    private suspend fun computeLiveGroupsForPlaylist(playlistId: String): List<ChannelGroup> = withContext(Dispatchers.IO) {
        if (playlistId.isBlank()) return@withContext emptyList()
        val raw = runCatching { catalogDb.groupsForPlaylist(playlistId) }.getOrDefault(emptyList())
        val merged = LinkedHashMap<String, Pair<MutableList<String>, Int>>()
        raw.forEach { row ->
            val group = row.groupName.ifBlank { "Sin grupo" }
            if (!liveGroupVisible(group, playlistId)) return@forEach
            val display = CountryResolver.cleanGroup(group).ifBlank { "General" }
            val current = merged[display]
            if (current == null) merged[display] = mutableListOf(group) to row.count
            else {
                if (group !in current.first) current.first += group
                merged[display] = current.first to (current.second + row.count)
            }
        }
        merged.map { (name, value) ->
            ChannelGroup(name = name, rawGroups = value.first.toList(), country = "", count = value.second)
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    suspend fun liveChannelsForPlaylist(playlistId: String, rawGroups: List<String>?, offset: Int, limit: Int): List<Channel> =
        withContext(Dispatchers.IO) {
            if (playlistId.isBlank() || limit <= 0) return@withContext emptyList()
            val groups = rawGroups?.filter { liveGroupVisible(it, playlistId) }?.distinct()
            if (groups != null && groups.isEmpty()) return@withContext emptyList()
            catalogDb.channelsPage(listOf(playlistId), groups, offset, limit).map { cacheChannel(it) }
        }

    suspend fun liveChannelCountForPlaylist(playlistId: String, rawGroups: List<String>?): Int =
        withContext(Dispatchers.IO) {
            if (playlistId.isBlank()) return@withContext 0
            val groups = rawGroups?.filter { liveGroupVisible(it) }?.distinct()
            if (groups != null && groups.isEmpty()) return@withContext 0
            catalogDb.channelCount(listOf(playlistId), groups)
        }

    suspend fun liveChannelIndexForPlaylist(playlistId: String, rawGroups: List<String>?, name: String, key: String): Int =
        withContext(Dispatchers.IO) {
            if (playlistId.isBlank()) return@withContext 0
            val groups = rawGroups?.filter { liveGroupVisible(it) }?.distinct()
            catalogDb.channelBefore(listOf(playlistId), groups, name, key)
        }

    /**
     * Página de canales. [rawGroups] debe venir de [liveGroups]; null significa
     * "todos los grupos visibles". Con bloqueos activos se traduce a una lista
     * explícita para que LIMIT/OFFSET siga siendo exacto.
     */
    suspend fun liveChannels(rawGroups: List<String>?, offset: Int, limit: Int): List<Channel> =
        withContext(Dispatchers.IO) {
            val ids = activeCatalogIds()
            if (ids.isEmpty() || limit <= 0) return@withContext emptyList()
            val groups = resolveLiveGroups(rawGroups)
            if (groups != null) {
                if (groups.isEmpty()) return@withContext emptyList()
                return@withContext catalogDb.channelsPage(ids, groups, offset, limit)
                    .map { cacheChannel(it) }
            }
            catalogDb.channelsPage(ids, null, offset, limit).map { cacheChannel(it) }
        }

    /** Posición real de un canal dentro de su grupo paginado, para restaurar la guía. */
    suspend fun liveChannelIndex(rawGroups: List<String>?, name: String, key: String): Int =
        withContext(Dispatchers.IO) {
            val ids = activeCatalogIds()
            if (ids.isEmpty()) return@withContext 0
            catalogDb.channelBefore(ids, resolveLiveGroups(rawGroups), name, key)
        }

    suspend fun liveChannelCount(rawGroups: List<String>?): Int = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty()) return@withContext 0
        val groups = resolveLiveGroups(rawGroups)
        if (groups != null && groups.isEmpty()) return@withContext 0
        catalogDb.channelCount(ids, groups)
    }

    private suspend fun resolveLiveGroups(requested: List<String>?): List<String>? {
        if (requested != null) {
            val allowed = requested.filter { liveGroupVisible(it) }
            return allowed.distinct()
        }
        val blocked = blockedLive()
        if (blocked.isEmpty() && hiddenLive().isEmpty()) return null
        val ids = activeCatalogIds()
        if (ids.isEmpty()) return emptyList()
        return catalogDb.activeGroups(ids).map { it.groupName.ifBlank { "Sin grupo" } }
            .distinct()
            .filter { liveGroupVisible(it) }
    }

    suspend fun previewChannels(limit: Int): List<Channel> = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty() || limit <= 0) return@withContext emptyList()
        val groups = resolveLiveGroups(null)
        if (groups != null && groups.isEmpty()) return@withContext emptyList()
        val head = catalogDb.previewLiveFiltered(ids, groups, limit)
        if (head.size < limit && groups != null) {
            // No hace falta completar: la vista previa solo necesita ejemplos.
        }
        head.map { cacheChannel(it) }
    }

    suspend fun liveGroupNames(): List<String> = liveGroups().map { it.name }

    /** Grupos reales con recuento para el gestor de TV (agregado SQL, sin cargar el catálogo). */
    suspend fun liveGroupEntries(): List<GroupEntry> = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty()) return@withContext emptyList()
        GroupFilter.merge(catalogDb.activeGroups(ids).map { it.groupName to it.count })
    }

    /** Grupos de TV de UNA lista (gestor de grupos independiente por lista). */
    suspend fun liveGroupEntriesForPlaylist(playlistId: String): List<GroupEntry> = withContext(Dispatchers.IO) {
        if (playlistId.isBlank()) return@withContext emptyList()
        GroupFilter.merge(catalogDb.groupsForPlaylist(playlistId).map { it.groupName to it.count })
    }

    /** Grupos de películas o series de UNA lista. */
    suspend fun vodGroupEntriesForPlaylist(playlistId: String, series: Boolean): List<GroupEntry> = withContext(Dispatchers.IO) {
        if (playlistId.isBlank()) return@withContext emptyList()
        val type = if (series) "series" else "movie"
        GroupFilter.merge(catalogDb.categoriesForPlaylist(playlistId, type).map { it.categoryName to it.count })
    }

    /** Grupos reales de películas o series para su gestor independiente. */
    suspend fun vodGroupEntries(series: Boolean): List<GroupEntry> = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty()) return@withContext emptyList()
        val type = if (series) "series" else "movie"
        GroupFilter.merge(catalogDb.categoryCounts(ids, type, "").map { it.categoryName to it.count })
    }

    suspend fun vodCountries(series: Boolean, playlistId: String = ""): List<CatalogCountry> {
        val key = "countries:$series:$playlistId:${hiddenVodKey(series)}"
        @Suppress("UNCHECKED_CAST")
        (navCacheGet(key) as? List<CatalogCountry>)?.let { return it }
        val result = computeVodCountries(series, playlistId)
        navCachePut(key, result)
        return result
    }

    private suspend fun computeVodCountries(series: Boolean, playlistId: String): List<CatalogCountry> = withContext(Dispatchers.IO) {
        val ids = playlistId.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: activeCatalogIds()
        if (ids.isEmpty()) return@withContext emptyList()
        val type = if (series) "series" else "movie"
        val visible = vodVisibility(series)
        val rows = ids.flatMap { pid ->
            runCatching { catalogDb.categoryCounts(listOf(pid), type, "") }.getOrDefault(emptyList())
                .filter { visible(it.categoryName, pid) }
        }
        val merged = LinkedHashMap<String, Int>()
        rows.forEach { row ->
            val country = row.countryName.ifBlank { CountryResolver.OTHER }
            merged[country] = (merged[country] ?: 0) + row.count
        }
        val other = CountryResolver.OTHER
        merged.map { CatalogCountry(it.key, it.value) }
            .sortedWith(compareBy({ it.name == other }, { it.name != "España" }, { it.name.lowercase() }))
    }

    suspend fun vodCategories(series: Boolean, country: String, playlistId: String = ""): List<VodCategory> {
        val key = "categories:$series:$country:$playlistId:${hiddenVodKey(series)}"
        @Suppress("UNCHECKED_CAST")
        (navCacheGet(key) as? List<VodCategory>)?.let { return it }
        val result = computeVodCategories(series, country, playlistId)
        navCachePut(key, result)
        return result
    }

    private suspend fun computeVodCategories(series: Boolean, country: String, playlistId: String): List<VodCategory> =
        withContext(Dispatchers.IO) {
            val ids = playlistId.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: activeCatalogIds()
            if (ids.isEmpty()) return@withContext emptyList()
            val type = if (series) "series" else "movie"
            val visible = vodVisibility(series)
            val rows = ids.flatMap { pid ->
                runCatching { catalogDb.categoryCounts(listOf(pid), type, country) }.getOrDefault(emptyList())
                    .filter { visible(it.categoryName, pid) }
            }
            val merged = LinkedHashMap<String, Pair<MutableList<String>, Int>>()
            rows.forEach { row ->
                val display = displayVodCategory(row.categoryName)
                val current = merged[display]
                if (current == null) {
                    merged[display] = mutableListOf(row.categoryName) to row.count
                } else {
                    if (row.categoryName !in current.first) current.first += row.categoryName
                    merged[display] = current.first to (current.second + row.count)
                }
            }
            merged.map { (name, value) ->
                VodCategory(name = name, rawCategories = value.first.toList(), country = country, count = value.second)
            }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        }

    suspend fun vodPage(
        series: Boolean,
        country: String,
        rawCategories: List<String>?,
        offset: Int,
        limit: Int,
        sort: String = "LIST",
        playlistId: String = "",
    ): List<VodItem> = withContext(Dispatchers.IO) {
        val ids = playlistId.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: activeCatalogIds()
        if (ids.isEmpty() || limit <= 0) return@withContext emptyList()
        val type = if (series) "series" else "movie"
        val order = normalizeVodSort(sort)
        val visible = vodVisibility(series)
        if (ids.size == 1) {
            val categories = visibleVodRaw(ids[0], series, rawCategories, visible)
            if (categories != null && categories.isEmpty()) return@withContext emptyList()
            return@withContext catalogDb.vodPage(ids, type, country, categories, offset, limit, order)
        }
        // Varias listas sin sección: se concatenan lista a lista, cada una con SUS reglas.
        val out = ArrayList<VodItem>()
        var skip = offset
        var remaining = limit
        for (pid in ids) {
            if (remaining <= 0) break
            val categories = visibleVodRaw(pid, series, rawCategories, visible)
            if (categories != null && categories.isEmpty()) continue
            val count = catalogDb.vodCount(listOf(pid), type, country, categories)
            if (skip >= count) { skip -= count; continue }
            val page = catalogDb.vodPage(listOf(pid), type, country, categories, skip, remaining, order)
            out += page
            remaining -= page.size
            skip = 0
        }
        out
    }

    /** Orden VOD permitido; cualquier valor desconocido cae en «orden de lista». */
    fun normalizeVodSort(sort: String): String = CatalogSortSql.normalize(sort)

    fun vodSort(): String = normalizeVodSort(currentProfile().vodSort)

    fun setVodSort(sort: String) {
        val normalized = normalizeVodSort(sort)
        val profile = currentProfile()
        if (profile.vodSort != normalized) updateProfile(profile.copy(vodSort = normalized))
    }

    suspend fun vodCount(
        series: Boolean,
        country: String,
        rawCategories: List<String>?,
        playlistId: String = "",
    ): Int = withContext(Dispatchers.IO) {
        val ids = playlistId.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: activeCatalogIds()
        if (ids.isEmpty()) return@withContext 0
        val type = if (series) "series" else "movie"
        val visible = vodVisibility(series)
        var total = 0
        for (pid in ids) {
            val categories = visibleVodRaw(pid, series, rawCategories, visible)
            if (categories != null && categories.isEmpty()) continue
            total += catalogDb.vodCount(listOf(pid), type, country, categories)
        }
        total
    }

    suspend fun previewVod(series: Boolean, limit: Int): List<VodItem> = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty() || limit <= 0) return@withContext emptyList()
        val type = if (series) "series" else "movie"
        val visible = vodVisibility(series)
        val out = ArrayList<VodItem>()
        for (pid in ids) {
            if (out.size >= limit) break
            val categories = visibleVodRaw(pid, series, null, visible)
            if (categories == null) {
                out += catalogDb.previewVod(listOf(pid), type, limit - out.size)
            } else if (categories.isNotEmpty()) {
                out += catalogDb.vodPage(listOf(pid), type, "", categories, 0, limit - out.size)
            }
        }
        out
    }

    suspend fun vodById(id: String): VodItem? = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty()) return@withContext null
        catalogDb.activeByKey(ids, id)?.let { row -> catalogDb.itemOf(row) as? VodItem }
    }

    // ------------------------------------------------------------------
    // Búsqueda, favoritos y elementos concretos
    // ------------------------------------------------------------------

    suspend fun searchChannels(query: String, limit: Int = 80): List<Channel> = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty() || query.isBlank()) return@withContext emptyList()
        val groups = resolveLiveGroups(null)
        if (groups != null && groups.isEmpty()) return@withContext emptyList()
        catalogDb.searchLiveFiltered(ids, groups, query, limit).map { cacheChannel(it) }
    }

    suspend fun searchVod(query: String, genre: String, year: String, limit: Int = 80): List<VodItem> =
        withContext(Dispatchers.IO) {
            val ids = activeCatalogIds()
            if (ids.isEmpty() || query.isBlank()) return@withContext emptyList()
            val types = listOf("movie", "series")
            val visibleMovie = vodVisibility(false)
            val visibleSeries = vodVisibility(true)
            val out = ArrayList<VodItem>()
            for (pid in ids) {
                if (out.size >= limit) break
                catalogDb.searchVod(listOf(pid), types, query, genre, year, 0, limit * 2)
                    .filter { item -> (if (item.isSeries) visibleSeries else visibleMovie)(item.category, pid) }
                    .forEach { if (out.size < limit) out += it }
            }
            out
        }

    /** Búsqueda por nombre limitada a Películas o Series (y opcionalmente a una lista). */
    suspend fun searchVodInList(
        query: String,
        series: Boolean,
        playlistId: String = "",
        limit: Int = 120,
    ): List<VodItem> = withContext(Dispatchers.IO) {
        val ids = if (playlistId.isNotBlank()) listOf(playlistId) else activeCatalogIds()
        if (ids.isEmpty() || query.isBlank()) return@withContext emptyList()
        val types = listOf(if (series) "series" else "movie")
        val visible = vodVisibility(series)
        val out = ArrayList<VodItem>()
        for (pid in ids) {
            if (out.size >= limit) break
            catalogDb.searchVod(listOf(pid), types, query.trim(), "", "", 0, limit * 2)
                .filter { visible(it.category, pid) }
                .forEach { if (out.size < limit) out += it }
        }
        out
    }

    suspend fun genres(): List<String> = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty()) emptyList()
        else catalogDb.genres(ids, listOf("movie", "series"), 24)
    }

    suspend fun years(): List<String> = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty()) emptyList()
        else catalogDb.years(ids, listOf("movie", "series"), 24)
    }

    /** Devuelve los elementos existentes (canal o VOD) en el orden pedido. */
    suspend fun itemsByIds(ids: List<String>, hideBlocked: Boolean = false): Map<String, Any> = withContext(Dispatchers.IO) {
        val playlistIds = activeCatalogIds()
        if (playlistIds.isEmpty() || ids.isEmpty()) return@withContext emptyMap()
        val found = LinkedHashMap<String, Any>()
        // hideBlocked: las películas/series de bloques ocultados o bloqueados no salen (Cine).
        val visibleMovie = if (hideBlocked) vodVisibility(false) else null
        val visibleSeries = if (hideBlocked) vodVisibility(true) else null
        ids.distinct().chunked(KEY_CHUNK).forEach { chunk ->
            catalogDb.activeByKeys(playlistIds, chunk).forEach { row ->
                when (val item = catalogDb.itemOf(row)) {
                    is Channel -> found[row.itemKey] = cacheChannel(item)
                    is VodItem -> {
                        val rule = if (item.isSeries) visibleSeries else visibleMovie
                        if (rule == null || rule(item.category, row.playlistId)) found[row.itemKey] = item
                    }
                }
            }
        }
        ids.mapNotNull { id -> found[id]?.let { id to it } }.toMap(LinkedHashMap())
    }

    suspend fun channelById(id: String): Channel? = withContext(Dispatchers.IO) {
        channelMeta[id]?.let { return@withContext it }
        val ids = activeCatalogIds()
        if (ids.isEmpty()) return@withContext null
        catalogDb.activeByKey(ids, id)?.let { row ->
            (catalogDb.itemOf(row) as? Channel)?.let { cacheChannel(it) }
        }
    }

    /** Vecino para zapping circular, sin cargar la lista completa. */
    suspend fun zap(channelId: String, delta: Int): Channel? = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty() || delta == 0) return@withContext null
        val groups = resolveLiveGroups(null)
        if (groups != null && groups.isEmpty()) return@withContext null
        val current = catalogDb.activeByKey(ids, channelId) ?: return@withContext null
        val before = catalogDb.channelBefore(ids, groups, current.name, current.itemKey)
        val total = catalogDb.channelCount(ids, groups)
        if (total <= 0) return@withContext null
        val target = Math.floorMod(before + delta, total)
        catalogDb.channelAt(ids, groups, target)?.let(::cacheChannel)
    }

    suspend fun channelWindow(channelId: String, radius: Int): List<Channel> = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty() || radius <= 0) return@withContext emptyList()
        val groups = resolveLiveGroups(null)
        if (groups != null && groups.isEmpty()) return@withContext emptyList()
        val current = catalogDb.activeByKey(ids, channelId) ?: return@withContext emptyList()
        val before = catalogDb.channelBefore(ids, groups, current.name, current.itemKey)
        val total = catalogDb.channelCount(ids, groups)
        if (total <= 0) return@withContext emptyList()
        val start = (before - radius).coerceAtLeast(0)
        val end = (before + radius).coerceAtMost(total - 1)
        (start..end).mapNotNull { offset ->
            catalogDb.channelAt(ids, groups, offset)?.let(::cacheChannel)
        }
    }

    suspend fun channelAndPlaylist(channelId: String): Pair<Playlist, Channel>? = withContext(Dispatchers.IO) {
        val channel = channelById(channelId) ?: return@withContext null
        val ids = activeCatalogIds()
        val row = if (ids.isEmpty()) null else catalogDb.activeByKey(ids, channelId)
        val playlist = row?.let { r -> _playlists.value.firstOrNull { it.id == r.playlistId } } ?: return@withContext null
        playlist to channel
    }

    /** Claves EPG ligeras (sin cargar payloads) para actualizar solo lo necesario. */
    suspend fun epgWanted(): Pair<Set<String>, Set<String>> = withContext(Dispatchers.IO) {
        val ids = activeCatalogIds()
        if (ids.isEmpty()) return@withContext emptySet<String>() to emptySet<String>()
        val (idsSet, namesSet) = catalogDb.epgWanted(ids)
        idsSet to namesSet
    }

    // ------------------------------------------------------------------
    // Ajustes / perfiles / progreso
    // ------------------------------------------------------------------

    fun currentProfile(): Profile = _profiles.value.firstOrNull { it.id == settings.activeProfileId }
        ?: _profiles.value.firstOrNull() ?: DefaultProfiles.first()

    fun isFavorite(id: String): Boolean = id in currentProfile().favorites

    fun toggleFavorite(id: String) {
        val profile = currentProfile()
        val next = if (id in profile.favorites) profile.favorites - id else profile.favorites + id
        updateProfile(profile.copy(favorites = next))
        invalidateQuickCards(profile.id)
    }

    /**
     * Se llama cuando la reproducción arranca de verdad (no al pulsar Play).
     * Guarda solo el id estable en el historial del perfil y del tipo correcto.
     */
    fun recordPlayed(type: String, id: String) {
        if (id.isBlank()) return
        val profile = currentProfile()
        val next = when (type.lowercase()) {
            "live" -> profile.copy(recentChannels = RecentHistory.merge(profile.recentChannels, id))
            "series" -> profile.copy(recentSeries = RecentHistory.merge(profile.recentSeries, id))
            "movie" -> profile.copy(recentMovies = RecentHistory.merge(profile.recentMovies, id))
            else -> return
        }
        if (next != profile) {
            updateProfile(next)
            invalidateQuickCards(profile.id)
        }
    }

    fun invalidateQuickCards(profileId: String? = null) {
        val p = profileId ?: currentProfile().id
        quickCards.invalidatePrefix("$p|")
        scope.launch { runCatching { quickCards.persist(_catalogVersion.value.toLong()) } }
    }

    fun quickKey(profileId: String, kind: String, special: String): String = "$profileId|$kind|$special"

    fun cachedQuickCards(profileId: String, kind: String, special: String): List<QuickCard> =
        quickCards.get(quickKey(profileId, kind, special))

    suspend fun resolveQuickVod(ids: List<String>, series: Boolean, profileId: String, special: String): List<VodItem> = withContext(Dispatchers.IO) {
        val found = itemsByIds(ids, hideBlocked = true)
        val items = ids.mapNotNull { found[it] as? VodItem }.filter { it.isSeries == series }
        val key = quickKey(profileId, if (series) "series" else "movie", special)
        quickCards.put(key, items.map { QuickCardCache.vod(it) })
        runCatching { quickCards.persist(_catalogVersion.value.toLong()) }
        items
    }

    suspend fun resolveQuickChannels(
        ids: List<String>,
        profileId: String,
        special: String,
        hints: List<Channel> = emptyList(),
    ): List<Channel> = withContext(Dispatchers.IO) {
        val found = itemsByIds(ids, hideBlocked = false).toMutableMap()
        var remap: Map<String, String> = emptyMap()
        if (special == "FAV_LIST") {
            val missing = ids.filter { found[it] !is Channel }
            if (missing.isNotEmpty()) {
                remap = remapMissingFavoriteIds(missing, profileId, special, hints)
                if (remap.isNotEmpty()) {
                    val applied = applyFavoriteRemap(profileId, remap)
                    itemsByIds(remap.values.toList(), hideBlocked = false).forEach { (id, item) ->
                        found.putIfAbsent(id, item)
                    }
                    Log.d("FAV_DEBUG", "remap=${remap.size} missing=${missing.size} applied=$applied")
                }
            }
        }
        val effectiveIds = ids.map { remap[it] ?: it }.distinct()
        val items = effectiveIds.mapNotNull { found[it] as? Channel }
        val key = quickKey(profileId, "live", special)
        quickCards.put(key, items.map { QuickCardCache.channel(it) })
        runCatching { quickCards.persist(_catalogVersion.value.toLong()) }
        items
    }

    private fun normalizedFavoriteText(value: String): String = value.trim().lowercase(java.util.Locale.ROOT)

    /**
     * Si una lista se renovó y cambió la URL de un canal, su id Guardado deja de existir.
     * Se reasigna SOLO si el canal actual coincide de forma fiable (nombre + flujo/grupo/logo)
     * con la ficha antigua de la caché ligera o de la última foto de TV en vivo.
     */
    private suspend fun remapMissingFavoriteIds(
        missing: List<String>,
        profileId: String,
        special: String,
        hints: List<Channel>,
    ): Map<String, String> {
        val activeIds = activeCatalogIds()
        if (activeIds.isEmpty() || missing.isEmpty()) return emptyMap()
        val cached = quickCards.get(quickKey(profileId, "live", special))
        val hintById = LinkedHashMap<String, Channel>()
        hints.filter { it.id in missing }.forEach { hintById[it.id] = it }
        cached.filter { it.id in missing }.forEach { card ->
            val old = hintById[card.id]
            val merged = Channel(
                id = card.id,
                name = card.name.ifBlank { old?.name.orEmpty() },
                streamId = card.streamId.ifBlank { old?.streamId.orEmpty() },
                logo = card.logo.ifBlank { card.poster }.ifBlank { old?.logo.orEmpty() },
                group = card.group.ifBlank { old?.group.orEmpty() },
            )
            if (old == null || old.streamId.isBlank() || merged.streamId.isNotBlank()) hintById[card.id] = merged
        }
        if (hintById.isEmpty()) return emptyMap()
        val used = HashSet<String>()
        val remap = LinkedHashMap<String, String>()
        missing.distinct().forEach { oldId ->
            val hint = hintById[oldId] ?: return@forEach
            val name = hint.name.trim()
            if (name.isBlank()) return@forEach
            val candidates = catalogDb.liveByName(activeIds, name)
                .filter {
                    it.id != oldId && it.id !in used &&
                        normalizedFavoriteText(it.name) == normalizedFavoriteText(name)
                }
            if (candidates.isEmpty()) return@forEach
            val scored = candidates.map { ch ->
                var score = 0
                if (hint.streamId.isNotBlank() && ch.streamId == hint.streamId) score += 8
                if (hint.group.isNotBlank() && normalizedFavoriteText(ch.group) == normalizedFavoriteText(hint.group)) score += 4
                val hintLogo = hint.logo.trim()
                if (hintLogo.isNotBlank() && ch.logo.trim() == hintLogo) score += 2
                ch to score
            }
            val bestScore = scored.maxOf { it.second }
            val picked = when {
                bestScore > 0 -> scored.filter { it.second == bestScore }.singleOrNull()?.first
                candidates.size == 1 -> candidates.first()
                else -> null
            }
            if (picked != null) {
                remap[oldId] = picked.id
                used += picked.id
            }
        }
        return remap
    }

    private fun applyFavoriteRemap(profileId: String, remap: Map<String, String>): Boolean {
        if (remap.isEmpty()) return false
        val profile = _profiles.value.firstOrNull { it.id == profileId } ?: return false
        val next = profile.favorites.map { remap[it] ?: it }.distinct()
        if (next == profile.favorites) return false
        updateProfile(profile.copy(favorites = next))
        return true
    }

    fun recentIds(type: String): List<String> {
        val profile = currentProfile()
        return when (type.lowercase()) {
            "live" -> profile.recentChannels
            "series" -> profile.recentSeries
            "movie" -> profile.recentMovies
            else -> emptyList()
        }
    }

    fun reorderFavorite(id: String, direction: Int) {
        val profile = currentProfile()
        val list = profile.favorites.toMutableList()
        val index = list.indexOf(id)
        val target = index + direction
        if (index in list.indices && target in list.indices) {
            list[index] = list[target].also { list[target] = list[index] }
            updateProfile(profile.copy(favorites = list))
        }
    }

    fun addPlaylist(playlist: Playlist) {
        _playlists.update { it + playlist }
        _activeIds.update { it + playlist.id }
        if (playlist.channels.isNotEmpty() || playlist.movies.isNotEmpty() || playlist.series.isNotEmpty()) {
            scope.launch {
                runCatching { catalogDb.saveImportedPlaylist(playlist) }
                catalogChanged()
            }
        }
        persistPlaylists(dataChanged = false)
    }

    /** Cambia solo los ajustes de la lista. NO reescribe el catálogo de Room. */
    fun updatePlaylist(playlist: Playlist) {
        if (_playlists.value.firstOrNull { it.id == playlist.id }?.enabled != playlist.enabled) onVisibilityChanged?.invoke()
        _playlists.update { list -> list.map { if (it.id == playlist.id) playlist.copy(channels = emptyList(), movies = emptyList(), series = emptyList(), categories = emptyList()) else it } }
        persistPlaylists(dataChanged = false)
    }

    fun setPlaylistEpgUrl(id: String, url: String) {
        if (url.isBlank()) return
        _playlists.update { list ->
            list.map { if (it.id == id && it.epgUrl.isBlank()) it.copy(epgUrl = url) else it }
        }
        persistPlaylists(dataChanged = false)
    }

    fun togglePlaylistBlock(playlistId: String, block: String) {
        onVisibilityChanged?.invoke()
        _playlists.update { list ->
            list.map { p ->
                if (p.id != playlistId) p
                else {
                    val next = if (block in p.blockedBlocks) p.blockedBlocks - block else p.blockedBlocks + block
                    p.copy(blockedBlocks = next)
                }
            }
        }
        persistPlaylists(dataChanged = false)
        catalogChanged()
    }

    fun setPlaylistBlocks(playlistId: String, keys: Collection<String>, blocked: Boolean) {
        onVisibilityChanged?.invoke()
        val keySet = keys.toSet()
        _playlists.update { list ->
            list.map { p ->
                if (p.id != playlistId) p
                else {
                    val next = LinkedHashSet(p.blockedBlocks)
                    if (blocked) next.addAll(keySet) else next.removeAll(keySet)
                    p.copy(blockedBlocks = next.toList())
                }
            }
        }
        persistPlaylists(dataChanged = false)
        catalogChanged()
    }

    /** Convierte los bloqueos antiguos (PAÍS| / GÉNERO|) a bloqueos por paquete (TV| / PEL| / SER|). */
    private fun migrateBlocks(p: Playlist): Playlist {
        val legacy = p.blockedBlocks.filter { it.startsWith("PAÍS|") || it.startsWith("GÉNERO|") }
        if (legacy.isEmpty()) return p
        val add = LinkedHashSet<String>()
        legacy.forEach { key ->
            val value = key.substringAfter('|')
            if (key.startsWith("PAÍS|")) {
                p.channels.filter { it.country.ifBlank { CountryResolver.OTHER } == value }.forEach { add += tvKey(it) }
                p.movies.filter { it.country.ifBlank { CountryResolver.OTHER } == value }.forEach { add += movieKey(it) }
                p.series.filter { it.country.ifBlank { CountryResolver.OTHER } == value }.forEach { add += seriesKey(it) }
            } else {
                add += "TV|$value"; add += "PEL|$value"; add += "SER|$value"
            }
        }
        return p.copy(blockedBlocks = (p.blockedBlocks - legacy.toSet() + add).distinct())
    }

    fun deletePlaylist(id: String) {
        onVisibilityChanged?.invoke()
        _playlists.update { it.filterNot { p -> p.id == id } }
        _activeIds.update { list -> list.filterNot { pid -> pid == id } }
        deletePlaylistFiles(id)
        scope.launch {
            runCatching { catalogDb.deletePlaylist(id) }
            catalogChanged()
        }
        persistPlaylists(dataChanged = false)
    }

    private fun deletePlaylistFiles(id: String) {
        listOf("plmeta_$id", "pldata_$id", "pl_$id").forEach { name ->
            listOf("json", "bak", "tmp").forEach { ext ->
                runCatching { java.io.File(context.filesDir, "$name.$ext").delete() }
            }
        }
    }

    fun duplicatePlaylist(id: String) {
        _playlists.value.firstOrNull { it.id == id }?.let { source ->
            val copy = source.copy(
                id = UUID.randomUUID().toString(),
                name = "${source.name} (copia)",
                channels = emptyList(),
                movies = emptyList(),
                series = emptyList(),
                categories = emptyList(),
            )
            _playlists.update { it + copy }
            _activeIds.update { it + copy.id }
            persistPlaylists(dataChanged = false)
            scope.launch {
                runCatching { catalogDb.copyCatalog(id, copy.id) }
                catalogChanged()
            }
        }
    }

    /** Guarda datos enriquecidos de una ficha (sinopsis, reparto…) sin recargar el catálogo. */
    fun updateVodMetadata(item: VodItem) {
        scope.launch {
            val ids = activeCatalogIds()
            val row = runCatching { catalogDb.activeByKey(ids, item.id) }.getOrNull() ?: return@launch
            runCatching { catalogDb.saveVod(row.playlistId, item, row.type) }
            catalogChanged()
        }
        persistPlaylists(dataChanged = false)
    }

    /**
     * Guarda el género hallado en segundo plano SIN avisar a la interfaz (no sube catalogVersion):
     * el listado no se recarga, no parpadea y conserva su posición.
     */
    fun saveVodGenreQuietly(item: VodItem) {
        scope.launch {
            val ids = activeCatalogIds()
            val row = runCatching { catalogDb.activeByKey(ids, item.id) }.getOrNull() ?: return@launch
            runCatching { catalogDb.saveVod(row.playlistId, item, row.type) }
        }
    }

    fun updateSeriesSeasons(vodId: String, seasons: List<Season>) {
        scope.launch {
            val ids = activeCatalogIds()
            val row = runCatching { catalogDb.activeByKey(ids, vodId) }.getOrNull() ?: return@launch
            val item = (catalogDb.itemOf(row) as? VodItem)?.copy(seasons = seasons) ?: return@launch
            runCatching { catalogDb.saveVod(row.playlistId, item, "series") }
            catalogChanged()
        }
        persistPlaylists(dataChanged = false)
    }

    fun toggleActive(id: String) {
        onVisibilityChanged?.invoke()
        _activeIds.update { if (id in it) it - id else it + id }
        persistPlaylists(dataChanged = false)
        catalogChanged()
    }

    /** Ajustes → Listas → Borrar lista guardada. Elimina el catálogo, no las credenciales. */
    suspend fun clearAllCatalog() {
        onVisibilityChanged?.invoke()
        catalogDb.clear()
        _playlists.update { list ->
            list.map { it.copy(lastUpdated = 0L) }
        }
        persistPlaylists(dataChanged = false)
        _cacheStatus.value = "Lista guardada borrada"
        notify("Lista guardada borrada. Pulsa Actualizar lista para volver a descargarla.")
        catalogChanged()
    }

    suspend fun clearCatalogFor(playlistId: String) {
        onVisibilityChanged?.invoke()
        catalogDb.deletePlaylist(playlistId)
        catalogChanged()
    }

    fun updateProfile(profile: Profile) {
        _profiles.update { list -> list.map { if (it.id == profile.id) profile else it } }
        scope.launch { store.save("profiles", _profiles.value) }
    }

    fun setActiveProfile(id: String) {
        settingsStore.update { it.copy(activeProfileId = id) }
        invalidateQuickCards(id)
    }

    fun saveProgress(key: String, positionMs: Long, durationMs: Long) {
        if (positionMs < 1000L) return
        _progress.update { list ->
            (list.filterNot { it.key == key } + PlaybackProgress(key, positionMs, durationMs, System.currentTimeMillis())).takeLast(400)
        }
        scope.launch { store.save("progress", _progress.value) }
    }

    fun progressFor(key: String): Long = _progress.value.firstOrNull { it.key == key }?.positionMs ?: 0L

    fun progressEntry(key: String): PlaybackProgress? = _progress.value.firstOrNull { it.key == key }

    fun clearProgress(key: String) {
        _progress.update { list -> list.filterNot { it.key == key } }
        scope.launch { store.save("progress", _progress.value) }
    }

    /** Al terminar de forma natural se borra el progreso: no se ofrece reanudar desde el final. */
    fun completeProgress(key: String) = clearProgress(key)

    fun addRecording(recording: Recording) {
        _recordings.update { list -> list.filterNot { it.id == recording.id } + recording }
        scope.launch { store.save("recordings", _recordings.value) }
    }

    fun updateRecording(recording: Recording) = addRecording(recording)

    fun deleteRecording(id: String) {
        _recordings.value.firstOrNull { it.id == id }?.takeIf { it.filePath.isNotBlank() }?.let { rec ->
            try { java.io.File(rec.filePath).delete() } catch (_: Exception) {}
        }
        _recordings.update { it.filterNot { rec -> rec.id == id } }
        scope.launch { store.save("recordings", _recordings.value) }
    }

    // ------------------------------------------------------------------
    // EPG
    // ------------------------------------------------------------------

    fun setEpg(programs: Map<String, List<Program>>) {
        _programs.value = programs
        epgSaveJob = scope.launch {
            runCatching { catalogDb.saveEpg(programs) }
            store.save("epg_cache", programs)
        }
    }

    fun clearEpg() {
        _programs.value = emptyMap()
        epgSaveJob = scope.launch {
            runCatching { catalogDb.clearEpg() }
            runCatching { java.io.File(context.filesDir, "epg_cache.json").delete() }
        }
    }

    fun programsFor(channelId: String): List<Program> {
        val all = _programs.value
        all[channelId]?.let { return shifted(it) }
        val channel = channelMeta[channelId]
        val keys = listOfNotNull(
            channel?.epgId,
            channel?.epgName,
            channel?.name,
        ).filter { it.isNotBlank() }
        keys.forEach { key ->
            all[key]?.let { return shifted(it) }
            all["name:${XmlTvParser.normalizeName(key)}"]?.let { return shifted(it) }
        }
        return emptyList()
    }

    fun shifted(list: List<Program>): List<Program> = GuideShift.apply(list, settings.timezoneOffsetMinutes)

    // ------------------------------------------------------------------
    // Exportación / importación (explícitas: aquí sí se materializa la lista)
    // ------------------------------------------------------------------

    suspend fun exportTo(uri: Uri): Boolean {
        return try {
            val full = _playlists.value.map { playlist ->
                val (channels, movies, series) = catalogDb.loadPlaylistCatalog(playlist.id)
                playlist.copy(
                    channels = channels,
                    movies = movies,
                    series = series,
                    categories = (channels.map { it.group } + movies.map { it.category } + series.map { it.category })
                        .filter { it.isNotBlank() }.distinct(),
                )
            }
            val stream = context.contentResolver.openOutputStream(uri) ?: return false
            stream.use {
                store.json.encodeToStream(
                    ExportBundle.serializer(),
                    ExportBundle(full, _profiles.value, _recordings.value),
                    it,
                )
            }
            true
        } catch (e: Exception) {
            notify("Error al exportar: ${e.message}")
            false
        }
    }

    suspend fun importFrom(uri: Uri): Boolean {
        return try {
            val stream = context.contentResolver.openInputStream(uri) ?: return false
            val bundle = stream.use { store.json.decodeFromStream(ExportBundle.serializer(), it) }
            val incomingIds = bundle.playlists.map { it.id }.toSet()
            _playlists.value.filter { it.id !in incomingIds }.forEach {
                deletePlaylistFiles(it.id)
                runCatching { catalogDb.deletePlaylist(it.id) }
            }
            _playlists.value = bundle.playlists.map {
                it.copy(channels = emptyList(), movies = emptyList(), series = emptyList(), categories = emptyList())
            }
            _profiles.value = bundle.profiles.ifEmpty { DefaultProfiles }
            _recordings.value = bundle.recordings
            _activeIds.value = bundle.playlists.filter { it.enabled }.map { it.id }
            persistPlaylists(dataChanged = true)
            bundle.playlists.forEach { playlist ->
                if (playlist.channels.isNotEmpty() || playlist.movies.isNotEmpty() || playlist.series.isNotEmpty()) {
                    runCatching { catalogDb.saveImportedPlaylist(playlist) }
                }
            }
            scope.launch {
                store.save("profiles", _profiles.value)
                store.save("recordings", _recordings.value)
                store.save("active_lists", _activeIds.value)
            }
            catalogChanged()
            notify("Importación completada: ${bundle.playlists.size} listas")
            true
        } catch (e: Exception) {
            notify("Error al importar: ${e.message}")
            false
        }
    }

    private fun persistPlaylists(dataChanged: Boolean = false) {
        val version = ++persistVersion
        scope.launch {
            persistMutex.withLock {
                if (version <= persistedVersion) return@withLock
                var ok = true
                try {
                    val snapshot = _playlists.value
                    val active = _activeIds.value
                    snapshot.forEach { playlist ->
                        val meta = playlist.copy(
                            channels = emptyList(),
                            movies = emptyList(),
                            series = emptyList(),
                            categories = emptyList(),
                        )
                        if (!store.save("plmeta_${playlist.id}", meta)) ok = false
                    }
                    val known = snapshot.map { it.id }.toSet()
                    context.filesDir.listFiles().orEmpty().forEach { file ->
                        val name = file.name
                        val delete = when {
                            name.startsWith("pldata_") -> true
                            name == "playlists.json" -> true
                            name.startsWith("pl_") && (name.endsWith(".json") || name.endsWith(".json.bak")) -> true
                            name.startsWith("plmeta_") -> {
                                val id = name.removePrefix("plmeta_").substringBefore('.')
                                id !in known
                            }
                            else -> false
                        }
                        if (delete) runCatching { file.delete() }
                    }
                    if (!store.save("playlists_manifest", snapshot.map { it.id })) ok = false
                    if (!store.save("active_lists", active)) ok = false
                } catch (_: Throwable) {
                    ok = false
                } finally {
                    persistedVersion = version
                }
            }
        }
    }

    @kotlinx.serialization.Serializable
    data class ExportBundle(
        val playlists: List<Playlist>,
        val profiles: List<Profile>,
        val recordings: List<Recording>,
    )
}