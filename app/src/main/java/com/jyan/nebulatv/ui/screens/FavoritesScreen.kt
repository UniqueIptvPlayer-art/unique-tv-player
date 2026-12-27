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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.data.model.displayGenre
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.components.BigButton
import com.jyan.nebulatv.ui.components.PosterPlaceholder
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.theme.Oled

private data class FavEntry(
    val id: String,
    val name: String,
    val kind: String,
    val channel: Channel? = null,
    val vod: VodItem? = null,
)

@Composable
fun FavoritesScreen(nav: AppNav, container: AppContainer) {
    val profiles by container.repository.profiles.collectAsState()
    val catalogVersion by container.repository.catalogVersion.collectAsState()
    val profile = container.repository.currentProfile()
    // Solo se resuelven los ids favoritos del perfil, sin cargar el catálogo.
    val items by produceState(emptyList<FavEntry>(), profile.favorites, catalogVersion) {
        val found = container.repository.itemsByIds(profile.favorites)
        value = profile.favorites.mapNotNull { id ->
            when (val item = found[id]) {
                is Channel -> FavEntry(id, item.name, "CANAL", channel = item)
                is VodItem -> FavEntry(id, item.name, if (item.isSeries) "SERIE" else "PELÍCULA", vod = item)
                else -> null
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("FAVORITOS — ${profile.name}", color = Oled.Text, fontSize = 36.sp)
        Text("Ordena con los botones ▲ ▼. Los favoritos son exclusivos de cada perfil.", color = Oled.Muted, fontSize = 17.sp)
        Spacer(Modifier.height(16.dp))
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(items, key = { _, item -> item.id }) { index, entry ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .tvNeonHover()
                        .background(Oled.Surface, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                ) {
                    // Películas y series: cartulina completa con póster, título
                    // y descripción. Los canales en vivo no tienen póster grande.
                    if (entry.vod != null) {
                        PosterPlaceholder(entry.vod.poster, Modifier.width(110.dp).height(160.dp))
                        Spacer(Modifier.width(16.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text("${index + 1}. ${entry.name}", color = Oled.Text, fontSize = 20.sp)
                        Text(
                            listOf(entry.kind, entry.vod?.displayGenre().orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
                            color = Oled.Violet, fontSize = 14.sp,
                        )
                        if (entry.vod != null && entry.vod.description.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                entry.vod.description,
                                color = Oled.Muted,
                                fontSize = 14.sp,
                                maxLines = 3,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row {
                            BigButton("▲", { container.repository.reorderFavorite(entry.id, -1) }, Modifier.width(80.dp), fontSize = 18)
                            Spacer(Modifier.width(8.dp))
                            BigButton("▼", { container.repository.reorderFavorite(entry.id, 1) }, Modifier.width(80.dp), fontSize = 18)
                            Spacer(Modifier.width(8.dp))
                            BigButton("Ver", {
                                entry.channel?.let { playChannel(nav, container, it) }
                                entry.vod?.let { playVod(nav, container, it) }
                            }, Modifier.width(130.dp), primary = true)
                            Spacer(Modifier.width(8.dp))
                            BigButton("Quitar", { container.repository.toggleFavorite(entry.id) }, Modifier.width(150.dp))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Aún no hay favoritos en este perfil", color = Oled.Muted, fontSize = 22.sp)
            }
        }
        Text("Perfiles disponibles: ${profiles.joinToString { it.name }}", color = Oled.Muted, fontSize = 14.sp)
    }
}
