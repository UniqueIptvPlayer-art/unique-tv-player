package com.jyan.nebulatv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.data.model.displayGenre
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.theme.Oled
import com.jyan.nebulatv.util.cleanRating

/**
 * Cartulina de película/serie: póster, puntuación real (si existe), nombre y
 * una línea con año/calidad. Compartida por el catálogo y la búsqueda para que
 * el resultado visual sea el mismo en toda la app.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniPoster(
    item: VodItem,
    showDescription: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onDoubleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** Avisa de cuándo la cartulina gana o pierde el foco (el catálogo recuerda la última usada). */
    onFocusChange: ((Boolean) -> Unit)? = null,
    /** Género hallado en segundo plano cuando la ficha del listado no lo trae. */
    genreHint: String = "",
    /** Reserva siempre la línea del género para que la cuadrícula no cambie de altura al llegar el dato. */
    reserveGenreLine: Boolean = false,
) {
    // Resalte claro de la cartulina que tiene el foco (D-pad o ratón): borde
    // neón y un leve aumento, sin animaciones costosas en el listado.
    var focused by remember { mutableStateOf(false) }
    val focusScale by animateFloatAsState(if (focused) 1.04f else 1f, label = "posterScale")
    val focusBorder by animateColorAsState(
        if (focused) Color(0xFF7C6BFF) else Color(0x22FFFFFF),
        label = "posterBorder",
    )
    Column(
        Modifier
            .padding(4.dp)
            .then(modifier)
            .onFocusChanged {
                focused = it.isFocused
                onFocusChange?.invoke(it.isFocused)
            }
            .then(
                if (onLongClick != null || onDoubleClick != null) {
                    Modifier.combinedClickable(
                        onClick = onClick,
                        onDoubleClick = onDoubleClick,
                        onLongClick = onLongClick,
                    )
                } else {
                    Modifier.clickable(onClick = onClick)
                },
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .graphicsLayer {
                    scaleX = focusScale
                    scaleY = focusScale
                }
                .tvNeonHover(focusable = false, radius = 12.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Oled.Surface)
                .border(if (focused) 3.dp else 1.dp, focusBorder, RoundedCornerShape(12.dp)),
        ) {
            if (item.poster.isNotBlank()) {
                AsyncImage(
                    model = item.poster,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Oled.Indigo, Oled.Purple)))) {
                    Text(
                        item.name.take(2).uppercase(),
                        color = Color(0x88FFFFFF),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
            // Puntuación de la película/serie (IMDb o la que traiga el metadato),
            // en una etiqueta compacta: un solo Text, sin coste en el listado.
            val rating = cleanRating(item.rating)
            if (rating.isNotBlank()) {
                Row(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("★", color = Color(0xFFFFD54F), fontSize = 11.sp)
                    Spacer(Modifier.width(3.dp))
                    Text(rating, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            item.name,
            color = Oled.Text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 15.sp,
        )
        // Año · duración · calidad en una línea y el GÉNERO en la suya, para que nunca quede
        // cortado por los demás datos (antes iba al final de la misma línea y se perdía).
        val sub = listOf(item.year, item.duration, item.quality).filter { it.isNotBlank() }.joinToString(" · ")
        if (sub.isNotBlank()) {
            Text(
                sub,
                color = Oled.Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val genre = com.jyan.nebulatv.util.GenreNames.localize(item.displayGenre().ifBlank { genreHint })
        if (genre.isNotBlank() || reserveGenreLine) {
            Text(
                genre.ifBlank { " " },
                color = Color(0xFFB9ABFF),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // En Favoritos la cartulina es completa: título y sinopsis visibles.
        if (showDescription && item.description.isNotBlank()) {
            Text(
                item.description,
                color = Oled.Muted,
                fontSize = 11.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 13.sp,
            )
        }
    }
}
