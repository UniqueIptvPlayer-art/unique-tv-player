package com.jyan.nebulatv.ui.mouse

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.jyan.nebulatv.data.SettingsStore
import com.jyan.nebulatv.ui.theme.Oled
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class CursorState(val position: Offset = Offset(-200f, -200f), val visible: Boolean = false)

/**
 * Observa botones/rueda del mouse sin dibujar ni reemplazar el puntero del sistema.
 * La Smart Box controla la apariencia y el movimiento del cursor desde sus ajustes.
 */
class MouseManager(private val settings: SettingsStore) {
    private val _cursor = MutableStateFlow(CursorState())
    val cursor: StateFlow<CursorState> = _cursor

    var onRightClick: (() -> Unit)? = null
    var onMiddleClick: (() -> Unit)? = null
    var onWheel: ((Float) -> Unit)? = null
    var onMouseBack: (() -> Unit)? = null

    fun updatePosition(position: Offset) {
        _cursor.value = CursorState(position, true)
    }

    fun wheelDelta(deltaY: Float): Float {
        val factor = when (settings.current.mouseSpeed) {
            "LENTO" -> 0.5f
            "RÁPIDO", "RAPIDO" -> 2f
            else -> 1f
        }
        return deltaY * factor
    }
}

@Composable
fun MouseRoot(mouse: MouseManager, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(mouse) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.type == PointerType.Mouse } ?: continue
                        mouse.updatePosition(change.position)
                        when (event.type) {
                            PointerEventType.Scroll -> {
                                val d = mouse.wheelDelta(change.scrollDelta.y)
                                if (d != 0f) mouse.onWheel?.invoke(d)
                            }
                            PointerEventType.Press -> {
                                if (event.buttons.isSecondaryPressed) {
                                    mouse.onRightClick?.invoke()
                                    change.consume()
                                } else if (event.buttons.isTertiaryPressed) {
                                    mouse.onMiddleClick?.invoke()
                                    change.consume()
                                } else if (event.buttons.isBackPressed) {
                                    mouse.onMouseBack?.invoke()
                                    change.consume()
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
    ) {
        content()
    }
}

/** Hover/foco obligatorio: escala 1.08x, borde neón y elevación en todo elemento clicable.
 *  Con mando a distancia el foco del D-pad activa exactamente el mismo indicador que el ratón. */
fun Modifier.tvNeonHover(
    radius: androidx.compose.ui.unit.Dp = 18.dp,
    /** false cuando el elemento ya es pulsable: dos focos seguidos hacían que OK no respondiera. */
    focusable: Boolean = true,
    onHover: ((Boolean) -> Unit)? = null,
): Modifier = composed {
    var hovered by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val active = hovered || focused
    val scale by animateFloatAsState(if (active) 1.06f else 1f, animationSpec = tween(120))
    DisposableEffect(active) {
        onHover?.invoke(active)
        onDispose { onHover?.invoke(false) }
    }
    this
        .then(if (focusable) Modifier.focusable() else Modifier)
        .onFocusChanged { focused = it.hasFocus }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            shadowElevation = 0f
            spotShadowColor = Oled.Focus
            shape = RoundedCornerShape(radius)
            clip = false
        }
        .border(
            width = if (active) 4.dp else 0.dp,
            color = if (active) Oled.SelectFill else Color.Transparent,
            shape = RoundedCornerShape(radius),
        )
        .border(
            width = if (active) 2.dp else 0.dp,
            color = if (active) Oled.SelectBorder else Color.Transparent,
            shape = RoundedCornerShape(radius),
        )
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (event.changes.none { it.type == PointerType.Mouse }) continue
                    when (event.type) {
                        PointerEventType.Enter, PointerEventType.Move -> hovered = true
                        PointerEventType.Exit -> hovered = false
                        else -> Unit
                    }
                }
            }
        }
}

/** Rueda del mouse => scroll horizontal en filas. */
fun Modifier.mouseWheelRow(state: LazyListState, enabled: Boolean = true): Modifier = composed {
    this.pointerInput(state, enabled) {
        if (!enabled) return@pointerInput
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type != PointerEventType.Scroll) continue
                val change = event.changes.firstOrNull { it.type == PointerType.Mouse } ?: continue
                val delta = change.scrollDelta.y + change.scrollDelta.x
                if (delta != 0f) {
                    state.dispatchRawDelta(-delta * 1.4f)
                    change.consume()
                }
            }
        }
    }
}
