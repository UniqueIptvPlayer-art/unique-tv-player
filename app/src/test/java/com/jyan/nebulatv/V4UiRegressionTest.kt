package com.jyan.nebulatv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Regresiones de la V4 sobre el código real: favoritos e historial dentro de
 * cada sección, vista limpia de Películas, orden persistente, diálogos de
 * pistas operables con mando, reanudación honesta, pausa al navegar, una sola
 * superficie de vídeo y arrastrar credenciales.
 */
class V4UiRegressionTest {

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
    fun `favoritos y recientes viven dentro de cada seccion`() {
        val catalog = read("ui/screens/CatalogScreen.kt")
        assertTrue(catalog.contains("★ FAVORITOS"))
        assertTrue(catalog.contains("▶ VISTOS RECIENTEMENTE"))
        assertTrue(catalog.contains("SPECIAL_FAVORITES"))
        assertTrue(catalog.contains("SPECIAL_RECENT"))
        // Estrictamente separados por tipo: mismo filtro de película/serie.
        assertTrue(catalog.contains("filter { it.isSeries == series }"))

        val live = read("ui/screens/LiveTvScreen.kt")
        assertTrue(live.contains("★ FAVORITOS"))
        assertTrue(live.contains("▶ VISTOS RECIENTEMENTE"))
        assertTrue(live.contains("profile.recentChannels"))

        // Historial actualizado al arrancar la reproducción real y por tipo.
        assertTrue(read("ui/screens/PlayerScreen.kt").contains("recordPlayed(item.contentType"))
        assertTrue(read("ui/screens/Playback.kt").contains("historyKey = item.id"))
        val models = read("data/model/Models.kt")
        listOf("recentChannels", "recentMovies", "recentSeries").forEach {
            assertTrue("Falta $it en el perfil", models.contains(it))
        }
        assertTrue(read("data/RecentHistory.kt").contains("const val MAX = 3"))
    }

    @Test
    fun `favoritos de peliculas y series son cartulinas completas`() {
        val catalog = read("ui/screens/CatalogScreen.kt")
        assertTrue(catalog.contains("showDescription = special == SPECIAL_FAVORITES"))
        assertTrue(catalog.contains("item.description"))
    }

    @Test
    fun `peliculas es una vista limpia sin paises ni cabecera`() {
        val catalog = read("ui/screens/CatalogScreen.kt")
        // El filtro de país solo se dibuja en Series.
        val countries = catalog.indexOf("country == ALL_COUNTRIES) {")
        val guard = catalog.lastIndexOf("if (series) {", countries)
        assertTrue("El filtro de país debe quedar dentro de if (series)", guard in 0 until countries)
        // En Películas el país no se aplica a la consulta.
        assertTrue(catalog.contains("if (!series || country == ALL_COUNTRIES)"))
    }

    @Test
    fun `orden compacto persistente y paginado en SQL`() {
        val catalog = read("ui/screens/CatalogScreen.kt")
        listOf("Orden de lista", "Nombre", "Añadidos").forEach { assertTrue("Falta $it", catalog.contains(it)) }
        assertTrue(catalog.contains("container.repository.setVodSort(value)"))
        assertTrue(read("data/AppRepository.kt").contains("fun setVodSort("))
        assertTrue(read("data/AppRepository.kt").contains("fun vodSort()"))
        // El orden se aplica a todas las páginas, no solo a la primera.
        assertTrue(catalog.contains("PAGE_SIZE, sort, playlistFilter)"))
        assertTrue(read("data/db/CatalogDao.kt").contains("CatalogSortSql.ORDER_BY"))
        assertTrue(read("data/db/CatalogEntity.kt").contains("source_order"))
        assertTrue(read("data/db/CatalogEntity.kt").contains("added_at"))
        assertTrue(read("data/db/NebulaDatabase.kt").contains("version = 4"))
        assertTrue(read("data/db/NebulaDatabase.kt").contains("MIGRATION_3_4"))
    }

    @Test
    fun `dialogos de audio y subtitulos operables con mando`() {
        val screen = read("ui/screens/PlayerScreen.kt")
        assertTrue(screen.contains("TvListDialog(title,"))
        assertTrue(screen.contains("TvListDialog("))
        assertTrue(screen.contains("Desactivar subtítulos"))
        assertTrue(screen.contains("Añadir desde USB (SRT/VTT)"))
        assertTrue(read("player/TrackLabels.kt").contains("Idioma no identificado"))
        assertFalse(read("player/TrackLabels.kt").contains("Idioma desconocido"))
    }

    @Test
    fun `reanudar VOD espera la linea de tiempo y salta una sola vez`() {
        val player = read("player/NebulaPlayerManager.kt")
        assertTrue(player.contains("ResumeSeekCoordinator()"))
        assertTrue(player.contains("applyPendingResume(p)"))
        // Nunca se busca antes de prepare.
        assertFalse(player.contains("p.seekTo(pendingResumeMs)"))
        // Se conserva en reintentos y mirrors.
        assertTrue(player.contains("resume.onRetry()"))
        assertTrue(player.contains("resume.arm("))
        // El progreso parcial no pisa el válido.
        assertTrue(player.contains("resume.canSaveProgress()"))
        val coordinator = read("player/ResumeSeekCoordinator.kt")
        assertTrue(coordinator.contains("issued"))
        assertTrue(coordinator.contains("onPermanentFailure"))
    }

    @Test
    fun `entrar en ajustes pausa sin recrear el reproductor`() {
        val rootFile = read("ui/AppRoot.kt")
        assertTrue(rootFile.contains("UiPausePolicy.shouldPause(nav.screen)"))
        assertTrue(rootFile.contains("container.player.pauseForNavigation()"))
        val player = read("player/NebulaPlayerManager.kt")
        assertTrue(player.contains("fun pauseForNavigation()"))
        assertTrue(player.contains("_player.value.pause()"))
    }

    @Test
    fun `una sola superficie de video sin parpadeo`() {
        val shared = read("ui/components/SharedVideo.kt")
        assertFalse("Ocultar con GONE destruye la superficie", shared.contains("View.GONE"))
        assertTrue(shared.contains("IntOffset(-20_000, -20_000)"))
        assertTrue(read("ui/AppRoot.kt").contains("lastMiniRect"))
    }

    @Test
    fun `arrastrar credenciales llega al campo y se guarda`() {
        val login = read("ui/screens/LoginScreen.kt")
        assertTrue(login.contains("CredentialDropRouter.attach"))
        assertTrue(login.contains("CredentialDropRouter.register"))
        assertTrue(login.contains("CredentialDraft("))
        assertTrue(login.contains("onGloballyPositioned"))
        // Confirmación antes de pisar una conexión completa.
        assertTrue(login.contains("¿Reemplazar credenciales?"))
        // Ctrl+V sigue funcionando.
        assertTrue(login.contains("isCtrlPressed && event.key == Key.V"))
        val activity = read("MainActivity.kt")
        assertTrue(activity.contains("DropInterceptLayout"))
        assertTrue(activity.contains("override fun dispatchDragEvent"))
        assertTrue(activity.contains("CredentialDropRouter.handleDrop"))
        // La raíz intercepta el DROP antes que el campo de texto.
        val dispatch = activity.substringAfter("override fun dispatchDragEvent")
        assertTrue(dispatch.indexOf("CredentialDropRouter.handleDrop") < dispatch.indexOf("super.dispatchDragEvent"))
    }

    @Test
    fun `acerca de habla de dispositivos Android compatibles sin prometer todos`() {
        val settings = read("ui/screens/SettingsScreen.kt")
        assertTrue(settings.contains("dispositivos compatibles con Android"))
        assertTrue(settings.contains("Android TV"))
        assertTrue(settings.contains("TV boxes"))
        assertTrue(settings.contains("No se garantiza"))
        // Autoría y aviso legal se conservan.
        assertTrue(settings.contains("Creador Juan Francisco D."))
        assertTrue(settings.contains("no proporciona, vende, aloja ni distribuye"))
        assertTrue(settings.contains("derechos y autorizaciones"))
    }
}
