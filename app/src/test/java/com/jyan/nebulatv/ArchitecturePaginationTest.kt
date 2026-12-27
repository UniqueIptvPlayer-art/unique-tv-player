package com.jyan.nebulatv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guardia de arquitectura: evita que una refactorización futura vuelva a
 * cargar el catálogo completo en memoria o a saltarse las consultas paginadas.
 */
class ArchitecturePaginationTest {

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
    fun `el DAO pagina el catalogo y no expone all de elementos`() {
        val dao = read("data/db/CatalogDao.kt")
        assertTrue("pageLive debe usar LIMIT/OFFSET", dao.contains("pageLive"))
        assertTrue("pageVod debe usar LIMIT/OFFSET", dao.contains("pageVod"))
        assertTrue(dao.contains("LIMIT :limit OFFSET :offset"))
        assertFalse(
            "catalog_items no puede tener un all() sin límite",
            Regex("""suspend fun all\s*\(\s*\)\s*:\s*List<CatalogEntity>""").containsMatchIn(dao),
        )
        // EpgDao sí puede usar all(): su volumen lo controla la ventana temporal.
        assertTrue(dao.contains("suspend fun all(): List<EpgEntity>"))
    }

    @Test
    fun `las pantallas y el repositorio no usan listas completas`() {
        val files = listOf(
            "data/AppRepository.kt",
            "ui/screens/HomeScreen.kt",
            "ui/screens/CatalogScreen.kt",
            "ui/screens/LiveTvScreen.kt",
            "ui/screens/SearchScreen.kt",
            "ui/screens/FavoritesScreen.kt",
            "ui/screens/EpgScreen.kt",
            "ui/screens/MultiViewScreen.kt",
            "ui/screens/PlayerScreen.kt",
            "ui/screens/SettingsScreen.kt",
            "ui/screens/BlockEditor.kt",
        )
        val forbidden = listOf("allChannels(", "allMovies(", "allSeries(", "catalogIndex")
        files.forEach { relative ->
            val text = read(relative)
            forbidden.forEach { api ->
                assertFalse("$relative todavía usa $api", text.contains(api))
            }
        }
    }

    @Test
    fun `la interfaz usa las APIs paginadas reales`() {
        assertTrue(read("data/AppRepository.kt").contains("suspend fun liveChannels("))
        assertTrue(read("data/AppRepository.kt").contains("suspend fun vodPage("))
        assertTrue(read("data/AppRepository.kt").contains("suspend fun searchChannels("))
        assertTrue(read("data/AppRepository.kt").contains("suspend fun itemsByIds("))

        assertTrue(read("ui/screens/LiveTvScreen.kt").contains("liveChannels("))
        assertTrue(read("ui/screens/CatalogScreen.kt").contains("vodPage("))
        assertTrue(read("ui/screens/CatalogScreen.kt").contains("vodCountries("))
        assertTrue(read("ui/screens/SearchScreen.kt").contains("searchChannels("))
        assertTrue(read("ui/screens/FavoritesScreen.kt").contains("itemsByIds("))
        assertTrue(read("ui/screens/HomeScreen.kt").contains("previewChannels("))
        assertTrue(read("ui/screens/BlockEditor.kt").contains("packagesForPlaylist("))
    }

    @Test
    fun `el progreso que ve el usuario procede del motor real`() {
        val card = read("ui/components/CatalogProgressCard.kt")
        assertTrue(card.contains("container.catalog.progress"))
        assertTrue(card.contains("item.received"))
        assertTrue(card.contains("item.saved"))
        assertTrue(card.contains("item.batches"))
        assertTrue(card.contains("item.elapsedMs"))
        assertTrue(card.contains("item.bytesRead"))
        assertTrue(card.contains("item.validation"))
        assertTrue(card.contains("item.error"))
        assertTrue(card.contains("item.previousAvailable"))
        assertTrue(read("ui/AppRoot.kt").contains("CatalogProgressOverlay(container)"))
    }

    @Test
    fun `las generaciones de catalogo no tocan los favoritos del perfil`() {
        val engine = read("data/db/CatalogDbStore.kt") + read("data/db/CatalogGenerationStore.kt") +
            read("data/db/CatalogRowMapper.kt")
        assertFalse("El motor de catálogo no debe modificar favoritos", engine.contains("favorites"))
        val profile = read("data/model/Models.kt")
        assertTrue(profile.contains("favorites"))
    }

    @Test
    fun `el motor usa staging generacional y parsers progresivos`() {
        val service = read("data/CatalogService.kt")
        assertTrue(service.contains("beginGeneration("))
        assertTrue(service.contains(".complete("))
        assertTrue(service.contains(".fail("))
        assertTrue(service.contains(".cancel("))
        assertTrue(service.contains("onItem = { type, item -> accept(type, item) }"))

        assertTrue(read("data/XtreamApi.kt").contains("suspend fun streamCatalog("))
        assertTrue(read("data/XtreamApi.kt").contains("decodeToSequence<JsonObject>"))
        assertTrue(read("data/M3uParser.kt").contains("suspend fun streamReader("))
        assertTrue(read("data/M3uParser.kt").contains("useLines"))
    }
}
