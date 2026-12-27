package com.jyan.nebulatv.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jyan.nebulatv.ui.theme.Oled
import kotlinx.coroutines.delay

/*
 * Selección «de mando» para las fichas (película, serie) y la barra del reproductor.
 *
 * Idea: la pantalla decide qué elemento está seleccionado (un índice) y lo dibuja
 * con un resalte muy visible. Así el D-pad y OK funcionan siempre igual, sin
 * depender de en qué elemento haya caído el foco de Compose (antes el foco podía
 * quedarse en un elemento sin resalte, p. ej. la «✕» o el póster, y parecía que
 * el mando no hacía nada).
 */

/**
 * Resalte del elemento seleccionado: escala, sombra y borde grueso. También
 * reacciona al ratón (hover más suave) y avisa con [onHover] al entrar el puntero.
 * No crea ningún nodo focusable.
 */
fun Modifier.tvVirtualFocus(
    selected: Boolean,
    radius: Dp = 18.dp,
    borderColor: Color = Oled.SelectBorder,
    onHover: (() -> Unit)? = null,
    /** Cuánto crece al estar seleccionado (1 + este valor). */
    scaleSelected: Float = 0.04f,
    borderWidth: Dp = 3.dp,
    /** Sombra al seleccionar: 0 quita el resplandor que se proyecta hacia abajo. */
    shadow: Float = 0f,
): Modifier = composed {
    var hovered by remember { mutableStateOf(false) }
    val currentHover by rememberUpdatedState(onHover)
    val scale by animateFloatAsState(
        targetValue = if (selected) 1f + scaleSelected else if (hovered) 1.03f else 1f,
        animationSpec = tween(110),
        label = "tvVirtualScale",
    )
    val frame = RoundedCornerShape(radius)
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            shadowElevation = if (selected) shadow else 0f
            spotShadowColor = borderColor
            this.shape = frame
            clip = false
        }
        .border(
            width = if (selected) borderWidth else if (hovered) 2.dp else 0.dp,
            color = if (selected) borderColor else Oled.Focus,
            shape = frame,
        )
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (event.changes.none { it.type == PointerType.Mouse }) continue
                    when (event.type) {
                        PointerEventType.Enter, PointerEventType.Move -> {
                            if (!hovered) {
                                hovered = true
                                currentHover?.invoke()
                            }
                        }
                        PointerEventType.Exit -> hovered = false
                        else -> Unit
                    }
                }
            }
        }
}

/**
 * Botón de ficha con selección por mando: al estar seleccionado se rellena de
 * blanco con texto oscuro, borde azul grueso y escala; no es focusable.
 */
@Composable
fun TvSelectButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    height: Dp = 72.dp,
    fontSize: Int = 19,
    onHover: () -> Unit = {},
) {
    val currentClick by rememberUpdatedState(onClick)
    val frame = RoundedCornerShape(height / 2)
    val fill = when {
        selected -> Brush.linearGradient(listOf(Oled.SelectFill, Oled.SelectFillEnd))
        primary -> Brush.linearGradient(listOf(Oled.Neon, Oled.Violet))
        else -> Brush.linearGradient(listOf(Oled.SurfaceLight, Oled.Indigo))
    }
    Box(
        modifier = modifier
            .height(height)
            .tvVirtualFocus(selected, radius = height / 2, borderColor = Oled.SelectBorder, onHover = onHover)
            .clip(frame)
            .background(fill)
            .pointerInput(Unit) { detectTapGestures(onTap = { currentClick() }) }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (primary && !selected) Oled.Black else Oled.Text,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Para los diálogos con botones normales (BigButton): al abrirse llevan el foco
 * al primer botón con reintentos, porque dentro de una ventana de diálogo el
 * nodo tarda unos fotogramas en poder recibir foco. Sin esto el resalte no
 * aparecía hasta la segunda pulsación del mando.
 */
fun Modifier.autoFocusFirst(): Modifier = composed {
    val requester = remember { FocusRequester() }
    var gotFocus by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        var tries = 0
        while (!gotFocus && tries < 25) {
            runCatching { requester.requestFocus() }
            delay(70)
            tries++
        }
    }
    this
        .focusRequester(requester)
        .onFocusChanged { gotFocus = it.hasFocus }
        .focusGroup()
}
