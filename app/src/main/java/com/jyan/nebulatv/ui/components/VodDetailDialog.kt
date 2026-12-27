package com.jyan.nebulatv.ui.components

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.data.model.displayGenre
import com.jyan.nebulatv.ui.theme.Oled
import com.jyan.nebulatv.util.CountryMapper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Ficha completa de película. Se abre con un solo clic y el primer clic NO
 * reproduce: primero se muestra sinopsis, reparto y acciones.
 *
 * Mando a distancia (1.9.1):
 *  - ← / → pasan entre «Reproducir», «Favoritos» y «Volver»; el botón
 *    seleccionado se ve relleno de blanco con borde azul grueso.
 *  - OK acciona el botón seleccionado.
 *  - ↑ / ↓ desplazan la sinopsis cuando es larga.
 *  - ATRÁS cierra la ficha.
 */
@Composable
fun VodDetailDialog(
    item: VodItem,
    loading: Boolean = false,
    isFavorite: Boolean = false,
    onFavorite: () -> Unit = {},
    onPlay: () -> Unit,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = true),
    ) {
        VodDetailContent(item, loading, isFavorite, onFavorite, onPlay, onClose)
    }
}

@Composable
private fun VodDetailContent(
    item: VodItem,
    loading: Boolean,
    isFavorite: Boolean,
    onFavorite: () -> Unit,
    onPlay: () -> Unit,
    onClose: () -> Unit,
) {
    // Botón seleccionado: 0 Reproducir · 1 Favoritos · 2 Volver.
    var selected by remember { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val openedAt = remember { System.currentTimeMillis() }

    // La raíz del diálogo recibe todas las teclas del mando. El foco se pide
    // DENTRO del diálogo y con reintentos: la ventana del diálogo tarda unos
    // fotogramas en poder aceptar foco (pedirlo desde fuera fallaba en silencio).
    val rootFocus = remember { FocusRequester() }
    var rootFocused by remember { mutableStateOf(false) }
    LaunchedEffect(rootFocused) {
        var tries = 0
        while (!rootFocused && tries < 40) {
            runCatching { rootFocus.requestFocus() }
            delay(70)
            tries++
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Oled.Black.copy(alpha = 0.82f))
            // pointerInput en vez de clickable: cierra al tocar fuera pero
            // no crea un elemento focusable que robe el foco del mando.
            .pointerInput(Unit) { detectTapGestures { onClose() } }
            .focusRequester(rootFocus)
            .onFocusChanged { rootFocused = it.hasFocus }
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> { selected = (selected - 1).coerceAtLeast(0); true }
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> { selected = (selected + 1).coerceAtMost(2); true }
                    AndroidKeyEvent.KEYCODE_DPAD_UP -> { scope.launch { scroll.animateScrollBy(-170f) }; true }
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> { scope.launch { scroll.animateScrollBy(170f) }; true }
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                    AndroidKeyEvent.KEYCODE_ENTER,
                    AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        // Se ignora la repetición de una pulsación larga y el OK que
                        // acaba de abrir la ficha, para no reproducir sin querer.
                        val fresh = System.currentTimeMillis() - openedAt > 350L
                        if (event.nativeKeyEvent.repeatCount == 0 && fresh) {
                            when (selected) {
                                0 -> onPlay()
                                1 -> onFavorite()
                                else -> onClose()
                            }
                        }
                        true
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .width(1060.dp)
                .heightIn(max = 700.dp)
                .pointerInput(Unit) { detectTapGestures { /* consume el clic dentro */ } }
                .background(Oled.Surface, RoundedCornerShape(20.dp))
                .padding(22.dp),
        ) {
            PosterPlaceholder(item.poster, Modifier.width(300.dp).height(450.dp))
            Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f).fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        item.name,
                        color = Oled.Text,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    // Solo ratón/táctil: no es focusable, así el mando no se queda
                    // atascado en un elemento sin resalte.
                    Text(
                        "✕",
                        color = Oled.Muted,
                        fontSize = 26.sp,
                        modifier = Modifier
                            .pointerInput(Unit) { detectTapGestures { onClose() } }
                            .padding(6.dp),
                    )
                }

                val country = item.countryName.ifBlank { item.country }
                val meta = listOf(
                    item.year,
                    item.duration,
                    item.quality,
                    com.jyan.nebulatv.util.cleanRating(item.rating).takeIf { it.isNotBlank() }?.let { "⭐ $it" },
                    country.takeIf { it.isNotBlank() && it != com.jyan.nebulatv.util.CountryResolver.OTHER }
                        ?.let { "${CountryMapper.flagForName(it)} $it" },
                ).filterNotNull().filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, color = Oled.Focus, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
                }
                val genre = item.displayGenre()
                if (genre.isNotBlank()) {
                    Text(com.jyan.nebulatv.util.trf("Género: {0}", com.jyan.nebulatv.util.GenreNames.localize(genre)), color = Oled.Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
                }

                Spacer(Modifier.height(10.dp))
                Column(Modifier.weight(1f).verticalScroll(scroll)) {
                    Text(
                        when {
                            item.description.isNotBlank() -> item.description
                            loading -> "Buscando sinopsis…"
                            else -> "Sin descripción disponible"
                        },
                        color = Oled.Text,
                        fontSize = 18.sp,
                        lineHeight = 25.sp,
                    )
                    if (item.description.isBlank() && !loading) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            com.jyan.nebulatv.util.tr("Añade una API key de TMDB u OMDb en Ajustes → Otro para ampliar la sinopsis."),
                            color = Oled.Muted,
                            fontSize = 14.sp,
                        )
                    }
                    if (item.director.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text("Director: ${item.director}", color = Oled.Text, fontSize = 16.sp)
                    }
                    if (item.cast.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Reparto: ${item.cast}", color = Oled.Muted, fontSize = 16.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TvSelectButton(
                        text = "▶ Reproducir",
                        selected = selected == 0,
                        primary = true,
                        onClick = onPlay,
                        onHover = { selected = 0 },
                        modifier = Modifier.weight(1.1f),
                        fontSize = 18,
                    )
                    Spacer(Modifier.width(14.dp))
                    TvSelectButton(
                        text = if (isFavorite) "★ Quitar de Favoritos" else "☆ Añadir a Favoritos",
                        selected = selected == 1,
                        onClick = onFavorite,
                        onHover = { selected = 1 },
                        modifier = Modifier.weight(1.4f),
                        fontSize = 18,
                    )
                    Spacer(Modifier.width(14.dp))
                    TvSelectButton(
                        text = "Volver",
                        selected = selected == 2,
                        onClick = onClose,
                        onHover = { selected = 2 },
                        modifier = Modifier.weight(0.8f),
                        fontSize = 18,
                    )
                }
                Text(
                    com.jyan.nebulatv.util.tr("◀ ▶ elegir   ·   OK aceptar   ·   ▲ ▼ leer sinopsis   ·   ATRÁS cerrar"),
                    color = Oled.Muted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
    }
}
