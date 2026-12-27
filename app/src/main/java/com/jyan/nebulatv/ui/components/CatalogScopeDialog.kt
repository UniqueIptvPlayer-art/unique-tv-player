package com.jyan.nebulatv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jyan.nebulatv.data.model.AccountType
import com.jyan.nebulatv.data.model.Playlist
import com.jyan.nebulatv.ui.theme.Oled

/**
 * Selector de alcance antes de descargar/actualizar una lista. Evita sustituir
 * secciones que el usuario no ha pedido: cada tipo conserva su generación.
 *
 * @param onConfirm recibe la lista y el conjunto de tipos (`live`, `movie`, `series`).
 */
@Composable
fun CatalogScopeDialog(
    playlists: List<Playlist>,
    initialPlaylistId: String? = null,
    title: String = "Actualizar lista",
    onDismiss: () -> Unit,
    onConfirm: (Playlist, Set<String>) -> Unit,
) {
    var selectedId by remember { mutableStateOf(initialPlaylistId ?: playlists.firstOrNull()?.id.orEmpty()) }
    val selected = playlists.firstOrNull { it.id == selectedId } ?: playlists.firstOrNull()
    val magOnly = selected?.type == AccountType.STALKER
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(780.dp)
                .heightIn(max = 720.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Oled.Card)
                .padding(26.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(com.jyan.nebulatv.util.tr(title), color = Oled.Text, fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                com.jyan.nebulatv.util.tr("Elige la lista y qué secciones descargar. Las secciones no elegidas conservan su catálogo actual."),
                color = Oled.Muted, fontSize = 15.sp,
            )

            if (playlists.size > 1) {
                Spacer(Modifier.height(14.dp))
                Text(com.jyan.nebulatv.util.tr("LISTA"), color = Oled.Muted, fontSize = 12.sp, letterSpacing = 1.sp)
                Spacer(Modifier.height(6.dp))
                playlists.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { p ->
                            BigButton(
                                p.name.ifBlank { "Lista" },
                                { selectedId = p.id },
                                Modifier.width(235.dp),
                                primary = p.id == selected?.id,
                                fontSize = 15,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            } else {
                Spacer(Modifier.height(10.dp))
                Text(selected?.name?.ifBlank { "Lista" } ?: "Sin listas guardadas", color = Oled.Text, fontSize = 18.sp)
            }

            Spacer(Modifier.height(12.dp))
            Text(com.jyan.nebulatv.util.tr("ALCANCE"), color = Oled.Muted, fontSize = 12.sp, letterSpacing = 1.sp)
            Spacer(Modifier.height(6.dp))
            val target = selected
            if (target == null) {
                Text(com.jyan.nebulatv.util.tr("Añade o guarda una lista primero."), color = Oled.Muted, fontSize = 16.sp)
            } else {
                ScopeOption(
                    label = com.jyan.nebulatv.util.tr("TODO · TV + películas + series"),
                    detail = com.jyan.nebulatv.util.tr("Descarga las tres secciones"),
                    enabled = true,
                ) { onConfirm(target, setOf("live", "movie", "series")) }
                ScopeOption(
                    label = com.jyan.nebulatv.util.tr("SOLO TV"),
                    detail = com.jyan.nebulatv.util.tr("Canales en vivo; películas y series no se tocan"),
                    enabled = true,
                ) { onConfirm(target, setOf("live")) }
                ScopeOption(
                    label = com.jyan.nebulatv.util.tr("SOLO PELÍCULAS"),
                    detail = com.jyan.nebulatv.util.tr(if (magOnly) "El portal MAG no ofrece VOD" else "TV y series no se tocan"),
                    enabled = !magOnly,
                ) { onConfirm(target, setOf("movie")) }
                ScopeOption(
                    label = com.jyan.nebulatv.util.tr("SOLO SERIES"),
                    detail = com.jyan.nebulatv.util.tr(if (magOnly) "El portal MAG no ofrece series" else "TV y películas no se tocan"),
                    enabled = !magOnly,
                ) { onConfirm(target, setOf("series")) }
                if (magOnly) {
                    Spacer(Modifier.height(6.dp))
                    Text(com.jyan.nebulatv.util.tr("Este portal MAG solo ofrece TV en vivo."), color = Oled.Muted, fontSize = 14.sp)
                }
            }

            Spacer(Modifier.height(14.dp))
            BigButton("Cancelar", onDismiss, Modifier.fillMaxWidth(), fontSize = 17)
        }
    }
}

@Composable
private fun ScopeOption(label: String, detail: String, enabled: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        BigButton(label, onClick, Modifier.fillMaxWidth(), enabled = enabled, fontSize = 18)
        Text(detail, color = Oled.Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 22.dp, top = 2.dp))
    }
}
