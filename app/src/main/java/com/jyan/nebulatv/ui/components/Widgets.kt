package com.jyan.nebulatv.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import androidx.compose.ui.focus.onFocusChanged
import com.jyan.nebulatv.ui.mouse.mouseWheelRow
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.theme.CardShape
import com.jyan.nebulatv.ui.theme.Oled

@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    fontSize: Int = 20,
) {
    val bg = when {
        !enabled -> Brush.linearGradient(listOf(Oled.SurfaceLight.copy(alpha = 0.5f), Oled.SurfaceLight.copy(alpha = 0.5f)))
        primary -> Brush.linearGradient(listOf(Oled.Neon, Oled.Violet))
        else -> Brush.linearGradient(listOf(Oled.SurfaceLight, Oled.Indigo))
    }
    // Resalte de foco para el mando: borde blanco grueso sobre el botón que se
    // activará con OK (ficha de película, ajustes, diálogos...).
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .height(80.dp)
            .tvNeonHover(focusable = false, radius = 40.dp)
            .clip(RoundedCornerShape(40.dp))
            .background(bg)
            .border(
                if (focused) 3.dp else 1.dp,
                if (focused) Oled.SelectBorder else Oled.Glass,
                RoundedCornerShape(40.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 26.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (primary && enabled) Oled.Black else Oled.Text,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SmallChip(text: String, color: Color = Oled.Violet) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(30.dp))
            .background(color.copy(alpha = 0.24f))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(text, color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun NeonCard(
    title: String,
    subtitle: String = "",
    imageUrl: String = "",
    badge: String = "",
    description: String = "",
    width: Int = 300,
    height: Int = 190,
    onClick: () -> Unit,
    onRightClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    var hovered by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(width.dp)
            .height(height.dp)
            .tvNeonHover(focusable = false, radius = 18.dp) { hovered = it }
            .clickable { onClick() }
            .then(
                if (onRightClick != null) Modifier.pointerInputClick { onRightClick() } else Modifier
            )
    ) {
        Card(
            shape = CardShape,
            colors = CardDefaults.cardColors(containerColor = Oled.Surface),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                if (imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)))
                    )
                )
                if (badge.isNotBlank()) {
                    Box(Modifier.padding(10.dp).align(Alignment.TopStart)) { SmallChip(badge, Oled.Neon) }
                }
                Column(
                    modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
                ) {
                    Text(title, color = Oled.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (subtitle.isNotBlank()) Text(subtitle, color = Oled.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (hovered && description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(description, color = Oled.Text, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
                trailing?.let { Box(Modifier.align(Alignment.TopEnd).padding(8.dp)) { it() } }
            }
        }
    }
}

private fun Modifier.pointerInputClick(onRightClick: () -> Unit): Modifier = this.then(
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Main)
                if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) {
                    onRightClick()
                    e.changes.forEach { it.consume() }
                }
            }
        }
    }
)

@Composable
fun PosterCard(
    title: String,
    subtitle: String,
    poster: String,
    badge: String = "",
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var synopsis by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .width(300.dp)
            .height(450.dp)
            .tvNeonHover(focusable = false, radius = 18.dp) { synopsis = it }
            .clickable { onClick() }
    ) {
        Card(
            shape = CardShape,
            colors = CardDefaults.cardColors(containerColor = Oled.Surface),
            modifier = Modifier.fillMaxSize().border(1.dp, Oled.Glass, CardShape),
        ) {
            Box(Modifier.fillMaxSize()) {
                if (poster.isNotBlank()) {
                    AsyncImage(model = poster, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Oled.Indigo, Oled.Purple))))
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.93f)))))
                if (badge.isNotBlank()) Box(Modifier.padding(8.dp).align(Alignment.TopStart)) { SmallChip(badge, Oled.Neon) }
                Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                    Text(title, color = Oled.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, color = Oled.Muted, fontSize = 15.sp, maxLines = if (synopsis) 5 else 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun <T> TvRow(
    title: String,
    items: List<T>,
    key: (T) -> Any,
    rowHeight: androidx.compose.ui.unit.Dp = 220.dp,
    card: @Composable (T) -> Unit,
) {
    // Un mismo id repetido (proveedores que repiten entradas) rompía Compose:
    // en una lista perezosa cada clave debe ser única.
    val unique = remember(items) { items.distinctBy { key(it) } }
    if (unique.isEmpty()) return
    val state = rememberLazyListState()
    Column(Modifier.padding(vertical = 10.dp)) {
        Text(title, color = Oled.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 28.dp, bottom = 10.dp))
        LazyRow(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight)
                .mouseWheelRow(state),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 28.dp),
        ) {
            itemsIndexed(unique, key = { _, item -> key(item) }) { _, item -> card(item) }
        }
    }
}

data class KeyboardTarget(val label: String, val value: String, val onChange: (String) -> Unit)

class KeyboardState {
    var target by mutableStateOf<KeyboardTarget?>(null)
}

@Composable
fun rememberKeyboard(): KeyboardState = remember { KeyboardState() }

@Composable
@Suppress("UNUSED_PARAMETER")
fun TvTextField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboard: KeyboardState,
    modifier: Modifier = Modifier,
    password: Boolean = false,
) {
    val ime = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = 17.sp) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        textStyle = TextStyle(fontSize = 22.sp, color = Oled.Text),
        modifier = modifier
            .height(84.dp)
            .tvNeonHover(focusable = false, radius = 14.dp)
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)
                ) {
                    ime?.show()
                    true
                } else false
            },
    )
}

@Composable
fun BigKeyboardDialog(keyboard: KeyboardState, title: String = "Teclado de TV") {
    val target = keyboard.target ?: return
    Dialog(onDismissRequest = { keyboard.target = null }) {
        val compact = LocalConfiguration.current.screenWidthDp < 900
        Column(
            modifier = Modifier
                .background(Oled.Black)
                .padding(if (compact) 10.dp else 20.dp)
                // En pantallas bajas el teclado entero se puede desplazar: nunca se pierde una fila.
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, color = Oled.Neon, fontSize = if (compact) 20.sp else 24.sp, fontWeight = FontWeight.Bold)
            Text(target.label, color = Oled.Muted, fontSize = 15.sp)
            Text(
                if (target.label.contains("contraseña", true)) "•".repeat(target.value.length.coerceAtMost(24)) else target.value,
                color = Oled.Text, fontSize = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            fun press(text: String) {
                val next = target.value + text
                target.onChange(next)
                keyboard.target = target.copy(value = next)
            }
            // Todas las letras (A-Z), números y los símbolos que hacen falta para URLs y claves.
            val rows = listOf(
                "ABCDEFGHIJ", "KLMNOPQRST", "UVWXYZ0123", "456789-_.@", "/:?=&%#+,",
            )
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { letter ->
                        KeyButton(letter.toString(), { press(letter.toString()) }, Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(5.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                KeyButton("ESPACIO", { press(" ") }, Modifier.weight(2f))
                KeyButton("BORRAR", {
                    val next = target.value.dropLast(1)
                    target.onChange(next)
                    keyboard.target = target.copy(value = next)
                }, Modifier.weight(1.6f))
                KeyButton("Aceptar", { keyboard.target = null }, Modifier.weight(1.4f), primary = true)
            }
        }
    }
}

/** Tecla compacta que se adapta al ancho disponible del teclado de TV. */
@Composable
private fun KeyButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .height(56.dp)
            .tvNeonHover(focusable = false, radius = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (primary) Brush.linearGradient(listOf(Oled.Neon, Oled.Violet))
                else Brush.linearGradient(listOf(Oled.SurfaceLight, Oled.Indigo)),
            )
            .border(
                if (focused) 2.dp else 1.dp,
                if (focused) Oled.SelectBorder else Oled.Glass,
                RoundedCornerShape(12.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (primary) Oled.Black else Oled.Text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun BigProgress(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Box(
        modifier = modifier
            .height(80.dp)
            .fillMaxWidth()
            .tvNeonHover(focusable = false, radius = 40.dp)
            .clip(RoundedCornerShape(40.dp))
            .background(Oled.SurfaceLight.copy(alpha = 0.85f))
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || durationMs <= 0) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> { onSeek((positionMs - 15_000).coerceAtLeast(0)); true }
                    Key.DirectionRight -> { onSeek((positionMs + 15_000).coerceAtMost(durationMs)); true }
                    else -> false
                }
            }
            .pointerInput(onSeek, durationMs) {
                detectTapGestures { offset ->
                    if (durationMs > 0) onSeek((offset.x / size.width * durationMs).toLong().coerceIn(0, durationMs))
                }
                detectDragGestures { change, _ ->
                    if (durationMs > 0) onSeek((change.position.x / size.width * durationMs).toLong().coerceIn(0, durationMs))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceAtLeast(0.001f))
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.horizontalGradient(listOf(Oled.Neon, Oled.Violet)))
        )
    }
}

@Composable
fun MessageToast(text: String) {
    if (text.isBlank()) return
    Box(
        Modifier
            .fillMaxWidth()
            .padding(20.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(30.dp))
                .background(Oled.Surface.copy(alpha = 0.94f))
                .padding(horizontal = 26.dp, vertical = 14.dp)
        ) {
            Text(com.jyan.nebulatv.util.tr(text), color = Oled.Text, fontSize = 18.sp)
        }
    }
}

@Composable
fun BusyOverlay(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Oled.Neon)
            Spacer(Modifier.height(14.dp))
            Text(text, color = Oled.Text, fontSize = 20.sp)
        }
    }
}

@Composable
fun PosterPlaceholder(poster: String, modifier: Modifier = Modifier) {
    if (poster.isNotBlank()) {
        AsyncImage(model = poster, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.clip(CardShape))
    } else {
        Box(modifier.clip(CardShape).background(Brush.linearGradient(listOf(Oled.Indigo, Oled.Purple))))
    }
}

/**
 * Pequeño diálogo de acciones para una pulsación larga (canal o cartulina):
 * no ejecuta nada por sí solo; el usuario elige una acción y el diálogo se cierra.
 */
@Composable
fun TvActionDialog(
    title: String,
    subtitle: String = "",
    actions: List<Pair<String, () -> Unit>>,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .autoFocusFirst()
                .widthIn(max = 620.dp)
                .background(Oled.Surface, RoundedCornerShape(20.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                color = Oled.Text,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = Oled.Muted, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(14.dp))
            actions.forEach { (label, action) ->
                BigButton(label, { action() }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
            }
            BigButton("Cancelar", onClose, Modifier.fillMaxWidth(), primary = true)
        }
    }
}
