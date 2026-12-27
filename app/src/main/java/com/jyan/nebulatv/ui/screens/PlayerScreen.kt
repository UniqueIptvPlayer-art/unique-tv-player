package com.jyan.nebulatv.ui.screens

import kotlinx.coroutines.Job
import com.jyan.nebulatv.ui.components.TvRowItem
import com.jyan.nebulatv.ui.components.TvListDialog
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import android.content.Context
import android.content.Intent
import android.view.ViewGroup
import android.util.TypedValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.MainActivity
import com.jyan.nebulatv.RemoteKeys
import com.jyan.nebulatv.player.PlayItem
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.components.BigButton
import com.jyan.nebulatv.ui.components.autoFocusFirst
import com.jyan.nebulatv.ui.components.tvVirtualFocus

import com.jyan.nebulatv.ui.components.MessageToast
import com.jyan.nebulatv.ui.mouse.MouseManager
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.theme.Oled
import com.jyan.nebulatv.util.formatClock
import com.jyan.nebulatv.util.tr
import com.jyan.nebulatv.util.formatDuration
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Un botón de la barra inferior del reproductor (el mando trabaja sobre la lista por índice). */
private class BarAction(
    val label: String,
    val width: Int,
    val primary: Boolean = false,
    val flexGapBefore: Boolean = false,
    val trailingText: String? = null,
    val onClick: () -> Unit,
)

/**
 * Botón compacto de la barra. `selected` lo decide el reproductor (índice de la
 * barra con ←/→): se dibuja relleno de blanco con borde azul grueso. No es
 * focusable: así el foco de Compose no puede quedarse en un botón sin resalte.
 */
@Composable
private fun SmallCtrl(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    selected: Boolean = false,
    onHover: (() -> Unit)? = null,
) {
    val currentClick by rememberUpdatedState(onClick)
    Box(
        modifier
            .height(48.dp)
            .tvVirtualFocus(selected, radius = 8.dp, borderColor = Oled.SelectBorder, onHover = onHover)
            .clip(RoundedCornerShape(7.dp))
            .background(
                when {
                    selected -> Oled.SelectFill
                    primary -> Oled.Focus
                    else -> Oled.Card.copy(alpha = 0.82f)
                },
            )
            .border(1.dp, if (primary && !selected) Color.White else Oled.Glass, RoundedCornerShape(7.dp))
            .focusProperties { canFocus = false }
            // El clic actúa al PULSAR: no espera a soltar ni se pierde si la barra se redibuja.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    currentClick()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected || primary) Color.White else Oled.Text,
            fontSize = 11.sp,
            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
fun PlayerScreen(
    nav: AppNav,
    container: AppContainer,
    mouse: MouseManager,
    onToggleSidebar: () -> Unit,
) {
    val context = LocalContext.current
    val item = nav.playItem ?: return
    val exo by container.player.player.collectAsState()
    val status by container.player.status.collectAsState()
    val mediaInfo by container.player.mediaInfo.collectAsState()
    val diagnostics by container.player.diagnostics.collectAsState()
    val settings by container.settings.flow.collectAsState()
    val channelLocked by container.player.channelLocked.collectAsState()
    val programsMap by container.repository.programs.collectAsState()
    val playlists by container.repository.playlists.collectAsState()
    val activeIds by container.repository.activeIds.collectAsState()
    // La cabecera y el zapping no deben recalcular toda la guía/lista cada segundo.
    val currentMinute = System.currentTimeMillis() / 60_000L
    val nowProgram = remember(item.channelId, programsMap, settings.timezoneOffsetMinutes, currentMinute) {
        container.repository.programsFor(item.channelId).firstOrNull {
            System.currentTimeMillis() in it.start until it.end
        }
    }
    val scope = rememberCoroutineScope()
    val toast by container.repository.message.collectAsState()
    var controls by remember { mutableStateOf(true) }
    // Foco del mando: la raíz del reproductor siempre es focusable para recibir
    // las teclas, y la barra de controles tiene su propio foco navegable.
    val keyFocus = remember { FocusRequester() }
    // Botón resaltado de la barra inferior con el mando (-1 = el mando controla el vídeo).
    var barIndex by remember { mutableIntStateOf(-1) }
    var controlEpoch by remember { mutableIntStateOf(0) }
    var seekFeedback by remember { mutableStateOf<SeekFeedback?>(null) }
    var qualityChoice by remember { mutableStateOf("AUTO") }
    var fullscreen by remember { mutableStateOf(false) }
    // El diálogo vive en AppNav: el clic derecho puede cerrarlo antes de salir.
    val dialog = nav.playerDialog
    fun setDialog(value: String) { nav.playerDialog = value }
    var volumeHint by remember { mutableStateOf(false) }
    var volumeHintGen by remember { mutableIntStateOf(0) }
    // Cada cambio reinicia el temporizador: la ventana se oculta 1,5 s después del ÚLTIMO cambio
    // (antes el sí/no no reiniciaba y podía quedarse visible o desaparecer antes de tiempo).
    fun flashVolume() {
        volumeHint = true
        volumeHintGen++
    }
    var recentBar by remember { mutableStateOf(false) }
    val recentChannels by produceState(emptyList<Channel>(), item.channelId, recentBar) {
        value = if (recentBar) container.repository.channelWindow(item.channelId, 8) else emptyList()
    }
    var infoUntil by remember { mutableStateOf(0L) }
    val subtitleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
            container.player.play(item.copy(subtitleUrl = uri.toString()))
            container.repository.notify("Subtítulos cargados desde USB")
        }
    }

    fun revealControls() {
        controls = true
        controlEpoch++
    }

    fun seekBy(deltaMs: Long) {
        if (item.live) return
        val player = container.player.player.value
        val duration = player.duration.takeIf { it > 0 } ?: status.duration
        val target = (player.currentPosition + deltaMs).coerceIn(0L, if (duration > 0) duration else Long.MAX_VALUE)
        container.player.seekTo(target)
        seekFeedback = SeekFeedback(deltaMs, target, duration)
        revealControls()
    }

    // Se observa el ratón sin recomponer el reproductor en cada movimiento.
    LaunchedEffect(Unit) {
        var last = 0L
        mouse.cursor.collect {
            val now = System.currentTimeMillis()
            if (!controls || now - last > 500L) {
                last = now
                revealControls()
            }
        }
    }
    // El foco no puede perderse: al entrar, al ocultar los controles y al
    // cerrar un diálogo vuelve a la raíz del reproductor.
    LaunchedEffect(Unit) { runCatching { keyFocus.requestFocus() } }
    LaunchedEffect(controls) { if (!controls) runCatching { keyFocus.requestFocus() } }
    LaunchedEffect(dialog) { if (dialog.isEmpty()) runCatching { keyFocus.requestFocus() } }
    // La barra sigue visible mientras se navega por ella con el mando: cada
    // pulsación reinicia el contador (revealControls) y el plazo es más largo.
    LaunchedEffect(controlEpoch, status.playing, barIndex) {
        if (controls && status.playing) {
            delay(if (barIndex >= 0) 7000 else 3000)
            controls = false
        }
    }
    // Si la barra desaparece, el mando vuelve a controlar el vídeo.
    val barVisible = controls || !status.playing
    LaunchedEffect(barVisible) { if (!barVisible) barIndex = -1 }
    LaunchedEffect(seekFeedback) {
        if (seekFeedback != null) {
            delay(1400)
            seekFeedback = null
        }
    }
    // Reanudar SIEMPRE que haga falta: si el reproductor quedó detenido (mini,
    // salir a segundo plano o error) se vuelve a preparar en el mismo punto
    // guardado; si ya suena este mismo canal, no se reconecta.
    fun ensurePlayback(reasonItem: PlayItem = item) {
        val exo = container.player.player.value
        val idle = exo.playbackState == ExoPlayer.STATE_IDLE
        val needsReplay = container.player.currentItem?.key != reasonItem.key || status.error.isNotBlank() || idle
        if (!needsReplay) return
        val saved = if (!reasonItem.live && reasonItem.resumeMs <= 0L) {
            container.repository.progressEntry(reasonItem.key)?.positionMs ?: 0L
        } else reasonItem.resumeMs
        container.player.play(if (saved > 0L) reasonItem.copy(resumeMs = maxOf(saved, reasonItem.resumeMs)) else reasonItem)
    }
    LaunchedEffect(item.key, item.resumeMs) {
        qualityChoice = "AUTO"
        ensurePlayback()
        container.player.restoreVolume()
    }

    // Al volver del segundo plano la actividad pudo parar el reproductor: se
    // recupera sin pantalla negra, en la última posición guardada.
    val activity = context as? ComponentActivity
    DisposableEffect(activity, item.key) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) ensurePlayback()
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    // Historial: solo cuando la reproducción arranca de verdad, no al pulsar Play.
    LaunchedEffect(status.playing, item.key) {
        if (status.playing) {
            container.repository.recordPlayed(item.contentType, item.historyKey.ifBlank { item.key })
        }
    }

    LaunchedEffect(recentBar) {
        if (recentBar) {
            delay(3500)
            recentBar = false
        }
    }

    LaunchedEffect(volumeHintGen) {
        if (volumeHintGen > 0) {
            delay(1500)
            volumeHint = false
        }
    }

    var neighbors by remember { mutableStateOf<Triple<String, Channel?, Channel?>?>(null) }
    var zapJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(item.channelId, item.live) {
        if (item.live && item.channelId.isNotBlank()) {
            neighbors = Triple(
                item.channelId,
                container.repository.zap(item.channelId, -1),
                container.repository.zap(item.channelId, 1),
            )
        }
    }

    fun switchChannel(delta: Int) {
        if (container.entitlement.state.value.expired) {
            container.repository.notify(tr("Prueba terminada · Desbloquea Pro para cambiar de canal"))
            return
        }
        if (container.player.isChannelLocked()) {
            container.repository.notify("Canal bloqueado: pulsa el candado para cambiarlo")
            return
        }
        infoUntil = System.currentTimeMillis() + 3000
        // Vecinos ya resueltos: el cambio es inmediato.
        val ready = neighbors?.takeIf { it.first == item.channelId }?.let { if (delta < 0) it.second else it.third }
        if (ready != null) {
            neighbors = null
            playChannel(nav, container, ready)
            return
        }
        if (zapJob?.isActive == true) return
        zapJob = scope.launch {
            val next = container.repository.zap(item.channelId, delta)
            if (next != null) playChannel(nav, container, next)
            else container.repository.notify("No hay más canales en las listas activas")
        }
    }

    // Botones de la barra inferior, en orden. El mando (←/→/OK) trabaja sobre esta
    // lista por índice, así que el resalte y la acción ejecutada siempre coinciden.
    val barActions = buildList<BarAction> {
        add(BarAction("⏮", 48) { switchChannel(-1) })
        add(BarAction(if (status.playing) "❚❚" else "▶", 60, primary = true) { container.player.togglePlayPause() })
        add(BarAction("⏭", 48) { switchChannel(1) })
        if (!item.live) {
            add(BarAction("−10 s", 58) { seekBy(-10_000) })
            add(BarAction("+10 s", 58) { seekBy(10_000) })
        }
        add(BarAction(tr("Audio"), 64, flexGapBefore = true) { setDialog("audio") })
        add(BarAction(tr("Subtítulos").take(4), 58) { setDialog("subs") })
        add(BarAction(tr("Guía"), 58) { setDialog("epg") })
        add(BarAction(tr("Info"), 58) { setDialog("info") })
        add(BarAction(tr("Calidad"), 72) { setDialog("quality") })
        add(
            BarAction(if (container.repository.isFavorite(item.channelId)) "♥" else "☆", 48) {
                if (item.channelId.isNotBlank()) container.repository.toggleFavorite(item.channelId)
            },
        )
        // Candado: fija el canal y reintenta solo si se cae la conexión.
        add(
            BarAction(if (channelLocked) "🔒" else "🔓", 52, primary = channelLocked) {
                val locked = container.player.toggleChannelLock()
                container.repository.notify(
                    if (locked) "Canal bloqueado: se reintentará automáticamente (máx. 10)"
                    else "Canal desbloqueado",
                )
            },
        )
        add(BarAction("−", 48, trailingText = "${(status.volume * 100).toInt()}%") { flashVolume(); container.player.changeVolume(-0.1f) })
        add(BarAction("+", 48) { flashVolume(); container.player.changeVolume(0.1f) })
        add(BarAction(tr("Más opciones").take(9) + " ⋯", 70, primary = true) { setDialog("more") })
    }

    DisposableEffect(mouse, item.key) {
        // El clic derecho lo gestiona AppRoot (en PLAYER sale a la miniventana).
        mouse.onMiddleClick = { container.player.togglePlayPause() }
        mouse.onWheel = { delta ->
            revealControls()
            flashVolume()
            container.player.changeVolume(-delta / 350f)
        }
        RemoteKeys.onPlayPause = { revealControls(); container.player.togglePlayPause() }
        RemoteKeys.onNext = { revealControls(); switchChannel(1) }
        RemoteKeys.onPrevious = { revealControls(); switchChannel(-1) }
        RemoteKeys.onForward = { seekBy(10_000) }
        RemoteKeys.onRewind = { seekBy(-10_000) }
        RemoteKeys.onPlayerMenu = { revealControls(); setDialog("more") }
        onDispose {
            RemoteKeys.clearPlayerKeys()
            RemoteKeys.onPlayerMenu = null
        }
    }

    DisposableEffect(Unit) {
        onDispose { nav.playerDialog = "" }
    }

    Box(
        Modifier
            .fillMaxSize()
            // Sin un nodo focusable la raíz no recibe las teclas del mando.
            .focusRequester(keyFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val code = event.nativeKeyEvent.keyCode
                val lastBar = barActions.lastIndex
                // Se entra a la barra por el botón ▶/❚❚.
                val entryIndex = 1.coerceAtMost(lastBar)
                when (code) {
                    // ←/→ entran en la barra y después pasan de botón en botón
                    // (el botón resaltado se acciona con OK). Cada pulsación
                    // mantiene la barra visible.
                    android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                        barIndex = if (barIndex < 0) entryIndex else (barIndex - 1).coerceAtLeast(0)
                        revealControls()
                        true
                    }
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        barIndex = if (barIndex < 0) entryIndex else (barIndex + 1).coerceAtMost(lastBar)
                        revealControls()
                        true
                    }
                    // ↑ desde la barra devuelve el control al vídeo; fuera de la
                    // barra cambia de canal en TV en vivo.
                    android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                        if (barIndex >= 0) {
                            barIndex = -1
                            revealControls()
                        } else if (item.live) {
                            switchChannel(-1)
                            infoUntil = System.currentTimeMillis() + 3000
                            revealControls()
                        } else {
                            revealControls()
                        }
                        true
                    }
                    // ↓ baja a la barra si está visible; con la barra oculta
                    // hace zapping en TV en vivo o la muestra en películas.
                    android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                        when {
                            barIndex >= 0 -> revealControls()
                            controls -> { barIndex = entryIndex; revealControls() }
                            item.live -> {
                                switchChannel(1)
                                infoUntil = System.currentTimeMillis() + 3000
                                revealControls()
                            }
                            else -> { barIndex = entryIndex; revealControls() }
                        }
                        true
                    }
                    // OK: acciona el botón resaltado de la barra; sin selección
                    // en la barra, pausa o reanuda. Se ignora la repetición.
                    android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                    android.view.KeyEvent.KEYCODE_ENTER,
                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        if (event.nativeKeyEvent.repeatCount == 0) {
                            revealControls()
                            if (barIndex in 0..lastBar) barActions[barIndex].onClick()
                            else container.player.togglePlayPause()
                        }
                        true
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY,
                    android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> { container.player.togglePlayPause(); revealControls(); true }

                    // Menú e Info del mando abren sus paneles del reproductor.
                    android.view.KeyEvent.KEYCODE_MENU -> { setDialog("more"); true }
                    android.view.KeyEvent.KEYCODE_INFO -> { setDialog("info"); true }

                    android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seekBy(10_000); true }
                    android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> { seekBy(-10_000); true }
                    android.view.KeyEvent.KEYCODE_MEDIA_NEXT,
                    android.view.KeyEvent.KEYCODE_CHANNEL_UP -> { switchChannel(1); revealControls(); true }
                    android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                    android.view.KeyEvent.KEYCODE_CHANNEL_DOWN -> { switchChannel(-1); revealControls(); true }

                    android.view.KeyEvent.KEYCODE_VOLUME_UP -> { flashVolume(); container.player.changeVolume(0.1f); true }
                    android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> { flashVolume(); container.player.changeVolume(-0.1f); true }
                    else -> false
                }
            },
    ) {
        // El vídeo lo dibuja la capa compartida de AppRoot (una única vista, sin recrearla al entrar en pantalla completa).
        // Aquí solo se captura el toque / doble toque, y el fondo es transparente para que se vea el vídeo.
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(item.live) {
                    detectTapGestures(
                        onTap = { if (controls) controls = false else revealControls() },
                        onDoubleTap = { offset ->
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            when {
                                !item.live && offset.x < width / 3f -> seekBy(-10_000)
                                !item.live && offset.x > width * 2f / 3f -> seekBy(10_000)
                                else -> fullscreen = !fullscreen
                            }
                        },
                    )
                },
        )

        // Un solo estado visible de carga para no confundir (sin "bufferizando/reintentando" por separado).
        if (status.error.isBlank() && (status.buffering || status.message.isNotBlank())) {
            Text("CARGANDO…", color = Oled.Neon, fontSize = 22.sp, modifier = Modifier.align(Alignment.Center))
        }
        if (status.error.isNotBlank()) {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 980.dp)
                    .background(Oled.Black.copy(alpha = 0.90f))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("ERROR DE STREAM", color = Oled.Danger, fontSize = 28.sp)
                Text(status.error, color = Oled.Text, fontSize = 17.sp, textAlign = TextAlign.Center)
                if (diagnostics.summary.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(diagnostics.summary, color = Oled.Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(12.dp))
                Row {
                    BigButton(tr("Reintentar"), { container.player.play(item) }, Modifier.width(200.dp), primary = true)
                    Spacer(Modifier.width(10.dp))
                    BigButton(tr("Reproductor externo"), {
                        val pos = container.player.player.value.currentPosition.takeIf { it > 0L } ?: status.position
                        if (!item.live && pos > 0L) container.repository.saveProgress(item.key, pos, status.duration)
                        container.player.stop()
                        val support = com.jyan.nebulatv.player.ExternalPlayer.supportsPositionFor(settings.externalPlayer)
                        val error = com.jyan.nebulatv.player.ExternalPlayer.launch(context, item.copy(resumeMs = pos), settings.externalPlayer, pos)
                        if (error != null) {
                            container.repository.notify(error)
                            container.player.play(item.copy(resumeMs = pos))
                        } else if (!item.live && pos > 0L && support == false) {
                            container.repository.notify("Este reproductor no acepta continuar en ${com.jyan.nebulatv.util.formatDuration(pos)}; tu progreso queda guardado")
                        }
                    }, Modifier.width(280.dp))
                    Spacer(Modifier.width(10.dp))
                    BigButton(tr("Siguiente canal"), { switchChannel(1) }, Modifier.width(230.dp))
                    Spacer(Modifier.width(10.dp))
                    BigButton(tr("Volver"), { nav.backToMini() }, Modifier.width(160.dp))
                }
            }
        }

        if (System.currentTimeMillis() < infoUntil) {
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
                    .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 28.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(item.title, color = Color.White, fontSize = 30.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text(nowProgram?.title ?: "En directo", color = Oled.Focus, fontSize = 19.sp)
                Text(formatClock(System.currentTimeMillis()), color = Oled.Muted, fontSize = 15.sp)
                Spacer(Modifier.height(10.dp))
                VideoSeekBar(status.position, status.duration, onSeek = {})
            }
        }

        seekFeedback?.let { feedback ->
            Column(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 80.dp, end = 40.dp)
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 28.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(if (feedback.deltaMs > 0) "+10 s" else "−10 s", color = Oled.Neon, fontSize = 32.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text("${formatDuration(feedback.positionMs)} / ${formatDuration(feedback.durationMs)}", color = Color.White, fontSize = 16.sp)
            }
        }

        if (recentBar) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 150.dp)
                    .background(Oled.Card.copy(alpha = 0.94f), RoundedCornerShape(24.dp))
                    .padding(12.dp),
            ) {
                recentChannels.forEach { channel ->
                    SmallCtrl(channel.name.take(12), {
                        if (container.player.isChannelLocked()) {
                            container.repository.notify("Canal bloqueado: pulsa el candado para cambiarlo")
                        } else {
                            playChannel(nav, container, channel)
                            recentBar = false
                        }
                    }, Modifier.width(140.dp))
                    Spacer(Modifier.width(6.dp))
                }
            }
        }

        if (volumeHint) {
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 110.dp)
                    .background(Oled.Surface.copy(alpha = 0.88f), RoundedCornerShape(30.dp))
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Volumen ${(status.volume * 100).toInt()}%", color = Oled.Text, fontSize = 18.sp)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.width(180.dp).height(8.dp).background(Oled.Glass, RoundedCornerShape(4.dp))) {
                    Box(
                        Modifier
                            .fillMaxWidth(status.volume.coerceIn(0f, 1f))
                            .height(8.dp)
                            .background(Oled.Neon, RoundedCornerShape(4.dp)),
                    )
                }
            }
        }

        if (controls || !status.playing) {
            // Cabecera mínima: título, programa y hora
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .background(BrushTop)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (item.live) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Oled.Danger)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text("EN VIVO", color = Color.White, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            }
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            item.title,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    if (nowProgram != null) {
                        Text(nowProgram.title, color = Oled.Muted, fontSize = 15.sp, maxLines = 1)
                    }
                }
                Text(formatClock(System.currentTimeMillis()), color = Color.White, fontSize = 14.sp)
            }

            // Barra inferior compacta
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(BrushBottom)
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                if (!item.live) {
                    VideoSeekBar(status.position, status.duration, onSeek = { container.player.seekTo(it) })
                    Spacer(Modifier.height(2.dp))
                }
                Row(
                    Modifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                ) {
                    barActions.forEachIndexed { index, action ->
                        if (action.flexGapBefore) Spacer(Modifier.weight(1f))
                        SmallCtrl(
                            action.label,
                            action.onClick,
                            Modifier.width(action.width.dp),
                            primary = action.primary,
                            selected = barIndex == index,
                            // Pasar el ratón selecciona el botón: OK del mando acciona ese mismo.
                            onHover = { barIndex = index; revealControls() },
                        )
                        action.trailingText?.let { Text(it, color = Oled.Text, fontSize = 12.sp) }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter)) { MessageToast(toast) }
    }

    when (dialog) {
        "audio" -> TrackDialog("Pistas de audio", container.player.tracks(C.TRACK_TYPE_AUDIO), { setDialog("") }) { container.player.selectTrack(it); setDialog("") }
        "subs" -> SubtitleDialog(
            container = container,
            settings = settings,
            tracks = container.player.tracks(C.TRACK_TYPE_TEXT),
            onPick = { container.player.selectTrack(it); setDialog("") },
            onDisable = { container.player.disableSubtitles(); setDialog("") },
            onAdd = { setDialog(""); subtitleLauncher.launch(arrayOf("*/*")) },
            onClose = { setDialog("") },
        )
        "epg" -> EpgDialog(nav, container, item, onClose = { setDialog("") })
        "info" -> InfoDialog(item, mediaInfo, status, diagnostics, onClose = { setDialog("") })
        "quality" -> QualityDialog(container, qualityChoice, mediaInfo, onSelect = { qualityChoice = it; container.player.setQuality(it); setDialog("") }, onClose = { setDialog("") })
        "more" -> MoreDialog(
            actions = listOf(
                "Imagen en imagen (PiP)" to {
                    val activity = context as? MainActivity
                    if (activity?.enterPip() != true) {
                        nav.backToMini()
                    }
                },
                "Grabar ahora (REC)" to {
                    container.recording.recordNow(item.title, item.url, item.headers)
                    container.repository.notify("Grabando ${item.title}")
                },
                "Información del vídeo" to { setDialog("info") },
                "Calidad de imagen" to { setDialog("quality") },
                "Opciones de reproducción" to { setDialog("opts") },
                "Reproductor externo" to {
                    // Guarda posición exacta antes de salir y pasa la posición al externo.
                    val pos = container.player.player.value.currentPosition.takeIf { it > 0L } ?: status.position
                    if (!item.live && pos > 0L) container.repository.saveProgress(item.key, pos, status.duration)
                    container.player.stop()
                    val support = com.jyan.nebulatv.player.ExternalPlayer.supportsPositionFor(settings.externalPlayer)
                    val error = com.jyan.nebulatv.player.ExternalPlayer.launch(context, item.copy(resumeMs = pos), settings.externalPlayer, pos)
                    if (error != null) {
                        container.repository.notify(error)
                        container.player.play(item.copy(resumeMs = pos))
                    } else {
                        if (!item.live && pos > 0L && support == false) {
                            container.repository.notify("Este reproductor no acepta continuar en ${com.jyan.nebulatv.util.formatDuration(pos)}; tu progreso queda guardado")
                        }
                        nav.miniPlayer = false
                        nav.miniRect = null
                        nav.back()
                    }
                },
                "Salir" to { nav.backToMini() },
            ),
            onClose = { if (dialog == "more") setDialog("") },
        )
        "opts" -> OptionsDialog(container, onLoadSubtitles = { subtitleLauncher.launch(arrayOf("*/*")) }, onClose = { setDialog("") })
        else -> Unit
    }
}

private data class SeekFeedback(val deltaMs: Long, val positionMs: Long, val durationMs: Long)

private val BrushTop = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent))
private val BrushBottom = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.58f)))

/** Barra de búsqueda compacta: se arrastra con ratón/táctil y muestra el tiempo exacto. */
@Composable
private fun VideoSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragMs by remember { mutableStateOf<Long?>(null) }
    val shown = dragMs ?: positionMs
    val fraction = if (durationMs > 0) (shown.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${formatDuration(shown)} / ${formatDuration(durationMs)}",
                color = Color.White,
                fontSize = 12.sp,
            )
            Spacer(Modifier.weight(1f))
            if (dragMs != null) Text("Suelta para buscar", color = Oled.Neon, fontSize = 11.sp)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (durationMs > 0) onSeek((offset.x / size.width * durationMs).toLong().coerceIn(0, durationMs))
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (durationMs > 0) dragMs = (offset.x / size.width * durationMs).toLong().coerceIn(0, durationMs)
                        },
                        onHorizontalDrag = { change, _ ->
                            if (durationMs > 0) {
                                dragMs = (change.position.x / size.width * durationMs).toLong().coerceIn(0, durationMs)
                                change.consume()
                            }
                        },
                        onDragEnd = {
                            val target = dragMs
                            dragMs = null
                            if (target != null) onSeek(target)
                        },
                        onDragCancel = { dragMs = null },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(5.dp).background(Oled.Glass, RoundedCornerShape(3.dp)))
            Box(Modifier.fillMaxWidth(fraction.coerceAtLeast(0.001f)).height(5.dp).background(Brush.horizontalGradient(listOf(Oled.Neon, Oled.Violet)), RoundedCornerShape(3.dp)))
            Box(Modifier.fillMaxWidth(fraction).height(18.dp), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.width(7.dp).height(14.dp).background(Color.White, RoundedCornerShape(4.dp)))
            }
        }
    }
}

@Composable
private fun InfoDialog(
    item: PlayItem,
    mediaInfo: com.jyan.nebulatv.player.MediaInfo,
    status: com.jyan.nebulatv.player.PlayerStatus,
    diagnostics: com.jyan.nebulatv.player.PlaybackDiagnostics,
    onClose: () -> Unit,
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .width(680.dp)
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Oled.Surface)
                .padding(22.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text("Información del vídeo", color = Oled.Text, fontSize = 23.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text(item.title, color = Oled.Focus, fontSize = 19.sp, modifier = Modifier.padding(top = 4.dp))
            Text(item.description.ifBlank { "Sin descripción disponible" }, color = Oled.Muted, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(vertical = 10.dp))
            val remaining = (status.duration - status.position).coerceAtLeast(0)
            InfoLine("Resolución", if (mediaInfo.width > 0 && mediaInfo.height > 0) "${mediaInfo.width} × ${mediaInfo.height}" else "Detectando…")
            InfoLine("Calidad", mediaInfo.qualityLabel)
            InfoLine("Códec", mediaInfo.codec.ifBlank { "No disponible" })
            InfoLine("Bitrate", if (mediaInfo.bitrate > 0) "${mediaInfo.bitrate / 1000} kbps" else "No disponible")
            InfoLine("Duración total", formatDuration(status.duration))
            InfoLine("Tiempo restante", formatDuration(remaining))
            Spacer(Modifier.height(10.dp))
            Text("Diagnóstico de reproducción", color = Oled.Text, fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            InfoLine("URL", diagnostics.urlRedacted.ifBlank { "—" })
            InfoLine("Protocolo", diagnostics.protocol.ifBlank { "—" })
            InfoLine("Tipo", diagnostics.kind.ifBlank { "—" })
            InfoLine("Estado", diagnostics.state.ifBlank { "—" })
            InfoLine("HTTP", if (diagnostics.httpCode > 0) diagnostics.httpCode.toString() else "—")
            InfoLine("Content-Type", diagnostics.contentType.ifBlank { "—" })
            InfoLine("Error Media3", diagnostics.errorCodeName.ifBlank { "—" })
            InfoLine("Causa", diagnostics.cause.ifBlank { "—" })
            InfoLine("Decoder", diagnostics.decoder.ifBlank { "—" })
            InfoLine("Tiempo a READY", if (diagnostics.timeToReadyMs > 0) "${diagnostics.timeToReadyMs} ms" else "—")
            InfoLine("Primer fotograma", if (diagnostics.firstFrameAt > 0) "Sí" else "No")
            InfoLine("Reintentos", diagnostics.retries.toString())
            Spacer(Modifier.height(14.dp))
            BigButton("Cerrar", onClose, Modifier.fillMaxWidth(), primary = true)
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = Oled.Muted, fontSize = 15.sp, modifier = Modifier.width(160.dp))
        Text(value, color = Oled.Text, fontSize = 15.sp)
    }
}

@Composable
private fun QualityDialog(
    container: AppContainer,
    selected: String,
    mediaInfo: com.jyan.nebulatv.player.MediaInfo,
    onSelect: (String) -> Unit,
    onClose: () -> Unit,
) {
    val options = container.player.qualityOptions()
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .autoFocusFirst()
                .width(460.dp)
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Oled.Surface)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text("Calidad", color = Oled.Text, fontSize = 23.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text("Actual: ${mediaInfo.qualityLabel}", color = Oled.Muted, fontSize = 14.sp)
            Spacer(Modifier.height(10.dp))
            options.forEach { option ->
                BigButton(
                    if (option == "AUTO") "AUTO (adaptativa)" else option,
                    { onSelect(option) },
                    Modifier.fillMaxWidth(),
                    primary = option == selected,
                    fontSize = 16,
                )
                Spacer(Modifier.height(6.dp))
            }
            if (options.size <= 1) Text("Este stream no ofrece varias calidades.", color = Oled.Muted, fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))
            BigButton("Cerrar", onClose, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun MoreDialog(actions: List<Pair<String, () -> Unit>>, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .autoFocusFirst()
                .width(460.dp)
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Oled.Surface)
                .padding(22.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text("Más opciones", color = Oled.Text, fontSize = 22.sp)
            Spacer(Modifier.height(12.dp))
            actions.forEach { (label, action) ->
                BigButton(label, { onClose(); action() }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
            }
            BigButton("Cerrar", onClose, Modifier.fillMaxWidth(), primary = true)
        }
    }
}

@Composable
private fun TrackDialog(
    title: String,
    tracks: List<com.jyan.nebulatv.player.TrackInfo>,
    onClose: () -> Unit,
    onPick: (com.jyan.nebulatv.player.TrackInfo) -> Unit,
) {
    val rows = tracks.map { track -> TvRowItem(track.label, { onPick(track) }) } + TvRowItem("Cerrar", onClose)
    TvListDialog(title, if (tracks.isEmpty()) "No hay pistas disponibles" else "", rows, onClose)
}

private val SubtitleStyles = listOf(
    "BLANCO|28|NINGUNO|NINGUNO" to "Blanco clásico",
    "BLANCO|28|NINGUNO|SOMBRA" to "Blanco con sombra",
    "BLANCO|28|FONDO|CONTORNO" to "Blanco con fondo",
    "AMARILLO|28|FONDO|CONTORNO" to "Amarillo con contorno",
    "AMARILLO|28|NINGUNO|CONTORNO" to "Amarillo con contorno sin fondo",
)

@Composable
private fun SubtitleDialog(
    container: AppContainer,
    settings: com.jyan.nebulatv.data.model.AppSettings,
    tracks: List<com.jyan.nebulatv.player.TrackInfo>,
    onPick: (com.jyan.nebulatv.player.TrackInfo) -> Unit,
    onDisable: () -> Unit,
    onAdd: () -> Unit,
    onClose: () -> Unit,
) {
    fun changeOffset(change: (Int) -> Int) {
        container.settings.update { s -> s.copy(subtitleOffsetMs = change(s.subtitleOffsetMs).coerceIn(-10_000, 10_000)) }
        container.player.applySettings()
    }
    fun changeSize(delta: Float) {
        container.settings.update { s -> s.copy(subtitleSize = (s.subtitleSize + delta).coerceIn(1f, 100f)) }
    }
    fun changeStyle(delta: Int) {
        val current = SubtitleStyles.indexOfFirst { it.first == settings.subtitleStyle }.coerceAtLeast(0)
        val next = SubtitleStyles[Math.floorMod(current + delta, SubtitleStyles.size)].first
        container.settings.update { s -> s.copy(subtitleStyle = next) }
    }
    fun changePosition(delta: Int) {
        container.settings.update { s -> s.copy(subtitleBottom = (s.subtitleBottom + delta).coerceIn(2, 40)) }
    }
    val styleName = SubtitleStyles.firstOrNull { it.first == settings.subtitleStyle }?.second ?: "Personalizado"
    val rows = buildList {
        tracks.forEach { track -> add(TvRowItem(track.label, { onPick(track) })) }
        add(TvRowItem("Desactivar subtítulos", onDisable))
        add(TvRowItem("Retraso: %+d ms".format(settings.subtitleOffsetMs), { changeOffset { 0 } }, { changeOffset { it - 500 } }, { changeOffset { it + 500 } }))
        add(TvRowItem("Tamaño: ${settings.subtitleSize.toInt().coerceIn(1, 100)} %", { changeSize(1f) }, { changeSize(-1f) }, { changeSize(1f) }))
        add(TvRowItem("Estilo: $styleName", { changeStyle(1) }, { changeStyle(-1) }, { changeStyle(1) }))
        add(TvRowItem("Posición: ${settings.subtitleBottom}%", { changePosition(2) }, { changePosition(-2) }, { changePosition(2) }))
        add(TvRowItem("Añadir desde USB (SRT/VTT)", onAdd))
        add(TvRowItem("Cerrar", onClose))
    }
    TvListDialog(
        tr("Subtítulos"),
        if (tracks.isEmpty()) "No hay pistas incrustadas en este stream" else "↑/↓ elegir · OK aplicar · ←/→ ajustar",
        rows,
        onClose,
    )
}

@Composable
private fun EpgDialog(nav: AppNav, container: AppContainer, item: PlayItem, onClose: () -> Unit) {
    val now = System.currentTimeMillis()
    val list = container.repository.programsFor(item.channelId).filter { it.end > now - 86_400_000L }.take(12)
    val channel by produceState<Channel?>(null, item.channelId) {
        value = container.repository.channelById(item.channelId)
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        Column(Modifier.autoFocusFirst().background(Oled.Surface, androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).padding(20.dp)) {
            Text("EPG — ${item.title}", color = Oled.Text, fontSize = 24.sp)
            list.forEach { program ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${formatClock(program.start)} ${program.title}", color = if (program.isLive) Oled.Neon else Oled.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    if (channel?.catchup == true && program.start < now) {
                        BigButton("Ver desde inicio", {
                            channel?.let { playChannel(nav, container, it, program.start) }
                        }, Modifier.width(250.dp), fontSize = 14)
                    }
                }
            }
            if (list.isEmpty()) Text("Sin información de programación", color = Oled.Muted, fontSize = 17.sp)
            BigButton("Cerrar", onClose, Modifier.fillMaxWidth(), primary = true)
        }
    }
}

@Composable
private fun OptionsDialog(container: AppContainer, onLoadSubtitles: () -> Unit, onClose: () -> Unit) {
    val settings by container.settings.flow.collectAsState()
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        Column(Modifier.autoFocusFirst().background(Oled.Surface, androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).padding(20.dp)) {
            Text("Opciones rápidas", color = Oled.Text, fontSize = 24.sp)
            Row {
                listOf(500, 1500, 3000, 5000, 10000, 30000).forEach { ms ->
                    BigButton("${ms / 1000}s", {
                        container.settings.update { it.copy(bufferMs = ms, bufferUserSet = true) }
                        container.player.applySettings()
                    }, Modifier.width(110.dp), primary = settings.bufferMs == ms, fontSize = 15)
                    Spacer(Modifier.width(4.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Row {
                listOf("AUTO", "16:9", "4:3", "ZOOM", "ESTIRAR").forEach { ratio ->
                    BigButton(ratio, { container.settings.update { it.copy(aspectRatio = ratio) } }, Modifier.width(140.dp), primary = settings.aspectRatio == ratio, fontSize = 15)
                    Spacer(Modifier.width(4.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            BigSliderInline("Subtítulos (%)", settings.subtitleSize, 1f, 100f) { container.settings.update { s -> s.copy(subtitleSize = it.coerceIn(1f, 100f)) } }
            BigSliderInline("A/V ms", settings.audioDelayMs.toFloat(), -2000f, 2000f) { container.player.applyAvSync(it.toInt()) }
            BigButton("Cargar subtítulos SRT/VTT desde USB", onLoadSubtitles, Modifier.fillMaxWidth())
            BigButton("Cerrar", onClose, Modifier.fillMaxWidth(), primary = true)
        }
    }
}

@Composable
private fun BigSliderInline(label: String, value: Float, min: Float, max: Float, onChange: (Float) -> Unit) {
    val fraction = ((value - min) / (max - min)).coerceIn(0f, 1f)
    Column(Modifier.padding(vertical = 5.dp)) {
        Text("$label: ${value.toInt()}", color = Oled.Text, fontSize = 17.sp)
        Box(
            Modifier
                .fillMaxWidth()
                .height(80.dp)
                .background(Oled.SurfaceLight, androidx.compose.foundation.shape.RoundedCornerShape(40.dp))
                .pointerInput(Unit) {
                    detectTapGestures { onChange(min + it.x / size.width * (max - min)) }
                },
        ) {
            Box(Modifier.fillMaxWidth(fraction.coerceAtLeast(0.005f)).height(10.dp).background(Oled.Neon))
        }
    }
}


