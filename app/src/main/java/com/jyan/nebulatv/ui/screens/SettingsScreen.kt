package com.jyan.nebulatv.ui.screens

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.CrashReporter
import com.jyan.nebulatv.data.DeviceInfo
import com.jyan.nebulatv.data.OrderSection
import com.jyan.nebulatv.data.ProviderSpeedResult
import com.jyan.nebulatv.data.ProviderSpeedTest
import com.jyan.nebulatv.data.SpeedResult
import com.jyan.nebulatv.data.SpeedTest
import com.jyan.nebulatv.data.UpdateDownloader
import com.jyan.nebulatv.data.applyManualOrder
import com.jyan.nebulatv.player.ExternalPlayer
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.components.BigButton
import com.jyan.nebulatv.ui.Screen
import com.jyan.nebulatv.ui.components.BigKeyboardDialog
import com.jyan.nebulatv.ui.components.KeyboardTarget
import com.jyan.nebulatv.ui.components.rememberKeyboard
import com.jyan.nebulatv.util.tr
import com.jyan.nebulatv.util.trf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.window.Dialog

// Paleta del panel "Opciones" de las fotos de referencia.
private val Header = Color(0xFF202A36)
private val PanelBg = Color(0xFF151B23)
private val CatBg = Color(0xFF0B0F14)
private val RowFocus = Color(0xFF454D5C)
private val Soft = Color(0xFFAAB4C2)
private val SwitchOn = Color(0xFF4FC3F7)

private enum class Kind { OPTION, CHOICES, SLIDER, SWITCH, ACTION, INFO, HEADER }

/**
 * Una fila de ajuste. OK la activa; ←/→ cambian el valor si es una opción.
 * Todas las filas aplican el cambio de verdad (reproductor, guía o interfaz): no hay ajustes decorativos.
 */
private class SRow(
    val title: String,
    val value: String = "",
    val kind: Kind = Kind.OPTION,
    val on: Boolean = false,
    val onLeft: (() -> Unit)? = null,
    val onRight: (() -> Unit)? = null,
    val onOk: () -> Unit = {},
    /** true cuando el título es un dato del usuario (nombre de lista o de grupo): no se traduce. */
    val rawTitle: Boolean = false,
    /** Opciones visibles a la vez (Kind.CHOICES): valor interno a etiqueta visible. */
    val choices: List<Pair<String, String>> = emptyList(),
    val selectedChoice: String = "",
    val onChoose: ((String) -> Unit)? = null,
    /** Valor actual del control deslizante (Kind.SLIDER). */
    val sliderValue: Float? = null,
    val sliderMin: Float = 1f,
    val sliderMax: Float = 100f,
    val onSlider: ((Float) -> Unit)? = null,
)

private val Categories = listOf(
    "General", "Listas", "EPG", "Apariencia", "Reproducción", "Mando a distancia", "Control parental", "Otro", "Acerca de UNIQUE TV PLAYER",
)

private val Languages = listOf(
    "" to "Automático",
    "es" to "Español",
    "en" to "English",
    "it" to "Italiano",
    "fr" to "Français",
    "de" to "Deutsch",
    "pt" to "Português",
    "ca" to "Català",
    "ru" to "Русский",
    "ar" to "العربية",
    "zh" to "中文",
)
private val Buffers = listOf(3 to "Pequeño (3 s)", 5 to "Normal (5 s)", 10 to "Grande (10 s)", 20 to "Muy grande (20 s)", 30 to "Ultra (30 s)")

private fun <T> step(list: List<T>, current: T, delta: Int): T {
    val i = list.indexOf(current).let { if (it < 0) 0 else it }
    return list[(i + delta).mod(list.size)]
}

private fun tzLabel(minutes: Int): String {
    if (minutes == 0) return "Sin desfase"
    val sign = if (minutes > 0) "+" else "-"
    val abs = kotlin.math.abs(minutes)
    return "$sign${abs / 60} h" + if (abs % 60 != 0) " ${abs % 60} min" else ""
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(nav: AppNav, container: AppContainer) {
    val context = LocalContext.current
    val settings by container.settings.flow.collectAsState()
    val entitlement by container.entitlement.state.collectAsState()
    // Se traduce en cada composición: al cambiar de idioma la lista se regenera.
    val categories = Categories.map { tr(it) }
    val playlists by container.repository.playlists.collectAsState()
    val catalogVersion by container.repository.catalogVersion.collectAsState()
    // Se observa el orden manual para que ▲/▼ redibuje la lista al instante.
    val manualOrder by container.repository.manualOrder.collectAsState()
    val keyboard = rememberKeyboard()
    val focus = remember { FocusRequester() }
    var cat by remember { mutableStateOf(0) }
    var rowIndex by remember { mutableStateOf(0) }
    var zone by remember { mutableStateOf(0) } // 0 categorías, 1 filas
    var subView by remember { mutableStateOf("") }
    var speed by remember { mutableStateOf<SpeedResult?>(null) }
    var testing by remember { mutableStateOf(false) }
    var providerSpeed by remember { mutableStateOf<ProviderSpeedResult?>(null) }
    var testingProvider by remember { mutableStateOf(false) }
    // Modo "Reordenar manual" del gestor de grupos: clave "subView:playlistId".
    var reorderKey by remember { mutableStateOf("") }
    // Lista desplegada en el acordeón del gestor de grupos (2+ listas).
    var expandedListKey by remember { mutableStateOf("") }
    var downloading by remember { mutableStateOf(false) }
    var audioDelay by remember { mutableStateOf(settings.audioDelayMs) }
    var pinDraft by remember { mutableStateOf("") }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var pendingHideAll by remember { mutableStateOf<Set<String>?>(null) }
    var showScopeDialog by remember { mutableStateOf(false) }
    val catState = rememberLazyListState()
    val rowsState = rememberLazyListState()
    val net = remember { DeviceInfo.network(context) }
    val io = remember { CoroutineScope(Dispatchers.IO) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) io.launch { container.repository.exportTo(uri) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) io.launch { container.repository.importFrom(uri) }
    }

    fun update(block: (com.jyan.nebulatv.data.model.AppSettings) -> com.jyan.nebulatv.data.model.AppSettings) = container.settings.update(block)
    fun notify(text: String) = container.repository.notify(text)
    val decoderOptions = listOf("HW" to "Hardware", "HW+" to "Hardware+", "SW" to "Software")
    fun selectDecoder(value: String) {
        val next = value.uppercase()
        if (next == settings.decoder.uppercase()) return
        update { it.copy(decoder = next) }
        container.player.applySettings()
        notify(trf("Decodificador de vídeo: {0}", decoderOptions.firstOrNull { it.first == next }?.second ?: next))
    }
    fun setSubtitlePercent(value: Float) {
        update { it.copy(subtitleSize = value.coerceIn(1f, 100f)) }
    }
    fun go(screen: Screen, preset: String? = null) {
        if (preset != null) nav.loginPreset = preset
        nav.go(screen)
    }

    val managerGroups by produceState(emptyList<com.jyan.nebulatv.data.GroupEntry>(), subView, catalogVersion) {
        // Agregados SQL de la generación activa: nunca se carga el catálogo completo.
        value = when (subView) {
            "groups_live" -> container.repository.liveGroupEntries()
            "groups_movie" -> container.repository.vodGroupEntries(false)
            "groups_series" -> container.repository.vodGroupEntries(true)
            else -> emptyList()
        }
    }
    // Punto 8: con 2+ listas, grupos propios de cada una (secciones apiladas).
    val perListGroups by produceState(emptyMap<String, List<com.jyan.nebulatv.data.GroupEntry>>(), subView, catalogVersion, playlists) {
        value = if (playlists.size >= 2 && subView in setOf("groups_live", "groups_movie", "groups_series")) {
            playlists.associate { p ->
                p.id to when (subView) {
                    "groups_live" -> container.repository.liveGroupEntriesForPlaylist(p.id)
                    "groups_movie" -> container.repository.vodGroupEntriesForPlaylist(p.id, false)
                    else -> container.repository.vodGroupEntriesForPlaylist(p.id, true)
                }
            }
        } else emptyMap()
    }
    val catalogCounts by produceState(emptyMap<String, com.jyan.nebulatv.data.db.CatalogCounts>(), playlists, catalogVersion) {
        value = playlists.associate { it.id to container.repository.countsForList(it.id) }
    }
    // Pares (idLista, grupo) de cada tipo, para contar visibles y ocultos en General sin abrir el gestor.
    // Con 2+ listas se cuentan por lista, igual que en el gestor.
    val allGroupNames by produceState(emptyMap<String, List<Pair<String, String>>>(), playlists, catalogVersion) {
        value = runCatching {
            val multi = playlists.size >= 2
            val live = if (multi) playlists.flatMap { p -> container.repository.liveGroupEntriesForPlaylist(p.id).map { p.id to it.name } }
                else container.repository.liveGroupEntries().map { "" to it.name }
            val movie = if (multi) playlists.flatMap { p -> container.repository.vodGroupEntriesForPlaylist(p.id, false).map { p.id to it.name } }
                else container.repository.vodGroupEntries(false).map { "" to it.name }
            val series = if (multi) playlists.flatMap { p -> container.repository.vodGroupEntriesForPlaylist(p.id, true).map { p.id to it.name } }
                else container.repository.vodGroupEntries(true).map { "" to it.name }
            mapOf("groups_live" to live, "groups_movie" to movie, "groups_series" to series)
        }.getOrDefault(emptyMap())
    }
    val lastUpdated = playlists.maxOfOrNull { it.lastUpdated } ?: 0L
    val lastUpdatedLabel = remember(lastUpdated) {
        if (lastUpdated <= 0L) "Nunca"
        else SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(lastUpdated))
    }

    fun startUpdateDownload() {
        if (downloading) return
        downloading = true
        io.launch {
            val result = runCatching { UpdateDownloader.downloadLatest(context, settings.updateBaseUrl) }
            withContext(Dispatchers.Main) {
                downloading = false
                result.fold(
                    onSuccess = { notify(it.message) },
                    onFailure = { notify(trf("No se pudo descargar la actualización: {0}", it.message)) },
                )
            }
        }
    }

    // ────────────── Filas de cada categoría ──────────────
    fun rowsFor(category: Int): List<SRow> {
        if (subView == "groups_live" || subView == "groups_movie" || subView == "groups_series") {
            val hidden = when (subView) {
                "groups_live" -> settings.hiddenLiveGroups + settings.hiddenGroups
                "groups_movie" -> settings.hiddenMovieGroups
                else -> settings.hiddenSeriesGroups
            }
            fun setHidden(next: Set<String>) = update {
                when (subView) {
                    "groups_live" -> it.copy(hiddenLiveGroups = next, hiddenGroups = emptySet())
                    "groups_movie" -> it.copy(hiddenMovieGroups = next)
                    else -> it.copy(hiddenSeriesGroups = next)
                }
            }
            val names = managerGroups.map { it.name }
            val hiddenCount = names.count { n -> hidden.any { it.equals(n, true) } }
            val title = when (subView) {
                "groups_live" -> "Grupos de TV"
                "groups_movie" -> "Grupos de películas"
                else -> "Grupos de series"
            }
            // Reordenar manual: el orden se guarda por sección y lista, con las
            // mismas claves que usan TV en vivo y el catálogo para aplicarlo.
            val orderSection = if (subView == "groups_live") OrderSection.LIVE_GROUPS else OrderSection.VOD_CATEGORIES
            fun orderKey(playlistId: String): String = when (subView) {
                "groups_live" -> playlistId
                "groups_movie" -> "m:$playlistId"
                else -> "s:$playlistId"
            }
            fun orderName(playlist: com.jyan.nebulatv.data.model.Playlist?, raw: String): String =
                if (subView == "groups_live" && playlist != null && playlists.size >= 2) "${playlist.name} · $raw" else raw
            fun savedOrder(section: OrderSection, key: String): List<String> = when (section) {
                OrderSection.LIVE_GROUPS -> manualOrder.liveGroups[key]
                OrderSection.LIVE_CHANNELS -> manualOrder.liveChannels[key]
                OrderSection.VOD_CATEGORIES -> manualOrder.vodCategories[key]
                OrderSection.VOD_ITEMS -> manualOrder.vodItems[key]
            }.orEmpty()
            fun ordered(
                entries: List<com.jyan.nebulatv.data.GroupEntry>,
                playlist: com.jyan.nebulatv.data.model.Playlist?,
            ): List<com.jyan.nebulatv.data.GroupEntry> = applyManualOrder(
                entries, savedOrder(orderSection, orderKey(playlist?.id.orEmpty())),
            ) { orderName(playlist, it.name) }
            fun move(
                playlist: com.jyan.nebulatv.data.model.Playlist?,
                name: String,
                delta: Int,
                entries: List<com.jyan.nebulatv.data.GroupEntry>,
            ) {
                val current = ordered(entries, playlist).map { orderName(playlist, it.name) }
                container.repository.moveOrder(
                    orderSection, orderKey(playlist?.id.orEmpty()), orderName(playlist, name), delta, current,
                )
            }
            fun reorderRow(id: String, label: String): SRow {
                val active = reorderKey == "$subView:$id"
                return SRow(
                    label,
                    if (active) "Activo: clic en un grupo lo sube · ← → lo mueven" else "Clic en los grupos para subir/bajar",
                    kind = Kind.ACTION,
                    onOk = { reorderKey = if (active) "" else "$subView:$id" },
                )
            }
            fun groupRows(
                playlist: com.jyan.nebulatv.data.model.Playlist?,
                entries: List<com.jyan.nebulatv.data.GroupEntry>,
                playlistId: String,
                visibleFor: (String) -> Boolean,
                toggleFor: (String) -> Unit,
            ): List<SRow> = ordered(entries, playlist).map { entry ->
                if (reorderKey == "$subView:$playlistId") {
                    // En modo reordenar, la acción vive en la fila del GRUPO:
                    // OK sube, ← sube y → baja. Nunca se mueve desde un canal.
                    SRow(
                        entry.name,
                        trf("{0} elementos · ▲ subir · ▼ bajar", entry.count),
                        kind = Kind.ACTION,
                        rawTitle = true,
                        onLeft = { move(playlist, entry.name, -1, entries) },
                        onRight = { move(playlist, entry.name, 1, entries) },
                        onOk = { move(playlist, entry.name, -1, entries) },
                    )
                } else {
                    SRow(entry.name, trf("{0} elementos", entry.count), kind = Kind.SWITCH, on = visibleFor(entry.name), rawTitle = true, onOk = { toggleFor(entry.name) })
                }
            }
            // Punto 8: una sección apilada por lista, con su propio Mostrar/Ocultar.
            if (playlists.size >= 2) {
                fun visibleFor(playlistId: String, name: String): Boolean =
                    !com.jyan.nebulatv.data.GroupFilter.isHidden(name, hidden, playlistId)
                fun toggleFor(playlistId: String, name: String) {
                    val visible = visibleFor(playlistId, name)
                    val next = if (visible) {
                        hidden + "$playlistId::$name"
                    } else {
                        hidden - "$playlistId::$name" - name
                    }
                    setHidden(next)
                }
                fun hideAllFor(playlistId: String, entries: List<com.jyan.nebulatv.data.GroupEntry>) =
                    setHidden(hidden + entries.map { "$playlistId::${it.name}" })
                fun showAllFor(playlistId: String, entries: List<com.jyan.nebulatv.data.GroupEntry>) =
                    setHidden(hidden - entries.map { "$playlistId::${it.name}" }.toSet() - entries.map { it.name }.toSet())
                return buildList {
                    val totals = com.jyan.nebulatv.data.GroupFilter.countVisibleHidden(
                        playlists.flatMap { p -> perListGroups[p.id].orEmpty().map { p.id to it.name } }, hidden,
                    )
                    add(SRow(trf("{0} por lista · {1} visibles · {2} ocultos", tr(title), totals.first, totals.second), kind = Kind.HEADER))
                    playlists.forEach { p ->
                        val entries = perListGroups[p.id].orEmpty()
                        // Acordeón: al pulsar una lista se despliegan sus grupos
                        // (con scroll) y al volver a pulsarla se cierra para
                        // poder operar con la siguiente.
                        val expanded = expandedListKey == p.id
                        val listCounts = com.jyan.nebulatv.data.GroupFilter.countVisibleHidden(entries.map { p.id to it.name }, hidden)
                        add(SRow(
                            (if (expanded) "▲ " else "▼ ") + p.name,
                            trf("{0} grupos · {1} visibles · {2} ocultos", entries.size, listCounts.first, listCounts.second) +
                                " · " + tr(if (expanded) "pulsa para cerrar" else "pulsa para abrir"),
                            kind = Kind.ACTION,
                            rawTitle = true,
                            onOk = { expandedListKey = if (expanded) "" else p.id },
                        ))
                        if (expanded) {
                            add(SRow(trf("Mostrar todos · {0}", p.name), kind = Kind.ACTION, rawTitle = true, onOk = { showAllFor(p.id, entries) }))
                            add(SRow(trf("Ocultar todos · {0}", p.name), kind = Kind.ACTION, rawTitle = true, onOk = { hideAllFor(p.id, entries) }))
                            add(reorderRow(p.id, trf("Reordenar manual · {0}", p.name)))
                            addAll(groupRows(p, entries, p.id, { visibleFor(p.id, it) }, { toggleFor(p.id, it) }))
                        }
                    }
                }
            }
            return buildList {
                add(SRow(trf("{0}: {1} visibles · {2} ocultos", tr(title), names.size - hiddenCount, hiddenCount), kind = Kind.HEADER))
                add(SRow("Mostrar todos los grupos", kind = Kind.ACTION, onOk = { setHidden(emptySet()) }))
                add(SRow(
                    "Ocultar todos los grupos",
                    "Requiere confirmación si hay muchos",
                    kind = Kind.ACTION,
                    onOk = {
                        val pending = pendingHideAll
                        when {
                            pending != null -> { setHidden(pending); pendingHideAll = null }
                            names.size > 20 -> {
                                pendingHideAll = names.toSet()
                                notify(trf("Pulsa otra vez «Ocultar todos» para confirmar ({0} grupos)", names.size))
                            }
                            else -> setHidden(names.toSet())
                        }
                    },
                ))
                add(reorderRow("", "Reordenar manual"))
                addAll(groupRows(
                    null, managerGroups, "",
                    { name -> hidden.none { it.equals(name, true) } },
                    { name ->
                        val visible = hidden.none { it.equals(name, true) }
                        val next = if (visible) (hidden + name).toSet() else hidden.filterNot { it.equals(name, true) }.toSet()
                        setHidden(next)
                    },
                ))
            }
        }
        fun onOff(title: String, value: Boolean, change: (Boolean) -> Unit) =
            SRow(title, kind = Kind.SWITCH, on = value, onOk = { change(!value) })
        fun <T> option(title: String, options: List<Pair<T, String>>, current: T, change: (T) -> Unit): SRow {
            val keys = options.map { it.first }
            val label = options.firstOrNull { it.first == current }?.second ?: options.first().second
            return SRow(
                title, label,
                onLeft = { change(step(keys, current, -1)) },
                onRight = { change(step(keys, current, 1)) },
                onOk = { change(step(keys, current, 1)) },
            )
        }
        return when (category) {
            0 -> {
                // Resumen «N visibles · M ocultos» de cada tipo (mientras carga el total solo se muestra lo ocultado).
                fun groupSummary(kind: String, hiddenSet: Set<String>): String {
                    val rows = allGroupNames[kind]
                    if (rows == null) return trf("{0} visibles · {1} ocultos", "…", hiddenSet.size)
                    val c = com.jyan.nebulatv.data.GroupFilter.countVisibleHidden(rows, hiddenSet)
                    return trf("{0} visibles · {1} ocultos", c.first, c.second)
                }
                listOf( // General
                // PRIORIDAD MÁXIMA: abre la ventanilla con scroll para elegir idioma.
                SRow(
                    tr("Idioma de la interfaz"),
                    Languages.firstOrNull { it.first == settings.uiLanguage }?.second ?: "Automático",
                    onOk = { showLanguageDialog = true },
                ),
                SRow("Gestionar grupos de TV", groupSummary("groups_live", settings.hiddenLiveGroups + settings.hiddenGroups), onOk = { subView = "groups_live"; rowIndex = 0 }),
                SRow("Gestionar grupos de películas", groupSummary("groups_movie", settings.hiddenMovieGroups), onOk = { subView = "groups_movie"; rowIndex = 0 }),
                SRow("Gestionar grupos de series", groupSummary("groups_series", settings.hiddenSeriesGroups), onOk = { subView = "groups_series"; rowIndex = 0 }),
                onOff("Abrir el último canal al iniciar", settings.openLastChannel) { v -> update { it.copy(openLastChannel = v) } },
                onOff("Pasar al siguiente canal si falla", settings.autoNextChannel) { v -> update { it.copy(autoNextChannel = v) } },
                option("Ahorro de pantalla OLED", listOf(0 to "Desactivado", 5 to "5 min", 10 to "10 min", 20 to "20 min"), settings.screensaverMinutes) { v -> update { it.copy(screensaverMinutes = v) } },
                SRow("Copia de seguridad (USB)", kind = Kind.ACTION, onOk = { exportLauncher.launch("nebulatv-backup.json") }),
                SRow("Restaurar copia (USB)", kind = Kind.ACTION, onOk = { importLauncher.launch(arrayOf("application/json", "*/*")) }),
                SRow("Borrar caché de imágenes", kind = Kind.ACTION, onOk = {
                    val loader = coil.Coil.imageLoader(context)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                    notify("Caché de imágenes borrada")
                }),
                SRow(
                    if (downloading) "Descargando APK y ZIP…" else "Descargar actualización / Exportar APK y ZIP",
                    "Guardar en Download/NebulaTV", kind = Kind.ACTION,
                    onOk = { startUpdateDownload() },
                ),
                )
            }
            1 -> buildList { // Listas
                playlists.forEach { p ->
                    val counts = catalogCounts[p.id] ?: com.jyan.nebulatv.data.db.CatalogCounts(0,0,0)
                    val expires = p.expiresAt?.takeIf { it > 0L }?.let { java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault()).format(java.util.Date(it)) } ?: tr("No disponible")
                    add(SRow(p.name.ifBlank { tr("Lista") }, trf("{0} canales · {1} películas · {2} series · Caduca: {3}", counts.live, counts.movies, counts.series, expires), rawTitle = true, onOk = { go(Screen.LISTS) }))
                }
                add(SRow("Añadir lista Xtream Codes", kind = Kind.ACTION, onOk = { go(Screen.LISTS, "XTREAM") }))
                add(SRow("Añadir lista M3U (URL)", kind = Kind.ACTION, onOk = { go(Screen.LISTS, "M3U_URL") }))
                add(SRow("Añadir lista M3U (archivo USB)", kind = Kind.ACTION, onOk = { go(Screen.LISTS, "M3U_FILE") }))
                add(SRow("Añadir portal MAC / MAG", kind = Kind.ACTION, onOk = { go(Screen.LISTS, "STALKER") }))
                add(SRow("Editar o eliminar listas", kind = Kind.ACTION, onOk = { go(Screen.LISTS) }))
                add(SRow("Última actualización", lastUpdatedLabel, kind = Kind.INFO))
                add(SRow(if (downloading) "Actualizando…" else "Actualizar lista", "Elegir lista y secciones", kind = Kind.ACTION, onOk = {
                    if (playlists.isEmpty()) container.repository.notify("No hay lista guardada")
                    else showScopeDialog = true
                }))
                add(SRow("Borrar lista guardada", "Mantiene usuario, contraseña y ajustes", kind = Kind.ACTION, onOk = {
                    io.launch { container.repository.clearAllCatalog() }
                }))
            }
            2 -> listOf( // EPG
                SRow("URL de EPG externa", settings.epgUrl.ifBlank { "Usar la de la lista" }, onOk = {
                    keyboard.target = KeyboardTarget(tr("URL de EPG (XMLTV)"), settings.epgUrl) { v -> update { it.copy(epgUrl = v) } }
                }),
                SRow("Actualizar EPG ahora", kind = Kind.ACTION, onOk = { io.launch { container.catalog.refreshEpg() } }),
                option("Actualización automática", listOf(1 to "Cada hora", 3 to "Cada 3 horas", 6 to "Cada 6 horas", 12 to "Cada 12 horas", 24 to "Cada día"), settings.epgAutoUpdateHours) { v -> update { it.copy(epgAutoUpdateHours = v) } },
                option("Horas visibles en la guía", listOf(2 to "2 horas", 3 to "3 horas", 4 to "4 horas"), if (settings.epgHours in 2..4) settings.epgHours else 3) { v -> update { it.copy(epgHours = v) } },
                SRow(
                    "Desfase horario de la guía", tzLabel(settings.timezoneOffsetMinutes),
                    onLeft = { update { it.copy(timezoneOffsetMinutes = (it.timezoneOffsetMinutes - 30).coerceAtLeast(-720)) } },
                    onRight = { update { it.copy(timezoneOffsetMinutes = (it.timezoneOffsetMinutes + 30).coerceAtMost(720)) } },
                ),
                SRow("Restablecer desfase de la guía", kind = Kind.ACTION, onOk = {
                    update { it.copy(timezoneOffsetMinutes = 0) }
                    notify("Desfase de la guía restablecido")
                }),
                SRow("Borrar caché de EPG", kind = Kind.ACTION, onOk = {
                    io.launch {
                        listOf("epg_cache.json", "epg_cache.bak", "epg_cache.tmp").forEach {
                            java.io.File(context.filesDir, it).delete()
                        }
                        container.repository.setEpg(emptyMap())
                        withContext(Dispatchers.Main) { notify("Caché de EPG borrada") }
                    }
                }),
            )
            3 -> listOf( // Apariencia
                option("Tamaño de la interfaz", listOf("AUTO" to "Automático", "MUY_PEQUENO" to "Muy pequeño", "PEQUENO" to "Pequeño", "MEDIO" to "Medio", "GRANDE" to "Grande", "MUY_GRANDE" to "Muy grande"), settings.uiScale) { v -> update { it.copy(uiScale = v) } },
                option("Tamaño del texto de la guía", listOf("PEQUEÑO" to "Pequeño", "MEDIANO" to "Mediano", "GRANDE" to "Grande"), settings.epgFontSize) { v -> update { it.copy(epgFontSize = v) } },
                onOff("Mostrar número de canal", settings.showChannelNumber) { v -> update { it.copy(showChannelNumber = v) } },
                option("Relación de aspecto", listOf("AUTO" to "Automática", "16:9" to "16:9", "4:3" to "4:3", "ZOOM" to "Zoom", "ESTIRAR" to "Estirar"), settings.aspectRatio) { v -> update { it.copy(aspectRatio = v) } },
            )
            4 -> listOf( // Reproducción
                option("Tamaño del buffer", Buffers, settings.bufferSeconds.let { v -> Buffers.map { it.first }.minByOrNull { kotlin.math.abs(it - v) } ?: 5 }) { v ->
                    update { it.copy(bufferSeconds = v, bufferMs = v * 1000, bufferUserSet = true) }; container.player.applySettings()
                },
                SRow(
                    "Descodificador de vídeo",
                    kind = Kind.CHOICES,
                    choices = decoderOptions,
                    selectedChoice = settings.decoder.uppercase(),
                    onChoose = { selectDecoder(it) },
                    onLeft = {
                        val keys = decoderOptions.map { it.first }
                        val i = keys.indexOf(settings.decoder.uppercase()).let { if (it < 0) 0 else it }
                        selectDecoder(keys[(i - 1).mod(keys.size)])
                    },
                    onRight = {
                        val keys = decoderOptions.map { it.first }
                        val i = keys.indexOf(settings.decoder.uppercase()).let { if (it < 0) 0 else it }
                        selectDecoder(keys[(i + 1).mod(keys.size)])
                    },
                    onOk = {
                        val keys = decoderOptions.map { it.first }
                        val i = keys.indexOf(settings.decoder.uppercase()).let { if (it < 0) 0 else it }
                        selectDecoder(keys[(i + 1).mod(keys.size)])
                    },
                ),
                onOff("Aceleración por hardware", settings.hardwareAcceleration) { v -> update { it.copy(hardwareAcceleration = v) }; container.player.applySettings() },
                onOff("Auto frame rate (AFR)", settings.autoFrameRate) { v -> update { it.copy(autoFrameRate = v) }; container.player.applySettings() },
                onOff("Audio passthrough", settings.audioPassthrough) { v -> update { it.copy(audioPassthrough = v) }; container.player.applySettings() },
                option("Calidad por defecto", listOf("AUTO" to "Automática", "SD" to "SD (576p)", "HD" to "HD (720p)", "FHD" to "Full HD (1080p)", "4K" to "4K"), settings.quality) { v ->
                    update { it.copy(quality = v) }; container.player.applyQuality()
                },
                onOff("Limitar a 1080p (menos calor)", settings.limit1080p) { v -> update { it.copy(limit1080p = v) }; container.player.applyQuality() },
                onOff("Anti-freeze (reconectar si se congela)", settings.antiFreeze) { v -> update { it.copy(antiFreeze = v) } },
                option("Idioma de audio", Languages, settings.audioLanguage) { v -> update { it.copy(audioLanguage = v) }; container.player.applySettings() },
                onOff("Subtítulos activados por defecto", settings.subtitlesEnabled) { v -> update { it.copy(subtitlesEnabled = v) }; container.player.applySettings() },
                option("Idioma de subtítulos", Languages, settings.subtitleLanguage) { v -> update { it.copy(subtitleLanguage = v) }; container.player.applySettings() },
                SRow(
                    "Sincronización audio/vídeo", "$audioDelay ms",
                    onLeft = { audioDelay = (audioDelay - 100).coerceAtLeast(-2000) },
                    onRight = { audioDelay = (audioDelay + 100).coerceAtMost(2000) },
                    onOk = { container.player.applyAvSync(audioDelay) },
                ),
                SRow(
                    "Desfase de subtítulos", "${settings.subtitleOffsetMs} ms",
                    onLeft = { update { it.copy(subtitleOffsetMs = (it.subtitleOffsetMs - 100).coerceAtLeast(-5000)) }; container.player.applySettings() },
                    onRight = { update { it.copy(subtitleOffsetMs = (it.subtitleOffsetMs + 100).coerceAtMost(5000)) }; container.player.applySettings() },
                    onOk = { update { it.copy(subtitleOffsetMs = 0) }; container.player.applySettings() },
                ),
                option("Estilo de subtítulos", listOf(
                    "BLANCO|28|NEGRO|NINGUNO" to "Blanco",
                    "AMARILLO|28|NEGRO|NINGUNO" to "Amarillo",
                    "BLANCO|28|NEGRO|CONTORNO" to "Contorno",
                    "BLANCO|28|NINGUNO|SOMBRA" to "Sombra",
                    "BLANCO|40|FONDO|NINGUNO" to "Fondo negro",
                ), settings.subtitleStyle) { v -> update { it.copy(subtitleStyle = v) }; container.player.applySettings() },
                // Tamaño de subtítulos: 1–100 % del tamaño base del reproductor interno.
                // Se aplica al instante porque SharedVideo observa subtitleSize.
                SRow(
                    "Tamaño de subtítulos",
                    "${settings.subtitleSize.toInt().coerceIn(1, 100)} %",
                    kind = Kind.SLIDER,
                    onLeft = { setSubtitlePercent(settings.subtitleSize - 1f) },
                    onRight = { setSubtitlePercent(settings.subtitleSize + 1f) },
                    onOk = { setSubtitlePercent(settings.subtitleSize + 1f) },
                    sliderValue = settings.subtitleSize,
                    sliderMin = 1f,
                    sliderMax = 100f,
                    onSlider = { setSubtitlePercent(it) },
                ),
                SRow(
                    "Posición de subtítulos", trf("{0}% desde abajo", settings.subtitleBottom),
                    onLeft = { update { it.copy(subtitleBottom = (it.subtitleBottom + 2).coerceIn(2, 40)) } },
                    onRight = { update { it.copy(subtitleBottom = (it.subtitleBottom - 2).coerceIn(2, 40)) } },
                    onOk = { update { it.copy(subtitleBottom = 12) } },
                ),
                option("Reproductor", listOf("INTERNAL" to "Interno", "EXTERNAL" to "Externo"), settings.playerMode) { v -> update { it.copy(playerMode = v) } },
                option("Aplicación externa", ExternalPlayer.targets.map { it.label to it.label }, settings.externalPlayer) { v -> update { it.copy(externalPlayer = v) } },
                SRow("Medir red y limitar calidad", kind = Kind.ACTION, onOk = {
                    io.launch {
                        val result = SpeedTest.measure()
                        withContext(Dispatchers.Main) {
                            container.player.applyNetworkCap(result.downloadMbps)
                            notify("Red ${String.format("%.1f", result.downloadMbps)} Mbps — límite aplicado")
                        }
                    }
                }),
            )
            5 -> listOf( // Mando a distancia
                option("Velocidad de la rueda del ratón", listOf("LENTO" to "Lenta", "NORMAL" to "Normal", "RÁPIDO" to "Rápida"), settings.mouseSpeed) { v -> update { it.copy(mouseSpeed = v) } },
                onOff("Clic derecho = Atrás", settings.rightClickBack) { v -> update { it.copy(rightClickBack = v) } },
                SRow("Atajos", "↑↓ canal · ←→ guía · OK pantalla completa", kind = Kind.INFO),
                SRow("Menú / ★", "Añadir o quitar de favoritos", kind = Kind.INFO),
                SRow("Atrás", "Volver / cerrar", kind = Kind.INFO),
            )
            6 -> listOf( // Control parental
                SRow("Perfiles (infantil, PIN, categorías bloqueadas)", kind = Kind.ACTION, onOk = { go(Screen.PROFILES) }),
                // El PIN se configura aquí, de forma opcional. Nunca se muestra su valor.
                SRow("PIN global (opcional)", if (settings.pin.isBlank()) "Desactivado · configure un PIN de 4 dígitos" else "Activado · 4 dígitos", onOk = {
                    keyboard.target = KeyboardTarget(tr("Nuevo PIN global (4 dígitos)"), "") { v -> pinDraft = v.filter { c -> c.isDigit() }.take(4) }
                }),
                SRow("Guardar PIN global", if (pinDraft.isBlank()) "Introduzca 4 dígitos" else "•••• (oculto)", kind = Kind.ACTION, onOk = {
                    if (pinDraft.length == 4) {
                        update { it.copy(pin = com.jyan.nebulatv.util.hashPin(pinDraft)) }; pinDraft = ""; notify("PIN global guardado")
                    } else notify("El PIN debe tener 4 dígitos")
                }),
                SRow("Quitar PIN global", kind = Kind.ACTION, onOk = { update { it.copy(pin = "") }; notify("PIN global eliminado") }),
            )
            7 -> listOf( // Otro
                SRow("API key TMDB", settings.tmdbApiKey.ifBlank { "Sin clave · sinopsis ampliada" }, onOk = {
                    keyboard.target = KeyboardTarget(tr("API key de TMDB (themoviedb.org)"), settings.tmdbApiKey) { v ->
                        update { it.copy(tmdbApiKey = v.trim()) }
                    }
                }),
                SRow("API key OMDb", settings.omdbApiKey.ifBlank { "Sin clave · respaldo de sinopsis" }, onOk = {
                    keyboard.target = KeyboardTarget(tr("API key de OMDb (omdbapi.com)"), settings.omdbApiKey) { v ->
                        update { it.copy(omdbApiKey = v.trim()) }
                    }
                }),
                SRow("Sinopsis de películas", "Xtream → M3U → TMDB → OMDb", kind = Kind.INFO),
                SRow("URL de actualizaciones", settings.updateBaseUrl.ifBlank { UpdateDownloader.DEFAULT_BASE_URL }, onOk = {
                    keyboard.target = KeyboardTarget(
                        tr("Base del último Release (termina en /download)"),
                        settings.updateBaseUrl.ifBlank { UpdateDownloader.DEFAULT_BASE_URL },
                    ) { v -> update { it.copy(updateBaseUrl = v.trim()) } }
                }),
                SRow("Red", "${net.type} · IP ${net.ip}", kind = Kind.INFO),
                SRow(if (testing) "Probando…" else "Probar mi conexión", speed?.let { "${it.rating.label} · ${String.format("%.1f", it.downloadMbps)} Mbps · ${it.pingMs} ms" } ?: "", kind = Kind.ACTION, onOk = {
                    if (!testing) { testing = true; io.launch { speed = SpeedTest.measure(); testing = false } }
                }),
                // Justo debajo: velocidad del SERVIDOR del proveedor. Si hay una
                // lista en edición se usa esa (desde Listas); si no, la activa.
                SRow(
                    if (testingProvider) "Probando el proveedor…" else "Probar velocidad del proveedor",
                    providerSpeed?.let { "${it.rating.label} · ${it.summary()}" }
                        ?: "Ping, respuesta, Mbps y parámetros del servidor activo",
                    kind = Kind.ACTION,
                    onOk = {
                        if (!testingProvider) {
                            testingProvider = true
                            io.launch {
                                val target = container.repository.activePlaylists().firstOrNull()
                                    ?: container.repository.playlists.value.firstOrNull()
                                val result = ProviderSpeedTest.measure(target)
                                withContext(Dispatchers.Main) {
                                    providerSpeed = result
                                    testingProvider = false
                                    notify(result.detail())
                                }
                            }
                        }
                    },
                ),
                SRow("Copiar informe de errores", kind = Kind.ACTION, onOk = {
                    val ok = CrashReporter.copyLastReportToClipboard(context)
                    notify(if (ok) "Informe copiado al portapapeles" else "No hay informe de errores guardado")
                }),
            )
            else -> { // Acerca de
                val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
                listOf(
                    SRow("Unique TV Player", trf("Versión {0}", version), kind = Kind.INFO),
                    SRow(
                        "Licencia",
                        when {
                            entitlement.pro -> "Pro activo"
                            entitlement.trialActive -> trf("Prueba: quedan {0} h", entitlement.hoursLeft)
                            else -> "Prueba terminada · Desbloquear Pro"
                        },
                        kind = Kind.ACTION,
                        onOk = { nav.go(Screen.PRO) },
                    ),
                    SRow(tr("Síguenos"), kind = Kind.HEADER),
                    SRow("Facebook · Unique TV Player", kind = Kind.ACTION, onOk = {
                        openUrlSafe(context, "https://www.facebook.com/people/Unique-IPTV-Player/61597807441661/")
                    }),
                    SRow("YouTube · @uniquetvplayer", kind = Kind.ACTION, onOk = {
                        openUrlSafe(context, "https://www.youtube.com/@uniquetvplayer")
                    }),
                    SRow("Instagram · @uniquetvplayer", kind = Kind.ACTION, onOk = {
                        openUrlSafe(context, "https://www.instagram.com/uniquetvplayer/")
                    }),
                    SRow("Autoría", "Creador Juan Francisco D.", kind = Kind.INFO),
                    SRow("Soporte", "unique.tv.player@hotmail.com", kind = Kind.INFO),
                    SRow(
                        "Qué es",
                        "Reproductor IPTV para dispositivos compatibles con Android, incluidos Android TV y TV boxes, " +
                            "diseñado para organizar y reproducir listas proporcionadas por el usuario.",
                        kind = Kind.INFO,
                    ),
                    SRow(
                        "Compatibilidad",
                        "Funciona en Android TV y TV boxes compatibles con Android. No se garantiza el funcionamiento " +
                            "en todos los equipos: depende de la versión de Android, del decodificador de vídeo y de la red.",
                        kind = Kind.INFO,
                    ),
                    SRow(
                        "Funciones",
                        "Reproducción, organización de listas, favoritos, EPG, perfiles y controles de reproducción.",
                        kind = Kind.INFO,
                    ),
                    SRow(
                        "Aviso legal",
                        "UNIQUE TV PLAYER no proporciona, vende, aloja ni distribuye listas IPTV, canales, películas o series. " +
                            "El usuario debe añadir sus propias fuentes y asegurarse de disponer de los derechos y autorizaciones necesarios para acceder a su contenido.",
                        kind = Kind.INFO,
                    ),
                    SRow("Contenido incluido", "La aplicación no incluye canales ni suscripciones.", kind = Kind.INFO),
                    SRow("Experiencia", "Una experiencia moderna, personalizable y centrada en el usuario para Android TV.", kind = Kind.INFO),
                    SRow("Dispositivo", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}", kind = Kind.INFO),
                    SRow("Diagnóstico", "Buffer ${settings.bufferSeconds} s · ${settings.decoder} · AFR ${if (settings.autoFrameRate) "sí" else "no"} · passthrough ${if (settings.audioPassthrough) "sí" else "no"}", kind = Kind.INFO),
                )
            }
        }
    }

    val rows = rowsFor(cat)
    val safeRow = rowIndex.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
    val title = when (subView) {
        "groups_live" -> tr("Gestionar grupos · TV")
        "groups_movie" -> tr("Gestionar grupos · Películas")
        "groups_series" -> tr("Gestionar grupos · Series")
        else -> categories[cat]
    }

    LaunchedEffect(Unit) { focus.requestFocus() }
    DisposableEffect(focus) {
        nav.contentFocus = focus
        onDispose { if (nav.contentFocus === focus) nav.contentFocus = null }
    }
    LaunchedEffect(safeRow, subView, cat) { rowsState.ensureShown(safeRow) }
    LaunchedEffect(cat) { catState.ensureShown(cat) }
    LaunchedEffect(settings.audioDelayMs) { audioDelay = settings.audioDelayMs }

    // Atrás: primero cierra el subpanel, luego vuelve a las categorías; después deja actuar a la navegación general.
    BackHandler(enabled = subView.isNotEmpty() || zone == 1) {
        if (subView.isNotEmpty()) { subView = ""; rowIndex = 0 } else zone = 0
    }

    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (zone == 0) { cat = (cat - 1).coerceAtLeast(0); rowIndex = 0; subView = "" }
                        else rowIndex = (safeRow - 1).coerceAtLeast(0)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (zone == 0) { cat = (cat + 1).coerceAtMost(categories.lastIndex); rowIndex = 0; subView = "" }
                        else rowIndex = (safeRow + 1).coerceAtMost(rows.lastIndex)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (zone == 1) {
                            val left = rows.getOrNull(safeRow)?.onLeft
                            if (left != null) left() else if (subView.isNotEmpty()) { subView = ""; rowIndex = 0 } else zone = 0
                            true
                        } else {
                            // ← desde la primera columna vuelve al carril, sin perder el foco.
                            val rail = nav.railFocus
                            if (rail != null) { runCatching { rail.requestFocus() }; true } else false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (zone == 0) { zone = 1; rowIndex = 0 }
                        else rows.getOrNull(safeRow)?.onRight?.invoke()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        if (zone == 0) { zone = 1; rowIndex = 0 } else rows.getOrNull(safeRow)?.let { if (it.kind != Kind.INFO && it.kind != Kind.HEADER) it.onOk() }
                        true
                    }
                    else -> false
                }
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            // Columna izquierda: categorías
            Column(Modifier.weight(0.34f).fillMaxHeight().background(CatBg).padding(top = 14.dp)) {
                Text(tr("Opciones"), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, bottom = 10.dp))
                LazyColumn(state = catState) {
                    itemsIndexed(categories) { i, name ->
                        val active = i == cat
                        val focused = active && zone == 0
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (focused) Color(0xFF2E7DFF) else if (active) Color(0x22FFFFFF) else Color.Transparent)
                                .combinedClickable(onClick = { cat = i; rowIndex = 0; subView = ""; zone = 1 }),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                name,
                                color = Color.White,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 14.dp),
                            )
                        }
                    }
                }
            }

            // Panel derecho: ajustes de la categoría
            Column(Modifier.weight(0.66f).fillMaxHeight().background(PanelBg)) {
                Box(Modifier.fillMaxWidth().height(84.dp).background(Header), contentAlignment = Alignment.CenterStart) {
                    Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 28.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(state = rowsState, modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(rows) { i, row ->
                            SettingRow(
                                row = row,
                                focused = zone == 1 && i == safeRow,
                                onClick = {
                                    rowIndex = i; zone = 1
                                    if (row.kind != Kind.INFO && row.kind != Kind.HEADER) row.onOk()
                                },
                            )
                        }
                    }
                    if (rowsState.canScrollForward || rowsState.canScrollBackward) {
                        Text(
                            (if (rowsState.canScrollBackward) "▲" else "") + (if (rowsState.canScrollForward) "▼" else ""),
                            color = Soft,
                            fontSize = 18.sp,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x66000000)).padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
    if (showLanguageDialog) {
        LanguageDialog(
            current = settings.uiLanguage,
            onDismiss = { showLanguageDialog = false },
            onPick = { v ->
                showLanguageDialog = false
                // 1) interfaz  2) Configuración General  3) etiquetas del reproductor
                update { it.copy(uiLanguage = v) }
                com.jyan.nebulatv.util.UiLocale.save(context, v)
                (context as? android.app.Activity)?.let { com.jyan.nebulatv.util.UiLocale.apply(it, v) }
            },
        )
    }
    if (showScopeDialog) {
        com.jyan.nebulatv.ui.components.CatalogScopeDialog(
            playlists = playlists,
            onDismiss = { showScopeDialog = false },
            onConfirm = { playlist, scope ->
                showScopeDialog = false
                notify(trf("Actualizando {0}: {1}", playlist.name, tr(scopeLabel(scope))))
                io.launch { container.catalog.reloadFromScratch(playlist, scope) }
            },
        )
    }
    BigKeyboardDialog(keyboard)
}

/** Selector de idioma: ventanilla con scroll vertical, nunca ciclos con clics. */
@Composable
private fun LanguageDialog(current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(560.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(PanelBg)
                .padding(20.dp),
        ) {
            Text(tr("Idioma de la interfaz"), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(Languages) { (value, label) ->
                    BigButton(
                        label + if (value == current) "  ✓" else "",
                        { onPick(value) },
                        Modifier.fillMaxWidth(),
                        primary = value == current,
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

private fun scopeLabel(scope: Set<String>): String = when (scope) {
    setOf("live") -> "solo TV"
    setOf("movie") -> "solo películas"
    setOf("series") -> "solo series"
    else -> "todo"
}

private suspend fun LazyListState.ensureShown(target: Int) {
    val visible = layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) { scrollToItem(target.coerceAtLeast(0)); return }
    val first = visible.first().index
    val last = visible.last().index
    when {
        target <= first -> scrollToItem((target - 1).coerceAtLeast(0))
        target >= last -> scrollToItem((target - (visible.size - 2)).coerceAtLeast(0))
    }
}

@OptIn(ExperimentalFoundationApi::class)

private fun openUrlSafe(context: android.content.Context, url: String) {
    val ok = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
    if (!ok) Toast.makeText(context, com.jyan.nebulatv.util.tr("No se encontró navegador para abrir el enlace"), Toast.LENGTH_SHORT).show()
}
@Composable
private fun SettingRow(row: SRow, focused: Boolean, onClick: () -> Unit) {
    if (row.kind == Kind.HEADER) {
        Text(if (row.rawTitle) row.title else tr(row.title), color = SwitchOn, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 28.dp, top = 16.dp, bottom = 6.dp))
        return
    }
    if (row.kind == Kind.SLIDER && row.sliderValue != null) {
        val value = row.sliderValue
        val span = (row.sliderMax - row.sliderMin).coerceAtLeast(1f)
        val fraction = ((value - row.sliderMin) / span).coerceIn(0f, 1f)
        val percent = value.toInt().coerceIn(row.sliderMin.toInt(), row.sliderMax.toInt())
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (focused) RowFocus else Color.Transparent)
                .border(if (focused) 2.dp else 0.dp, if (focused) Color(0xFFAEB7C6) else Color.Transparent, RoundedCornerShape(8.dp))
                .combinedClickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr(row.title), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(
                    if (focused) "◀  $percent %  ▶" else "$percent %",
                    color = Soft, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .pointerInput(row.sliderMin, row.sliderMax, row.onSlider) {
                        detectTapGestures { pos ->
                            val width = size.width.coerceAtLeast(1)
                            val f = (pos.x / width).coerceIn(0f, 1f)
                            val raw = row.sliderMin + f * span
                            row.onSlider?.invoke((raw + 0.5f).toInt().toFloat().coerceIn(row.sliderMin, row.sliderMax))
                        }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x33FFFFFF)))
                Box(Modifier.fillMaxWidth(fraction.coerceAtLeast(0.01f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (focused) Color(0xFF4FC3F7) else Color(0xFF2E7DFF)))
            }
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) RowFocus else Color.Transparent)
            .border(if (focused) 2.dp else 0.dp, if (focused) Color(0xFFAEB7C6) else Color.Transparent, RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (row.rawTitle) row.title else tr(row.title), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (row.kind == Kind.CHOICES) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.choices.forEach { (key, label) ->
                        val selected = key == row.selectedChoice
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) Color(0xFF2E7DFF) else Color(0x22FFFFFF))
                                .border(
                                    if (selected) 2.dp else 1.dp,
                                    if (selected) Color(0xFF9F8BFF) else Color(0x33FFFFFF),
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable { row.onChoose?.invoke(key) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                tr(label),
                                color = if (selected) Color.White else Soft,
                                fontSize = 16.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            } else if (row.kind != Kind.SWITCH && row.value.isNotBlank()) {
                Text(
                    (if (focused && (row.onLeft != null || row.onRight != null)) "◀  ${tr(row.value)}  ▶" else tr(row.value)),
                    color = Soft, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (row.kind == Kind.SWITCH) {
            Box(
                Modifier
                    .width(56.dp)
                    .height(28.dp)
                    .clip(CircleShape)
                    .background(if (row.on) Color(0x884FC3F7) else Color(0x55FFFFFF)),
                contentAlignment = if (row.on) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Box(Modifier.padding(2.dp).size(24.dp).clip(CircleShape).background(if (row.on) SwitchOn else Color.White))
            }
        }
    }
}
