package com.jyan.nebulatv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.RemoteKeys
import com.jyan.nebulatv.appContainer
import com.jyan.nebulatv.data.model.playHeaders
import com.jyan.nebulatv.player.PlayItem
import com.jyan.nebulatv.ui.components.BigButton
import com.jyan.nebulatv.ui.components.CatalogProgressOverlay
import com.jyan.nebulatv.ui.components.BigKeyboardDialog
import com.jyan.nebulatv.ui.components.MessageToast
import com.jyan.nebulatv.ui.components.SharedVideoLayer
import com.jyan.nebulatv.ui.components.VideoSlot
import com.jyan.nebulatv.ui.components.VideoTarget
import com.jyan.nebulatv.ui.components.rememberKeyboard
import com.jyan.nebulatv.ui.components.tvVirtualFocus
import com.jyan.nebulatv.ui.mouse.MouseManager
import com.jyan.nebulatv.ui.mouse.MouseRoot
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.screens.CatalogScreen
import com.jyan.nebulatv.ui.screens.EpgScreen
import com.jyan.nebulatv.ui.screens.FavoritesScreen
import com.jyan.nebulatv.ui.screens.HomeScreen
import com.jyan.nebulatv.ui.screens.LiveTvScreen
import com.jyan.nebulatv.ui.screens.LoginScreen
import com.jyan.nebulatv.ui.screens.MultiViewScreen
import com.jyan.nebulatv.ui.screens.PlayerScreen
import com.jyan.nebulatv.ui.screens.ProScreen
import com.jyan.nebulatv.ui.screens.ProfilesScreen
import com.jyan.nebulatv.ui.screens.RecordingsScreen
import com.jyan.nebulatv.ui.screens.SearchScreen
import com.jyan.nebulatv.ui.screens.SettingsScreen
import com.jyan.nebulatv.ui.theme.Oled
import com.jyan.nebulatv.util.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

enum class Screen { HOME, LIVE, EPG, MOVIES, SERIES, FAVORITES, SEARCH, SETTINGS, LISTS, PLAYER, MULTIVIEW, RECORDINGS, PROFILES, DETAIL, PRO }

class AppNav {
    var screen by mutableStateOf(Screen.LIVE)
    var playItem by mutableStateOf<PlayItem?>(null)
    var multiItems = mutableStateListOf<PlayItem>()
    var detailKey by mutableStateOf("")
    /** País preseleccionado al abrir Películas/Series desde un bloque de TV en vivo. */
    var countryFilter by mutableStateOf("")
    var selectedChannelId by mutableStateOf("")
    /** Rectángulo (en px de la ventana) donde la pantalla actual quiere ver el vídeo; null = no hay hueco. */
    var videoRect by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    /** Miniatura interna arriba a la derecha: el mismo ExoPlayer sigue sonando sin reconectar. */
    var miniPlayer by mutableStateOf(false)
    var miniRect by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var loginPreset by mutableStateOf("XTREAM")
    /** Sección ampliada a pantalla completa (sin panel lateral); null = navegación normal. */
    var immersiveSection by mutableStateOf<Screen?>(null)
    /** Posición de la guía de TV para restaurarla al volver del reproductor. */
    var liveGroupIndex by mutableStateOf(0)
    var liveChannelIndex by mutableStateOf(0)
    /** Pregunta Continuar/Empezar antes de abrir un VOD con progreso guardado. */
    var resumePrompt by mutableStateOf<ResumePrompt?>(null)
    /** Foco del carril lateral (← desde el contenido) y del contenido (→ desde el carril). */
    var railFocus by mutableStateOf<androidx.compose.ui.focus.FocusRequester?>(null)
    /** TV en vivo: columna de grupos visible (false = panel derecho expandido). */
    var liveGroupsExpanded by mutableStateOf(true)
    /** Diálogo abierto en el reproductor (audio, subtítulos, info…): "" = ninguno. */
    var playerDialog by mutableStateOf("")
    /** null = sin límite; si no, claves permitidas mientras la prueba está terminada. */
    var trialAllowedKeys: Set<String>? = null

    // Estado del catálogo por tipo: al volver del reproductor se regresa a la MISMA casilla.
    var movieCategory by mutableStateOf("")
    var moviePlaylistFilter by mutableStateOf("")
    var movieScrollIndex by mutableStateOf(0)
    var movieScrollOffset by mutableStateOf(0)
    var movieSelectedId by mutableStateOf("")
    var seriesCategory by mutableStateOf("")
    var seriesPlaylistFilter by mutableStateOf("")
    var seriesScrollIndex by mutableStateOf(0)
    var seriesScrollOffset by mutableStateOf(0)
    var seriesSelectedId by mutableStateOf("")
    var contentFocus by mutableStateOf<androidx.compose.ui.focus.FocusRequester?>(null)
    /** Películas/Series: false = barra de categorías oculta (cartulinas a toda pantalla). */
    var catalogBarVisible by mutableStateOf(true)
    /** Buscador dentro de Películas y Series. */
    var movieQuery by mutableStateOf("")
    var seriesQuery by mutableStateOf("")
    /** Buscador general: texto, secciones habilitadas, resultados y posición. */
    var searchQuery by mutableStateOf("")
    var searchLive by mutableStateOf(true)
    var searchMovies by mutableStateOf(true)
    var searchSeries by mutableStateOf(true)
    var searchKey = ""
    var searchResults: com.jyan.nebulatv.ui.screens.SearchResults? = null
    var searchIndex = 0
    var searchOffset = 0
    var searchSelectedId = ""
    var detailFromSearch = false
    /** Marcas para no ejecutar Atrás dos veces cuando el clic derecho genera además la tecla Atrás. */
    var lastSecondaryAt = 0L
    var lastSystemBackAt = 0L
    /** true mientras el carril lateral tiene el foco del mando: las pantallas no deben quitárselo. */
    var railFocused by mutableStateOf(false)
    /** Favoritos / Vistos recientes abiertos en Películas y Series al salir (para volver al mismo sitio). */
    var movieSpecial by mutableStateOf("")
    var seriesSpecial by mutableStateOf("")
    /** Elementos ya cargados por sección al salir: al volver se piden de nuevo todos y el scroll no salta. */
    var movieLoaded by mutableStateOf<Map<String, Int>>(emptyMap())
    var seriesLoaded by mutableStateOf<Map<String, Int>>(emptyMap())
    private val stack = mutableStateListOf<Screen>()

    fun enterImmersive(section: Screen) {
        if (section != screen) reset(section)
        catalogBarVisible = true
        immersiveSection = section
    }

    fun exitImmersive() {
        catalogBarVisible = true
        immersiveSection = null
    }

    fun go(next: Screen) {
        if (next == screen) return
        stack += screen
        screen = next
    }

    fun canGoBack(): Boolean = stack.isNotEmpty()

    fun back(): Boolean {
        if (stack.isEmpty()) return false
        screen = stack.removeAt(stack.lastIndex)
        return true
    }

    fun reset(to: Screen) {
        stack.clear()
        catalogBarVisible = true
        screen = to
    }

    fun play(item: PlayItem) {
        if (!com.jyan.nebulatv.entitlement.trialAllows(item.key, item.channelId, item.historyKey, trialAllowedKeys)) {
            go(Screen.PRO)
            return
        }
        miniPlayer = false
        miniRect = null
        playItem = item
        go(Screen.PLAYER)
    }

    /** Atrás desde pantalla completa: el mismo stream pasa a la miniatura, sin reiniciar. */
    fun backToMini(): Boolean {
        if (playItem == null) return false
        miniPlayer = true
        val moved = back()
        // Sin pantalla anterior: se vuelve a la principal sin cortar la reproducción.
        if (!moved) reset(Screen.LIVE)
        return true
    }
}

data class ResumePrompt(val item: PlayItem, val resumeMs: Long, val durationMs: Long)

/** Pantallas en las que la miniventana no debe verse nunca (Configuración y catálogo). */
private val NoMiniScreens = setOf(
    Screen.SETTINGS, Screen.LISTS, Screen.PROFILES, Screen.RECORDINGS, Screen.MOVIES, Screen.SERIES, Screen.PRO,
)

private val MenuItems = listOf(
    "TV en Vivo" to Screen.LIVE,
    "Guía EPG" to Screen.EPG,
    "Películas" to Screen.MOVIES,
    "Series" to Screen.SERIES,
    "Buscar" to Screen.SEARCH,
    "Listas" to Screen.LISTS,
    "Grabaciones" to Screen.RECORDINGS,
    "Perfiles" to Screen.PROFILES,
    "Ajustes" to Screen.SETTINGS,
)

@Composable
fun AppRoot(openLastOnLaunch: Boolean) {
    com.jyan.nebulatv.CrashReporter.mark("AppRoot composition start")
    val context = LocalContext.current
    val container = context.appContainer
    val nav = remember { AppNav() }
    val scope = rememberCoroutineScope()
    val mouse = remember { MouseManager(container.settings) }
    val keyboard = rememberKeyboard()
    val settings by container.settings.flow.collectAsState()
    val entitlement by container.entitlement.state.collectAsState()
    val status by container.player.status.collectAsState()
    val toast by container.repository.message.collectAsState()
    LaunchedEffect(toast) {
        if (toast.isNotBlank()) {
            delay(4000)
            container.repository.notify("")
        }
    }
    var contextMenu by remember { mutableStateOf(false) }
    var sidebar by remember { mutableStateOf(true) }
    var dimmed by remember { mutableStateOf(false) }

    var showExitConfirm by remember { mutableStateOf(false) }
    var proPromptShown by remember { mutableStateOf(false) }

    // Con la prueba terminada, cada pantalla registra qué elemento se puede reproducir.
    LaunchedEffect(entitlement.expired) {
        nav.trialAllowedKeys = if (entitlement.expired) emptySet() else null
    }

    // Al abrir con la prueba terminada se muestra una vez la pantalla de licencia.
    LaunchedEffect(entitlement.expired) {
        if (entitlement.expired && !proPromptShown) {
            proPromptShown = true
            nav.go(Screen.PRO)
        }
    }

    fun goBack() {
        if (nav.screen == Screen.PLAYER && nav.playerDialog.isNotBlank()) {
            nav.playerDialog = ""
            return
        }
        val target = resolveBackTarget(
            hasKeyboard = keyboard.target != null,
            hasMenu = contextMenu,
            hasDialog = showExitConfirm,
            // En el reproductor la vista ampliada no se ve: Atrás debe salir a la primera.
            immersive = nav.screen != Screen.PLAYER && (
                nav.immersiveSection != null ||
                    (!nav.catalogBarVisible && (nav.screen == Screen.MOVIES || nav.screen == Screen.SERIES))
                ),
            inPlayer = nav.screen == Screen.PLAYER,
            canNavigateBack = nav.canGoBack(),
        )
        when (target) {
            BackTarget.CLOSE_KEYBOARD -> keyboard.target = null
            BackTarget.CLOSE_MENU -> contextMenu = false
            BackTarget.CLOSE_DIALOG -> showExitConfirm = false
            // Un paso cada vez: primero vuelve la barra de categorías y después el carril.
            BackTarget.EXIT_IMMERSIVE -> if (!nav.catalogBarVisible) nav.catalogBarVisible = true else nav.exitImmersive()
            BackTarget.PLAYER_TO_MINI -> nav.backToMini()
            BackTarget.NAVIGATE_BACK -> nav.back()
            // Raíz sin más pantallas: nunca consumir Atrás sin hacer nada.
            BackTarget.CONFIRM_EXIT -> showExitConfirm = true
        }
    }

    // Se observa el ratón sin recomponer toda la app en cada movimiento.
    LaunchedEffect(settings.screensaverMinutes) {
        mouse.cursor.collectLatest {
            dimmed = false
            if (settings.screensaverMinutes > 0) {
                delay((settings.screensaverMinutes * 60_000L))
                dimmed = true
            }
        }
    }
    fun backFromKey() {
        val now = System.currentTimeMillis()
        if (now - nav.lastSecondaryAt < 400L) return
        nav.lastSystemBackAt = now
        goBack()
    }

    DisposableEffect(mouse, nav, nav.screen) {
        mouse.onRightClick = handler@{
            val now = System.currentTimeMillis()
            if (now - nav.lastSystemBackAt < 400L) return@handler
            nav.lastSecondaryAt = now
            // Clic derecho = Atrás en toda la app; el menú rápido queda en el botón MENU del mando.
            // En pantalla completa SIEMPRE sale a la miniventana superior derecha
            // conservando el mismo contenido y sin cortar la reproducción.
            when {
                // Vista expandida de TV en vivo: primero vuelve la columna de grupos.
                nav.screen == Screen.LIVE && !nav.liveGroupsExpanded -> nav.liveGroupsExpanded = true
                // Diálogo abierto en el reproductor: el primer clic derecho lo cierra.
                nav.screen == Screen.PLAYER && nav.playerDialog.isNotBlank() -> nav.playerDialog = ""
                nav.screen == Screen.PLAYER -> nav.backToMini()
                nav.immersiveSection != null || !nav.catalogBarVisible -> goBack()
                settings.rightClickBack -> goBack()
                else -> contextMenu = !contextMenu
            }
        }
        mouse.onMiddleClick = { container.player.togglePlayPause() }
        mouse.onWheel = { delta ->
            if (nav.screen == Screen.PLAYER) container.player.changeVolume(-delta / 350f)
        }
        mouse.onMouseBack = { goBack() }
        onDispose {
            mouse.onRightClick = null
            mouse.onMiddleClick = null
            mouse.onWheel = null
            mouse.onMouseBack = null
        }
    }

    BackHandler { backFromKey() }

    // En vista inmersiva el carril lateral desaparece: si se entró con doble OK del mando,
    // el foco pasa al contenido para que el D-pad siga funcionando.
    LaunchedEffect(nav.immersiveSection) {
        if (nav.immersiveSection == null) return@LaunchedEffect
        var tries = 0
        while (tries < 20) {
            val target = nav.contentFocus
            if (target != null && runCatching { target.requestFocus() }.isSuccess) break
            delay(32)
            tries++
        }
    }

    DisposableEffect(nav.screen) {
        val back: () -> Unit = { backFromKey() }
        if (nav.screen == Screen.PLAYER) RemoteKeys.onBack = back
        onDispose { if (RemoteKeys.onBack === back) RemoteKeys.onBack = null }
    }

    DisposableEffect(nav.screen) {
        val menu = {
            when (nav.screen) {
                Screen.PLAYER -> RemoteKeys.onPlayerMenu?.invoke() ?: Unit
                Screen.LIVE -> {
                    val id = nav.selectedChannelId
                    if (id.isNotBlank()) {
                        container.repository.toggleFavorite(id)
                        container.repository.notify(if (container.repository.isFavorite(id)) "Añadido a Favoritos" else "Quitado de Favoritos")
                    }
                }
                else -> contextMenu = !contextMenu
            }
            Unit
        }
        RemoteKeys.onMenu = menu
        onDispose { if (RemoteKeys.onMenu === menu) RemoteKeys.onMenu = null }
    }

    LaunchedEffect(Unit) {
        com.jyan.nebulatv.CrashReporter.mark("AppRoot LaunchedEffect start")
        container.repository.loadAll()
        com.jyan.nebulatv.CrashReporter.mark("repository.loadAll OK")
        // Precarga de categorías de TV y Películas/Series desde el inicio:
        // al volver de un vídeo la lista aparece al instante, sin recargar.
        runCatching { container.repository.warmNavigationCaches() }
        if (!container.settings.current.bufferUserSet &&
            com.jyan.nebulatv.data.DeviceInfo.network(context).type == "WiFi" &&
            container.settings.current.bufferSeconds != 5
        ) {
            container.settings.update { it.copy(bufferSeconds = 5) }
        }
        container.player.onFatalError = { error ->
            val current = container.player.currentItem
            if (container.settings.current.autoNextChannel && current?.live == true && current.channelId.isNotBlank()) {
                scope.launch {
                    val next = container.repository.zap(current.channelId, 1)
                    if (next != null) {
                        container.repository.notify("$error — pasando a ${next.name}")
                        container.player.play(
                            PlayItem(
                                key = next.id,
                                title = next.name,
                                url = next.streamUrl,
                                headers = next.playHeaders(),
                                mirrors = next.mirrorUrls,
                                channelId = next.id,
                                live = true,
                            ),
                        )
                    } else {
                        container.repository.notify(error)
                    }
                }
            } else {
                container.repository.notify(error)
            }
        }
        container.player.onProgress = { key, pos, duration -> container.repository.saveProgress(key, pos, duration) }
        container.player.onEndedKey = { key -> container.repository.completeProgress(key) }
        container.player.onEnded = {
            // TV en vivo: NUNCA se sale solo de pantalla completa (fin de flujo,
            // corte de red o bloqueo). Se reconecta el mismo canal y el
            // anti-freeze sigue actuando. Solo VOD vuelve atrás al terminar.
            if (container.player.currentItem?.live == true) {
                container.player.reconnectCurrent()
            } else {
                nav.miniPlayer = false
                nav.back()
            }
        }
        if (openLastOnLaunch && container.settings.current.openLastChannel) {
            container.repository.channelById(container.settings.current.lastChannelId)?.let { channel ->
                nav.play(PlayItem(key = channel.id, title = channel.name, url = channel.streamUrl, headers = channel.playHeaders(), mirrors = channel.mirrorUrls, channelId = channel.id))
            }
        }
        // Al arrancar SOLO se lee Room. No se descarga nada automáticamente:
        // la lista solo se reemplaza cuando el usuario pulsa "Actualizar lista".
    }

    LaunchedEffect(settings.epgAutoUpdateHours) {
        val hours = settings.epgAutoUpdateHours.coerceIn(1, 48)
        while (true) {
            delay(hours * 3_600_000L)
            runCatching { container.catalog.refreshEpg(silent = true) }
        }
    }

    MouseRoot(mouse) {
        Box(
            Modifier
                .fillMaxSize()
                .background(BrushOLED)
        ) {
            // Una única capa de vídeo para toda la app: pantalla completa en PLAYER, rectángulo de vista previa en LIVE.
            // Se conserva el último rectángulo de la miniatura: al volver de
            // pantalla completa no hay ni un fotograma «oculto» que parpadee.
            var lastMiniRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
            LaunchedEffect(nav.miniRect) { nav.miniRect?.let { lastMiniRect = it } }
            val miniRect = nav.miniRect ?: lastMiniRect
            val videoTarget: VideoTarget = when {
                nav.screen == Screen.PLAYER -> VideoTarget.Full
                nav.screen == Screen.LIVE -> nav.videoRect?.let { VideoTarget.Box(it) } ?: VideoTarget.Hidden
                nav.miniPlayer && miniRect != null -> VideoTarget.Box(miniRect!!)
                else -> VideoTarget.Hidden
            }
            // En miniatura el vídeo debe quedar por encima del contenido de la pantalla;
            // en pantalla completa va debajo para que los controles sean visibles.
            Box(Modifier.zIndex(if (nav.miniPlayer && nav.screen != Screen.PLAYER) 5f else 0f)) {
                SharedVideoLayer(container, videoTarget, settings.aspectRatio, settings.subtitleSize)
            }
            Row(Modifier.fillMaxSize()) {
                if (nav.screen != Screen.PLAYER && nav.immersiveSection == null) {
                    AppRail(nav)
                }
                Box(Modifier.weight(1f).fillMaxSize()) {
                    when (nav.screen) {
                        Screen.HOME -> HomeScreen(nav, container)
                        Screen.LIVE -> LiveTvScreen(nav, container)
                        Screen.EPG -> EpgScreen(nav, container)
                        Screen.MOVIES -> CatalogScreen(nav, container, series = false)
                        Screen.SERIES -> CatalogScreen(nav, container, series = true)
                        Screen.FAVORITES -> FavoritesScreen(nav, container)
                        Screen.SEARCH -> SearchScreen(nav, container)
                        Screen.SETTINGS -> SettingsScreen(nav, container)
                        Screen.LISTS -> LoginScreen(nav, container)
                        Screen.PLAYER -> PlayerScreen(nav, container, mouse, onToggleSidebar = { sidebar = !sidebar })
                        Screen.MULTIVIEW -> if (entitlement.pro) MultiViewScreen(nav, container)
                            else ProScreen(nav, container, reason = tr("Multivista es una función Pro"))
                        Screen.RECORDINGS -> if (entitlement.pro) RecordingsScreen(nav, container)
                            else ProScreen(nav, container, reason = tr("Grabaciones es una función Pro"))
                        Screen.PROFILES -> if (entitlement.pro) ProfilesScreen(nav, container)
                            else ProScreen(nav, container, reason = tr("Perfiles es una función Pro"))
                        Screen.DETAIL -> CatalogScreen(nav, container, series = false)
                        Screen.PRO -> ProScreen(nav, container)
                    }
                }
            }

            // Reglas de reproducción al navegar:
            //  - Configuración / subpantallas: sin miniventana (se detiene y se limpia).
            //  - Películas/Series: al salir de pantalla completa no queda miniventana arriba.
            //  - Un canal de TV en vivo nunca sigue sonando fuera de TV en vivo o del reproductor.
            LaunchedEffect(nav.screen) {
                val current = container.player.currentItem ?: return@LaunchedEffect
                val screen = nav.screen
                val noMini = screen in NoMiniScreens
                when {
                    noMini -> {
                        nav.miniPlayer = false
                        nav.miniRect = null
                        container.player.stop()
                    }
                    current.live && screen != Screen.LIVE && screen != Screen.PLAYER -> {
                        nav.miniPlayer = false
                        nav.miniRect = null
                        container.player.stop()
                    }
                    UiPausePolicy.shouldPause(nav.screen) && container.player.isPlaying() -> {
                        container.player.pauseForNavigation()
                        nav.miniPlayer = true
                    }
                }
            }

            // La TV en vivo tiene su propia vista previa. Al entrar ahí el mismo
            // ExoPlayer pasa a esa vista: se cierra la miniatura, NO se detiene.
            LaunchedEffect(nav.screen) {
                if (nav.screen == Screen.LIVE && nav.miniPlayer) {
                    nav.miniPlayer = false
                    nav.miniRect = null
                }
            }

            val playingItem = container.player.currentItem
            if (nav.screen != Screen.PLAYER && nav.miniPlayer && playingItem != null) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .zIndex(6f)
                        .padding(top = 14.dp, end = 14.dp)
                        .fillMaxWidth(0.34f)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                        .border(2.dp, Color(0xFF7C6BFF), RoundedCornerShape(16.dp)),
                ) {
                    VideoSlot(nav, Modifier.fillMaxSize(), mini = true)
                    // Un clic sobre el vídeo vuelve a pantalla completa conservando el segundo exacto.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clickable {
                                nav.miniPlayer = false
                                nav.miniRect = null
                                nav.play(playingItem)
                            },
                    )
                    Row(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xCC000000))
                                .clickable {
                                    nav.miniPlayer = false
                                    nav.miniRect = null
                                    nav.play(playingItem)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) { Text("⛶", color = Color.White, fontSize = 18.sp) }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xCC000000))
                                .clickable {
                                    nav.miniPlayer = false
                                    nav.miniRect = null
                                    runCatching { container.player.stop() }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) { Text("✕", color = Color.White, fontSize = 18.sp) }
                    }
                    Text(
                        playingItem.title,
                        color = Oled.Text,
                        fontSize = 12.sp,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .background(Color(0xAA000000))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (contextMenu) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Oled.Black.copy(alpha = 0.72f))
                        .clickable { contextMenu = false },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier
                            .background(Oled.Surface, androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
                            .padding(24.dp)
                            .heightIn(max = 620.dp)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(tr("MENÚ RÁPIDO — Click derecho"), color = Oled.Neon, fontSize = 24.dp.value.sp)
                        Spacer(Modifier.height(12.dp))
                        MenuItems.forEach { (label, target) ->
                            BigButton(tr(label), { nav.go(target); contextMenu = false }, Modifier.width(360.dp), primary = target == nav.screen)
                            Spacer(Modifier.height(8.dp))
                        }
                        BigButton("Cerrar menú", { contextMenu = false }, Modifier.width(360.dp), primary = true)
                    }
                }
            }

            // La salida de pantalla completa se hace con Atrás/ESC; no hay
            // chip flotante que estorbe la vista.

            nav.resumePrompt?.let { prompt ->
                androidx.compose.ui.window.Dialog(onDismissRequest = { nav.resumePrompt = null }) {
                    Column(
                        Modifier
                            .width(620.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                            .background(Oled.Card)
                            .padding(26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(prompt.item.title, color = Oled.Text, fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Tienes una reproducción sin terminar en ${com.jyan.nebulatv.util.formatDuration(prompt.resumeMs)}" +
                                if (prompt.durationMs > 0) " de ${com.jyan.nebulatv.util.formatDuration(prompt.durationMs)}" else "",
                            color = Oled.Muted, fontSize = 16.sp,
                        )
                        Spacer(Modifier.height(18.dp))
                        BigButton("Continuar desde ${com.jyan.nebulatv.util.formatDuration(prompt.resumeMs)}", {
                            nav.resumePrompt = null
                            nav.play(prompt.item)
                        }, Modifier.fillMaxWidth(), primary = true)
                        Spacer(Modifier.height(8.dp))
                        BigButton("Empezar desde el principio", {
                            nav.resumePrompt = null
                            container.repository.clearProgress(prompt.item.key)
                            nav.play(prompt.item.copy(resumeMs = 0L))
                        }, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        BigButton("Cancelar", { nav.resumePrompt = null }, Modifier.fillMaxWidth())
                    }
                }
            }

            if (showExitConfirm) {
                androidx.compose.ui.window.Dialog(onDismissRequest = { showExitConfirm = false }) {
                    Column(
                        Modifier
                            .width(520.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                            .background(Oled.Card)
                            .padding(26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(tr("¿Salir de UNIQUE TV PLAYER?"), color = Oled.Text, fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Text(tr("Se guardará el progreso de reproducción."), color = Oled.Muted, fontSize = 16.sp)
                        Spacer(Modifier.height(18.dp))
                        Row {
                            BigButton(tr("Salir"), {
                                showExitConfirm = false
                                scope.launch {
                                    runCatching { container.repository.flush() }
                                    (context as? android.app.Activity)?.finish()
                                }
                            }, Modifier.width(200.dp), primary = true)
                            Spacer(Modifier.width(12.dp))
                            BigButton(tr("Cancelar"), { showExitConfirm = false }, Modifier.width(200.dp))
                        }
                    }
                }
            }

            Box(Modifier.align(Alignment.BottomCenter)) { MessageToast(toast) }
            if (dimmed) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Oled.Black)
                        .clickable { dimmed = false },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(tr("Modo ahorro OLED — mueve el mouse para despertar"), color = Oled.Muted, fontSize = 22.sp)
                }
            }
            CatalogProgressOverlay(container)
            BigKeyboardDialog(keyboard)
        }
    }
}


@Composable
private fun AppRail(nav: AppNav) {
    val railFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var railHasFocus by remember { mutableStateOf(false) }
    DisposableEffect(railFocus) {
        nav.railFocus = railFocus
        onDispose {
            if (nav.railFocus === railFocus) nav.railFocus = null
            nav.railFocused = false
        }
    }
    val primary = listOf(
        Triple("📺", "TV EN VIVO", Screen.LIVE),
        Triple("🎬", "PELÍCULAS", Screen.MOVIES),
        Triple("📚", "SERIES", Screen.SERIES),
    )
    val accesses = listOf(
        Triple("⌕", "Buscar", Screen.SEARCH),
        Triple("●", "Grabaciones", Screen.RECORDINGS),
        Triple("⚙", "Ajustes", Screen.SETTINGS),
    )
    val total = primary.size + accesses.size
    // Posición del resalte del mando: 0..2 pestañas principales, 3..5 accesos de abajo.
    fun indexFor(screen: Screen): Int = when (screen) {
        Screen.LIVE -> 0
        Screen.MOVIES, Screen.DETAIL -> 1
        Screen.SERIES -> 2
        Screen.SEARCH -> 3
        Screen.RECORDINGS -> 4
        Screen.SETTINGS, Screen.LISTS -> 5
        else -> 0
    }
    var railIndex by remember { mutableIntStateOf(indexFor(nav.screen)) }
    LaunchedEffect(nav.screen) { railIndex = indexFor(nav.screen) }
    // Doble pulsación (ratón o dos OK seguidos del mando) = vista inmersiva.
    // El clic simple del ratón lo resuelve cada fila; el mando pasa por activate(index).
    var lastTapScreen by remember { mutableStateOf<Screen?>(null) }
    var lastTapAt by remember { mutableStateOf(0L) }
    fun enterFull(screen: Screen) {
        nav.enterImmersive(screen)
        if (screen == Screen.LIVE) nav.liveGroupsExpanded = true
        lastTapScreen = null
        lastTapAt = 0L
    }
    fun clickPrimary(screen: Screen) {
        nav.reset(screen)
    }
    fun clickAccess(screen: Screen) {
        nav.go(screen)
    }
    fun activate(index: Int) {
        railIndex = index
        val isPrimary = index < primary.size
        val screen = if (isPrimary) primary[index].third else accesses[index - primary.size].third
        val now = System.currentTimeMillis()
        if (lastTapScreen == screen && now - lastTapAt in 1..450) {
            enterFull(screen)
        } else {
            lastTapScreen = screen
            lastTapAt = now
            if (isPrimary) clickPrimary(screen) else clickAccess(screen)
        }
    }
    Column(
        Modifier
            .width(196.dp)
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color(0xFF101726), Color(0xFF0C101A), Color(0xFF1A1530))
                )
            )
            // El carril entero es UN solo destino de foco y el resalte lo lleva `railIndex`:
            // ↑/↓ recorren sus seis elementos sin depender del foco de Compose, OK acciona
            // el resaltado (el foco se queda aquí) y → entra en la columna de contenido.
            .focusRequester(railFocus)
            .onFocusChanged {
                railHasFocus = it.hasFocus
                nav.railFocused = it.hasFocus
            }
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                        railIndex = (railIndex - 1).coerceAtLeast(0)
                        true
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                        railIndex = (railIndex + 1).coerceAtMost(total - 1)
                        true
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> true
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        val target = nav.contentFocus
                        if (target != null) {
                            runCatching { target.requestFocus() }
                        } else {
                            focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Right)
                        }
                        true
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    android.view.KeyEvent.KEYCODE_ENTER,
                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        if (event.nativeKeyEvent.repeatCount == 0) activate(railIndex)
                        true
                    }
                    else -> false
                }
            }
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Icono dorado de la app (el mismo que se instala en el dispositivo), no solo el nombre escrito.
        com.jyan.nebulatv.ui.components.BrandLogoAuto()
        Spacer(Modifier.height(12.dp))
        primary.forEachIndexed { index, (icon, label, screen) ->
            RailTab(
                icon, label,
                nav.screen == screen || (screen == Screen.MOVIES && nav.screen == Screen.DETAIL),
                { railIndex = index; clickPrimary(it) },
                screen,
                Modifier,
                // Doble clic = expandir el siguiente nivel completo: en TV en vivo
                // se muestran las categorías y, dentro de ellas, el siguiente doble
                // clic expande los canales (y otro abre la reproducción). El clic
                // simple sigue navegando igual que antes.
                onDoubleClick = { enterFull(screen) },
                focused = railHasFocus && railIndex == index,
                zoneActive = railHasFocus,
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x22FFFFFF)))
        Spacer(Modifier.weight(1f))
        Text(tr("ACCESOS"), color = Oled.Muted, fontSize = 9.sp, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(6.dp))
        accesses.forEachIndexed { offset, (icon, label, screen) ->
            val index = primary.size + offset
            RailAction(
                icon,
                tr(label),
                nav.screen == screen || (screen == Screen.SETTINGS && nav.screen == Screen.LISTS),
                railHasFocus && railIndex == index,
                railHasFocus,
                onDoubleClick = { enterFull(screen) },
            ) {
                railIndex = index
                clickAccess(screen)
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

/** Pestaña principal grande, con icono + texto completo. El resalte del mando lo decide el carril. */
@Composable
private fun RailTab(
    icon: String,
    label: String,
    selected: Boolean,
    onPrimary: (Screen) -> Unit,
    screen: Screen,
    modifier: Modifier = Modifier,
    onDoubleClick: () -> Unit = {},
    focused: Boolean = false,
    /** true cuando el foco está en el carril: si no, lo seleccionado se atenúa. */
    zoneActive: Boolean = true,
) {
    val currentPrimary by androidx.compose.runtime.rememberUpdatedState(onPrimary)
    val currentDouble by androidx.compose.runtime.rememberUpdatedState(onDoubleClick)
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .fillMaxWidth()
            .height(78.dp)
            .padding(vertical = 3.dp)
            // Con el mando: relleno blanco, texto oscuro y borde azul grueso (distinto de «seleccionada»).
            .tvVirtualFocus(focused, radius = 14.dp, borderColor = Oled.SelectBorder, scaleSelected = 0.02f, borderWidth = 3.dp, shadow = 0f)
            .clip(shape)
            .background(
                when {
                    focused -> androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(Oled.SelectFill, Oled.SelectFillEnd)
                    )
                    selected -> androidx.compose.ui.graphics.Brush.linearGradient(
                        if (zoneActive) listOf(Color(0xFF2E7DFF), Color(0xFF7C6BFF))
                        else listOf(Color(0x552E7DFF), Color(0x557C6BFF))
                    )
                    else -> androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(Color(0x221D283B), Color(0x111D283B))
                    )
                }
            )
            .border(
                if (selected && !focused) 2.dp else 1.dp,
                if (selected && !focused) Color(0xFF9F8BFF) else Color(0x22FFFFFF),
                shape,
            )
            .pointerInput(screen) {
                detectTapGestures(
                    onTap = { currentPrimary(screen) },
                    // Doble clic de ratón (o doble OK del mando) = vista inmersiva.
                    onDoubleTap = { currentDouble() },
                )
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon, fontSize = 28.sp)
        Spacer(Modifier.width(12.dp))
        Text(
            tr(label),
            color = if (focused || selected) Color.White else Color(0xFFD7DCE8),
            fontSize = 17.sp,
            fontWeight = if (selected || focused) androidx.compose.ui.text.font.FontWeight.ExtraBold else androidx.compose.ui.text.font.FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun RailAction(
    icon: String,
    label: String,
    selected: Boolean,
    focused: Boolean,
    zoneActive: Boolean = true,
    onDoubleClick: () -> Unit = {},
    onClick: () -> Unit,
) {
    val currentClick by androidx.compose.runtime.rememberUpdatedState(onClick)
    val currentDouble by androidx.compose.runtime.rememberUpdatedState(onDoubleClick)
    val shape = RoundedCornerShape(9.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .padding(vertical = 2.dp)
            .tvVirtualFocus(focused, radius = 9.dp, borderColor = Oled.SelectBorder, scaleSelected = 0.02f, borderWidth = 3.dp, shadow = 0f)
            .clip(shape)
            .background(if (focused) Oled.SelectFill else if (selected) (if (zoneActive) Color(0x333A6BFF) else Color(0x1A3A6BFF)) else Color.Transparent)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { currentClick() },
                    onDoubleTap = { currentDouble() },
                )
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon, color = if (focused) Color.White else if (selected) Oled.Neon else Oled.Muted, fontSize = 17.sp)
        Spacer(Modifier.width(9.dp))
        Text(
            label,
            color = if (focused || selected) Color.White else Oled.Muted,
            fontSize = 13.sp,
            fontWeight = if (focused) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun TopTabs(nav: AppNav, onBack: () -> Unit, compact: Boolean = false) {
    val height = if (compact) 36 else 44
    val fontSize = if (compact) 10 else 11
    val tabWidth = if (compact) 74.dp else 104.dp
    val tabs = if (compact) {
        listOf("LIVE" to Screen.LIVE, "PELIS" to Screen.MOVIES, "SER" to Screen.SERIES, "SET" to Screen.SETTINGS)
    } else {
        listOf("EN VIVO" to Screen.LIVE, "PELÍCULAS" to Screen.MOVIES, "SERIES" to Screen.SERIES, "AJUSTES" to Screen.SETTINGS)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(Oled.Background)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        tabs.forEach { (label, target) ->
            CompactTab(
                label,
                nav.screen == target,
                { nav.go(target) },
                Modifier.width(tabWidth),
                heightDp = height,
                fontSizeSp = fontSize,
            )
            Spacer(Modifier.width(4.dp))
        }
        Spacer(Modifier.weight(1f))
        CompactTab(
            if (compact) "◀" else "Atrás",
            false,
            onBack,
            Modifier.width(if (compact) 48.dp else 64.dp),
            heightDp = height,
            fontSizeSp = fontSize,
        )
    }
}

@Composable
private fun CompactTab(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    heightDp: Int = 44,
    fontSizeSp: Int = 11,
) {
    Box(
        modifier
            .height(heightDp.dp)
            .tvNeonHover(focusable = false, radius = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Oled.Focus else Oled.Card)
            .border(1.dp, if (selected) Color.White else Oled.Glass, RoundedCornerShape(8.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Color.White else Oled.Muted,
            fontSize = fontSizeSp.sp,
            maxLines = 1,
        )
    }
}

private val BrushOLED = androidx.compose.ui.graphics.Brush.linearGradient(
    listOf(Oled.Black, Oled.Night, Oled.Deep, Oled.Purple)
)

@Composable
private fun Sidebar(nav: AppNav, container: AppContainer, onHide: () -> Unit) {
    val profile by container.repository.profiles.collectAsState()
    val current = container.repository.currentProfile()
    Column(
        Modifier
            .width(250.dp)
            .fillMaxSize()
            .background(Oled.Black.copy(alpha = 0.82f))
            .padding(vertical = 16.dp, horizontal = 10.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            com.jyan.nebulatv.ui.components.BrandLogo(56.dp)
            Spacer(Modifier.width(10.dp))
            Text("UNIQUE TV PLAYER", color = Oled.Focus, fontSize = 16.sp, maxLines = 2)
        }
        Text("Perfil: ${current.name}", color = Oled.Muted, fontSize = 15.sp, modifier = Modifier.padding(start = 12.dp, bottom = 12.dp))
        MenuItems.forEach { (label, target) ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .tvNeonHover(focusable = false)
                    .clickable { nav.go(target) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(tr(label), color = if (nav.screen == target) Oled.Neon else Oled.Text, fontSize = 19.sp)
            }
        }
        Spacer(Modifier.weight(1f))
        BigButton("Ocultar menú", onHide, Modifier.fillMaxWidth())
        Text("${profile.size} perfiles", color = Oled.Muted, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
    }
}
