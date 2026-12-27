package com.jyan.nebulatv.ui.screens

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.data.model.hasRealGenre
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.ui.Screen
import com.jyan.nebulatv.ui.components.BigButton
import com.jyan.nebulatv.ui.components.BigKeyboardDialog
import com.jyan.nebulatv.ui.components.MiniPoster
import com.jyan.nebulatv.ui.components.TvTextField
import com.jyan.nebulatv.ui.components.VodDetailDialog
import com.jyan.nebulatv.ui.components.rememberKeyboard
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.theme.Oled
import kotlinx.coroutines.delay

/** Resultados de la última búsqueda; se guardan en AppNav para que sigan al volver. */
data class SearchResults(
    val channels: List<Channel> = emptyList(),
    val movies: List<VodItem> = emptyList(),
    val series: List<VodItem> = emptyList(),
)

@Composable
fun SearchScreen(nav: AppNav, container: AppContainer) {
    val context = LocalContext.current
    val keyboard = rememberKeyboard()
    val catalogVersion by container.repository.catalogVersion.collectAsState()
    val profiles by container.repository.profiles.collectAsState()
    val settings by container.settings.flow.collectAsState()
    val favoriteIds = (profiles.firstOrNull { it.id == settings.activeProfileId } ?: profiles.firstOrNull())
        ?.favorites?.toSet().orEmpty()
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) nav.searchQuery = spoken
    }
    val query = nav.searchQuery
    val key = "$query|${nav.searchLive}|${nav.searchMovies}|${nav.searchSeries}|$catalogVersion"
    var results by remember { mutableStateOf(nav.searchResults ?: SearchResults()) }
    var quickView by remember { mutableStateOf<VodItem?>(null) }
    var detailLoading by remember { mutableStateOf(false) }

    // La búsqueda se resuelve en Room con LIMIT y solo en las secciones habilitadas.
    LaunchedEffect(key) {
        if (key == nav.searchKey && nav.searchResults != null) return@LaunchedEffect
        if (query.isBlank()) {
            results = SearchResults()
        } else {
            delay(220)
            results = SearchResults(
                channels = if (nav.searchLive) container.repository.searchChannels(query, 80) else emptyList(),
                movies = if (nav.searchMovies) container.repository.searchVodInList(query, false, "", 80) else emptyList(),
                series = if (nav.searchSeries) container.repository.searchVodInList(query, true, "", 80) else emptyList(),
            )
        }
        nav.searchKey = key
        nav.searchResults = results
    }

    // Vuelta desde la ficha de una serie: el detalle no debe quedar abierto en Series.
    LaunchedEffect(Unit) {
        if (nav.detailFromSearch) {
            nav.detailFromSearch = false
            nav.detailKey = ""
        }
    }

    LaunchedEffect(quickView?.id) {
        val base = quickView ?: return@LaunchedEffect
        if (base.description.isNotBlank() && base.cast.isNotBlank() && base.hasRealGenre()) return@LaunchedEffect
        detailLoading = true
        val enriched = runCatching { container.metadata.enrich(base, series = false) }.getOrDefault(base)
        if (quickView?.id == base.id) quickView = enriched
        if (enriched != base) container.repository.updateVodMetadata(enriched)
        detailLoading = false
    }

    val gridState = rememberLazyGridState(nav.searchIndex, nav.searchOffset)
    DisposableEffect(Unit) {
        onDispose {
            nav.searchIndex = gridState.firstVisibleItemIndex
            nav.searchOffset = gridState.firstVisibleItemScrollOffset
        }
    }
    val lastCard = remember { FocusRequester() }
    val entrySelected = remember { nav.searchSelectedId }
    LaunchedEffect(Unit) {
        if (entrySelected.isBlank()) return@LaunchedEffect
        repeat(20) {
            delay(60)
            if (runCatching { lastCard.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }
    fun cardModifier(id: String): Modifier = if (id == entrySelected) Modifier.focusRequester(lastCard) else Modifier

    val total = results.channels.size + results.movies.size + results.series.size

    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("BUSCADOR", color = Oled.Text, fontSize = 36.sp)
        Spacer(Modifier.height(10.dp))
        // Solo tres pestañas; cada una se habilita o deshabilita.
        Row {
            SearchToggle("TV en vivo", nav.searchLive) { nav.searchLive = !nav.searchLive }
            Spacer(Modifier.width(8.dp))
            SearchToggle("Películas", nav.searchMovies) { nav.searchMovies = !nav.searchMovies }
            Spacer(Modifier.width(8.dp))
            SearchToggle("Series", nav.searchSeries) { nav.searchSeries = !nav.searchSeries }
        }
        Spacer(Modifier.height(12.dp))
        Row {
            TvTextField("Buscar…", query, { nav.searchQuery = it }, keyboard, Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            BigButton("🎤 Voz", {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Di qué quieres buscar")
                }
                if (context.packageManager.queryIntentActivities(intent, 0).isNotEmpty()) {
                    voiceLauncher.launch(intent)
                } else container.repository.notify("Esta Box no soporta búsqueda por voz")
            }, Modifier.width(200.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            when {
                !nav.searchLive && !nav.searchMovies && !nav.searchSeries -> "Habilita al menos una pestaña"
                query.isBlank() -> "Introduce un texto para buscar"
                else -> "Resultados: $total"
            },
            color = Oled.Neon,
            fontSize = 22.sp,
        )
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(160.dp),
            modifier = Modifier.weight(1f).padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (results.channels.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "h-live") { SearchSection("TV EN VIVO", results.channels.size) }
                items(results.channels.distinctBy { it.id }, key = { "c" + it.id }, span = { GridItemSpan(maxLineSpan) }) { channel ->
                    SearchRow(channel.name, channel.group, cardModifier(channel.id)) {
                        nav.searchSelectedId = channel.id
                        playChannel(nav, container, channel)
                    }
                }
            }
            if (results.movies.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "h-movies") { SearchSection("PELÍCULAS", results.movies.size) }
                items(results.movies.distinctBy { it.id }, key = { "m" + it.id }) { item ->
                    // Primero la ficha; no se reproduce nada hasta pulsar Reproducir.
                    MiniPoster(item = item, modifier = cardModifier(item.id), onClick = {
                        nav.searchSelectedId = item.id
                        quickView = item
                    })
                }
            }
            if (results.series.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "h-series") { SearchSection("SERIES", results.series.size) }
                items(results.series.distinctBy { it.id }, key = { "s" + it.id }) { item ->
                    MiniPoster(item = item, modifier = cardModifier(item.id), onClick = {
                        nav.searchSelectedId = item.id
                        nav.detailFromSearch = true
                        nav.detailKey = item.id
                        nav.go(Screen.SERIES)
                    })
                }
            }
        }
    }
    BigKeyboardDialog(keyboard)

    quickView?.let { item ->
        VodDetailDialog(
            item = item,
            loading = detailLoading,
            isFavorite = item.id in favoriteIds,
            onFavorite = { container.repository.toggleFavorite(item.id) },
            onPlay = {
                quickView?.let { playVod(nav, container, it) }
                quickView = null
            },
            onClose = { quickView = null },
        )
    }
}

@Composable
private fun SearchToggle(label: String, enabled: Boolean, onClick: () -> Unit) {
    BigButton(if (enabled) "✓ $label" else label, onClick, Modifier.width(220.dp), primary = enabled, fontSize = 16)
}

/** Encabezado de una sección de resultados. */
@Composable
private fun SearchSection(title: String, count: Int) {
    Text(
        "$title · $count",
        color = Oled.Neon,
        fontSize = 18.sp,
        modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
    )
}

@Composable
private fun SearchRow(title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(88.dp)
            .then(modifier)
            .tvNeonHover(focusable = false)
            .background(Oled.Surface, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Oled.Text, fontSize = 19.sp)
            Text(subtitle, color = Oled.Muted, fontSize = 15.sp)
        }
        Text("▶", color = Oled.Neon, fontSize = 22.sp)
    }
    Spacer(Modifier.height(8.dp))
}
