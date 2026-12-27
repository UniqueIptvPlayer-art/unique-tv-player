package com.jyan.nebulatv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.player.PlayItem
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.components.BigButton
import com.jyan.nebulatv.ui.components.BigKeyboardDialog
import com.jyan.nebulatv.ui.components.TvTextField
import com.jyan.nebulatv.ui.components.rememberKeyboard
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.theme.Oled
import com.jyan.nebulatv.util.formatDate

@Composable
fun RecordingsScreen(nav: AppNav, container: AppContainer) {
    val recordings by container.repository.recordings.collectAsState()
    val keyboard = rememberKeyboard()
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var minutes by remember { mutableStateOf("60") }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("GRABACIONES", color = Oled.Text, fontSize = 36.sp)
        Text("Graba en almacenamiento interno o programación desde EPG", color = Oled.Muted, fontSize = 17.sp)
        Spacer(Modifier.height(14.dp))
        Row {
            TvTextField("Nombre", name, { name = it }, keyboard, Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            TvTextField("URL del stream", url, { url = it }, keyboard, Modifier.weight(1.6f))
            Spacer(Modifier.width(10.dp))
            TvTextField("Minutos", minutes, { minutes = it }, keyboard, Modifier.width(180.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row {
            BigButton("Grabar ahora", {
                if (url.isNotBlank()) {
                    container.recording.recordNow(name.ifBlank { "Grabación" }, url, emptyMap(), minutes.toIntOrNull() ?: 60)
                    name = ""
                }
            }, Modifier.width(260.dp), primary = true)
            Spacer(Modifier.width(10.dp))
            BigButton("Programar", {
                if (url.isNotBlank()) {
                    val start = System.currentTimeMillis() + 60_000L
                    container.recording.schedule(name.ifBlank { "Grabación programada" }, url, start, minutes.toIntOrNull() ?: 60)
                    name = ""
                }
            }, Modifier.width(260.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("${recordings.size} grabaciones", color = Oled.Neon, fontSize = 22.sp)
        LazyColumn(Modifier.weight(1f)) {
            items(recordings, key = { it.id }) { rec ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .tvNeonHover()
                        .background(Oled.Surface, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(rec.name, color = Oled.Text, fontSize = 19.sp)
                        Text("${formatDate(rec.startTime)} · ${if (rec.done) "guardada" else "pendiente"} · ${rec.durationMinutes} min", color = Oled.Muted, fontSize = 15.sp)
                    }
                    BigButton("Reproducir", {
                        val source = rec.filePath.ifBlank { rec.url }
                        nav.play(PlayItem(key = rec.id, title = rec.name, url = source, live = false))
                    }, Modifier.width(190.dp), primary = rec.done)
                    Spacer(Modifier.width(8.dp))
                    BigButton("Borrar", { container.repository.deleteRecording(rec.id) }, Modifier.width(150.dp))
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        if (recordings.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No hay grabaciones todavía", color = Oled.Muted, fontSize = 22.sp)
            }
        }
    }
    BigKeyboardDialog(keyboard)
}
