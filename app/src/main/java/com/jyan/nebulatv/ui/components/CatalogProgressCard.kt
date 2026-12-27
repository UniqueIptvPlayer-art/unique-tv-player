package com.jyan.nebulatv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.engine.CatalogProgress
import com.jyan.nebulatv.ui.theme.Oled
import kotlinx.coroutines.delay

/**
 * Tarjeta de progreso real del motor de catálogo. Todos los valores salen de
 * [CatalogProgress]; no hay animaciones de relleno ni porcentajes inventados.
 *
 * Permanece visible mientras haya una generación en curso. Al terminar se
 * retira sola a los pocos segundos, dejando el resultado en el aviso normal.
 */
@Composable
fun CatalogProgressOverlay(container: AppContainer) {
    val progress by container.catalog.progress.collectAsState()
    var tick by remember { mutableStateOf(0L) }

    val all = progress.values.sortedBy { it.startedAt }
    val active = all.filter { !it.finished }
    val recentlyFinished = all.filter { it.finished && it.finishedAt > 0L }
    val visible = if (active.isNotEmpty()) {
        active
    } else {
        recentlyFinished.filter { tick - it.finishedAt < 5_000L }
    }

    // Fuerza un redibujado periódico para el tiempo transcurrido y la
    // desaparición de la tarjeta al terminar.
    LaunchedEffect(active.isNotEmpty(), recentlyFinished.map { it.finishedAt }) {
        while (true) {
            tick = System.currentTimeMillis()
            delay(500)
        }
    }

    if (visible.isEmpty()) return

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xAA000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 760.dp)
                .padding(24.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Oled.Card)
                .border(1.dp, Oled.Glass, RoundedCornerShape(24.dp))
                .padding(26.dp),
        ) {
            visible.forEachIndexed { index, item ->
                if (index > 0) Spacer(Modifier.height(18.dp))
                ProgressBody(
                    item,
                    onCancel = if (!item.finished) ({ container.catalog.cancel(item.playlistId) }) else null,
                )
            }
        }
    }
}

@Composable
private fun ProgressBody(item: CatalogProgress, onCancel: (() -> Unit)? = null) {
    val accent = when (item.state) {
        com.jyan.nebulatv.data.engine.GenerationState.FAILED -> Oled.Danger
        com.jyan.nebulatv.data.engine.GenerationState.COMPLETED -> Oled.Focus
        else -> Oled.Text
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column {
            Text(
                item.playlistName.ifBlank { "Lista" },
                color = Oled.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold,
            )
            Text(
                "${item.connectionType.ifBlank { "—" }} · ${item.section.label}",
                color = Oled.Muted, fontSize = 16.sp,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(item.stateLabel, color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (item.previousAvailable) {
                Text("Catálogo anterior disponible", color = Oled.Muted, fontSize = 14.sp)
            }
        }
    }

    Spacer(Modifier.height(14.dp))
    // Porcentaje numérico pegado a su barra: 0 %–100 % cuando el progreso es
    // medible y barra indeterminada (sin inventar cifras) mientras no lo es.
    val percent = item.percent
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (percent != null) {
            LinearProgressIndicator(
                progress = { percent / 100f },
                modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = Oled.Focus,
                trackColor = Oled.SurfaceLight,
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = Oled.Focus,
                trackColor = Oled.SurfaceLight,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            if (percent != null) "$percent %" else "… %",
            color = Oled.Focus, fontSize = 16.sp, fontWeight = FontWeight.Bold,
        )
    }
    Spacer(Modifier.height(10.dp))

    // Tiempo restante en horizontal, justo ENCIMA del indicador de velocidad
    // y con su mismo estilo visual (mm:ss calculado con la velocidad real).
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Metric("Restante", formatEta(item.etaMs))
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Metric("Recibidos", formatCount(item.received))
        Metric("Guardados", formatCount(item.saved))
        Metric("Lotes", item.batches.toString())
        Metric("Tiempo", formatDuration(item.elapsedMs))
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Metric("Velocidad", "${formatCount(item.itemsPerSecond.toLong())} elem/s")
        Metric("Red", if (item.bytesRead > 0L) "${formatBytes(item.bytesRead)} · ${formatBytes(item.bytesPerSecond.toLong())}/s" else "—")
        // Contador real de la sección en curso (canales / películas / series), con total si se conoce.
        Metric(
            "Sección",
            "${item.section.label}: ${formatCount(item.currentSectionSaved)}" +
                if (item.currentSectionTotal > 0) " / ${formatCount(item.currentSectionTotal)}" else "",
        )
    }

    if (onCancel != null) {
        Spacer(Modifier.height(12.dp))
        BigButton("Cancelar", onCancel, Modifier.width(220.dp))
    }

    if (item.validation.isNotBlank()) {
        Spacer(Modifier.height(10.dp))
        Text("Validación: ${item.validation}", color = Oled.Muted, fontSize = 15.sp)
    }
    if (item.error.isNotBlank()) {
        Spacer(Modifier.height(8.dp))
        Text("Error: ${item.error}", color = Oled.Danger, fontSize = 15.sp)
    }
    if (item.warnings.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text("Avisos: ${item.warnings.take(3).joinToString(" · ")}", color = Oled.Muted, fontSize = 14.sp)
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column(Modifier.width(170.dp)) {
        Text(label, color = Oled.Muted, fontSize = 14.sp)
        Text(value, color = Oled.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** mm:ss del tiempo restante; "Calculando…" mientras no haya datos fiables. */
private fun formatEta(ms: Long?): String {
    if (ms == null) return "Calculando…"
    val total = (ms / 1000).coerceAtLeast(0)
    val minutes = total / 60
    val seconds = total % 60
    return "%02d:%02d".format(minutes, seconds)
}

private fun formatCount(value: Long): String = when {
    value >= 1_000_000 -> String.format("%.1fM", value / 1_000_000.0)
    value >= 1_000 -> String.format("%.1fk", value / 1_000.0)
    else -> value.toString()
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format("%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

private fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val minutes = total / 60
    val seconds = total % 60
    return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
}
