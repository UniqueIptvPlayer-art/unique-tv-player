package com.jyan.nebulatv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.Program
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.components.BigButton
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.theme.Oled
import com.jyan.nebulatv.util.formatClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun EpgScreen(nav: AppNav, container: AppContainer) {
    val catalogVersion by container.repository.catalogVersion.collectAsState()
    val settings by container.settings.flow.collectAsState()
    // El tamaño del texto de la guía también se aplica aquí (antes solo en TV en vivo).
    val fontScale = when (settings.epgFontSize) { "PEQUEÑO" -> 0.88f; "GRANDE" -> 1.18f; else -> 1f }
    val channels by produceState(emptyList<Channel>(), catalogVersion) {
        value = container.repository.previewChannels(150)
    }
    val programs by container.repository.programs.collectAsState()
    var selected by remember { mutableStateOf<Pair<Channel, Program>?>(null) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val epgScroll = rememberScrollState()
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    val hours = (0..11).map { now + it * 3_600_000L }
    val withData = remember(channels, programs) { channels.count { container.repository.programsFor(it.id).isNotEmpty() } }

    Column(Modifier.fillMaxSize().padding(14.dp)) {
        val offsetHours = settings.timezoneOffsetMinutes / 60f
        val offsetLabel = if (settings.timezoneOffsetMinutes != 0) " · desfase ${if (offsetHours > 0) "+" else ""}${offsetHours.toInt()} h" else ""
        Text(
            "GUÍA EPG — $withData canales con datos · ahora ${formatClock(now)}$offsetLabel",
            color = Oled.Text, fontSize = (30 * fontScale).sp,
        )
        Row {
            Spacer(Modifier.width(220.dp))
            Row(Modifier.horizontalScroll(epgScroll)) {
                hours.forEach { time ->
                    Box(Modifier.width(360.dp)) { Text(formatClock(time), color = Oled.Neon, fontSize = (17 * fontScale).sp) }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(channels, key = { it.id }) { channel ->
                val list = container.repository.programsFor(channel.id).filter { it.end > now - 7 * 86_400_000L && it.start < now + 12 * 3_600_000L }
                val current = list.firstOrNull { now in it.start until it.end }
                val next = list.firstOrNull { it.start > now }
                Row(Modifier.height(96.dp).padding(vertical = 3.dp)) {
                    Column(Modifier.width(220.dp).padding(end = 8.dp)) {
                        Text(channel.name, color = Oled.Text, fontSize = (15 * fontScale).sp, maxLines = 1)
                        Text(current?.title ?: "Sin información de programación", color = Oled.Neon, fontSize = (12 * fontScale).sp, maxLines = 1)
                        Text(next?.let { "Después: ${it.title}" } ?: "Sin siguiente", color = Oled.Muted, fontSize = (11 * fontScale).sp, maxLines = 1)
                    }
                    Row(Modifier.horizontalScroll(epgScroll)) {
                        if (list.isEmpty()) {
                            Box(
                                Modifier
                                    .width(360.dp)
                                    .height(88.dp)
                                    .background(Oled.Surface, RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                            ) { Text("Sin información de programación", color = Oled.Muted, fontSize = (15 * fontScale).sp) }
                        } else list.forEach { program ->
                            val width = (((program.end - program.start) / 60000f) * 6f).coerceIn(60f, 1200f).dp
                            Box(
                                Modifier
                                    .width(width)
                                    .height(88.dp)
                                    .tvNeonHover(focusable = false, radius = 10.dp)
                                    .background(
                                        if (program.isLive) Oled.Indigo else Oled.Surface,
                                        RoundedCornerShape(10.dp),
                                    )
                                    .clickable { selected = channel to program }
                                    .padding(10.dp)
                            ) {
                                Text("${formatClock(program.start)} ${program.title}", color = if (program.isLive) Oled.Neon else Oled.Text, fontSize = (14 * fontScale).sp, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        BigButton("Actualizar EPG", {
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { container.catalog.refreshEpg() }
        }, Modifier.width(300.dp))
    }

    selected?.let { (channel, program) ->
        Dialog(onDismissRequest = { selected = null }) {
            Column(
                Modifier.background(Oled.Surface, RoundedCornerShape(22.dp)).padding(24.dp),
            ) {
                Text(program.title, color = Oled.Text, fontSize = (26 * fontScale).sp)
                Text("${formatClock(program.start)} - ${formatClock(program.end)} · ${channel.name}", color = Oled.Muted, fontSize = (17 * fontScale).sp)
                Text(program.description.ifBlank { "Sin descripción" }, color = Oled.Text, fontSize = (17 * fontScale).sp)
                Spacer(Modifier.height(14.dp))
                Row {
                    if (channel.catchup && program.start < System.currentTimeMillis()) {
                        BigButton("Ver desde el inicio (catch-up)", {
                            playChannel(nav, container, channel, program.start)
                            selected = null
                        }, Modifier.width(420.dp), primary = true)
                    }
                    Spacer(Modifier.width(10.dp))
                    BigButton("Cerrar", { selected = null }, Modifier.width(180.dp))
                }
            }
        }
    }
}
