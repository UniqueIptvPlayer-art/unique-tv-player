package com.jyan.nebulatv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.data.model.hasRealGenre
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.Screen
import com.jyan.nebulatv.ui.components.NeonCard
import com.jyan.nebulatv.ui.components.PosterCard
import com.jyan.nebulatv.ui.components.TvRow
import com.jyan.nebulatv.ui.components.VodDetailDialog
import com.jyan.nebulatv.ui.theme.Oled
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class HomeEntry(
    val id: String,
    val name: String,
    val image: String,
    val subtitle: String = "",
    val channel: Channel? = null,
    val vod: VodItem? = null,
)

private data class HomeSnapshot(
    val channels: List<Channel> = emptyList(),
    val movies: List<VodItem> = emptyList(),
    val series: List<VodItem> = emptyList(),
    val continueWatching: List<HomeEntry> = emptyList(),
    val favorites: List<HomeEntry> = emptyList(),
)

@Composable
fun HomeScreen(nav: AppNav, container: AppContainer) {
    val progress by container.repository.progress.collectAsState()
    val catalogVersion by container.repository.catalogVersion.collectAsState()
    val profile = container.repository.currentProfile()

    // Cada bloque pide solo su página; nunca se cargan las listas completas.
    val snapshot by produceState(HomeSnapshot(), catalogVersion, progress, profile.favorites) {
        val channels = container.repository.previewChannels(40)
        val movies = container.repository.previewVod(false, 60)
        val series = container.repository.previewVod(true, 60)
        val recent = progress.sortedByDescending { it.updatedAt }.map { it.key }.take(24)
        val wanted = (recent + profile.favorites).distinct()
        val found = container.repository.itemsByIds(wanted)
        fun entry(id: String): HomeEntry? = when (val item = found[id]) {
            is Channel -> HomeEntry(id, item.name, item.logo, item.group, channel = item)
            is VodItem -> HomeEntry(id, item.name, item.poster, if (item.isSeries) "SERIE" else "PELÍCULA", vod = item)
            else -> null
        }
        value = HomeSnapshot(
            channels = channels,
            movies = movies,
            series = series,
            continueWatching = recent.mapNotNull(::entry),
            favorites = profile.favorites.mapNotNull(::entry),
        )
    }

    val scroll = rememberScrollState()
    var quickView by remember { mutableStateOf<VodItem?>(null) }
    var detailLoading by remember { mutableStateOf(false) }
    // La ficha se completa al abrirla si falta sinopsis, reparto o un género real.
    LaunchedEffect(quickView?.id) {
        val base = quickView ?: return@LaunchedEffect
        if (base.description.isNotBlank() && base.cast.isNotBlank() && base.hasRealGenre()) return@LaunchedEffect
        detailLoading = true
        val enriched = runCatching { container.metadata.enrich(base, series = base.isSeries) }.getOrDefault(base)
        if (quickView?.id == base.id) quickView = enriched
        if (enriched != base) container.repository.updateVodMetadata(enriched)
        detailLoading = false
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(bottom = 20.dp)
    ) {
        HomeHeader(nav)
        ListTabs(container)
        TvRow("Seguir viendo", snapshot.continueWatching, key = { it.id }) { item ->
            NeonCard(title = item.name, imageUrl = item.image, badge = "CONTINUAR", onClick = {
                item.channel?.let { playChannel(nav, container, it) }
                item.vod?.let { playVod(nav, container, it) }
            })
        }
        TvRow("TV en vivo", snapshot.channels, key = { it.id }) { channel ->
            NeonCard(
                title = channel.name,
                subtitle = channel.group,
                imageUrl = channel.logo,
                badge = "LIVE",
                onClick = { playChannel(nav, container, channel) },
            )
        }
        TvRow("Películas", snapshot.movies, key = { it.id }, rowHeight = 470.dp) { item ->
            PosterCard(title = item.name, subtitle = "${item.year} · ${item.duration} · ${item.quality}", poster = item.poster, badge = item.quality, onClick = {
                quickView = item
            })
        }
        TvRow("Series", snapshot.series, key = { it.id }, rowHeight = 470.dp) { item ->
            PosterCard(title = item.name, subtitle = "${item.seasons.size} temporadas · ${item.year}", poster = item.poster, badge = "SERIE", onClick = {
                nav.detailKey = item.id
                nav.go(Screen.SERIES)
            })
        }
        TvRow("Favoritos", snapshot.favorites, key = { it.id }) { item ->
            NeonCard(title = item.name, imageUrl = item.image, badge = "FAV", onClick = {
                item.channel?.let { playChannel(nav, container, it) }
                item.vod?.let { playVod(nav, container, it) }
            })
        }
    }
    quickView?.let { item ->
        VodDetailDialog(
            item = item,
            loading = detailLoading,
            onPlay = { quickView = null; playVod(nav, container, item) },
            onClose = { quickView = null },
        )
    }
}

/** Cabecera limpia: logo pequeño, buscador y hora. Sin tutoriales ni mensajes de bienvenida. */
@Composable
private fun HomeHeader(nav: AppNav) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000L)
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.jyan.nebulatv.ui.components.BrandLogo(44.dp)
        Spacer(Modifier.width(10.dp))
        Text("UNIQUE TV PLAYER", color = Oled.Text, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        Row(
            Modifier
                .width(330.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Oled.Card)
                .border(1.dp, Oled.Glass, RoundedCornerShape(20.dp))
                .clickable { nav.go(Screen.SEARCH) }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("⌕", color = Oled.Focus, fontSize = 20.sp)
            Spacer(Modifier.width(10.dp))
            Text("Buscar canales, películas o series", color = Oled.Muted, fontSize = 14.sp, maxLines = 1)
        }
        Spacer(Modifier.width(18.dp))
        Text(
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)),
            color = Oled.Muted,
            fontSize = 16.sp,
        )
    }
}
