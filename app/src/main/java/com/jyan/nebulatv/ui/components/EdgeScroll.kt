package com.jyan.nebulatv.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Detecta cuándo el cursor del ratón está pegado a un borde de la pantalla (sin consumir el evento).
 * [onEdge] recibe dx / dy ∈ {-1, 0, 1}: -1 = borde izquierdo/superior, 1 = derecho/inferior, 0 = ninguno.
 * La pantalla decide qué desplazar y a qué ritmo (suave, sin saltos).
 */
fun Modifier.edgeScroll(margin: Float = 0.03f, onEdge: (dx: Int, dy: Int) -> Unit): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Exit) { onEdge(0, 0); continue }
                val pos = event.changes.firstOrNull()?.position ?: continue
                val dx = when {
                    pos.x > size.width * (1f - margin) -> 1
                    pos.x < size.width * margin -> -1
                    else -> 0
                }
                val dy = when {
                    pos.y > size.height * (1f - margin) -> 1
                    pos.y < size.height * margin -> -1
                    else -> 0
                }
                onEdge(dx, dy)
            }
        }
    }
