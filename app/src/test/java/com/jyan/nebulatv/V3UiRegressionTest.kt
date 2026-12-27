package com.jyan.nebulatv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Regresiones de la V3 verificadas sobre el código real: pestañas principales
 * uniformes, doble clic inmersivo, sin banner permanente, paleta oscura y
 * pantalla Acerca de con autoría y aviso legal.
 */
class V3UiRegressionTest {

    private val root: File by lazy {
        val candidates = listOf(
            File("src/main/java/com/jyan/nebulatv"),
            File("app/src/main/java/com/jyan/nebulatv"),
        )
        candidates.firstOrNull { it.isDirectory }
            ?: error("No se encuentra el código fuente desde ${File(".").absolutePath}")
    }

    private fun read(relative: String): String = File(root, relative).readText()

    private fun appRail(): String {
        val appRoot = read("ui/AppRoot.kt")
        val start = appRoot.indexOf("private fun AppRail(")
        val end = appRoot.indexOf("private fun RailTab(")
        assertTrue("AppRail debe existir", start >= 0 && end > start)
        return appRoot.substring(start, end)
    }

    @Test
    fun `tres pestanas principales iguales y favoritos fuera del menu`() {
        val rail = appRail()
        listOf("TV EN VIVO", "PELÍCULAS", "SERIES").forEach { label ->
            assertTrue("Falta la pestaña $label", rail.contains(label))
        }
        // Las tres se dibujan con el mismo componente RailTab dentro del bucle.
        assertEquals(1, Regex("""RailTab\(""").findAll(rail).count())
        assertTrue(rail.contains("primary.forEach"))
        // V4: Favoritos deja de ser una pestaña suelta; vive dentro de TV/Películas/Series.
        assertFalse("Favoritos ya no va en el raíl", rail.contains("FAVORITOS"))
        val appRoot = read("ui/AppRoot.kt")
        assertFalse("Favoritos ya no va en el menú rápido", appRoot.contains("\"Favoritos\" to Screen.FAVORITES"))
    }

    @Test
    fun `doble clic activa inmersiva y atras la desactiva`() {
        val rail = appRail()
        assertTrue(rail.contains("enterImmersive"))
        val appRoot = read("ui/AppRoot.kt")
        assertTrue(appRoot.contains("BackTarget.EXIT_IMMERSIVE -> if (!nav.catalogBarVisible)"))
        assertTrue(appRoot.contains("immersiveSection == null"))
    }

    @Test
    fun `no queda banner inferior permanente de cacheStatus`() {
        val appRoot = read("ui/AppRoot.kt")
        assertFalse("El banner permanente debe haberse eliminado", appRoot.contains("if (cacheStatus.isNotBlank()"))
        val repo = read("data/AppRepository.kt")
        // El arranque desde Room ya no publica un estado informativo persistente.
        assertFalse(repo.contains("_cacheStatus.value = when {"))
        assertFalse(repo.contains("\"Lista guardada: \${counts.live}"))
    }

    @Test
    fun `paleta de ajustes oscura sin azul claro`() {
        val settings = read("ui/screens/SettingsScreen.kt")
        assertFalse("PanelBg claro eliminado", settings.contains("0xFF3D5A87"))
        assertFalse("Header claro eliminado", settings.contains("0xFF8CA3BA"))
        assertTrue(settings.contains("private val PanelBg = Color(0xFF151B23)"))
        assertTrue(settings.contains("private val Header = Color(0xFF202A36)"))
    }

    @Test
    fun `tres gestores de grupos independientes`() {
        val settings = read("ui/screens/SettingsScreen.kt")
        assertTrue(settings.contains("Gestionar grupos de TV"))
        assertTrue(settings.contains("Gestionar grupos de películas"))
        assertTrue(settings.contains("Gestionar grupos de series"))
        assertTrue(settings.contains("\"groups_live\""))
        assertTrue(settings.contains("\"groups_movie\""))
        assertTrue(settings.contains("\"groups_series\""))
        val models = read("data/model/Models.kt")
        assertTrue(models.contains("hiddenLiveGroups"))
        assertTrue(models.contains("hiddenMovieGroups"))
        assertTrue(models.contains("hiddenSeriesGroups"))
    }

    @Test
    fun `selector de alcance antes de descargar o actualizar`() {
        val dialog = read("ui/components/CatalogScopeDialog.kt")
        listOf("TODO", "SOLO TV", "SOLO PELÍCULAS", "SOLO SERIES").forEach {
            assertTrue("Falta la opción $it", dialog.contains(it))
        }
        assertTrue(read("ui/screens/SettingsScreen.kt").contains("CatalogScopeDialog("))
        assertTrue(read("ui/screens/LoginScreen.kt").contains("CatalogScopeDialog("))
    }

    @Test
    fun `pantalla Acerca de con autoria y aviso legal`() {
        val settings = read("ui/screens/SettingsScreen.kt")
        assertTrue(settings.contains("Creador Juan Francisco D."))
        assertTrue(settings.contains("no proporciona, vende, aloja ni distribuye"))
        assertTrue(settings.contains("derechos y autorizaciones"))
        assertTrue(settings.contains("Acerca de UNIQUE TV PLAYER"))
        val stringsFile = File(root, "../../../../res/values/strings.xml").canonicalFile
        assertTrue("strings.xml no encontrado en $stringsFile", stringsFile.exists())
        assertTrue(stringsFile.readText().contains("<string name=\"app_name\">Unique TV Player</string>"))
    }

    @Test
    fun `reproduccion elige la fuente por evidencia y no por conjetura`() {
        val player = read("player/NebulaPlayerManager.kt")
        assertTrue(player.contains("kindForUrl("))
        assertTrue(player.contains("StreamProbe.probe("))
        assertTrue(player.contains("StreamKind.HLS -> HlsMediaSource"))
        assertTrue(player.contains("StreamKind.DASH -> DashMediaSource"))
        assertTrue(player.contains("MAX_RETRIES"))
        assertTrue(player.contains("if (failure.permanent)"))
        assertTrue(player.contains("playToken++"))
        // El diagnóstico visible existe y no expone la URL completa.
        assertTrue(player.contains("urlRedacted = StreamProbe.redactUrl"))
        val screen = read("ui/screens/PlayerScreen.kt")
        assertTrue(screen.contains("Reproductor externo"))
        assertTrue(screen.contains("diagnostics.urlRedacted"))
    }

    @Test
    fun `resumen de v3 en la guia de tv conserva el canal`() {
        val live = read("ui/screens/LiveTvScreen.kt")
        assertTrue(live.contains("nav.selectedChannelId"))
        assertTrue(live.contains("liveChannelIndex("))
        assertTrue(live.contains("restored"))
        assertTrue(read("ui/AppRoot.kt").contains("var liveGroupIndex"))
    }
}
