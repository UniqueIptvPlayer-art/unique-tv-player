package com.jyan.nebulatv.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.jyan.nebulatv.data.db.CatalogDbStore
import com.jyan.nebulatv.data.engine.CatalogProgress
import com.jyan.nebulatv.data.engine.CatalogSection
import com.jyan.nebulatv.data.engine.GenerationState
import com.jyan.nebulatv.data.model.AccountType
import com.jyan.nebulatv.data.model.Playlist
import com.jyan.nebulatv.data.model.Program
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap

/** Instantánea mínima para conservar el progreso entre reinicios (no contiene credenciales). */
@Serializable
private data class PersistedProgress(
    val playlistId: String = "",
    val playlistName: String = "",
    val connectionType: String = "",
    val section: String = "CONNECTING",
    val state: String = "FAILED",
    val received: Long = 0L,
    val saved: Long = 0L,
    val batches: Int = 0,
    val startedAt: Long = 0L,
    val updatedAt: Long = 0L,
    val finishedAt: Long = 0L,
    val bytesRead: Long = 0L,
    val totalBytes: Long = -1L,
    val error: String = "",
    val validation: String = "",
    val previousAvailable: Boolean = false,
)

/**
 * Orquesta las actualizaciones. El motor escribe SIEMPRE en generaciones de
 * staging; si algo falla o el usuario cancela solo se borra el staging y la
 * generación activa (la lista visible) permanece intacta.
 */
class CatalogService(
    private val context: Context,
    private val repository: AppRepository,
    private val settings: SettingsStore,
) {
    companion object {
        private const val TAG = "NebulaTV-Catalog"
        val ALL_CONTENT: Set<String> = setOf("live", "movie", "series")
    }

    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val epgLock = Mutex()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val cancelledByUser = ConcurrentHashMap.newKeySet<String>()
    /** Listas que se están actualizando solas (en silencio). */
    private val silentIds = ConcurrentHashMap.newKeySet<String>()

    fun isBusy(): Boolean = jobs.isNotEmpty()

    private val _progress = MutableStateFlow<Map<String, CatalogProgress>>(emptyMap())
    /** Progreso real por lista. No se simula: sale de los contadores del motor. */
    val progress: StateFlow<Map<String, CatalogProgress>> = _progress.asStateFlow()
    private val progressStore = com.jyan.nebulatv.data.JsonStore(context)
    @Volatile private var lastPersist = 0L

    init {
        // K: recupera el último progreso guardado. Los procesos que quedaron a
        // medias ya no están descargando, así que se muestran como interrumpidos.
        background.launch {
            val saved = runCatching {
                progressStore.load("catalog_progress", emptyList<PersistedProgress>())
            }.getOrDefault(emptyList())
            if (saved.isEmpty()) return@launch
            val restored = saved.mapNotNull { item ->
                val section = runCatching { CatalogSection.valueOf(item.section) }.getOrDefault(CatalogSection.CONNECTING)
                val state = runCatching { GenerationState.valueOf(item.state) }.getOrDefault(GenerationState.FAILED)
                val effective = if (state == GenerationState.DOWNLOADING || state == GenerationState.VALIDATING || state == GenerationState.PENDING) {
                    GenerationState.FAILED
                } else state
                item.playlistId.takeIf { it.isNotBlank() }?.let {
                    CatalogProgress(
                        playlistId = item.playlistId,
                        playlistName = item.playlistName,
                        connectionType = item.connectionType,
                        section = section,
                        state = effective,
                        received = item.received,
                        saved = item.saved,
                        batches = item.batches,
                        startedAt = item.startedAt,
                        updatedAt = item.updatedAt,
                        finishedAt = if (effective == GenerationState.FAILED && item.finishedAt == 0L) System.currentTimeMillis() else item.finishedAt,
                        bytesRead = item.bytesRead,
                        totalBytes = item.totalBytes,
                        error = if (effective == GenerationState.FAILED && item.error.isBlank()) "Descarga interrumpida al cerrar la aplicación" else item.error,
                        validation = item.validation,
                        previousAvailable = item.previousAvailable,
                    )
                }
            }
            if (restored.isNotEmpty()) _progress.update { current -> restored.associateBy { it.playlistId } + current }
        }
    }

    fun cancel(playlistId: String) {
        cancelledByUser += playlistId
        jobs[playlistId]?.cancel()
    }

    fun cancelAll() {
        jobs.keys.forEach(::cancel)
    }

    fun progressFor(playlistId: String): CatalogProgress? = _progress.value[playlistId]

    private fun report(progress: CatalogProgress) {
        _progress.update { it + (progress.playlistId to progress) }
        val now = System.currentTimeMillis()
        if (progress.finished || now - lastPersist > 1500L) {
            lastPersist = now
            val snapshot = PersistedProgress(
                playlistId = progress.playlistId,
                playlistName = progress.playlistName,
                connectionType = progress.connectionType,
                section = progress.section.name,
                state = progress.state.name,
                received = progress.received,
                saved = progress.saved,
                batches = progress.batches,
                startedAt = progress.startedAt,
                updatedAt = progress.updatedAt,
                finishedAt = progress.finishedAt,
                bytesRead = progress.bytesRead,
                totalBytes = progress.totalBytes,
                error = progress.error,
                validation = progress.validation,
                previousAvailable = progress.previousAvailable,
            )
            background.launch {
                val current = _progress.value.values.map { it.toPersisted() }
                    .filter { it.playlistId != snapshot.playlistId } + snapshot
                runCatching { progressStore.save("catalog_progress", current) }
            }
        }
    }

    private fun CatalogProgress.toPersisted(): PersistedProgress = PersistedProgress(
        playlistId = playlistId,
        playlistName = playlistName,
        connectionType = connectionType,
        section = section.name,
        state = state.name,
        received = received,
        saved = saved,
        batches = batches,
        startedAt = startedAt,
        updatedAt = updatedAt,
        finishedAt = finishedAt,
        bytesRead = bytesRead,
        totalBytes = totalBytes,
        error = error,
        validation = validation,
        previousAvailable = previousAvailable,
    )

    private fun clearReport(playlistId: String) {
        _progress.update { it - playlistId }
        background.launch {
            val rest = _progress.value.values.map { it.toPersisted() }.filter { it.playlistId != playlistId }
            runCatching { progressStore.save("catalog_progress", rest) }
        }
    }

    suspend fun refresh(playlist: Playlist, scope: Set<String> = ALL_CONTENT) = update(playlist, scope)

    /** Botón "Actualizar lista": ya no borra Room antes; usa el mismo motor de staging. */
    suspend fun reloadFromScratch(playlist: Playlist, scope: Set<String> = ALL_CONTENT) = update(playlist, scope)

    /**
     * Actualiza solo las secciones elegidas. Las generaciones activas de las
     * demás secciones no se tocan: cada tipo tiene su propio puntero.
     */
    private suspend fun update(playlist: Playlist, scope: Set<String> = ALL_CONTENT, silent: Boolean = false) {
        // Una actualización pedida a mano sustituye a la silenciosa; la silenciosa nunca pisa otra.
        val running = jobs[playlist.id]
        if (running != null) {
            if (silent) return
            if (playlist.id in silentIds) {
                running.cancel()
                running.join()
            }
        }
        // En modo silencioso no hay ventana de progreso, avisos ni textos de estado.
        fun report(value: CatalogProgress) { if (!silent) this.report(value) }
        fun notify(text: String) { if (!silent) repository.notify(text) }
        fun status(text: String) { if (!silent) repository.setCacheStatus(text) }
        val wanted = scope.intersect(ALL_CONTENT).ifEmpty { ALL_CONTENT }
        if (playlist.type != AccountType.M3U_FILE && !NetErrors.isOnline(context)) {
            status("Sin conexión, mostrando última lista guardada")
            notify("Sin conexión a internet. Se mantiene la última lista guardada.")
            report(
                CatalogProgress(
                    playlistId = playlist.id,
                    playlistName = playlist.name,
                    connectionType = playlist.type.name,
                    state = GenerationState.FAILED,
                    startedAt = System.currentTimeMillis(),
                    finishedAt = System.currentTimeMillis(),
                    error = "Sin conexión a internet",
                    previousAvailable = repository.hasCatalog(playlist.id),
                ),
            )
            return
        }

        val id = playlist.id
        currentCoroutineContext()[Job]?.let { jobs[id] = it }
        if (silent) silentIds += id else silentIds -= id
        val startedAt = System.currentTimeMillis()
        val previousAvailable = repository.hasCatalog(id)
        var bytesRead = 0L
        var totalBytes = -1L
        var lastReport = 0L
        var lastReceived = 0L
        var lastSaved = 0L
        var lastBatches = 0
        // Base al cambiar de sección: el contador muestra lo de ESTA sección.
        var sectionBaseReceived = 0L
        var sectionBaseSaved = 0L
        var sectionBaseBatches = 0
        // Progreso global: secciones iniciadas/terminadas sobre el total pedido.
        var sectionsTotal = if (playlist.type == AccountType.XTREAM) wanted.size else 1
        var sectionsSeen = 0
        var currentSection = if (playlist.type == AccountType.M3U_URL || playlist.type == AccountType.M3U_FILE) {
            CatalogSection.M3U
        } else if (playlist.type == AccountType.STALKER) {
            CatalogSection.LIVE
        } else {
            CatalogSection.CONNECTING
        }

        fun snapshot(
            state: GenerationState,
            section: CatalogSection = currentSection,
            error: String = "",
            validation: String = "",
            finished: Long = 0L,
        ): CatalogProgress = CatalogProgress(
            playlistId = id,
            playlistName = playlist.name,
            connectionType = connectionTypeLabel(playlist.type),
            section = section,
            state = state,
            received = lastReceived,
            saved = lastSaved,
            batches = lastBatches,
            startedAt = startedAt,
            updatedAt = System.currentTimeMillis(),
            finishedAt = finished,
            bytesRead = bytesRead,
            totalBytes = totalBytes,
            error = error,
            validation = validation,
            previousAvailable = previousAvailable,
            currentSectionSaved = (lastSaved - sectionBaseSaved).coerceAtLeast(0L),
            currentSectionBatches = (lastBatches - sectionBaseBatches).coerceAtLeast(0),
            currentSectionTotal = (lastReceived - sectionBaseReceived).coerceAtLeast(0L),
            sectionsDone = (sectionsSeen - 1).coerceAtLeast(0),
            sectionsTotal = sectionsTotal,
        )

        report(snapshot(GenerationState.DOWNLOADING))

        val writers = LinkedHashMap<String, CatalogDbStore.GenerationWriter>()
        val counts = LinkedHashMap<String, Int>()
        // Orden original del proveedor y fecha de incorporación de esta descarga.
        val orderCounters = LinkedHashMap<String, Int>()
        val addedAt = startedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
        var lastError = ""

        suspend fun writerFor(type: String): CatalogDbStore.GenerationWriter =
            writers.getOrPut(type) { repository.beginGeneration(id, type) }

        suspend fun reportFromWriters(
            section: CatalogSection = currentSection,
            force: Boolean = false,
        ) {
            var received = 0L
            var saved = 0L
            var batches = 0
            writers.values.forEach { w ->
                val (r, s, b) = w.stats()
                received += r
                saved += s
                batches += b
            }
            val previousReceived = lastReceived
            lastReceived = received
            lastSaved = saved
            lastBatches = batches
            val now = System.currentTimeMillis()
            if (force || received - previousReceived >= 200 || now - lastReport >= 350) {
                lastReport = now
                report(snapshot(GenerationState.DOWNLOADING, section = section))
            }
        }

        suspend fun accept(type: String, item: Any) {
            if (type !in wanted) return
            val writer = writerFor(type)
            val order = orderCounters.getOrDefault(type, 0)
            orderCounters[type] = order + 1
            val row = repository.rowFor(id, writer.generationId, type, item, order, addedAt)
            writer.addSuspend(row)
            val received = writers.values.sumOf { it.stats().first }
            val now = System.currentTimeMillis()
            if (received - lastReceived >= 200 || now - lastReport >= 350) {
                lastReport = now
                reportFromWriters(force = true)
            }
        }

        suspend fun finish(type: String, ok: Boolean, note: String) {
            val writer = writers[type]
            if (writer == null) {
                if (ok) counts[type] = 0
                return
            }
            if (ok) {
                val activated = writer.complete(if (note.isBlank()) "Xtream" else note)
                counts[type] = writer.stats().second.toInt()
                if (!activated) counts[type] = 0
            } else {
                lastError = note.ifBlank { "Sección $type fallida" }
                writer.fail(lastError)
                counts[type] = 0
            }
            reportFromWriters(force = true)
        }

        suspend fun failOpenWriters(message: String) {
            writers.values.filterNot { it.isFinished }.forEach { runCatching { it.fail(message) } }
        }

        suspend fun cancelOpenWriters() {
            writers.values.filterNot { it.isFinished }.forEach { runCatching { it.cancel() } }
        }

        suspend fun loadXtream(source: Playlist) {
            val warnings = XtreamApi.streamCatalog(
                playlist = source,
                scope = wanted,
                onSection = { type, _ ->
                    // Empieza una sección nueva: reinicia el contador visible.
                    sectionsSeen++
                    sectionBaseReceived = lastReceived
                    sectionBaseSaved = lastSaved
                    sectionBaseBatches = lastBatches
                    currentSection = when (type) {
                        "live" -> CatalogSection.LIVE
                        "movie" -> CatalogSection.MOVIES
                        "series" -> CatalogSection.SERIES
                        else -> CatalogSection.LIVE
                    }
                    reportFromWriters(force = true)
                },
                onSectionEnd = { type, ok, error -> finish(type, ok, error) },
                onBytes = { read, total ->
                    bytesRead = read
                    totalBytes = total
                },
                onItem = { type, item -> accept(type, item) },
                onExpiration = { expires ->
                    repository.playlists.value.firstOrNull { it.id == id }
                        ?.let { repository.updatePlaylist(it.copy(expiresAt = expires)) }
                },
            )
            if (warnings.isNotEmpty()) {
                lastError = warnings.joinToString(" · ")
                notify("${playlist.name}: ${warnings.size} sección(es) con avisos · ${warnings.joinToString(" · ")}")
            }
        }

        try {
            status("Actualizando ${playlist.name}…")
            notify("Cargando ${playlist.name}…")
            when (playlist.type) {
                AccountType.XTREAM -> loadXtream(playlist)

                AccountType.M3U_URL -> {
                    sectionsSeen = 1
                    currentSection = CatalogSection.M3U
                    reportFromWriters(force = true)
                    var epgUrl = ""
                    var xtream: Playlist? = null
                    try {
                        M3uParser.streamUrl(
                            url = playlist.m3uUrl,
                            playlistId = id,
                            onItem = { type, item -> accept(type, item) },
                            onWarning = { warning ->
                                if (warning.isNotBlank()) lastError = warning
                            },
                            onEpgUrl = { epgUrl = it },
                            onBytes = { read, total -> bytesRead = read; totalBytes = total },
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Solo si no llegó ningún elemento y el enlace lleva una cuenta Xtream.
                        val account = M3uUrl.xtreamAccount(playlist.m3uUrl)
                        if (account == null || writers.isNotEmpty()) throw e
                        xtream = playlist.copy(
                            type = AccountType.XTREAM,
                            server = account.server,
                            username = account.username,
                            password = account.password,
                        )
                    }
                    val fallback = xtream
                    if (fallback != null) {
                        notify("El servidor no entrega el M3U; se carga la misma cuenta por Xtream Codes")
                        sectionsTotal = wanted.size
                        sectionsSeen = 0
                        loadXtream(fallback)
                        // La lista pasa a Xtream solo si de verdad ha cargado contenido.
                        if (counts.values.any { it > 0 }) {
                            repository.playlists.value.firstOrNull { it.id == id }?.let {
                                repository.updatePlaylist(
                                    it.copy(
                                        type = AccountType.XTREAM,
                                        server = fallback.server,
                                        username = fallback.username,
                                        password = fallback.password,
                                    ),
                                )
                            }
                        }
                    } else {
                        if (playlist.epgUrl.isBlank()) {
                            val auto = epgUrl.ifBlank { xmltvFromGetPhp(playlist.m3uUrl) }
                            if (auto.isNotBlank()) repository.setPlaylistEpgUrl(id, auto)
                        }
                        writers.keys.toList().forEach { type -> finish(type, true, "M3U") }
                    }
                }

                AccountType.M3U_FILE -> {
                    sectionsSeen = 1
                    currentSection = CatalogSection.M3U
                    reportFromWriters(force = true)
                    var epgUrl = ""
                    M3uParser.streamUri(
                        context = context,
                        uri = Uri.parse(playlist.localPath),
                        playlistId = id,
                        onItem = { type, item -> accept(type, item) },
                        onWarning = { warning ->
                            if (warning.isNotBlank()) lastError = warning
                        },
                        onEpgUrl = { epgUrl = it },
                        onBytes = { read, total -> bytesRead = read; totalBytes = total },
                    )
                    if (playlist.epgUrl.isBlank() && epgUrl.isNotBlank()) repository.setPlaylistEpgUrl(id, epgUrl)
                    writers.keys.toList().forEach { type -> finish(type, true, "M3U local") }
                }

                AccountType.STALKER -> {
                    sectionsSeen = 1
                    if ("live" !in wanted) {
                        throw IllegalStateException("Este portal MAG solo ofrece TV en vivo: elige TODO o SOLO TV")
                    }
                    if (wanted.size > 1) {
                        notify("El portal MAG solo ofrece TV en vivo; se actualizan solo canales")
                    }
                    currentSection = CatalogSection.LIVE
                    val result = StalkerApi.fetch(playlist)
                    result.channels.forEach { channel -> accept("live", channel) }
                    finish("live", true, "Portal MAG")
                    repository.playlists.value.firstOrNull { it.id == id }
                        ?.let { repository.updatePlaylist(it.copy(token = result.token)) }
                }
            }

            // Si una sección no se cerró por una excepción, no se activa.
            failOpenWriters(lastError.ifBlank { "La sección no terminó correctamente" })

            val live = counts["live"] ?: 0
            val movies = counts["movie"] ?: 0
            val series = counts["series"] ?: 0
            val requestedTotal = listOf("live", "movie", "series").filter { it in wanted }
                .sumOf { counts[it] ?: 0 }
            if (requestedTotal == 0) {
                if (!silent) clearReport(id)
                val partial = wanted.size < ALL_CONTENT.size
                status("La sección respondió vacía: se mantiene el catálogo anterior")
                notify(
                    "${playlist.name}: ${if (partial) "la sección seleccionada respondió vacía" else "la lista respondió vacía"}. " +
                        "Se mantiene el catálogo anterior.",
                )
                return
            }

            lastSaved = (live + movies + series).toLong()
            report(
                snapshot(
                    state = GenerationState.COMPLETED,
                    section = CatalogSection.FINISHING,
                    validation = "Validado y activado · $live canales, $movies películas, $series series",
                    finished = System.currentTimeMillis(),
                ),
            )
            repository.markUpdated(id, System.currentTimeMillis())
            status("Lista actualizada · $live canales")
            notify(
                "${playlist.name}: $live canales, $movies películas, $series series" +
                    if (lastError.isBlank()) "" else " ⚠ $lastError",
            )
            repository.catalogChanged()
            refreshEpgInBackground()
        } catch (e: CancellationException) {
            // La limpieza del staging debe completarse aunque el job ya esté
            // cancelado; de lo contrario quedarían filas temporales en Room.
            withContext(NonCancellable) { cancelOpenWriters() }
            val user = cancelledByUser.remove(id)
            report(
                snapshot(
                    state = GenerationState.CANCELLED,
                    error = if (user) "Cancelada por el usuario" else "Descarga interrumpida",
                    validation = if (previousAvailable) "Se conserva el catálogo anterior" else "Sin catálogo anterior",
                    finished = System.currentTimeMillis(),
                ),
            )
            status("Actualización cancelada; se mantiene la lista anterior")
            notify("${playlist.name}: actualización cancelada. Se mantiene la lista guardada.")
            if (!user) throw e
        } catch (e: OutOfMemoryError) {
            failOpenWriters("Memoria insuficiente")
            report(
                snapshot(
                    state = GenerationState.FAILED,
                    error = "Memoria insuficiente",
                    validation = "Se conserva el catálogo anterior",
                    finished = System.currentTimeMillis(),
                ),
            )
            status("Error de memoria: se mantiene la última lista guardada")
            notify("Memoria insuficiente al cargar la lista. Se mantiene la lista guardada.")
        } catch (e: Exception) {
            failOpenWriters(e.message ?: "Error de descarga")
            report(
                snapshot(
                    state = GenerationState.FAILED,
                    error = e.message?.take(500).orEmpty(),
                    validation = "Se conserva el catálogo anterior",
                    finished = System.currentTimeMillis(),
                ),
            )
            status("Error: se mantiene la última lista guardada")
            notify(NetErrors.describe(e, context) + " Se mantiene la lista guardada.")
        } finally {
            jobs.remove(id)
            silentIds -= id
            cancelledByUser.remove(id)
        }
    }

    private fun connectionTypeLabel(type: AccountType): String = when (type) {
        AccountType.XTREAM -> "Xtream Codes"
        AccountType.M3U_URL -> "M3U remota"
        AccountType.M3U_FILE -> "M3U local"
        AccountType.STALKER -> "Portal Stalker/MAG"
    }

    suspend fun refreshAll(auto: Boolean = false) {
        val now = System.currentTimeMillis()
        repository.playlists.value.filter { it.enabled }.forEach { playlist ->
            val outdated = playlist.dataVersion < 2 && playlist.lastUpdated > 0L
            val due = outdated || when (playlist.updateInterval) {
                "AHORA" -> true
                "NUNCA" -> !auto
                "6H" -> now - playlist.lastUpdated >= 6 * 60 * 60_000L
                "12H" -> now - playlist.lastUpdated >= 12 * 60 * 60_000L
                else -> now - playlist.lastUpdated >= 24 * 60 * 60_000L
            }
            if (due || !auto) update(playlist, silent = auto)
        }
        refreshEpg(silent = true, wait = false)
    }

    private fun refreshEpgInBackground() {
        background.launch { runCatching { refreshEpg(silent = true, wait = false) } }
    }

    private fun epgUrlFor(playlist: Playlist): String = when {
        playlist.epgUrl.isNotBlank() -> playlist.epgUrl
        playlist.type == AccountType.XTREAM && playlist.server.isNotBlank() -> runCatching { XtreamApi.xmltvUrl(playlist) }.getOrDefault("")
        playlist.type == AccountType.M3U_URL -> xmltvFromGetPhp(playlist.m3uUrl)
        else -> ""
    }

    /**
     * Si la lista M3U viene de un panel (`get.php?username=…&password=…`), el mismo
     * servidor ofrece la guía EPG completa en `xmltv.php` con esas credenciales.
     * Así la M3U también tiene EPG sin configurar nada a mano.
     */
    internal fun xmltvFromGetPhp(m3uUrl: String): String {
        val uri = runCatching { java.net.URI(m3uUrl.trim()) }.getOrNull() ?: return ""
        if (!uri.path.orEmpty().trimEnd('/').endsWith("get.php")) return ""
        val params = uri.rawQuery.orEmpty().split('&').mapNotNull { pair ->
            val i = pair.indexOf('=')
            if (i <= 0) null else pair.substring(0, i) to pair.substring(i + 1)
        }.toMap()
        val user = params["username"].orEmpty()
        val pass = params["password"].orEmpty()
        if (user.isBlank() || pass.isBlank()) return ""
        val port = if (uri.port > 0) ":${uri.port}" else ""
        return "${uri.scheme ?: "http"}://${uri.host}$port/xmltv.php?username=$user&password=$pass"
    }

    suspend fun refreshEpg(silent: Boolean = false, wait: Boolean = true, reset: Boolean = false) {
        withContext(Dispatchers.IO) {
            if (wait) epgLock.lock() else if (!epgLock.tryLock()) return@withContext
            try {
                downloadEpg(silent, reset)
            } finally {
                epgLock.unlock()
            }
        }
    }

    private suspend fun downloadEpg(silent: Boolean, reset: Boolean) {
        val urls = (settings.current.epgUrl.split(',', ';', '\n', ' ') + repository.activePlaylists().map { epgUrlFor(it) })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        if (urls.isEmpty()) {
            Log.i(TAG, "EPG: el servidor no ofrece URL XMLTV ni hay una configurada")
            if (!silent) repository.notify("No hay URL de EPG configurada")
            return
        }
        Log.i(TAG, "EPG: actualizando ${urls.size} fuente(s)")
        val now = System.currentTimeMillis()
        val from = now - 2 * 60 * 60_000L
        val to = now + maxOf(settings.current.epgHours, 12) * 60 * 60_000L
        val (wantedIdSet, wantedNameSet) = repository.epgWanted()
        val wantedIds = wantedIdSet.ifEmpty { null }
        val wantedNames = wantedNameSet.map { XmlTvParser.normalizeName(it) }
            .filter { it.isNotBlank() }
            .toSet()
            .ifEmpty { null }
        val merged = (if (reset) emptyMap<String, List<Program>>() else repository.programs.value)
            .mapValues { (_, list) -> list.filter { it.end > from } }
            .filterValues { it.isNotEmpty() }
            .toMutableMap()
        var loaded = 0
        urls.forEach { url ->
            try {
                val parsed = XmlTvParser.parseUrl(url, wantedIds, wantedNames, from, to)
                parsed.forEach { (id, list) ->
                    merged[id] = (merged[id].orEmpty() + list).distinctBy { it.start to it.title }.sortedBy { it.start }
                }
                loaded += parsed.size
                if (!silent) repository.notify("EPG actualizado (${parsed.size} canales)")
            } catch (e: Exception) {
                if (!silent) repository.notify("Error EPG: ${e.message}")
            }
        }
        if (loaded > 0 || merged.isNotEmpty()) {
            repository.setEpg(merged)
            Log.i(TAG, "EPG guardado: ${merged.values.sumOf { it.size }} programas en ${merged.size} claves")
        } else {
            Log.i(TAG, "EPG: el servidor no devolvió programación; la lista de canales sigue intacta")
        }
    }

    suspend fun test(playlist: Playlist): String = withContext(Dispatchers.IO) {
        try {
            // Una M3U remota puede tardar minutos en generarse la primera vez:
            // 25 s era demasiado poco y salía «Servidor no responde».
            val timeoutMs = when (playlist.type) {
                AccountType.M3U_URL, AccountType.M3U_FILE -> 300_000L
                else -> 25_000L
            }
            kotlinx.coroutines.withTimeout(timeoutMs) {
                when (playlist.type) {
                    AccountType.XTREAM -> XtreamApi.testConnection(playlist)
                    AccountType.M3U_URL -> {
                        var count = 0
                        try {
                            M3uParser.streamUrl(playlist.m3uUrl, playlist.id, onItem = { _, _ -> count++ })
                            "M3U: $count canales encontrados"
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val account = M3uUrl.xtreamAccount(playlist.m3uUrl) ?: throw e
                            XtreamApi.testConnection(
                                playlist.copy(
                                    type = AccountType.XTREAM,
                                    server = account.server,
                                    username = account.username,
                                    password = account.password,
                                ),
                            )
                        }
                    }
                    AccountType.M3U_FILE -> {
                        var count = 0
                        M3uParser.streamUri(context, Uri.parse(playlist.localPath), playlist.id, onItem = { _, _ -> count++ })
                        "M3U local: $count canales"
                    }
                    AccountType.STALKER -> "MAG: ${StalkerApi.fetch(playlist).channels.size} canales"
                }
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            if (playlist.type == AccountType.M3U_URL) "La lista M3U tarda demasiado en descargarse (tiempo agotado)"
            else "Servidor no responde"
        } catch (e: Exception) {
            NetErrors.describe(e, context)
        }
    }

    fun epgFor(channelId: String, epgId: String, now: Long): Program? {
        val direct = repository.programsFor(channelId).firstOrNull { now in it.start until it.end }
        if (direct != null) return direct
        return repository.programs.value[epgId]?.let { repository.shifted(it) }?.firstOrNull { now in it.start until it.end }
    }

    /**
     * Respaldo puntual con get_short_epg / get_simple_data_table para el canal
     * que el usuario abre. No se ejecuta para toda la lista.
     */
    suspend fun ensureChannelEpg(channelId: String): List<Program> = withContext(Dispatchers.IO) {
        if (repository.programsFor(channelId).isNotEmpty()) return@withContext repository.programsFor(channelId)
        val pair = repository.channelAndPlaylist(channelId) ?: return@withContext emptyList()
        val (playlist, channel) = pair
        if (playlist.type != AccountType.XTREAM) return@withContext emptyList()
        val streamId = channel.streamId.ifBlank { channel.id.substringAfterLast('-') }
        var list = runCatching { XtreamApi.shortEpg(playlist, streamId) }.getOrDefault(emptyList())
        if (list.isEmpty()) {
            list = runCatching { XtreamApi.simpleDataTable(playlist, streamId) }.getOrDefault(emptyList())
        }
        if (list.isNotEmpty()) {
            val merged = repository.programs.value.toMutableMap()
            list.groupBy { channel.epgId.ifBlank { channelId } }.forEach { (key, value) ->
                merged[key] = (merged[key].orEmpty() + value).distinctBy { it.start to it.title }.sortedBy { it.start }
            }
            repository.setEpg(merged)
        }
        list
    }
}
