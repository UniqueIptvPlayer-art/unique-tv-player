package com.jyan.nebulatv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.model.Playlist
import com.jyan.nebulatv.data.db.CatalogPackage
import com.jyan.nebulatv.ui.components.HorizontalTabs
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.theme.Oled
import com.jyan.nebulatv.util.CountryResolver

private const val ALL = "Todos"

private fun kindLabel(kind: String) = when (kind) {
    "TV" -> "TV"
    "PEL" -> "Películas"
    else -> "Series"
}

/**
 * Editor de bloques de una lista: activa o bloquea cada paquete (categoría) de TV, películas y series.
 * Permite bloquear todo y después activar solo lo que interesa, filtrando por tipo y por país.
 */
@Composable
fun BlockEditorDialog(container: AppContainer, playlistId: String, onClose: () -> Unit) {
    val playlists by container.repository.playlists.collectAsState()
    val catalogVersion by container.repository.catalogVersion.collectAsState()
    val playlist = playlists.firstOrNull { it.id == playlistId }
    var kind by remember { mutableStateOf(ALL) }
    var country by remember { mutableStateOf(ALL) }

    if (playlist == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val packages by produceState(emptyList<CatalogPackage>(), playlistId, catalogVersion) {
        value = container.repository.packagesForPlaylist(playlistId)
    }
    val blocked = remember(playlist.blockedBlocks) { playlist.blockedBlocks.toSet() }
    val countries = remember(packages) { listOf(ALL) + packages.map { it.country }.distinct() }
    val visible = remember(packages, kind, country) {
        packages.filter { pkg ->
            (kind == ALL || kindLabel(pkg.kind) == kind) && (country == ALL || pkg.country == country)
        }
    }
    val activeCount = packages.count { it.key !in blocked }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Oled.Background)
                .padding(horizontal = 28.dp, vertical = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Editor de categorías · ${playlist.name}", color = Oled.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "$activeCount habilitadas de ${packages.size} · lo bloqueado no aparece en la barra, el listado ni la búsqueda",
                        color = Oled.Muted,
                        fontSize = 15.sp,
                    )
                }
                Pill("Cerrar", selected = true, onClick = onClose)
            }
            Spacer(Modifier.height(12.dp))

            val bulk = listOf<Pair<String, () -> Unit>>(
                "Bloquear todos" to { container.repository.setPlaylistBlocks(playlist.id, packages.map { it.key }, true) },
                "Desbloquear todos" to { container.repository.setPlaylistBlocks(playlist.id, packages.map { it.key }, false) },
                "Bloquear los mostrados" to { container.repository.setPlaylistBlocks(playlist.id, visible.map { it.key }, true) },
                "Activar los mostrados" to { container.repository.setPlaylistBlocks(playlist.id, visible.map { it.key }, false) },
            )
            HorizontalTabs(Modifier.fillMaxWidth().height(48.dp)) {
                items(bulk) { (label, action) -> Pill(label, selected = label.startsWith("Activar")) { action() } }
            }
            Spacer(Modifier.height(8.dp))

            HorizontalTabs(Modifier.fillMaxWidth().height(48.dp)) {
                items(listOf(ALL, "TV", "Películas", "Series")) { option ->
                    Pill(option, selected = kind == option) { kind = option }
                }
            }
            Spacer(Modifier.height(6.dp))
            HorizontalTabs(Modifier.fillMaxWidth().height(48.dp)) {
                items(countries) { option ->
                    Pill(option, selected = country == option) { country = option }
                }
            }
            Spacer(Modifier.height(10.dp))

            LazyColumn(Modifier.weight(1f)) {
                items(visible, key = { it.key }) { pkg ->
                    val enabled = pkg.key !in blocked
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .tvNeonHover(focusable = false, radius = 10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (enabled) Color(0xFF1B2A3F) else Color(0xFF3A2020))
                            .clickable { container.repository.setPlaylistBlocks(playlist.id, listOf(pkg.key), enabled) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .width(64.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (enabled) Oled.Neon else Color(0xFF6A3030))
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(kindLabel(pkg.kind), color = if (enabled) Oled.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pkg.name, color = Oled.Text, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(pkg.country, color = Oled.Muted, fontSize = 13.sp, maxLines = 1)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            CategorySwitch(enabled)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (enabled) "HABILITADO" else "BLOQUEADO",
                                color = if (enabled) Color(0xFF75E0A7) else Color(0xFFFF8C9B),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("${pkg.count}", color = Oled.Muted, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CategorySwitch(enabled: Boolean) {
    Box(
        Modifier
            .width(52.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) Color(0xFF2E9E68) else Color(0xFF8A3030))
            .padding(3.dp),
        contentAlignment = if (enabled) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(22.dp).clip(RoundedCornerShape(50)).background(Color.White))
    }
}

@Composable
private fun Pill(text: String, selected: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .height(48.dp)
            .tvNeonHover(focusable = false, radius = 24.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) Oled.Neon else Oled.SurfaceLight)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (selected) Oled.Black else Oled.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
