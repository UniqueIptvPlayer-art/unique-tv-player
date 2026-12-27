package com.jyan.nebulatv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jyan.nebulatv.ui.theme.Oled
import kotlinx.coroutines.launch

/**
 * Fila de pestañas/chips que nunca deja contenido cortado:
 * - arrastre táctil y rueda del ratón horizontal/vertical;
 * - flechas visibles y clicables cuando hay más contenido a izquierda o derecha.
 */
@Composable
fun HorizontalTabs(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = 4.dp, end = 48.dp),
    content: LazyListScope.() -> Unit,
) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Box(modifier) {
        LazyRow(
            state = state,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Scroll) {
                                val scroll = event.changes.firstOrNull()?.scrollDelta
                                val delta = scroll?.let { if (it.x != 0f) it.x else it.y } ?: 0f
                                if (delta != 0f) {
                                    scope.launch { state.scrollBy(delta * 220f) }
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                },
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }

        if (state.canScrollBackward) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(48.dp)
                    .background(Brush.horizontalGradient(listOf(Oled.Background, Color.Transparent)))
                    .clickable { scope.launch { state.animateScrollBy(-420f) } },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text("◀", color = Oled.Text, fontSize = 22.sp)
            }
        }
        if (state.canScrollForward) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(48.dp)
                    .clip(RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp))
                    .background(Brush.horizontalGradient(listOf(Color.Transparent, Oled.Background)))
                    .clickable { scope.launch { state.animateScrollBy(420f) } },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text("▶", color = Oled.Focus, fontSize = 22.sp)
            }
        }
    }
}
