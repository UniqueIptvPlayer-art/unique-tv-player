package com.jyan.nebulatv.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jyan.nebulatv.ui.theme.Oled
import kotlinx.coroutines.delay

/** Fila de [TvListDialog]: OK la acciona; ←/→ ajustan el valor si la fila lo admite. */
class TvRowItem(
    val label: String,
    val onOk: () -> Unit,
    val onLeft: (() -> Unit)? = null,
    val onRight: (() -> Unit)? = null,
)

/**
 * Diálogo de lista para el mando: un único destino de foco y el resalte lo lleva un índice.
 * ↑/↓ recorren, OK acciona, ←/→ ajustan. No depende del foco de cada botón.
 */
@Composable
fun TvListDialog(title: String, subtitle: String, rows: List<TvRowItem>, onClose: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    val state = rememberLazyListState()
    val focus = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    val safe = index.coerceIn(0, (rows.size - 1).coerceAtLeast(0))

    Dialog(onDismissRequest = onClose) {
        LaunchedEffect(Unit) {
            var tries = 0
            while (!hasFocus && tries < 25) {
                runCatching { focus.requestFocus() }
                delay(60)
                tries++
            }
        }
        LaunchedEffect(safe) {
            val visible = state.layoutInfo.visibleItemsInfo
            val first = visible.firstOrNull()?.index ?: 0
            val last = visible.lastOrNull()?.index ?: 0
            if (safe <= first || safe >= last) runCatching { state.scrollToItem((safe - 2).coerceAtLeast(0)) }
        }
        Column(
            Modifier
                .widthIn(min = 460.dp, max = 720.dp)
                .background(Oled.Surface, RoundedCornerShape(20.dp))
                .padding(20.dp)
                .focusRequester(focus)
                .onFocusChanged { hasFocus = it.hasFocus }
                .focusable()
                .onPreviewKeyEvent { event ->
                    val code = event.nativeKeyEvent.keyCode
                    val isOk = code == KeyEvent.KEYCODE_DPAD_CENTER ||
                        code == KeyEvent.KEYCODE_ENTER ||
                        code == KeyEvent.KEYCODE_NUMPAD_ENTER
                    val isArrow = code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN ||
                        code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
                    if (!isOk && !isArrow) return@onPreviewKeyEvent false
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                    val row = rows.getOrNull(safe)
                    when (code) {
                        KeyEvent.KEYCODE_DPAD_UP -> index = (safe - 1).coerceAtLeast(0)
                        KeyEvent.KEYCODE_DPAD_DOWN -> index = (safe + 1).coerceAtMost((rows.size - 1).coerceAtLeast(0))
                        KeyEvent.KEYCODE_DPAD_LEFT -> row?.onLeft?.invoke()
                        KeyEvent.KEYCODE_DPAD_RIGHT -> row?.onRight?.invoke()
                        else -> if (event.nativeKeyEvent.repeatCount == 0) row?.onOk?.invoke()
                    }
                    true
                },
        ) {
            Text(title, color = Oled.Text, fontSize = 24.sp)
            if (subtitle.isNotBlank()) Text(subtitle, color = Oled.Muted, fontSize = 14.sp)
            Spacer(Modifier.height(10.dp))
            LazyColumn(state = state, modifier = Modifier.heightIn(max = 380.dp)) {
                itemsIndexed(rows) { i, row ->
                    val selected = i == safe
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .clip(shape)
                            .background(if (selected) Oled.SelectFill else Oled.SurfaceLight)
                            .border(if (selected) 3.dp else 1.dp, if (selected) Oled.SelectBorder else Oled.Glass, shape)
                            .focusProperties { canFocus = false }
                            .clickable { index = i; row.onOk() }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            row.label,
                            color = if (selected) Color.White else Oled.Text,
                            fontSize = 17.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        if (row.onLeft != null) Arrow("◀", selected) { index = i; row.onLeft.invoke() }
                        if (row.onRight != null) Arrow("▶", selected) { index = i; row.onRight.invoke() }
                    }
                }
            }
        }
    }
}

@Composable
private fun Arrow(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .focusProperties { canFocus = false }
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 2.dp),
    ) {
        Text(text, color = if (selected) Color.White else Oled.Text, fontSize = 18.sp)
    }
}
