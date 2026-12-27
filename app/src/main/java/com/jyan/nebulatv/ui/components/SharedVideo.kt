package com.jyan.nebulatv.ui.components

import android.graphics.Color as AColor
import android.view.View
import android.view.ViewGroup
import android.util.TypedValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.ui.AppNav
import kotlin.math.roundToInt

/**
 * Guarda las vistas de vídeo de la app, una por modo de superficie: SurfaceView
 * para pantalla completa (máxima fluidez, como VLC) y TextureView para la
 * miniatura, la vista previa y el filtro de imagen.
 */
class VideoHost {
    private val views = mutableMapOf<Boolean, PlayerView>()
    /** La vista del modo activo (la última usada). */
    var view: PlayerView? = null
    /** Mientras se reinicia la superficie, el update no debe reenganchar el player. */
    var resettingSurface = false

    fun get(texture: Boolean): PlayerView? = views[texture]
    fun put(texture: Boolean, playerView: PlayerView) {
        views[texture] = playerView
        view = playerView
    }
}

/** Dónde se pinta el vídeo: nada, pantalla completa o un rectángulo (vista previa / miniatura). */
sealed class VideoTarget {
    data object Hidden : VideoTarget()
    data object Full : VideoTarget()
    data class Box(val rect: Rect) : VideoTarget()
}

fun resizeModeFor(aspect: String): Int = when (aspect) {
    "16:9" -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
    "4:3" -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_HEIGHT
    "ZOOM" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    "ESTIRAR" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
}

/**
 * Capa de vídeo única. Vive siempre en la raíz de la app: al pasar de vista previa a pantalla completa
 * solo cambia su tamaño/posición. No se destruye la superficie, no se reconecta el canal y no hay parpadeo.
 */
@Composable
fun SharedVideoLayer(
    container: AppContainer,
    target: VideoTarget,
    aspect: String,
    subtitleSize: Float,
) {
    val exo by container.player.player.collectAsState()
    val settings by container.settings.flow.collectAsState()
    val density = LocalDensity.current
    // Petición del motor de un reinicio limpio de superficie (audio sin imagen).
    val stallToken by container.player.videoStalled.collectAsState()
    val placement = when (target) {
        is VideoTarget.Box -> Modifier
            .offset { IntOffset(target.rect.left.roundToInt(), target.rect.top.roundToInt()) }
            .size(
                with(density) { target.rect.width.toDp() },
                with(density) { target.rect.height.toDp() },
            )
        VideoTarget.Full -> Modifier.fillMaxSize()
        // Fuera de pantalla y pequeño, pero SIEMPRE adjunto y visible: así la
        // superficie del vídeo nunca se destruye ni se vuelve a crear.
        VideoTarget.Hidden -> Modifier
            .offset { IntOffset(-20_000, -20_000) }
            .size(2.dp)
    }
    // UNA SOLA superficie para todos los modos (vista previa, miniatura y pantalla completa):
    // SurfaceView, el decodificador escribe directo en ella, como VLC. Antes se cambiaba de
    // TextureView a SurfaceView al entrar/salir de pantalla completa: la vista se destruía y se
    // creaba otra, y ese intercambio era el destello de imagen. Ahora la vista es la misma y
    // solo cambian su tamaño y su posición.
    val useTexture = false
    AndroidView(
        factory = { ctx ->
            (container.videoHost.get(useTexture) ?: (
                android.view.LayoutInflater.from(ctx).inflate(
                    if (useTexture) com.jyan.nebulatv.R.layout.view_shared_video
                    else com.jyan.nebulatv.R.layout.view_shared_video_surface,
                    null,
                ) as PlayerView
                ).apply {
                useController = false
                // La vista nativa nunca toma el foco: las teclas del mando llegan siempre a la capa Compose.
                isFocusable = false
                isFocusableInTouchMode = false
                // Fondo negro propio (franjas de aspect ratio) y obturador transparente: sin destello negro al cambiar de canal.
                setBackgroundColor(AColor.BLACK)
                setShutterBackgroundColor(AColor.TRANSPARENT)
                setKeepContentOnPlayerReset(true)
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }).also {
                (it.parent as? ViewGroup)?.removeView(it)
                container.videoHost.put(useTexture, it)
            }
        },
        update = { v ->
            if (v.player !== exo && !container.videoHost.resettingSurface) v.player = exo
            // No se suelta/reengancha aquí: este bloque corre en cada recomposición y, mientras la
            // superficie nueva aún se creaba, hacerlo provocaba destellos tras el doble clic.
            // PlayerView ya conecta la superficie cuando está lista.
            val mode = resizeModeFor(aspect)
            if (v.resizeMode != mode) v.resizeMode = mode
            val sv = v.subtitleView
            // Solo se reaplica cuando cambia algo: este update corre en cada
            // recomposición y no debe hacer trabajo de más mientras hay vídeo.
            val subtitleKey = "$subtitleSize|${settings.subtitleBottom}|${settings.subtitleStyle}"
            if (sv != null && sv.tag != subtitleKey) {
                sv.tag = subtitleKey
                sv.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleSize)
                // Posición vertical configurable (2 %–40 % desde abajo): el usuario decide.
                sv.setBottomPaddingFraction((settings.subtitleBottom.coerceIn(0, 50)) / 100f)
                try {
                    val parts = settings.subtitleStyle.split("|")
                    val fg = when (parts.getOrNull(0)?.uppercase()) {
                        "AMARILLO" -> AColor.YELLOW
                        else -> AColor.WHITE
                    }
                    val bg = when (parts.getOrNull(2)?.uppercase()) {
                        "FONDO" -> AColor.argb(180, 0, 0, 0)
                        else -> AColor.TRANSPARENT
                    }
                    val edgeType = when (parts.getOrNull(3)?.uppercase()) {
                        "CONTORNO" -> androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE
                        // Sombra legible sobre cualquier fondo (imagen o vídeo claro).
                        "SOMBRA" -> androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
                        else -> androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_NONE
                    }
                    sv.setStyle(androidx.media3.ui.CaptionStyleCompat(fg, bg, AColor.TRANSPARENT, edgeType, AColor.BLACK, null))
                } catch (_: Throwable) {}
            }
            // Nunca GONE/INVISIBLE: ocultar la vista destruiría la superficie y
            // el siguiente cambio de tamaño volvería a crear el vídeo (parpadeo).
            if (v.visibility != View.VISIBLE) v.visibility = View.VISIBLE
        },
        modifier = placement,
        // La vista que se retira suelta siempre el reproductor: Media3 solo limpia la superficie
        // si es la suya, así que no afecta a la nueva; y al reutilizarla se vuelve a enganchar.
        onRelease = { v -> v.player = null },
    )

    // Audio activo sin imagen: se suelta y se vuelve a enganchar la superficie
    // de vídeo (el reproductor NO se toca, el audio sigue sonando).
    LaunchedEffect(stallToken, exo) {
        if (stallToken <= 0 || exo == null) return@LaunchedEffect
        val view = container.videoHost.view ?: return@LaunchedEffect
        if (container.videoHost.resettingSurface) return@LaunchedEffect
        container.videoHost.resettingSurface = true
        try {
            view.player = null
            kotlinx.coroutines.delay(180)
        } finally {
            container.videoHost.resettingSurface = false
            if (view.player == null) view.player = container.player.player.value
        }
    }
}

/** Hueco que reserva la pantalla para la vista previa; la capa de vídeo se coloca exactamente encima. */
@Composable
fun VideoSlot(nav: AppNav, modifier: Modifier = Modifier, mini: Boolean = false) {
    DisposableEffect(Unit) {
        onDispose {
            if (mini) nav.miniRect = null else nav.videoRect = null
        }
    }
    Box(modifier.onGloballyPositioned {
        if (mini) nav.miniRect = it.boundsInRoot() else nav.videoRect = it.boundsInRoot()
    })
}
