package com.jyan.nebulatv.ui.screens

import android.util.Log
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.LiveSnapshot
import com.jyan.nebulatv.data.OrderSection
import com.jyan.nebulatv.data.toSnap
import com.jyan.nebulatv.data.applyManualOrder
import com.jyan.nebulatv.data.db.ChannelGroup
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.Program
import com.jyan.nebulatv.data.model.playHeaders
import com.jyan.nebulatv.player.ExternalPlayer
import com.jyan.nebulatv.player.PlayItem
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.components.TvActionDialog
import com.jyan.nebulatv.ui.components.VideoSlot
import com.jyan.nebulatv.util.tr
import com.jyan.nebulatv.util.CountryMapper
import com.jyan.nebulatv.util.CountryResolver
import com.jyan.nebulatv.util.formatClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Paleta tomada de las fotos de referencia (guía de canales sobre azul noche).
private val ScreenBg = Color(0xFF0D1422)
private val CellBg = Color(0xFF1C2A47)
private val CellText = Color(0xFFFFFFFF)
private val CellSelected = Color(0xFFA9AFB9)
private val CellFocused = Color(0xFF454D5C)
private val GroupFocusBg = Color(0xFF454D5C)
private val Muted = Color(0xFFB8BEC9)
private val NowLine = Color(0xFFCFE3FF)
private val Accent = Color(0xFF4FC3F7)

private const val HALF_HOUR = 30 * 60_000L
// Más ancho para el nombre completo del canal: las casillas horarias de la
// derecha se reparten el resto (weight) y se estrechan en consecuencia.
private const val NAME_COL_DP = 400
private const val ROW_DP = 66

private class Cell(val start: Long, val end: Long, val title: String, val real: Boolean)

/** Convierte la programación en celdas contiguas dentro de la ventana visible, rellenando huecos con "Sin información". */
private fun cellsFor(programs: List<Program>, windowStart: Long, windowEnd: Long): List<Cell> {
    val out = ArrayList<Cell>()
    var cursor = windowStart
    for (p in programs) {
        if (p.end <= windowStart || p.start >= windowEnd) continue
        val s = maxOf(p.start, windowStart)
        val e = minOf(p.end, windowEnd)
        if (s > cursor) out += Cell(cursor, s, "Sin información", false)
        if (e > s) out += Cell(s, e, p.title.ifBlank { "Sin título" }, true)
        cursor = maxOf(cursor, e)
    }
    if (cursor < windowEnd) out += Cell(cursor, windowEnd, "Sin información", false)
    return out
}

/** Mantiene visible el elemento seleccionado con el mando. */
private suspend fun LazyListState.ensureVisible(target: Int) {
    val visible = layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) {
        scrollToItem(target.coerceAtLeast(0))
        return
    }
    val first = visible.first().index
    val last = visible.last().index
    when {
        target <= first -> scrollToItem((target - 1).coerceAtLeast(0))
        target >= last -> scrollToItem((target - (visible.size - 2)).coerceAtLeast(0))
    }
}

/**
 * TV en vivo con la disposición de las fotos: columna de grupos | vista previa + ficha | guía EPG con línea de hora.
 * Mando: ←/→ cambia de zona o desplaza la guía en el tiempo, ↑/↓ recorre, OK abre pantalla completa.
 * Ratón: clic selecciona, doble clic abre, rueda desplaza y el cursor en el borde de la pantalla desplaza solo.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiveTvScreen(nav: AppNav, container: AppContainer) {
    val ready by container.repository.ready.collectAsState()
    val building by container.repository.catalogBuilding.collectAsState()
    val catalogVersion by container.repository.catalogVersion.collectAsState()
    val playlists by container.repository.playlists.collectAsState()
    val activeIds by container.repository.activeIds.collectAsState()
    val profiles by container.repository.profiles.collectAsState()
    val settings by container.settings.flow.collectAsState()
    val entitlement by container.entitlement.state.collectAsState()
    // Prueba terminada: solo se muestra el primer canal del primer grupo.
    val limited = entitlement.expired
    val programsMap by container.repository.programs.collectAsState()
    val status by container.player.status.collectAsState()
    val density = LocalDensity.current
    val context = LocalContext.current
    var actionChannel by remember { mutableStateOf<Channel?>(null) }
    // Punto 9: orden manual de grupos y canales.
    val manualOrder by container.repository.manualOrder.collectAsState()
    var actionGroupName by remember { mutableStateOf("") }
    var actionGroupKey by remember { mutableStateOf("") }

    // Foto de lo último visto: se pinta ya, mientras Room se abre y refresca.
    val snap = remember {
        container.snapshots.live?.takeIf { it.signature == container.snapshots.signature(container.settings.current) }
    }
    var zone by remember { mutableStateOf(2) } // 1 grupos, 2 guía
    var groupIndex by remember { mutableStateOf(snap?.groupIndex ?: 0) }
    var channelIndex by remember { mutableStateOf(snap?.channelIndex ?: 0) }
    var timeShiftMin by remember { mutableStateOf(0) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var timeWidthPx by remember { mutableStateOf(0) }
    var edgeY by remember { mutableStateOf(0) }
    val groupsState = rememberLazyListState()
    val channelsState = rememberLazyListState()
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val hidden = settings.hiddenLiveGroups + settings.hiddenGroups
    val profile = profiles.firstOrNull { it.id == settings.activeProfileId }
        ?: profiles.firstOrNull() ?: container.repository.currentProfile()
    val favoriteIds = profile.favorites
    val recentIds = profile.recentChannels
    val groups by produceState(
        snap?.groups?.map { it.toGroup() }.orEmpty(),
        ready, catalogVersion, hidden, favoriteIds, recentIds, playlists, activeIds, manualOrder,
    ) {
        if (!ready) return@produceState
        val activeLists = container.repository.activePlaylistList()
        // I: con dos o más listas activas cada una es una sección propia (lista · grupo).
        // Nunca se mezclan canales de servidores distintos en la misma sección.
        // Punto 9: se respeta el orden manual guardado (si existe).
        val base = if (activeLists.size >= 2) {
            activeLists.flatMap { p ->
                val mapped = container.repository.liveGroupsForPlaylist(p.id).map { g ->
                    g.copy(name = "${p.name} · ${g.name}", kind = "PL:${p.id}")
                }
                applyManualOrder(mapped, container.repository.orderFor(OrderSection.LIVE_GROUPS, p.id)) { it.name }
            }
        } else {
            val mapped = withContext(Dispatchers.IO) { container.repository.liveGroups() }
            applyManualOrder(mapped, container.repository.orderFor(OrderSection.LIVE_GROUPS, "")) { it.name }
        }
        // ★ FAVORITOS y ▶ VISTOS RECIENTEMENTE encabezan la columna de grupos.
        // El contador y la lista salen de la MISMA resolución contra Room: solo cuentan
        // canales en vivo reales. La caché ligera y la última foto solo aportan metadatos
        // para recuperar un favorito cuyo id cambió al renovar la lista; nunca inventan filas.
        val profileId = profile.id
        val hints = snap?.channels.orEmpty()
        val favoriteChannels = container.repository.resolveQuickChannels(favoriteIds, profileId, "FAV_LIST", hints)
        val recentChannels = container.repository.resolveQuickChannels(recentIds, profileId, "RECENT_LIST", hints)
        value = buildList {
            if (favoriteChannels.isNotEmpty()) {
                add(ChannelGroup("★ FAVORITOS", emptyList(), "", favoriteChannels.size, kind = "FAV", ids = favoriteChannels.map { it.id }))
            }
            if (recentChannels.isNotEmpty()) {
                add(ChannelGroup("▶ VISTOS RECIENTEMENTE", emptyList(), "", recentChannels.size, kind = "RECENT", ids = recentChannels.map { it.id }))
            }
            addAll(base)
        }
        Log.d(
            "FAV_DEBUG",
            "guardados=${favoriteIds.size} encontrados=${favoriteChannels.size} " +
                "estado=grupos ready=$ready building=$building grupos=${value.size}",
        )
    }
    val favorites = favoriteIds.toSet()
    val safeGroup = if (limited) 0 else groupIndex.coerceIn(0, (groups.size - 1).coerceAtLeast(0))

    // Se pagina por grupo: primero 300 canales y se amplía solo al acercarse
    // al final. Nunca se mantiene el catálogo completo en memoria.
    var loadedChannels by remember { mutableStateOf(snap?.channels.orEmpty()) }
    var channelTotal by remember { mutableStateOf(snap?.total ?: 0) }
    // Clave estable del grupo para su orden manual de canales.
    fun channelOrderKey(group: ChannelGroup?): String {
        if (group == null) return ""
        val pid = if (group.kind.startsWith("PL:")) group.kind.removePrefix("PL:") else ""
        return "$pid::${group.rawGroups.firstOrNull() ?: group.name}"
    }
    LaunchedEffect(safeGroup, groups, catalogVersion, manualOrder, ready) {
        if (!ready) return@LaunchedEffect
        val group = groups.getOrNull(safeGroup)
        val playlistId = group?.kind?.takeIf { it.startsWith("PL:") }?.removePrefix("PL:").orEmpty()
        val order = container.repository.orderFor(OrderSection.LIVE_CHANNELS, channelOrderKey(group))
        when {
            group != null && (group.kind == "FAV" || group.kind == "RECENT") -> {
                // Mismo origen que el contador del grupo (resolveQuickChannels): nunca divergen.
                val kind = if (group.kind == "FAV") "FAV_LIST" else "RECENT_LIST"
                val profileId = container.repository.currentProfile().id
                val resolved = container.repository.resolveQuickChannels(group.ids, profileId, kind, snap?.channels.orEmpty())
                loadedChannels = resolved
                channelTotal = resolved.size
                if (group.kind == "FAV") {
                    Log.d(
                        "FAV_DEBUG",
                        "guardados=${favoriteIds.size} encontrados=${resolved.size} " +
                            "estado=FAV_visible grupo=${safeGroup}/${groups.size} total=$channelTotal",
                    )
                }
            }
            playlistId.isNotBlank() -> {
                val raw = group?.rawGroups
                channelTotal = container.repository.liveChannelCountForPlaylist(playlistId, raw)
                loadedChannels = applyManualOrder(container.repository.liveChannelsForPlaylist(playlistId, raw, 0, 300), order) { it.id }
            }
            else -> {
                val raw = group?.rawGroups
                channelTotal = container.repository.liveChannelCount(raw)
                loadedChannels = applyManualOrder(container.repository.liveChannels(raw, 0, 300), order) { it.id }
            }
        }
    }
    val safeIndex = if (limited) 0 else channelIndex.coerceIn(0, (channelTotal - 1).coerceAtLeast(0))
    val selectedGroupKey = channelOrderKey(groups.getOrNull(safeGroup))

    var restored by remember { mutableStateOf(false) }

    // Al volver del reproductor se restaura el mismo canal, grupo y posición de guía.
    LaunchedEffect(groups, ready) {
        if (!ready || restored || groups.isEmpty()) return@LaunchedEffect
        val savedId = nav.selectedChannelId
        if (savedId.isNotBlank()) {
            val channel = container.repository.channelById(savedId)
            if (channel != null) {
                val channelPlaylist = groups.firstOrNull { g ->
                    g.kind.startsWith("PL:") && channel.id.contains(g.kind.removePrefix("PL:")) &&
                        g.rawGroups.any { it.equals(channel.group, true) }
                }
                val gi = channelPlaylist?.let { groups.indexOf(it) }
                    ?: groups.indexOfFirst { g -> g.kind.isEmpty() && g.rawGroups.any { it.equals(channel.group, true) } }
                if (gi >= 0) {
                    groupIndex = gi
                    val target = groups[gi]
                    val index = if (target.kind.startsWith("PL:")) {
                        container.repository.liveChannelIndexForPlaylist(
                            target.kind.removePrefix("PL:"), target.rawGroups, channel.name, channel.id,
                        )
                    } else {
                        container.repository.liveChannelIndex(target.rawGroups, channel.name, channel.id)
                    }
                    channelIndex = index
                } else {
                    groupIndex = nav.liveGroupIndex.coerceIn(0, groups.lastIndex)
                    channelIndex = nav.liveChannelIndex
                    container.repository.notify("El canal anterior cambió de grupo; se muestra su posición más cercana")
                }
            } else {
                groupIndex = nav.liveGroupIndex.coerceIn(0, groups.lastIndex)
                channelIndex = nav.liveChannelIndex
                container.repository.notify("El canal guardado ya no existe; se muestra el más cercano")
            }
        }
        restored = true
    }
    LaunchedEffect(safeGroup, safeIndex, restored) {
        if (restored) {
            nav.liveGroupIndex = safeGroup
            nav.liveChannelIndex = safeIndex
        }
    }

    LaunchedEffect(groups, loadedChannels, safeGroup, safeIndex, ready) {
        if (!ready || groups.isEmpty() || loadedChannels.isEmpty()) return@LaunchedEffect
        delay(600)
        container.snapshots.saveLive(
            LiveSnapshot(
                signature = container.snapshots.signature(container.settings.current),
                groups = groups.map { it.toSnap() },
                groupIndex = safeGroup,
                channelIndex = safeIndex,
                channels = loadedChannels.take(maxOf(300, safeIndex + 20).coerceAtMost(900)),
                total = channelTotal,
            ),
        )
    }

    LaunchedEffect(safeIndex, loadedChannels.size, channelTotal, groups, ready) {
        if (!ready) return@LaunchedEffect
        val group = groups.getOrNull(safeGroup)
        if (group != null && (group.kind == "FAV" || group.kind == "RECENT")) return@LaunchedEffect
        val playlistId = group?.kind?.takeIf { it.startsWith("PL:") }?.removePrefix("PL:").orEmpty()
        val raw = group?.rawGroups
        if (safeIndex >= loadedChannels.size - 10 && loadedChannels.size < channelTotal) {
            val page = if (playlistId.isNotBlank()) {
                container.repository.liveChannelsForPlaylist(playlistId, raw, loadedChannels.size, 300)
            } else {
                container.repository.liveChannels(raw, loadedChannels.size, 300)
            }
            if (page.isNotEmpty()) {
                val order = container.repository.orderFor(OrderSection.LIVE_CHANNELS, selectedGroupKey)
                loadedChannels = applyManualOrder((loadedChannels + page).distinctBy { it.id }, order) { it.id }
            }
        }
    }
    val selected = loadedChannels.getOrNull(safeIndex)
    // Con la prueba terminada, el único elemento reproducible es el primer canal visible.
    LaunchedEffect(limited, selected?.id) {
        if (limited) nav.trialAllowedKeys = setOfNotNull(selected?.id)
    }
    val selectedPrograms = remember(selected?.id, programsMap, settings.timezoneOffsetMinutes) {
        selected?.let { container.repository.programsFor(it.id).sortedBy { p -> p.start } }.orEmpty()
    }
    val current = selectedPrograms.firstOrNull { now in it.start until it.end }
    val next = selectedPrograms.firstOrNull { it.start > now }

    // Ventana de la guía: empieza en la media hora anterior y se desplaza de 30 en 30 min.
    val visibleHours = if (settings.epgHours in 2..4) settings.epgHours else 3
    val visibleMin = visibleHours * 60
    // Bloques de una hora exacta: la guía no se desplaza sola.
    val baseStart = now / 3_600_000L * 3_600_000L
    val windowStart = baseStart + timeShiftMin * 60_000L
    val windowEnd = windowStart + visibleMin * 60_000L
    val timeWidthDp = with(density) { timeWidthPx.toDp().value }
    val dpPerMin = if (timeWidthDp > 0f) timeWidthDp / visibleMin else 1f
    val fontScale = when (settings.epgFontSize) { "PEQUEÑO" -> 0.88f; "GRANDE" -> 1.18f; else -> 1f }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    // Punto 2: Atrás en la vista expandida restaura la columna de grupos antes de salir.
    BackHandler(enabled = !nav.liveGroupsExpanded) { nav.liveGroupsExpanded = true }

    // Si se llega desde el carril lateral (el mando está ahí) no se le quita el foco:
    // → entra en esta pantalla. Al abrir la app o volver del reproductor sí se toma.
    LaunchedEffect(Unit) { if (!nav.railFocused) focus.requestFocus() }
    DisposableEffect(focus) {
        nav.contentFocus = focus
        onDispose { if (nav.contentFocus === focus) nav.contentFocus = null }
    }
    LaunchedEffect(safeGroup, groups.size) { groupsState.ensureVisible(safeGroup) }
    LaunchedEffect(safeIndex, safeGroup) { channelsState.ensureVisible(safeIndex) }

    // Auto-scroll al borde: el cursor pegado a un lado desplaza la guía / la lista, suave y sin saltos.
    LaunchedEffect(edgeY) {
        while (edgeY != 0) {
            channelsState.animateScrollBy(edgeY * 260f)
            delay(320)
        }
    }

    // Punto 6: al abrir TV en vivo NO se conecta ni reproduce nada solo.
    // Solo se recuerda el canal seleccionado para restaurar la posición.
    LaunchedEffect(selected?.id, restored) {
        if (!restored) return@LaunchedEffect
        selected?.let { nav.selectedChannelId = it.id }
    }

    // La reproducción (vista previa o pantalla completa) empieza SOLO cuando el
    // usuario elige un canal de forma explícita (clic, doble clic u OK).
    // Favoritos/Recientes pueden venir de la caché visual sin URL mientras Room
    // termina de resolverlos: si se pulsa antes, se completa el canal por su id.
    fun withPlayableChannel(channel: Channel, action: (Channel) -> Unit) {
        if (channel.streamUrl.isNotBlank()) {
            action(channel)
            return
        }
        scope.launch {
            val full = container.repository.channelById(channel.id)
            if (full != null && full.streamUrl.isNotBlank()) {
                action(full)
            } else {
                container.repository.notify(tr("No se pudo cargar el canal. Vuelve a intentarlo."))
            }
        }
    }

    fun previewChannel(channel: Channel?) {
        channel ?: return
        withPlayableChannel(channel) { ready ->
            val item = PlayItem(
                key = ready.id,
                title = ready.name,
                url = ready.streamUrl,
                headers = ready.playHeaders(),
                mirrors = ready.mirrorUrls,
                channelId = ready.id,
                live = true,
            )
            if (container.player.currentItem?.key != ready.id) container.player.play(item)
            container.player.restoreVolume()
        }
    }
    // Sin precarga de red de los canales vecinos: ocupaba conexiones del proveedor (ver NebulaPlayerManager.preload).

    fun openFullscreen(target: Channel? = selected) {
        val channel = target ?: return
        withPlayableChannel(channel) { ready ->
            container.player.restoreVolume()
            playChannel(nav, container, ready)
        }
    }

    fun toggleFavoriteSelected() {
        val channel = selected ?: return
        container.repository.toggleFavorite(channel.id)
        container.repository.notify(if (container.repository.isFavorite(channel.id)) "Añadido a Favoritos" else "Quitado de Favoritos")
    }

    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .focusable()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Exit) { edgeY = 0; continue }
                        val pos = event.changes.firstOrNull()?.position ?: continue
                        edgeY = when {
                            pos.y > size.height * 0.975f -> 1
                            pos.y < size.height * 0.02f -> -1
                            else -> 0
                        }
                    }
                }
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (zone == 1) { groupIndex = (safeGroup - 1).coerceAtLeast(0); channelIndex = 0 }
                        else if (channelTotal > 0) channelIndex = (safeIndex - 1).coerceAtLeast(0)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (zone == 1) { groupIndex = (safeGroup + 1).coerceAtMost(groups.lastIndex.coerceAtLeast(0)); channelIndex = 0 }
                        else if (channelTotal > 0) channelIndex = (safeIndex + 1).coerceAtMost(channelTotal - 1)
                        true
                    }
                    KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                        if (zone == 2) channelIndex = (safeIndex - 8).coerceAtLeast(0) else groupIndex = (safeGroup - 8).coerceAtLeast(0)
                        true
                    }
                    KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        if (zone == 2) channelIndex = (safeIndex + 8).coerceAtMost((channelTotal - 1).coerceAtLeast(0))
                        else groupIndex = (safeGroup + 8).coerceAtMost(groups.lastIndex.coerceAtLeast(0))
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        when {
                            zone == 1 -> {
                                // De la columna mediana al carril izquierdo, sin perder el foco.
                                val rail = nav.railFocus
                                if (rail != null) { runCatching { rail.requestFocus() }; true } else false
                            }
                            timeShiftMin > 0 -> { timeShiftMin -= 60; true }
                            !nav.liveGroupsExpanded -> { nav.liveGroupsExpanded = true; zone = 1; true }
                            else -> { zone = 1; true }
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (zone == 1) zone = 2 else timeShiftMin = (timeShiftMin + 60).coerceAtMost(720)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        if (zone == 1) { channelIndex = 0; zone = 2 } else openFullscreen()
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> { timeShiftMin = (timeShiftMin - 60).coerceAtLeast(-120); true }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { timeShiftMin = (timeShiftMin + 60).coerceAtMost(720); true }
                    KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_PROG_YELLOW -> { toggleFavoriteSelected(); true }
                    else -> false
                }
            },
    ) {
        Row(Modifier.fillMaxSize().padding(start = 4.dp, top = 14.dp, end = 10.dp, bottom = 8.dp)) {
            if (nav.liveGroupsExpanded) {
                GroupPane(
                    rows = if (limited) groups.take(1) else groups,
                    selected = safeGroup,
                    zone = zone,
                    fontScale = fontScale,
                    state = groupsState,
                    onPick = { groupIndex = it; channelIndex = 0; zone = 2 },
                    onDoublePick = { position ->
                        // Doble clic en un grupo: se expande el panel derecho a pantalla completa.
                        groupIndex = position
                        channelIndex = 0
                        zone = 2
                        nav.liveGroupsExpanded = false
                    },
                    onLongClick = { position ->
                        val g = groups.getOrNull(position) ?: return@GroupPane
                        actionGroupName = g.name
                        actionGroupKey = if (g.kind.startsWith("PL:")) g.kind.removePrefix("PL:") else ""
                    },
                    modifier = Modifier.weight(0.30f),
                )
                Spacer(Modifier.width(10.dp))
            }

            Column(Modifier.weight(1f).fillMaxHeight()) {
                PreviewPane(
                    nav = nav,
                    selected = selected,
                    current = current,
                    next = next,
                    favorites = favorites,
                    buffering = status.buffering,
                    statusMessage = status.message,
                    now = now,
                    fontScale = fontScale,
                    onToggleFavorite = { toggleFavoriteSelected() },
                    modifier = Modifier.weight(0.40f),
                )

                Spacer(Modifier.height(10.dp))

                TimeHeader(
                    now = now,
                    windowStart = windowStart,
                    windowEnd = windowEnd,
                    dpPerMin = dpPerMin,
                    fontScale = fontScale,
                    onTimeWidth = { timeWidthPx = it },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x66FFFFFF)))

                ChannelGuide(
                    filtered = if (limited) loadedChannels.take(1) else loadedChannels,
                    safeIndex = safeIndex,
                    zone = zone,
                    ready = ready,
                    building = building,
                    hasPlaylists = playlists.isNotEmpty(),
                    channelsEmpty = channelTotal == 0,
                    safeGroup = safeGroup,
                    programsMap = programsMap,
                    programsFor = { id -> container.repository.programsFor(id) },
                    timezoneOffset = settings.timezoneOffsetMinutes,
                    windowStart = windowStart,
                    windowEnd = windowEnd,
                    dpPerMin = dpPerMin,
                    timeWidthDp = timeWidthDp,
                    fontScale = fontScale,
                    now = now,
                    timeShiftMin = timeShiftMin,
                    onShiftMinutes = { delta -> timeShiftMin = (timeShiftMin + delta).coerceIn(-120, 720) },
                    state = channelsState,
                    showChannelNumber = settings.showChannelNumber,
                    onPick = {
                        channelIndex = it
                        zone = 2
                        previewChannel(loadedChannels.getOrNull(it))
                    },
                    onOpen = { channel -> openFullscreen(channel) },
                    onLongClick = { channel -> actionChannel = channel },
                    playingKey = container.player.currentItem?.key.orEmpty(),
                    modifier = Modifier.weight(0.60f),
                )
            }
        }
    }

    // Pulsación larga sobre un grupo: orden manual (▲/▼) o volver al orden de la lista.
    if (actionGroupName.isNotBlank()) {
        val groupNames = groups.map { it.name }
        TvActionDialog(
            title = actionGroupName,
            subtitle = "Orden de los grupos",
            actions = listOf(
                "▲ Subir grupo" to {
                    container.repository.moveOrder(OrderSection.LIVE_GROUPS, actionGroupKey, actionGroupName, -1, groupNames)
                },
                "▼ Bajar grupo" to {
                    container.repository.moveOrder(OrderSection.LIVE_GROUPS, actionGroupKey, actionGroupName, 1, groupNames)
                },
                "Restaurar orden por defecto" to {
                    container.repository.clearOrder(OrderSection.LIVE_GROUPS, actionGroupKey)
                    actionGroupName = ""
                },
            ),
            onClose = { actionGroupName = "" },
        )
    }

    // Pulsación larga: ventana pequeña con acciones, nunca guardar directo.
    actionChannel?.let { channel ->
        val favorite = container.repository.isFavorite(channel.id)
        TvActionDialog(
            title = channel.name,
            subtitle = channel.group,
            actions = listOf(
                (if (favorite) "Quitar de Favoritos" else "Guardar a Favoritos") to {
                    container.repository.toggleFavorite(channel.id)
                    container.repository.notify(if (favorite) "Quitado de Favoritos" else "Añadido a Favoritos")
                    actionChannel = null
                },
                "Reproducir con reproductor externo" to {
                    val item = PlayItem(
                        key = channel.id,
                        title = channel.name,
                        url = channel.streamUrl,
                        headers = channel.playHeaders(),
                        mirrors = channel.mirrorUrls,
                        channelId = channel.id,
                        live = true,
                    )
                    val error = ExternalPlayer.launch(context, item, settings.externalPlayer)
                    if (error != null) container.repository.notify(error)
                    actionChannel = null
                },
                // Punto 9: orden manual de canales dentro del grupo.
                "▲ Subir canal" to {
                    container.repository.moveOrder(
                        OrderSection.LIVE_CHANNELS, selectedGroupKey, channel.id, -1, loadedChannels.map { it.id },
                    )
                },
                "▼ Bajar canal" to {
                    container.repository.moveOrder(
                        OrderSection.LIVE_CHANNELS, selectedGroupKey, channel.id, 1, loadedChannels.map { it.id },
                    )
                },
                "Restaurar orden por defecto" to {
                    container.repository.clearOrder(OrderSection.LIVE_CHANNELS, selectedGroupKey)
                    actionChannel = null
                },
            ),
            onClose = { actionChannel = null },
        )
    }
}

/** Columna izquierda de grupos: Favoritos, Todos y una fila por grupo. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupPane(
    rows: List<ChannelGroup>,
    selected: Int,
    zone: Int,
    fontScale: Float,
    state: LazyListState,
    onPick: (Int) -> Unit,
    onDoublePick: (Int) -> Unit,
    onLongClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxHeight()) {
        if (rows.isEmpty()) {
            Text(
                "Sin categorías habilitadas.\nEdita la lista en Configuración → Listas → Editor.",
                color = Muted,
                fontSize = 16.sp,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(rows) { position, row ->
                    val active = position == selected
                    val focused = active && zone == 1
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((58 * fontScale).dp)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (focused) GroupFocusBg else if (active) Color(0x332E7DFF) else Color.Transparent)
                            .border(
                                if (focused) 2.dp else if (active) 1.dp else 0.dp,
                                if (focused) Color(0xFFAEB7C6) else if (active) Color(0xFF7C6BFF) else Color.Transparent,
                                RoundedCornerShape(8.dp),
                            )
                            .combinedClickable(
                                onClick = { onPick(position) },
                                onDoubleClick = { onDoublePick(position) },
                                onLongClick = { onLongClick(position) },
                            ),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp)) {
                            Text(
                                row.name,
                                color = CellText,
                                fontSize = (19 * fontScale).sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${row.count} canales",
                                color = if (focused) CellText else Muted,
                                fontSize = (13 * fontScale).sp,
                            )
                        }
                    }
                }
            }
            ScrollHint(state, Modifier.align(Alignment.BottomEnd))
        }
    }
}

/** Vista previa (hueco para la capa de vídeo única) + ficha del programa actual. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PreviewPane(
    nav: AppNav,
    selected: Channel?,
    current: Program?,
    next: Program?,
    favorites: Set<String>,
    buffering: Boolean,
    statusMessage: String,
    now: Long,
    fontScale: Float,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxHeight().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
            // Hueco transparente: la capa de vídeo única se coloca exactamente aquí.
            VideoSlot(nav, Modifier.fillMaxSize())
            if (selected != null && (buffering || statusMessage.isNotBlank())) {
                Text(
                    "CARGANDO…",
                    color = Color.White,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xB3000000))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            // El título y la descripción usan TODO el ancho disponible: la
            // columna derecha solo reserva lo justo para favorito y grupo.
            Text(
                current?.title ?: if (selected == null) "" else "Sin información",
                color = Color.White,
                fontSize = (26 * fontScale).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (current != null) {
                Spacer(Modifier.height(6.dp))
                val total = (current.end - current.start).coerceAtLeast(1L)
                val done = ((now - current.start).toFloat() / total).coerceIn(0f, 1f)
                val remaining = ((current.end - now) / 60_000L).coerceAtLeast(0L)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${formatClock(current.start)} – ${formatClock(current.end)}", color = CellText, fontSize = (17 * fontScale).sp)
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.width(90.dp).height(4.dp).clip(CircleShape).background(Color(0x55FFFFFF))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(done).background(Color.White))
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("$remaining min", color = CellText, fontSize = (17 * fontScale).sp)
                }
                if (next != null) {
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "Después: ${formatClock(next.start)} · ${next.title}",
                        color = Muted,
                        fontSize = (16 * fontScale).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (current.description.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    // Sin recortes artificiales: se lee completa si cabe en el panel.
                    Text(current.description, color = Muted, fontSize = (15 * fontScale).sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                }
            } else if (selected != null) {
                Spacer(Modifier.height(6.dp))
                Text("Sin información de programación", color = Muted, fontSize = (17 * fontScale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 6.dp)) {
            val fav = selected != null && selected.id in favorites
            Text(
                if (fav) "★" else "☆",
                color = if (fav) Accent else Color.White,
                fontSize = 28.sp,
                modifier = Modifier.combinedClickable(onClick = onToggleFavorite),
            )
            Text(
                selected?.group.orEmpty(),
                color = CellText,
                fontSize = (15 * fontScale).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(150.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
    }
}

/** Cabecera de horas de la guía; informa del ancho disponible para calcular la escala temporal. */
@Composable
private fun TimeHeader(
    now: Long,
    windowStart: Long,
    windowEnd: Long,
    dpPerMin: Float,
    fontScale: Float,
    onTimeWidth: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            SimpleDateFormat("EEE, d MMM, HH:mm", Locale("es")).format(Date(now)),
            color = Accent,
            fontSize = (17 * fontScale).sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(NAME_COL_DP.dp),
            maxLines = 1,
        )
        Box(Modifier.weight(1f).fillMaxHeight().onSizeChanged { onTimeWidth(it.width) }) {
            var t = (windowStart + HALF_HOUR - 1) / HALF_HOUR * HALF_HOUR
            while (t < windowEnd) {
                val x = ((t - windowStart) / 60_000f * dpPerMin)
                Text(
                    formatClock(t),
                    color = CellText,
                    fontSize = (17 * fontScale).sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.offset(x = x.dp - 20.dp),
                )
                t += HALF_HOUR
            }
        }
    }
}

/** Guía de canales con sus celdas EPG, línea de hora actual y avisos de lista vacía. */
@Composable
private fun ChannelGuide(
    filtered: List<Channel>,
    safeIndex: Int,
    zone: Int,
    ready: Boolean,
    building: Boolean,
    hasPlaylists: Boolean,
    channelsEmpty: Boolean,
    safeGroup: Int,
    programsMap: Map<String, List<Program>>,
    programsFor: (String) -> List<Program>,
    timezoneOffset: Int,
    windowStart: Long,
    windowEnd: Long,
    dpPerMin: Float,
    timeWidthDp: Float,
    fontScale: Float,
    now: Long,
    timeShiftMin: Int,
    onShiftMinutes: (Int) -> Unit,
    state: LazyListState,
    showChannelNumber: Boolean,
    onPick: (Int) -> Unit,
    onOpen: (Channel) -> Unit,
    onLongClick: (Channel) -> Unit,
    playingKey: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth()) {
        when {
            filtered.isEmpty() -> {
                val hint = when {
                    !ready || building -> "Cargando canales…"
                    !hasPlaylists -> "No hay listas todavía.\nAñade una en Configuración → Listas."
                    channelsEmpty -> "La lista está vacía o se está descargando.\nRevisa el aviso de carga o actualiza en Configuración → Listas."
                    else -> "No hay canales en esta categoría."
                }
                Text(hint, color = Muted, fontSize = 18.sp, modifier = Modifier.padding(20.dp))
            }
            else -> {
                LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(filtered, key = { _, ch -> ch.id }) { position, channel ->
                        val rowSelected = position == safeIndex
                        val rowPrograms = remember(channel.id, programsMap, timezoneOffset) {
                            programsFor(channel.id).sortedBy { it.start }
                        }
                        GuideRow(
                            channel = channel,
                            number = position + 1,
                            showNumber = showChannelNumber,
                            selected = rowSelected,
                            focused = rowSelected && zone == 2,
                            playing = playingKey == channel.id,
                            programs = rowPrograms,
                            windowStart = windowStart,
                            windowEnd = windowEnd,
                            dpPerMin = dpPerMin,
                            timeWidthDp = timeWidthDp,
                            fontScale = fontScale,
                            now = now,
                            onClick = { onPick(position) },
                            onDoubleClick = { onPick(position); onOpen(channel) },
                            onLongClick = { onLongClick(channel) },
                        )
                    }
                }
                if (now in windowStart until windowEnd && timeWidthDp > 0f) {
                    val x = (now - windowStart) / 60_000f * dpPerMin
                    Box(
                        Modifier
                            .offset(x = NAME_COL_DP.dp + x.dp)
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(NowLine),
                    )
                }
                ScrollHint(state, Modifier.align(Alignment.BottomEnd))
            }
        }
        if (timeShiftMin > 0) {
            Text(
                "◀", color = Muted, fontSize = 22.sp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = (NAME_COL_DP + 2).dp)
                    .clickable { onShiftMinutes(-60) },
            )
        }
        if (timeShiftMin < 720) {
            Text(
                "▶", color = Muted, fontSize = 22.sp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .clickable { onShiftMinutes(60) },
            )
        }
    }
}

/** Marca "▲ / ▼" cuando la lista tiene más contenido fuera de la pantalla. */
@Composable
private fun ScrollHint(state: LazyListState, modifier: Modifier = Modifier) {
    val more = state.canScrollForward
    val back = state.canScrollBackward
    if (!more && !back) return
    Text(
        (if (back) "▲" else "") + (if (more) "▼" else ""),
        color = Muted,
        fontSize = 18.sp,
        modifier = modifier.padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GuideRow(
    channel: Channel,
    number: Int,
    showNumber: Boolean,
    selected: Boolean,
    focused: Boolean,
    playing: Boolean,
    programs: List<Program>,
    windowStart: Long,
    windowEnd: Long,
    dpPerMin: Float,
    timeWidthDp: Float,
    fontScale: Float,
    now: Long,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    val cells = remember(programs, windowStart, windowEnd) { cellsFor(programs, windowStart, windowEnd) }
    Row(
        Modifier
            .fillMaxWidth()
            .height((ROW_DP * fontScale.coerceAtLeast(1f)).dp)
            .padding(vertical = 2.dp)
            .combinedClickable(onClick = onClick, onDoubleClick = onDoubleClick, onLongClick = onLongClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.width(NAME_COL_DP.dp).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            if (showNumber) {
                Text(
                    "$number",
                    color = if (selected) Accent else CellText,
                    fontSize = (20 * fontScale).sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(44.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                if (channel.logo.isNotBlank()) {
                    AsyncImage(model = channel.logo, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(3.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            if (playing) {
                Text("▶", color = Accent, fontSize = (16 * fontScale).sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                channel.name,
                color = if (selected) Accent else CellText,
                fontSize = (19 * fontScale).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            if (cells.isEmpty()) {
                Text(
                    "Sin información de programación",
                    color = Muted,
                    fontSize = (16 * fontScale).sp,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 12.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x55000000))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            if (timeWidthDp > 0f) {
                cells.forEach { cell ->
                    val x = (cell.start - windowStart) / 60_000f * dpPerMin
                    val w = ((cell.end - cell.start) / 60_000f * dpPerMin - 3f).coerceAtLeast(2f)
                    val isNow = now in cell.start until cell.end
                    val bg = when {
                        focused && isNow -> CellFocused
                        selected && isNow -> CellSelected
                        else -> CellBg
                    }
                    Box(
                        Modifier
                            .offset(x = x.dp)
                            .width(w.dp)
                            .fillMaxHeight()
                            // La celda del programa actual se dibuja por encima para que su
                            // título completo no quede tapado por bloques posteriores.
                            .zIndex(if (isNow) 1f else 0f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        // Solo el fondo se recorta: el texto puede extenderse sin quedar cortado.
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(5.dp)).background(bg))
                        if (cell.real) {
                            Text(
                                cell.title,
                                color = when {
                                    focused && isNow -> CellText
                                    else -> CellText
                                },
                                fontSize = (18 * fontScale).sp,
                                maxLines = 1,
                                // El programa en emisión se muestra completo; el resto, elipsis.
                                overflow = if (isNow) TextOverflow.Visible else TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
