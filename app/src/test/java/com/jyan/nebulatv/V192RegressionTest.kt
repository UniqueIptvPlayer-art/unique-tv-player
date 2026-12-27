package com.jyan.nebulatv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.9.2 sobre el código real: Cine solo muestra lo habilitado, el mando recorre las barras
 * laterales con selección propia y el scroll del listado sobrevive a la ficha y al reproductor.
 */
class V192RegressionTest {

    private val root: File by lazy {
        val candidates = listOf(
            File("src/main/java/com/jyan/nebulatv"),
            File("app/src/main/java/com/jyan/nebulatv"),
        )
        candidates.firstOrNull { it.isDirectory }
            ?: error("No se encuentra el código fuente desde ${File(".").absolutePath}")
    }

    private fun read(relative: String): String = File(root, relative).readText()

    @Test
    fun `lo oculto y lo bloqueado se aplica por lista en todas las consultas de catalogo`() {
        val repo = read("data/AppRepository.kt")
        assertTrue(repo.contains("private fun blockedVodFor("))
        assertTrue(repo.contains("private fun vodVisibility("))
        assertTrue(repo.contains("private suspend fun visibleVodRaw("))
        // Ya no se une el bloqueo de todas las listas ni se pasa «null = catálogo entero».
        assertFalse(repo.contains("private fun blockedVod("))
        assertFalse(repo.contains("vodCategoryVisible("))
        // Favoritos y vistos de Cine también respetan lo oculto (la resolución rápida lo aplica en el repositorio).
        assertTrue(repo.contains("suspend fun itemsByIds(ids: List<String>, hideBlocked: Boolean = false)"))
        assertTrue(repo.contains("val found = itemsByIds(ids, hideBlocked = true)"))
        assertTrue(read("ui/screens/CatalogScreen.kt").contains("resolveQuickVod(ids, series, profileId, special)"))
    }

    @Test
    fun `la columna de Cine solo muestra listas habilitadas con contenido visible`() {
        val catalog = read("ui/screens/CatalogScreen.kt")
        assertTrue(catalog.contains("val visibleListsState by produceState"))
        assertTrue(catalog.contains("visibleLists.forEach { list ->"))
        assertFalse(catalog.contains("activeLists"))
        // El listado no se pide hasta tener categorías y listas resueltas.
        assertTrue(catalog.contains("if (!categoriesReady || !listsReady) return@LaunchedEffect"))
    }

    @Test
    fun `el scroll del listado se conserva al abrir una ficha y al volver del reproductor`() {
        val catalog = read("ui/screens/CatalogScreen.kt")
        // Se recarga con lo que había cargado, no con una sola página.
        assertTrue(catalog.contains("val keep = listingSignature == loadedSignature"))
        assertTrue(catalog.contains("restoreCounts"))
        assertTrue(catalog.contains("nav.movieLoaded = counts"))
        // Favoritos/recientes ya no recargan el listado de categorías.
        assertFalse(catalog.contains("catalogVersion, special, favoriteList, recentList"))
        // La primera ejecución no manda el scroll a 0.
        assertTrue(catalog.contains("listingInitialized"))
    }

    @Test
    fun `el carril y la barra lateral llevan la seleccion del mando por indice`() {
        val root = read("ui/AppRoot.kt")
        assertTrue(root.contains("var railIndex by remember"))
        assertTrue(root.contains("var railFocused by mutableStateOf"))
        val catalog = read("ui/screens/CatalogScreen.kt")
        assertTrue(catalog.contains("var sideIndex by remember"))
        assertTrue(catalog.contains("private enum class SideKind"))
        assertTrue(catalog.contains("fun enterGrid()"))
        // Las filas de la barra no son elementos focusables propios (la selección es virtual).
        val rowStart = catalog.indexOf("private fun CategoryRow(")
        val rowEnd = catalog.indexOf("private fun CountryChip(")
        assertTrue(rowStart in 0 until rowEnd)
        assertFalse(catalog.substring(rowStart, rowEnd).contains("tvNeonHover"))
        assertTrue(read("ui/components/MiniPoster.kt").contains("onFocusChange"))
        assertTrue(read("ui/screens/LiveTvScreen.kt").contains("if (!nav.railFocused) focus.requestFocus()"))
    }
}
