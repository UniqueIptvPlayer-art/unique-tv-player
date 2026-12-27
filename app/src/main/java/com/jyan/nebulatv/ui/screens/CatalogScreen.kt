package com.jyan.nebulatv.ui.screens

import androidx.compose.ui.draw.clipToBounds
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.jyan.nebulatv.AppContainer
import com.jyan.nebulatv.data.CatalogCountry
import com.jyan.nebulatv.data.OrderSection
import com.jyan.nebulatv.data.applyManualOrder
import com.jyan.nebulatv.data.SnapSection
import com.jyan.nebulatv.data.VodSnapshot
import com.jyan.nebulatv.data.toSnap
import com.jyan.nebulatv.data.XtreamApi
import com.jyan.nebulatv.data.db.VodCategory
import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.data.model.displayGenre
import com.jyan.nebulatv.data.model.hasRealGenre
import com.jyan.nebulatv.ui.AppNav
import com.jyan.nebulatv.player.ExternalPlayer
import com.jyan.nebulatv.player.PlayItem
import com.jyan.nebulatv.ui.components.BigButton
import com.jyan.nebulatv.ui.components.BigKeyboardDialog
import com.jyan.nebulatv.ui.components.MiniPoster
import com.jyan.nebulatv.ui.components.KeyboardTarget
import com.jyan.nebulatv.ui.components.TvActionDialog
import com.jyan.nebulatv.ui.components.TvSelectButton
import com.jyan.nebulatv.ui.components.tvVirtualFocus
import com.jyan.nebulatv.ui.components.rememberKeyboard
import com.jyan.nebulatv.ui.components.PosterPlaceholder
import com.jyan.nebulatv.ui.components.VodDetailDialog
import com.jyan.nebulatv.ui.components.edgeScroll
import com.jyan.nebulatv.ui.mouse.tvNeonHover
import com.jyan.nebulatv.ui.theme.Oled
import com.jyan.nebulatv.util.CountryMapper
import com.jyan.nebulatv.util.tr
import com.jyan.nebulatv.util.trf
import com.jyan.nebulatv.util.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val ALL_COUNTRIES = "Todos los países"
private const val PAGE_SIZE = 120
private const val SPECIAL_FAVORITES = "FAV"
private const val SPECIAL_RECENT = "RECENT"

/** Películas o series: barra 2 solo con categorías y cuadro derecho solo con cartulinas. */
@Composable
fun CatalogScreen(nav: AppNav, container: AppContainer, series: Boolean) {
    val catalogVersion by container.repository.catalogVersion.collectAsState()
    val progress by container.repository.progress.collectAsState()
    val tvPlaylists by container.repository.playlists.collectAsState()
    val tvActiveIds by container.repository.activeIds.collectAsState()
    val profiles by container.repository.profiles.collectAsState()
    val settings by container.settings.flow.collectAsState()
    val entitlement by container.entitlement.state.collectAsState()
    // Prueba terminada: solo se muestra el primer elemento de cada listado.
    val limited = entitlement.expired
    val profile = profiles.firstOrNull { it.id == settings.activeProfileId } ?: profiles.firstOrNull()
    val favoriteIds = remember(profile) { profile?.favorites?.toSet().orEmpty() }
    val favoriteList = profile?.favorites.orEmpty()
    val recentList = (if (series) profile?.recentSeries else profile?.recentMovies).orEmpty()
    var country by remember { mutableStateOf(nav.countryFilter.ifBlank { ALL_COUNTRIES }) }
    val ready by container.repository.ready.collectAsState()
    val building by container.repository.catalogBuilding.collectAsState()
    // Foto de lo último visto: se pinta ya, mientras Room se abre y refresca.
    val snap = remember(series) {
        (if (series) container.snapshots.series else container.snapshots.movies)?.takeIf {
            nav.countryFilter.isBlank() && it.signature == container.snapshots.signature(container.settings.current)
        }
    }
    val freshStart = remember(series) {
        (if (series) nav.seriesCategory else nav.movieCategory).isBlank() &&
            (if (series) nav.seriesSpecial else nav.movieSpecial).isBlank()
    }
    // Punto 5: se restaura la categoría y la lista donde estaba el usuario.
    var category by remember {
        mutableStateOf((if (series) nav.seriesCategory else nav.movieCategory).ifBlank { if (freshStart) snap?.category.orEmpty() else "" })
    }
    // Favoritos / Vistos recientes también se recuerdan al salir a una ficha o al reproductor.
    var special by remember { mutableStateOf(if (series) nav.seriesSpecial else nav.movieSpecial) }
    val savedSelectedId = if (series) nav.seriesSelectedId else nav.movieSelectedId
    var sort by remember(settings.activeProfileId) { mutableStateOf(container.repository.vodSort()) }
    var quickView by remember { mutableStateOf<VodItem?>(null) }
    var detailLoading by remember { mutableStateOf(false) }
    // Buscador de Películas/Series: filtra en tiempo real por nombre.
    var query by remember { mutableStateOf(if (series) nav.seriesQuery else nav.movieQuery) }
    val keyboard = rememberKeyboard()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    // Las tarjetas de Favoritos/Recientes se pintan al instante desde caché sin URL.
    // Si se pulsa antes de que termine la resolución, se completa desde Room y se reproduce.
    fun playResolvedVod(item: VodItem, closeQuick: Boolean = false) {
        if (item.streamUrl.isNotBlank()) {
            if (closeQuick) quickView = null
            playVod(nav, container, item)
            return
        }
        scope.launch {
            val full = container.repository.vodById(item.id)
            if (full != null && full.streamUrl.isNotBlank()) {
                if (closeQuick) quickView = null
                playVod(nav, container, full)
            } else {
                container.repository.notify(tr("No se pudo cargar la película. Vuelve a intentarlo."))
            }
        }
    }
    // Segunda barra (listas, buscador y categorías): es UN solo destino de foco y el resalte
    // del mando lo lleva `sideIndex`. Así ↑/↓ recorren siempre la fila siguiente, el resalte
    // se ve y → pasa a las cartulinas / ← vuelve al carril sin depender del foco de Compose.
    val sideFocus = remember { FocusRequester() }
    var sideIndex by remember { mutableIntStateOf(0) }
    var sideHasFocus by remember { mutableStateOf(false) }
    val sideState = rememberLazyListState()
    var okDownKey by remember { mutableStateOf("") }
    var okLong by remember { mutableStateOf(false) }
    // Al cerrar el teclado de TV (OK en «Listo» o Atrás) el foco vuelve a la barra lateral
    // y no se pierde; solo si el teclado se llegó a abrir (al entrar no se roba el foco).
    var keyboardWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(keyboard.target) {
        if (keyboard.target != null) {
            keyboardWasOpen = true
        } else if (keyboardWasOpen) {
            keyboardWasOpen = false
            runCatching { sideFocus.requestFocus() }
        }
    }
    val context = LocalContext.current
    // Pulsación larga: ventana de acciones (nunca guardar directo a favoritos).
    var actionItem by remember { mutableStateOf<VodItem?>(null) }
    // Punto 9: orden manual de categorías y de películas/series.
    val manualOrder by container.repository.manualOrder.collectAsState()
    var actionCategory by remember { mutableStateOf("") }
    // → desde el carril entra en esta barra. Se vuelve a registrar al salir de la ficha de una serie.
    DisposableEffect(sideFocus, nav.detailKey) {
        nav.contentFocus = sideFocus
        onDispose { if (nav.contentFocus === sideFocus) nav.contentFocus = null }
    }
    // I: separador por lista cuando hay dos o más listas. "" = todas (unión explícita).
    var playlistFilter by remember {
        mutableStateOf(
            (if (series) nav.seriesPlaylistFilter else nav.moviePlaylistFilter)
                .ifBlank { if (freshStart) snap?.playlistFilter.orEmpty() else "" },
        )
    }
    // Solo cuentan las listas HABILITADAS (activas) que además tienen algo que mostrar: una
    // lista con todos sus bloques ocultados o bloqueados no aparece en la columna ni en el listado.
    val visibleListsState by produceState<List<com.jyan.nebulatv.data.model.Playlist>?>(
        snap?.lists?.map { com.jyan.nebulatv.data.model.Playlist(id = it.id, name = it.name, enabled = true) },
        ready, series, catalogVersion, tvActiveIds, tvPlaylists, settings.hiddenMovieGroups, settings.hiddenSeriesGroups,
    ) {
        if (!ready) return@produceState
        value = container.repository.activePlaylistList().filter { list ->
            runCatching { container.repository.vodCount(series, "", null, list.id) }.getOrDefault(0) > 0
        }
    }
    val listsReady = visibleListsState != null
    val visibleLists = visibleListsState.orEmpty()
    LaunchedEffect(visibleLists.size, listsReady) {
        if (listsReady) {
            if (visibleLists.size < 2) {
                playlistFilter = ""
            } else if (playlistFilter.isNotBlank() && visibleLists.none { it.id == playlistFilter }) {
                // Por defecto se muestran TODAS las listas juntas; el filtro solo se
                // limpia si la lista elegida ya no existe o ya no tiene nada visible.
                playlistFilter = ""
            }
        }
    }
    // Con 2+ listas y sin filtro, un único listado con secciones por lista.
    val unifiedMode = visibleLists.size >= 2 && playlistFilter.isBlank()
    // Claves del orden manual (▲/▼) por sección y lista.
    val categoryOrderKey = "${if (series) "s" else "m"}:$playlistFilter"
    val itemOrderKey = "${if (series) "s" else "m"}:$playlistFilter:$category"

    // El filtro de país solo vale para la apertura desde TV en vivo.
    LaunchedEffect(Unit) { nav.countryFilter = "" }

    val savedIndex = remember { if (series) nav.seriesScrollIndex else nav.movieScrollIndex }
    val savedOffset = remember { if (series) nav.seriesScrollOffset else nav.movieScrollOffset }
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = savedIndex,
        initialFirstVisibleItemScrollOffset = savedOffset,
    )
    // Foco exacto en la tarjeta desde la que se reprodujo; también es la tarjeta a la que
    // se entra con → desde la barra lateral.
    val restoreFocus = remember { FocusRequester() }
    val countriesState = rememberLazyListState()
    var edgeX by remember { mutableStateOf(0) }
    var edgeY by remember { mutableStateOf(0) }
    LaunchedEffect(edgeX, edgeY) {
        while (edgeX != 0 || edgeY != 0) {
            if (edgeY != 0) gridState.animateScrollBy(edgeY * 320f)
            if (edgeX != 0) countriesState.animateScrollBy(edgeX * 260f)
            delay(260)
        }
    }
    // Países y categorías se resuelven con agregados de Room (GROUP BY), no
    // recorriendo el catálogo completo.
    val countries by produceState(emptyList<CatalogCountry>(), ready, series, catalogVersion, playlistFilter, settings.hiddenMovieGroups, settings.hiddenSeriesGroups) {
        // En Películas no hay filtro de país: no se consulta lo que no se usa.
        value = if (series) container.repository.vodCountries(series = true, playlistId = playlistFilter) else emptyList()
    }
    // «Resueltas» = las categorías ya corresponden a la lista/país/versión actuales. Sin esto el
    // listado se pedía con categorías vacías (= catálogo entero, con lo oculto y lo bloqueado).
    val categoriesQuery = "$series|$country|$playlistFilter|$catalogVersion"
    var categoriesLoadedFor by remember { mutableStateOf("") }
    val categoriesReady = categoriesLoadedFor == categoriesQuery
    val categories by produceState(
        snap?.categories?.map { it.toCategory() }.orEmpty(),
        ready, series, country, catalogVersion, playlistFilter, settings.hiddenMovieGroups, settings.hiddenSeriesGroups, manualOrder,
    ) {
        if (!ready) return@produceState
        val list = container.repository.vodCategories(series, if (country == ALL_COUNTRIES) "" else country, playlistFilter)
        value = applyManualOrder(list, container.repository.orderFor(OrderSection.VOD_CATEGORIES, categoryOrderKey)) { it.name }
        categoriesLoadedFor = categoriesQuery
    }
    LaunchedEffect(countries) {
        if (country != ALL_COUNTRIES && countries.none { it.name == country }) country = ALL_COUNTRIES
    }
    LaunchedEffect(categories, special, categoriesReady) {
        // Solo se corrige cuando ya hay categorías: al volver del reproductor
        // no se pisa la categoría restaurada con la primera de la lista.
        if (categoriesReady && special.isEmpty() && categories.isNotEmpty() && categories.none { it.name == category }) {
            category = categories.firstOrNull()?.name.orEmpty()
        }
    }
    val selected = categories.firstOrNull { it.name == category }
    val rawCategories = selected?.rawCategories

    val snapList = remember { snap?.takeIf { query.isBlank() && special.isEmpty() } }
    var items by remember { mutableStateOf(snapList?.items.orEmpty()) }
    var total by remember { mutableStateOf(snapList?.total ?: 0) }
    var loading by remember { mutableStateOf(snapList?.items.isNullOrEmpty()) }
    var loadingMore by remember { mutableStateOf(false) }
    // Listado unificado: una sección por lista, en el mismo orden que las listas.
    var sections by remember {
        mutableStateOf(
            snapList?.sections.orEmpty().map {
                com.jyan.nebulatv.data.model.Playlist(id = it.id, name = it.name, enabled = true) to it.items
            },
        )
    }
    var sectionTotals by remember { mutableStateOf(snapList?.sections.orEmpty().associate { it.id to it.total }) }
    // Clave única garantizada: un id repetido rompía la cuadrícula (LazyGrid).
    val shownItems = items.distinctBy { it.id }.let { if (limited) it.take(1) else it }
    val shownSections = sections.map { (playlist, list) -> playlist to list.distinctBy { it.id } }
        .let { if (limited) it.take(1).map { s -> s.first to s.second.take(1) } else it }
    LaunchedEffect(limited, shownItems.firstOrNull()?.id, shownSections.firstOrNull()?.second?.firstOrNull()?.id) {
        if (limited) {
            nav.trialAllowedKeys = setOfNotNull(
                shownItems.firstOrNull()?.id,
                shownSections.firstOrNull()?.second?.firstOrNull()?.id,
            )
        }
    }
    // En Películas no hay filtro de país: solo cuadrícula + categorías.
    val dbCountry = if (!series || country == ALL_COUNTRIES) "" else country

    // Scroll y foco al volver de la ficha / el reproductor:
    //  · `restoring` = hay una posición guardada que reponer (se cancela si el usuario cambia de listado).
    //  · `restoreCounts` = cuántos elementos había cargados al salir: se vuelven a pedir TODOS de una vez.
    //    Antes solo se recargaba la primera página (120) y la lista «encogía»: el scroll saltaba arriba.
    var restoring by remember { mutableStateOf(savedIndex > 0 || savedOffset > 0) }
    var restoreCounts by remember {
        mutableStateOf(
            if (savedIndex > 0 || savedOffset > 0) (if (series) nav.seriesLoaded else nav.movieLoaded) else emptyMap(),
        )
    }
    var loadedSignature by remember { mutableStateOf("") }
    var lastPosterId by remember { mutableStateOf(savedSelectedId) }
    var entryTargetId by remember { mutableStateOf(savedSelectedId) }
    val listingSignature = "$series|$dbCountry|$category|$special|$sort|$playlistFilter|$query"
    // Favoritos/recientes solo recargan el listado cuando se está viendo ESE listado.
    val specialIds = when (special) {
        SPECIAL_FAVORITES -> favoriteList
        SPECIAL_RECENT -> recentList
        else -> emptyList()
    }
    val visibleListIds = visibleLists.map { it.id }

    DisposableEffect(Unit) {
        onDispose {
            val counts: Map<String, Int> =
                if (sections.isNotEmpty()) sections.associate { it.first.id to it.second.size } else mapOf("" to items.size)
            // La búsqueda también se conserva: al volver siguen los mismos resultados y posición.
            val keepScroll = !restoring
            if (series) nav.seriesQuery = query else nav.movieQuery = query
            if (series) {
                nav.seriesCategory = category
                nav.seriesSpecial = special
                nav.seriesPlaylistFilter = playlistFilter
                if (keepScroll) {
                    nav.seriesScrollIndex = gridState.firstVisibleItemIndex
                    nav.seriesScrollOffset = gridState.firstVisibleItemScrollOffset
                    nav.seriesLoaded = counts
                }
            } else {
                nav.movieCategory = category
                nav.movieSpecial = special
                nav.moviePlaylistFilter = playlistFilter
                if (keepScroll) {
                    nav.movieScrollIndex = gridState.firstVisibleItemIndex
                    nav.movieScrollOffset = gridState.firstVisibleItemScrollOffset
                    nav.movieLoaded = counts
                }
            }
        }
    }

    LaunchedEffect(series, dbCountry, category, catalogVersion, special, specialIds, sort, playlistFilter, query, rawCategories, categoriesReady, listsReady, visibleListIds) {
        val plain = query.isBlank() && special.isEmpty()
        if (plain) {
            // Sin categorías y listas resueltas no se carga nada.
            if (!categoriesReady || !listsReady) return@LaunchedEffect
            if (categories.isEmpty()) {
                sections = emptyList(); sectionTotals = emptyMap(); items = emptyList(); total = 0
                loadedSignature = listingSignature
                loading = false
                return@LaunchedEffect
            }
            // La categoría activa aún se está eligiendo (se corrige sola arriba).
            if (selected == null) return@LaunchedEffect
        }
        // No se vacía la cuadrícula: vaciarla perdía la posición del scroll al
        // volver de la ficha. Solo se muestra «Cargando» si aún no hay nada.
        val profileId = container.repository.currentProfile().id
        val cachedSpecial = if (special.isNotEmpty()) {
            container.repository.cachedQuickCards(profileId, if (series) "series" else "movie", special)
                .map { com.jyan.nebulatv.data.QuickCardCache.toVod(it) }
                .filter { it.isSeries == series }
        } else emptyList()
        if (items.isEmpty() && cachedSpecial.isNotEmpty() && query.isBlank()) {
            items = cachedSpecial
            total = cachedSpecial.size
            loading = false
        } else if (items.isEmpty()) {
            loading = true
        }
        // Mismo listado (p. ej. recarga por catalogVersion al abrir una ficha): se conserva todo lo
        // ya cargado. Listado distinto: una página, o lo que había cargado al salir si se vuelve.
        val keep = listingSignature == loadedSignature
        val wanted: Map<String, Int> = when {
            keep && sections.isNotEmpty() -> sections.associate { it.first.id to it.second.size }
            keep -> mapOf("" to items.size)
            else -> restoreCounts
        }
        if (plain && unifiedMode) {
            // Listado único: cada lista aporta su sección, una detrás de otra. Las listas sin
            // películas visibles en esta categoría no muestran encabezado.
            val fresh = visibleLists.map { p ->
                val want = maxOf(PAGE_SIZE, wanted[p.id] ?: 0)
                p to applyManualOrder(
                    container.repository.vodPage(series, dbCountry, rawCategories, 0, want, sort, p.id),
                    container.repository.orderFor(OrderSection.VOD_ITEMS, "${if (series) "s" else "m"}:${p.id}:$category"),
                ) { it.id }
            }.filter { it.second.isNotEmpty() }
            val totals = visibleLists.associate { it.id to container.repository.vodCount(series, dbCountry, rawCategories, it.id) }
            sections = fresh
            sectionTotals = totals
            total = fresh.sumOf { totals[it.first.id] ?: 0 }
            items = fresh.flatMap { it.second }
            loadedSignature = listingSignature
            loading = false
            return@LaunchedEffect
        }
        sections = emptyList()
        sectionTotals = emptyMap()
        if (query.isNotBlank()) {
            // Búsqueda por nombre en Room sobre la lista activa (o la elegida).
            items = container.repository.searchVodInList(query, series, playlistFilter, PAGE_SIZE)
            total = items.size
        } else if (special.isNotEmpty()) {
            // Favoritos y vistos recientes: pinta caché local al instante y refresca en segundo plano.
            val ids = if (special == SPECIAL_FAVORITES) favoriteList else recentList
            val resolved = container.repository.resolveQuickVod(ids, series, profileId, special)
            items = resolved
            total = resolved.size
        } else {
            total = container.repository.vodCount(series, dbCountry, rawCategories, playlistFilter)
            val want = maxOf(PAGE_SIZE, wanted[""] ?: 0)
            val page = container.repository.vodPage(series, dbCountry, rawCategories, 0, want, sort, playlistFilter)
            items = applyManualOrder(page, container.repository.orderFor(OrderSection.VOD_ITEMS, itemOrderKey)) { it.id }
        }
        loadedSignature = listingSignature
        loading = false
    }

    LaunchedEffect(items, categories, sections, ready) {
        if (!ready || !categoriesReady || query.isNotBlank() || special.isNotEmpty() || country != ALL_COUNTRIES ||
            items.isEmpty() || loadedSignature != listingSignature
        ) return@LaunchedEffect
        delay(500)
        container.snapshots.saveVod(
            series,
            VodSnapshot(
                signature = container.snapshots.signature(container.settings.current),
                category = category,
                playlistFilter = playlistFilter,
                categories = categories.map { it.toSnap() },
                lists = visibleLists.map { SnapSection(it.id, it.name) },
                sections = sections.map { (list, loaded) ->
                    SnapSection(list.id, list.name, sectionTotals[list.id] ?: loaded.size, loaded.take(PAGE_SIZE).map { it.copy(seasons = emptyList()) })
                },
                items = if (sections.isEmpty()) items.take(PAGE_SIZE).map { it.copy(seasons = emptyList()) } else
                    sections.flatMap { pair -> pair.second.take(PAGE_SIZE) }.map { it.copy(seasons = emptyList()) },
                total = total,
            ),
        )
    }

    // Número real de favoritos de ESTA sección (películas o series que existen y son visibles).
    val favoriteCount by produceState(0, ready, favoriteList, catalogVersion, series) {
        if (!ready) return@produceState
        val found = container.repository.itemsByIds(favoriteList, hideBlocked = true)
        value = favoriteList.count { (found[it] as? VodItem)?.isSeries == series }
    }

    // Un cambio real de categoría/búsqueda/lista/orden vuelve arriba y cancela la restauración;
    // al volver de la ficha no cambia ninguna de estas claves y la posición se conserva.
    // La primera ejecución (al entrar en la pantalla) no toca el scroll guardado.
    var listingInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(series, dbCountry, category, special, playlistFilter, query, sort) {
        if (!listingInitialized) {
            listingInitialized = true
            return@LaunchedEffect
        }
        restoring = false
        restoreCounts = emptyMap()
        runCatching { gridState.scrollToItem(0) }
    }

    // Reposición del scroll: en cuanto la cuadrícula está dibujada con los elementos pedidos.
    LaunchedEffect(items, restoring) {
        if (!restoring || items.isEmpty()) return@LaunchedEffect
        val expected = items.size + sections.size
        withTimeoutOrNull(1500L) {
            snapshotFlow { gridState.layoutInfo.totalItemsCount }.first { it >= expected }
        }
        val last = (gridState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
        runCatching { gridState.scrollToItem(savedIndex.coerceAtMost(last), savedOffset) }
        restoring = false
        restoreCounts = emptyMap()
    }

    // Foco exacto en la tarjeta desde la que se reprodujo (al volver del player), una vez
    // repuesto el scroll para que esa tarjeta esté dibujada. Si se llega desde el carril no se roba el foco.
    var focusRestored by remember { mutableStateOf(false) }
    LaunchedEffect(items, restoring, savedSelectedId) {
        if (focusRestored || restoring || savedSelectedId.isBlank() || items.none { it.id == savedSelectedId }) {
            return@LaunchedEffect
        }
        if (nav.railFocused) {
            focusRestored = true
            return@LaunchedEffect
        }
        var tries = 0
        while (tries < 25) {
            delay(60)
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) break
            tries++
        }
        focusRestored = true
    }

    // Carga incremental al acercarse al final de la cuadrícula.
    LaunchedEffect(gridState, series, dbCountry, category, catalogVersion, special, sort, playlistFilter, query, rawCategories, visibleListIds) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { last ->
                if (!loading && !loadingMore && !restoring && special.isEmpty() && query.isBlank() && items.size < total && last >= items.size - 12) {
                    loadingMore = true
                    if (unifiedMode) {
                        // Se amplía cada sección que aún tenga elementos.
                        sections = sections.map { (p, loaded) ->
                            val sectionTotal = sectionTotals[p.id] ?: 0
                            if (loaded.size < sectionTotal) {
                                val page = container.repository.vodPage(series, dbCountry, rawCategories, loaded.size, PAGE_SIZE, sort, p.id)
                                p to (loaded + page)
                            } else {
                                p to loaded
                            }
                        }
                        items = sections.flatMap { it.second }
                    } else {
                        val page = container.repository.vodPage(series, dbCountry, rawCategories, items.size, PAGE_SIZE, sort, playlistFilter)
                        if (page.isNotEmpty()) items = applyManualOrder((items + page).distinctBy { it.id }, container.repository.orderFor(OrderSection.VOD_ITEMS, itemOrderKey)) { it.id }
                    }
                    loadingMore = false
                }
            }
    }

    LaunchedEffect(nav.detailKey) {
        if (series && nav.detailKey.isBlank() && nav.detailFromSearch) {
            nav.detailFromSearch = false
            nav.back()
        }
    }

    val detail by produceState<VodItem?>(null, nav.detailKey, catalogVersion, series) {
        value = if (series && nav.detailKey.isNotBlank()) container.repository.vodById(nav.detailKey) else null
    }
    if (series && nav.detailKey.isNotBlank() && detail != null) {
        SeriesDetail(nav, container, detail!!, progress.associate { it.key to it.positionMs }, favoriteIds)
        return
    }

    // La ficha se abre SIEMPRE antes de reproducir. La sinopsis se completa en
    // segundo plano y, si no hay claves/API, se muestra igualmente el panel.
    LaunchedEffect(quickView?.id) {
        val base0 = quickView ?: return@LaunchedEffect
        val needsUrl = base0.streamUrl.isBlank()
        // También se completa cuando falta un GÉNERO REAL, no solo sinopsis/reparto.
        if (!needsUrl && base0.description.isNotBlank() && base0.cast.isNotBlank() && base0.hasRealGenre()) return@LaunchedEffect
        detailLoading = true
        // Favoritos/Recientes pueden abrirse desde la tarjeta de caché (sin URL): se recupera
        // la ficha real de Room antes de enriquecer y reproducir.
        val base = if (needsUrl) container.repository.vodById(base0.id) ?: base0 else base0
        if (quickView?.id != base0.id) {
            detailLoading = false
            return@LaunchedEffect
        }
        if (needsUrl && base != base0) quickView = base
        if (base.description.isNotBlank() && base.cast.isNotBlank() && base.hasRealGenre()) {
            detailLoading = false
            return@LaunchedEffect
        }
        val enriched = runCatching { container.metadata.enrich(base, series = false) }.getOrDefault(base)
        if (quickView?.id == base.id) quickView = enriched
        if (enriched != base) container.repository.updateVodMetadata(enriched)
        detailLoading = false
    }

    // Género real bajo cada cartulina de PELÍCULAS. El listado del proveedor casi nunca lo trae,
    // así que se completa en segundo plano solo para las que se ven: una consulta ligera cada 250 ms
    // (get_vod_info), cancelada si se hace scroll, y una sola vez por película. El resultado se
    // guarda sin recargar el listado, así que no hay parpadeo ni saltos de posición.
    val genreFill = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    val genreTried = remember { HashSet<String>() }
    LaunchedEffect(gridState, series, items) {
        if (series) return@LaunchedEffect
        val byId = items.associateBy { it.id }
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
            .distinctUntilChanged()
            .collectLatest { visibleIds ->
                for (id in visibleIds) {
                    val movie = byId[id] ?: continue
                    if (movie.displayGenre().isNotBlank() || genreFill.containsKey(id)) continue
                    if (!genreTried.add(id)) continue
                    val genre = container.metadata.quickGenre(movie)
                    if (genre.isNotBlank()) genreFill[id] = genre
                    delay(250)
                }
            }
    }

    // Una sola definición de la cartulina para el listado normal y el unificado.
    val posterCell: @Composable (VodItem) -> Unit = { item ->
        MiniPoster(
            item = item,
            genreHint = genreFill[item.id].orEmpty(),
            reserveGenreLine = !series,
            showDescription = special == SPECIAL_FAVORITES,
            onClick = {
                if (series) {
                    nav.seriesSelectedId = item.id
                    nav.detailKey = item.id
                    nav.go(com.jyan.nebulatv.ui.Screen.SERIES)
                } else {
                    nav.movieSelectedId = item.id
                    quickView = item
                }
            },
            onLongClick = { actionItem = item },
            onDoubleClick = {
                // D: doble clic abre el reproductor directamente (sin pasar por la ficha).
                if (series) {
                    nav.seriesSelectedId = item.id
                    nav.detailKey = item.id
                    nav.go(com.jyan.nebulatv.ui.Screen.SERIES)
                } else {
                    nav.movieSelectedId = item.id
                    playResolvedVod(item)
                }
            },
            modifier = if (item.id == entryTargetId) Modifier.focusRequester(restoreFocus) else Modifier,
            onFocusChange = { focusedNow -> if (focusedNow) lastPosterId = item.id },
        )
    }

    // ───────── Barra lateral: filas, resalte y teclas del mando ─────────
    val sideItems = buildList<SideItem> {
        if (visibleLists.size >= 2) {
            add(SideItem("hdr-lists", SideKind.HEADER, tr("LISTAS")))
            visibleLists.forEach { list ->
                add(SideItem(
                    key = "list:${list.id}",
                    kind = SideKind.ROW,
                    label = list.name,
                    active = playlistFilter == list.id,
                    onClick = {
                        playlistFilter = list.id
                        special = ""
                        category = ""
                    },
                ))
            }
            add(SideItem(
                key = "all-lists",
                kind = SideKind.ROW,
                label = tr("Todas las listas"),
                active = playlistFilter.isBlank(),
                onClick = {
                    playlistFilter = ""
                    special = ""
                    category = ""
                },
            ))
            add(SideItem("sep-lists", SideKind.SEPARATOR))
        }
        add(SideItem("hdr-cats", SideKind.HEADER, tr("CATEGORÍAS")))
        // La búsqueda va POR ENCIMA de Favoritos, como primer elemento.
        add(SideItem("search", SideKind.SEARCH))
        add(SideItem(
            key = "fav",
            kind = SideKind.ROW,
            label = tr("★ FAVORITOS") + if (favoriteCount > 0) " ($favoriteCount)" else "",
            active = query.isBlank() && special == SPECIAL_FAVORITES,
            onClick = {
                special = SPECIAL_FAVORITES
                category = ""
            },
        ))
        add(SideItem(
            key = "recent",
            kind = SideKind.ROW,
            label = tr("▶ VISTOS RECIENTEMENTE"),
            active = query.isBlank() && special == SPECIAL_RECENT,
            onClick = {
                special = SPECIAL_RECENT
                category = ""
            },
        ))
        add(SideItem("sep-cats", SideKind.SEPARATOR))
        if (categories.isEmpty()) {
            add(SideItem("empty", SideKind.INFO, tr("No hay categorías habilitadas.\nEdita la lista en Configuración → Listas → Editor.")))
        } else {
            categories.forEach { cat ->
                add(SideItem(
                    key = "cat:${cat.name}",
                    kind = SideKind.ROW,
                    label = cat.name,
                    active = query.isBlank() && special.isEmpty() && cat.name == category,
                    onLong = { actionCategory = cat.name },
                    onClick = {
                        special = ""
                        category = cat.name
                        query = ""
                    },
                ))
            }
        }
    }
    val sideLast = sideItems.lastIndex.coerceAtLeast(0)

    // Siguiente fila seleccionable hacia arriba (-1) o abajo (+1); las cabeceras se saltan.
    fun stepSide(delta: Int) {
        var i = sideIndex.coerceIn(0, sideLast)
        while (true) {
            i += delta
            if (i !in sideItems.indices) return
            if (sideItems[i].selectable()) {
                sideIndex = i
                return
            }
        }
    }

    // Doble clic (o doble OK) sobre una fila: la barra de categorías se oculta y las cartulinas
    // ocupan toda la pantalla. Atrás / clic derecho deshace un paso.
    var lastRowKey by remember { mutableStateOf("") }
    var lastRowAt by remember { mutableStateOf(0L) }
    fun activateRow(entry: SideItem) {
        entry.onClick()
        val now = System.currentTimeMillis()
        if (entry.key == lastRowKey && now - lastRowAt in 1..500) {
            lastRowKey = ""
            nav.immersiveSection = nav.screen
            nav.catalogBarVisible = false
        } else {
            lastRowKey = entry.key
            lastRowAt = now
        }
    }

    // → desde la barra lateral: entra en las cartulinas (la última usada si se ve; si no, la primera visible).
    fun enterGrid() {
        val visibleIds = gridState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }
        val target = when {
            lastPosterId.isNotBlank() && lastPosterId in visibleIds && items.any { it.id == lastPosterId } -> lastPosterId
            else -> items.firstOrNull { it.id in visibleIds }?.id ?: items.firstOrNull()?.id.orEmpty()
        }
        if (target.isBlank()) {
            focusManager.moveFocus(FocusDirection.Right)
            return
        }
        entryTargetId = target
        scope.launch {
            var tries = 0
            while (tries < 12) {
                delay(32)
                if (runCatching { restoreFocus.requestFocus() }.isSuccess) return@launch
                tries++
            }
        }
    }

    // El resalte sigue a la fila activa mientras el mando no está en esta barra, y al entrar
    // en ella empieza ahí (o en la primera fila seleccionable).
    val activeKey = when {
        query.isNotBlank() -> "search"
        special == SPECIAL_FAVORITES -> "fav"
        special == SPECIAL_RECENT -> "recent"
        category.isNotBlank() -> "cat:$category"
        else -> ""
    }
    LaunchedEffect(activeKey, sideItems.size, sideHasFocus) {
        if (!sideHasFocus && activeKey.isNotBlank()) {
            val index = sideItems.indexOfFirst { it.key == activeKey }
            if (index >= 0) {
                sideIndex = index
                runCatching { sideState.ensureRowShown(index) }
            }
        }
    }
    LaunchedEffect(sideHasFocus) {
        if (sideHasFocus && sideItems.getOrNull(sideIndex.coerceIn(0, sideLast))?.selectable() != true) {
            sideIndex = sideItems.indexOfFirst { it.selectable() }.coerceAtLeast(0)
        }
    }
    LaunchedEffect(sideIndex, sideHasFocus) {
        if (sideHasFocus) runCatching { sideState.ensureRowShown(sideIndex.coerceIn(0, sideLast)) }
    }

    var barWasVisible by remember { mutableStateOf(nav.catalogBarVisible) }
    LaunchedEffect(nav.catalogBarVisible) {
        if (nav.catalogBarVisible == barWasVisible) return@LaunchedEffect
        barWasVisible = nav.catalogBarVisible
        delay(80)
        if (nav.catalogBarVisible) runCatching { sideFocus.requestFocus() } else enterGrid()
    }

    Row(Modifier.fillMaxSize().edgeScroll { dx, dy -> edgeX = dx; edgeY = dy }) {
        Column(
            Modifier
                .width(if (nav.catalogBarVisible) 310.dp else 0.dp)
                .fillMaxHeight()
                .clipToBounds()
                .background(Color(0xFF111722))
                .focusRequester(sideFocus)
                .onFocusChanged {
                    sideHasFocus = it.hasFocus
                    if (!it.hasFocus) {
                        okDownKey = ""
                        okLong = false
                    }
                }
                .focusProperties { canFocus = nav.catalogBarVisible }
                .focusable()
                .onPreviewKeyEvent { event ->
                    val code = event.nativeKeyEvent.keyCode
                    val current = sideIndex.coerceIn(0, sideLast)
                    val entry = sideItems.getOrNull(current)
                    val isOk = code == KeyEvent.KEYCODE_DPAD_CENTER ||
                        code == KeyEvent.KEYCODE_ENTER ||
                        code == KeyEvent.KEYCODE_NUMPAD_ENTER
                    if (isOk) {
                        // OK corto acciona la fila al soltar; OK mantenido abre su menú (orden ▲/▼).
                        if (event.type == KeyEventType.KeyDown) {
                            if (event.nativeKeyEvent.repeatCount == 0) {
                                okDownKey = entry?.key.orEmpty()
                                okLong = false
                            } else if (!okLong && entry != null && entry.key == okDownKey) {
                                val openMenu = entry.onLong
                                if (openMenu != null) {
                                    okLong = true
                                    openMenu()
                                }
                            }
                        } else if (event.type == KeyEventType.KeyUp) {
                            if (!okLong && entry != null && entry.key == okDownKey && entry.selectable()) {
                                if (entry.kind == SideKind.SEARCH) {
                                    keyboard.target = KeyboardTarget(tr("Buscar por nombre…"), query, { query = it })
                                } else {
                                    activateRow(entry)
                                }
                            }
                            okDownKey = ""
                            okLong = false
                        }
                        return@onPreviewKeyEvent true
                    }
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (code) {
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            stepSide(-1)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            stepSide(1)
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            runCatching { nav.railFocus?.requestFocus() }
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            enterGrid()
                            true
                        }
                        KeyEvent.KEYCODE_DEL -> {
                            if (entry?.kind == SideKind.SEARCH) {
                                query = query.dropLast(1)
                                true
                            } else {
                                false
                            }
                        }
                        else -> {
                            // Teclado físico: con el buscador resaltado, escribir filtra por nombre.
                            if (entry?.kind == SideKind.SEARCH) {
                                val c = event.nativeKeyEvent.unicodeChar.toChar()
                                if (!c.isISOControl() && !c.isWhitespace()) {
                                    query = query + c
                                    true
                                } else {
                                    false
                                }
                            } else {
                                false
                            }
                        }
                    }
                }
                .padding(vertical = 12.dp),
        ) {
            LazyColumn(state = sideState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(sideItems, key = { _, entry -> entry.key }) { index, entry ->
                    val highlighted = sideHasFocus && index == sideIndex.coerceIn(0, sideLast) && entry.selectable()
                    when (entry.kind) {
                        SideKind.HEADER -> Text(
                            entry.label,
                            color = Oled.Muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            modifier = Modifier.padding(start = 18.dp, top = 4.dp, bottom = 6.dp),
                        )
                        SideKind.SEARCH -> CatalogSearchBar(
                            query,
                            { query = it },
                            keyboard,
                            sideFocus,
                            highlighted = highlighted,
                            onSelect = { sideIndex = index },
                        )
                        SideKind.SEPARATOR -> Box(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).height(1.dp).background(Color(0x22FFFFFF)),
                        )
                        SideKind.INFO -> Text(
                            entry.label,
                            color = Oled.Muted,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(18.dp),
                        )
                        SideKind.ROW -> CategoryRow(
                            name = entry.label,
                            selected = entry.active,
                            highlighted = highlighted,
                            onLongClick = entry.onLong,
                            onClick = {
                                sideIndex = index
                                activateRow(entry)
                            },
                        )
                    }
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                // ← desde la primera columna de cartulinas (o desde los filtros) vuelve a la barra
                // lateral; dentro de la cuadrícula ← sigue moviendo entre cartulinas.
                .onKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                        if (!focusManager.moveFocus(FocusDirection.Left)) {
                            if (nav.catalogBarVisible) runCatching { sideFocus.requestFocus() }
                            else nav.catalogBarVisible = true
                        }
                        true
                    } else {
                        false
                    }
                }
                .padding(start = 14.dp, end = 12.dp, top = 12.dp),
        ) {
            // Solo Series conserva el filtro por país; Películas es una vista
            // limpia: cuadrícula de cartulinas + navegación por categorías.
            if (series) {
                LazyRow(
                    state = countriesState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 10.dp),
                ) {
                    item {
                        CountryChip("🌐", tr(ALL_COUNTRIES), country == ALL_COUNTRIES) {
                            country = ALL_COUNTRIES
                            category = ""
                        }
                    }
                    items(countries, key = { it.name }) { option ->
                        CountryChip(CountryMapper.flagForName(option.name), option.name, country == option.name) {
                            country = option.name
                            category = ""
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (special.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("ORDEN"), color = Oled.Muted, fontSize = 11.sp, letterSpacing = 1.2.sp)
                    Spacer(Modifier.width(8.dp))
                    listOf("LIST" to "Orden de lista", "NAME" to "Nombre", "ADDED" to "Añadidos").forEach { (value, label) ->
                        SortChip(tr(label), sort == value) {
                            sort = value
                            container.repository.setVodSort(value)
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            if (items.isEmpty() && (!ready || building || loading)) {
                Text(
                    trf("Cargando {0}…", tr(if (series) "series" else "películas")),
                    color = Oled.Muted,
                    fontSize = 20.sp,
                    modifier = Modifier.padding(16.dp),
                )
            } else if (items.isEmpty()) {
                Text(
                    when {
                        query.isNotBlank() -> trf("No se encontró «{0}» en {1}.", query, tr(if (series) "series" else "películas"))
                        else -> when (special) {
                        SPECIAL_FAVORITES -> trf("Aún no hay {0} favoritas en este perfil.", tr(if (series) "series" else "películas"))
                            SPECIAL_RECENT -> trf("Aún no has visto {0} en este perfil.", tr(if (series) "series" else "películas"))
                            else -> trf("No hay {0} en esta categoría.\nSi tu lista las incluye, pulsa Actualizar en AJUSTES → Listas.", tr(if (series) "series" else "películas"))
                        }
                    },
                    color = Oled.Muted,
                    fontSize = 17.sp,
                    modifier = Modifier.padding(16.dp),
                )
            } else if (unifiedMode && query.isBlank() && special.isEmpty()) {
                // Varias listas juntas en un único listado: primero la primera
                // lista, luego la segunda, cada una con su encabezado.
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(160.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 30.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    shownSections.forEach { (playlist, list) ->
                        item(span = { GridItemSpan(maxLineSpan) }, key = "header-${playlist.id}") {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(playlist.name, color = Oled.Focus, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    trf("{0} de {1}", list.size, sectionTotals[playlist.id] ?: list.size),
                                    color = Oled.Muted, fontSize = 13.sp,
                                )
                            }
                        }
                        items(list, key = { it.id }) { item -> posterCell(item) }
                    }
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(160.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 30.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(shownItems, key = { it.id }) { item -> posterCell(item) }
                }
            }
        }
    }

    actionItem?.let { item ->
        val favorite = container.repository.isFavorite(item.id)
        TvActionDialog(
            title = item.name,
            subtitle = com.jyan.nebulatv.util.GenreNames.localize(item.displayGenre()),
            actions = listOf(
                (if (favorite) tr("Quitar de Favoritos") else tr("Guardar a Favoritos")) to {
                    container.repository.toggleFavorite(item.id)
                    container.repository.notify(if (favorite) tr("Quitado de Favoritos") else tr("Añadido a Favoritos"))
                    actionItem = null
                },
                tr("▲ Subir") to {
                    container.repository.moveOrder(OrderSection.VOD_ITEMS, itemOrderKey, item.id, -1, items.map { it.id })
                },
                tr("▼ Bajar") to {
                    container.repository.moveOrder(OrderSection.VOD_ITEMS, itemOrderKey, item.id, 1, items.map { it.id })
                },
                tr("Restaurar orden por defecto") to {
                    container.repository.clearOrder(OrderSection.VOD_ITEMS, itemOrderKey)
                    actionItem = null
                },
                tr("Reproducir con reproductor externo") to {
                    if (item.streamUrl.isBlank()) {
                        container.repository.notify(tr("Este elemento no tiene una URL reproducible"))
                    } else {
                        val play = PlayItem(
                            key = item.id,
                            title = item.name,
                            url = item.streamUrl,
                            headers = item.headers,
                            live = false,
                            description = item.description,
                            poster = item.poster,
                            contentType = if (item.isSeries) "series" else "movie",
                            historyKey = item.id,
                        )
                        val error = ExternalPlayer.launch(context, play, settings.externalPlayer)
                        if (error != null) container.repository.notify(error)
                    }
                    actionItem = null
                },
            ),
            onClose = { actionItem = null },
        )
    }
    // Pulsación larga sobre una categoría: ▲/▼ o volver al orden de la lista.
    if (actionCategory.isNotBlank()) {
        TvActionDialog(
            title = actionCategory,
            subtitle = tr("Orden de las categorías"),
            actions = listOf(
                tr("▲ Subir categoría") to {
                    container.repository.moveOrder(OrderSection.VOD_CATEGORIES, categoryOrderKey, actionCategory, -1, categories.map { it.name })
                },
                tr("▼ Bajar categoría") to {
                    container.repository.moveOrder(OrderSection.VOD_CATEGORIES, categoryOrderKey, actionCategory, 1, categories.map { it.name })
                },
                tr("Restaurar orden por defecto") to {
                    container.repository.clearOrder(OrderSection.VOD_CATEGORIES, categoryOrderKey)
                    actionCategory = ""
                },
            ),
            onClose = { actionCategory = "" },
        )
    }
    BigKeyboardDialog(keyboard)

    quickView?.let { item ->
        VodDetailDialog(
            item = item,
            loading = detailLoading,
            isFavorite = item.id in favoriteIds,
            onFavorite = { container.repository.toggleFavorite(item.id) },
            onPlay = {
                quickView?.let { playResolvedVod(it, closeQuick = true) }
            },
            onClose = { quickView = null },
        )
    }
}

/** Barra de búsqueda: toque/ratón abre el teclado; con el mando la maneja la barra lateral (OK abre el teclado). */
@Composable
private fun CatalogSearchBar(
    query: String,
    onQuery: (String) -> Unit,
    keyboard: com.jyan.nebulatv.ui.components.KeyboardState,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onSelect: () -> Unit = {},
) {
    val currentQuery by rememberUpdatedState(query)
    val currentOnQuery by rememberUpdatedState(onQuery)
    val currentSelect by rememberUpdatedState(onSelect)
    fun openKeyboard() {
        keyboard.target = KeyboardTarget(tr("Buscar por nombre…"), currentQuery, currentOnQuery)
    }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp)
            .height(58.dp)
            .tvVirtualFocus(highlighted, radius = 10.dp, borderColor = Oled.SelectBorder)
            .clip(shape)
            .background(if (highlighted) Oled.SelectFill else Color(0xFF141B28))
            .border(
                1.dp,
                if (highlighted) Color.Transparent else Color(0x22FFFFFF),
                shape,
            )
            // Toque/ratón: además de abrir el teclado, se lleva el foco real a la barra lateral
            // para que el teclado físico y el D-pad sigan funcionando.
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    currentSelect()
                    runCatching { focusRequester.requestFocus() }
                    openKeyboard()
                })
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🔍", fontSize = 17.sp)
        Spacer(Modifier.width(10.dp))
        Text(
            if (query.isBlank()) tr("Buscar por nombre…") else query,
            color = if (highlighted) Color.White else if (query.isBlank()) Oled.Muted else Oled.Text,
            fontSize = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (query.isNotEmpty()) {
            Text(
                "✕",
                color = if (highlighted) Color.White else Oled.Muted,
                fontSize = 17.sp,
                modifier = Modifier
                    .pointerInput(Unit) { detectTapGestures(onTap = { currentOnQuery("") }) }
                    .padding(4.dp),
            )
        }
    }
}

@Composable
private fun SortChip(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .height(34.dp)
            .tvNeonHover(focusable = false, radius = 17.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(if (focused) Oled.SelectFill else if (selected) Color(0xFF2E7DFF) else Color(0xFF202838))
            .border(
                if (focused) 3.dp else 1.dp,
                if (focused) Oled.SelectBorder else if (selected) Color(0xFF9F8BFF) else Color(0x22FFFFFF),
                RoundedCornerShape(17.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, maxLines = 1)
    }
}

/**
 * Fila de la barra lateral. `highlighted` = la fila donde está el mando (relleno claro, texto oscuro
 * y borde azul grueso); `selected` = la categoría/lista activa (fondo azul oscuro y marca violeta).
 * No es un elemento focusable: la selección la lleva la barra lateral.
 */
@Composable
private fun CategoryRow(
    name: String,
    selected: Boolean,
    highlighted: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val currentClick by rememberUpdatedState(onClick)
    val currentLong by rememberUpdatedState(onLongClick)
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp)
            .height(58.dp)
            .tvVirtualFocus(highlighted, radius = 10.dp, borderColor = Oled.SelectBorder)
            .clip(shape)
            .background(
                when {
                    highlighted -> Oled.SelectFill
                    selected -> Color(0xFF273B62)
                    else -> Color.Transparent
                },
            )
            .border(
                if (selected && !highlighted) 2.dp else 0.dp,
                if (selected && !highlighted) Color(0xFF7C6BFF) else Color.Transparent,
                shape,
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = { currentLong?.invoke() },
                    onTap = { currentClick() },
                )
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(5.dp).height(30.dp).clip(RoundedCornerShape(3.dp))
                .background(if (selected) Color(0xFF2E7DFF) else Color.Transparent),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            name,
            color = Oled.Text,
            fontSize = 17.sp,
            fontWeight = if (selected || highlighted) FontWeight.Bold else FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CountryChip(flag: String, name: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier
            .height(42.dp)
            .tvNeonHover(focusable = false, radius = 21.dp)
            .clip(RoundedCornerShape(21.dp))
            .background(if (focused) Oled.SelectFill else if (selected) Color(0xFF2E7DFF) else Color(0xFF202838))
            .border(
                if (focused) 3.dp else if (selected) 2.dp else 1.dp,
                if (focused) Oled.SelectBorder else if (selected) Color(0xFF9F8BFF) else Color(0x22FFFFFF),
                RoundedCornerShape(21.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(flag, fontSize = 17.sp)
        Spacer(Modifier.width(7.dp))
        Text(name, color = Color.White, fontSize = 14.sp, maxLines = 1)
    }
}

/** Carga los episodios de una serie Xtream (el id de lista es un UUID: se busca por prefijo). */
private suspend fun loadSeasons(container: AppContainer, item: VodItem) {
    withContext(Dispatchers.IO) {
        val rest = item.id.removePrefix("xser-")
        val playlist = container.repository.playlists.value.firstOrNull { rest.startsWith(it.id + "-") }
        if (playlist != null) {
            val rawId = rest.removePrefix(playlist.id + "-")
            try {
                container.repository.updateSeriesSeasons(item.id, XtreamApi.seriesSeasons(playlist, rawId))
            } catch (e: Exception) {
                container.repository.notify(trf("No se pudieron cargar los episodios: {0}", e.message))
            }
        }
    }
}

/**
 * Ficha de serie: acciones (Reproducir / Favoritos / Volver), pestañas de
 * temporadas y lista de episodios.
 *
 * Mando a distancia (1.9.1) — la selección la lleva esta pantalla y se ve con
 * un resalte grande (relleno blanco + borde azul en botones y pestañas; borde
 * y escala en el episodio):
 *  - ← / → pasan entre los botones y entre las pestañas de temporada
 *    (← en el primero devuelve el foco al panel lateral).
 *  - ↓ / ↑ cambian de zona: acciones → temporadas → episodios, y por la lista.
 *  - OK acciona: botón, elegir temporada o reproducir el episodio resaltado.
 */
@Composable
private fun SeriesDetail(nav: AppNav, container: AppContainer, item: VodItem, progress: Map<String, Long>, favoriteIds: Set<String>) {
    var seasonIndex by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var enriching by remember { mutableStateOf(false) }
    val season = item.seasons.getOrNull(seasonIndex)

    // Selección del mando: zona 0 acciones · 1 temporadas · 2 episodios.
    var zone by remember { mutableStateOf(0) }
    var actionSel by remember { mutableStateOf(0) }
    var seasonCursor by remember { mutableStateOf(0) }
    var episodeSel by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()
    val openedAt = remember { System.currentTimeMillis() }

    // Foco real de la pantalla: una raíz que recibe todas las teclas del mando.
    val rootFocus = remember { FocusRequester() }
    var rootFocused by remember { mutableStateOf(false) }
    var handedToRail by remember { mutableStateOf(false) }
    DisposableEffect(rootFocus) {
        nav.contentFocus = rootFocus
        onDispose { if (nav.contentFocus === rootFocus) nav.contentFocus = null }
    }
    LaunchedEffect(rootFocused, handedToRail) {
        var tries = 0
        while (!rootFocused && !handedToRail && tries < 40) {
            runCatching { rootFocus.requestFocus() }
            delay(70)
            tries++
        }
    }

    LaunchedEffect(item.id) {
        if (item.isSeries && item.seasons.isEmpty() && item.id.startsWith("xser-")) {
            loading = true
            loadSeasons(container, item)
            loading = false
        }
        if (item.description.isBlank() || item.cast.isBlank() || !item.hasRealGenre()) {
            enriching = true
            val enriched = runCatching { container.metadata.enrich(item, series = true) }.getOrDefault(item)
            if (enriched != item) container.repository.updateVodMetadata(enriched)
            enriching = false
        }
    }

    // Mantiene a la vista el episodio resaltado; en las demás zonas vuelve arriba.
    LaunchedEffect(zone, episodeSel, seasonIndex) {
        if (zone == 2) {
            val target = episodeSel + 1
            val layout = listState.layoutInfo
            val info = layout.visibleItemsInfo.firstOrNull { it.index == target }
            val fullyVisible = info != null && info.offset >= 0 && info.offset + info.size <= layout.viewportEndOffset
            if (!fullyVisible) listState.animateScrollToItem(if (target > 1) target - 1 else target)
        } else {
            listState.animateScrollToItem(0)
        }
    }

    fun playFirst() {
        season?.episodes?.firstOrNull()?.let { playVod(nav, container, item, it) } ?: playVod(nav, container, item)
    }

    fun commitSeason(index: Int) {
        seasonIndex = index
        episodeSel = 0
    }

    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(rootFocus)
            .onFocusChanged {
                rootFocused = it.hasFocus
                if (it.hasFocus) handedToRail = false
            }
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val seasonCount = item.seasons.size
                val cursorEpisodes = item.seasons.getOrNull(seasonCursor)?.episodes.orEmpty()
                fun goRail() {
                    handedToRail = true
                    runCatching { nav.railFocus?.requestFocus() }
                }
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        when (zone) {
                            0 -> if (actionSel > 0) actionSel -= 1 else goRail()
                            1 -> if (seasonCursor > 0) seasonCursor -= 1 else goRail()
                            else -> goRail()
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        when (zone) {
                            0 -> actionSel = (actionSel + 1).coerceAtMost(2)
                            1 -> seasonCursor = (seasonCursor + 1).coerceAtMost((seasonCount - 1).coerceAtLeast(0))
                            else -> Unit
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        when (zone) {
                            1 -> zone = 0
                            2 -> if (episodeSel > 0) episodeSel -= 1 else zone = if (seasonCount > 0) 1 else 0
                            else -> Unit
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        when (zone) {
                            0 -> {
                                if (seasonCount > 0) {
                                    seasonCursor = seasonCursor.coerceIn(0, seasonCount - 1)
                                    zone = 1
                                } else if (season?.episodes?.isNotEmpty() == true) {
                                    zone = 2
                                }
                            }
                            1 -> {
                                // Bajar desde las pestañas confirma la temporada resaltada.
                                if (seasonCursor != seasonIndex) commitSeason(seasonCursor)
                                if (cursorEpisodes.isNotEmpty()) zone = 2
                            }
                            else -> {
                                val count = season?.episodes?.size ?: 0
                                if (episodeSel < count - 1) episodeSel += 1
                            }
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        // Se ignora la repetición y el OK que acaba de abrir la ficha.
                        val fresh = System.currentTimeMillis() - openedAt > 350L
                        if (event.nativeKeyEvent.repeatCount == 0 && fresh) {
                            when (zone) {
                                0 -> when (actionSel) {
                                    0 -> playFirst()
                                    1 -> container.repository.toggleFavorite(item.id)
                                    else -> nav.detailKey = ""
                                }
                                1 -> {
                                    commitSeason(seasonCursor)
                                    if (cursorEpisodes.isNotEmpty()) zone = 2
                                }
                                else -> season?.episodes?.getOrNull(episodeSel)?.let { playVod(nav, container, item, it) }
                            }
                        }
                        true
                    }
                    else -> false
                }
            },
    ) {
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(20.dp)
                .focusProperties { canFocus = false },
            state = listState,
        ) {
            item {
                Row {
                    PosterPlaceholder(item.poster, Modifier.width(260.dp).height(380.dp))
                    Spacer(Modifier.width(24.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, color = Oled.Text, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                        val info = listOf(item.year, item.duration, item.quality, item.rating, com.jyan.nebulatv.util.GenreNames.localize(item.displayGenre()))
                            .filter { it.isNotBlank() }.joinToString(" · ")
                        if (info.isNotBlank()) Text(info, color = Oled.Muted, fontSize = 17.sp)
                        if (item.director.isNotBlank()) Text(trf("Director: {0}", item.director), color = Oled.Muted, fontSize = 16.sp)
                        if (item.cast.isNotBlank()) Text(trf("Reparto: {0}", item.cast), color = Oled.Muted, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            item.description.ifBlank { if (enriching) tr("Buscando sinopsis…") else tr("Sin descripción disponible") },
                            color = Oled.Text,
                            fontSize = 18.sp,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(16.dp))
                        Row {
                            TvSelectButton(
                                tr("▶ Reproducir"),
                                selected = zone == 0 && actionSel == 0,
                                onClick = { playFirst() },
                                modifier = Modifier.width(220.dp),
                                primary = true,
                                onHover = { zone = 0; actionSel = 0 },
                            )
                            Spacer(Modifier.width(10.dp))
                            TvSelectButton(
                                if (item.id in favoriteIds) tr("★ Quitar de Favoritos") else tr("☆ Añadir a Favoritos"),
                                selected = zone == 0 && actionSel == 1,
                                onClick = { container.repository.toggleFavorite(item.id) },
                                modifier = Modifier.width(280.dp),
                                onHover = { zone = 0; actionSel = 1 },
                            )
                            Spacer(Modifier.width(10.dp))
                            TvSelectButton(
                                tr("Volver"),
                                selected = zone == 0 && actionSel == 2,
                                onClick = { nav.detailKey = "" },
                                modifier = Modifier.width(160.dp),
                                onHover = { zone = 0; actionSel = 2 },
                            )
                        }
                        if (loading) {
                            Spacer(Modifier.height(10.dp))
                            Text(tr("Cargando episodios…"), color = Oled.Muted, fontSize = 16.sp)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(tr("TEMPORADAS"), color = Oled.Neon, fontSize = 22.sp)
                Spacer(Modifier.height(8.dp))
                if (item.seasons.isEmpty()) {
                    Text(
                        if (loading) tr("Cargando…") else tr("Sin temporadas disponibles."),
                        color = Oled.Muted,
                        fontSize = 16.sp,
                    )
                } else {
                    // Pestañas de temporada: con muchas temporadas la fila se desplaza sola.
                    val tabsState = rememberLazyListState()
                    LaunchedEffect(zone, seasonCursor) {
                        if (zone == 1) tabsState.animateScrollToItem((seasonCursor - 2).coerceAtLeast(0))
                    }
                    LazyRow(
                        state = tabsState,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 10.dp, horizontal = 6.dp),
                        modifier = Modifier.fillMaxWidth().focusProperties { canFocus = false },
                    ) {
                        itemsIndexed(item.seasons) { index, s ->
                            TvSelectButton(
                                trf("T{0}", s.number),
                                selected = zone == 1 && seasonCursor == index,
                                onClick = { seasonCursor = index; commitSeason(index) },
                                modifier = Modifier.width(130.dp),
                                primary = index == seasonIndex,
                                height = 64.dp,
                                onHover = { zone = 1; seasonCursor = index },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            season?.episodes?.forEachIndexed { epIndex, ep ->
                item {
                    val epSelected = zone == 2 && episodeSel == epIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .tvVirtualFocus(epSelected, radius = 14.dp, onHover = { zone = 2; episodeSel = epIndex })
                            .background(if (epSelected) Oled.SurfaceLight else Oled.Surface, RoundedCornerShape(14.dp))
                            .focusProperties { canFocus = false }
                            .clickable { playVod(nav, container, item, ep) }
                            .padding(12.dp),
                    ) {
                        Box(Modifier.width(120.dp).height(84.dp).clip(RoundedCornerShape(10.dp)).background(Oled.SurfaceLight)) {
                            if (ep.poster.isNotBlank()) AsyncImage(ep.poster, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${ep.number}. ${ep.name}", color = Oled.Text, fontSize = 19.sp)
                            Text(ep.description.ifBlank { tr("Sin descripción") }, color = Oled.Muted, fontSize = 15.sp, maxLines = 2)
                            val pos = progress[ep.id] ?: 0L
                            if (pos > 0) Text(trf("Visto — {0}", formatDuration(pos)), color = Oled.Neon, fontSize = 14.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

/** Tipo de fila de la barra lateral (listas, buscador, favoritos, categorías). */
private enum class SideKind { HEADER, ROW, SEARCH, SEPARATOR, INFO }

private class SideItem(
    val key: String,
    val kind: SideKind,
    val label: String = "",
    val active: Boolean = false,
    val onLong: (() -> Unit)? = null,
    val onClick: () -> Unit = {},
) {
    fun selectable(): Boolean = kind == SideKind.ROW || kind == SideKind.SEARCH
}

/** Mantiene visible la fila resaltada con el mando, con un margen para ver las vecinas. */
private suspend fun LazyListState.ensureRowShown(target: Int) {
    val visible = layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) {
        scrollToItem(target.coerceAtLeast(0))
        return
    }
    val first = visible.first().index
    val last = visible.last().index
    when {
        target <= first -> scrollToItem((target - 1).coerceAtLeast(0))
        target >= last -> scrollToItem((target - (visible.size - 2)).coerceAtLeast(0))
    }
}
