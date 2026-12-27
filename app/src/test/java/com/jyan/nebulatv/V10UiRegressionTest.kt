package com.jyan.nebulatv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Auditoría de la reproducción interna sobre el código real: superficie directa
 * (SurfaceView) en pantalla completa, sin configuración de imagen, arranque sin
 * «Cargando» eterno y entrega con el nombre Unique TV Player.
 */
class V10UiRegressionTest {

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
    fun `pantalla completa usa SurfaceView directa`() {
        val layout = File(root, "../../../../res/layout/view_shared_video_surface.xml").canonicalFile
        assertTrue("Falta el layout SurfaceView en $layout", layout.exists())
        assertTrue(layout.readText().contains("surface_type=\"surface_view\""))
        val shared = read("ui/components/SharedVideo.kt")
        // 1.10.1: UNA sola superficie directa para vista previa, miniatura y pantalla completa.
        // Intercambiar TextureView/SurfaceView al cambiar de modo destruía la vista (destello).
        assertTrue(shared.contains("val useTexture = false"))
        assertFalse("No se puede recrear la vista al cambiar de modo", shared.contains("key(useTexture)"))
        assertTrue(shared.contains("view_shared_video_surface"))
        // Una vista desechada no puede desenganchar la superficie de la nueva.
        assertTrue(shared.contains("onRelease = { v -> v.player = null }"))
        // Se reengancha la superficie si se perdió, sin tocar el audio.
        assertFalse(shared.contains("if (!surfaceReady)"))
    }

    @Test
    fun `sin configuracion de imagen en el reproductor interno`() {
        val player = read("ui/screens/PlayerScreen.kt")
        assertFalse(player.contains("Ajustes de imagen"))
        assertFalse(player.contains("ImageDialog("))
        assertFalse(player.contains("imageBrightness"))
        val shared = read("ui/components/SharedVideo.kt")
        assertFalse(shared.contains("imageColorMatrix"))
        assertFalse(shared.contains("LAYER_TYPE_HARDWARE"))
    }

    @Test
    fun `arranque sin Cargando eterno con recuperacion`() {
        val manager = read("player/NebulaPlayerManager.kt")
        // 1.10.1: una sola escalera de respaldo por falta de datos, en escalones de 12 s.
        assertFalse(manager.contains("bufferingSeconds"))
        assertTrue(manager.contains("stalled >= NO_DATA_STEP_SECONDS"))
        assertTrue(manager.contains("NO_DATA_STEP_SECONDS = 12"))
        // «Audio sin imagen» (READY sin primer fotograma) sigue reenganchando la superficie.
        assertTrue(manager.contains("_videoStalled.value = _videoStalled.value + 1"))
        // La sonda usa el mismo agente que el reproductor (VLC).
        assertTrue(read("player/StreamDiagnostics.kt").contains("VLC/3.0.20 LibVLC/3.0.20"))
    }

    @Test
    fun `exportar e importar lista abren el selector del dispositivo`() {
        val login = read("ui/screens/LoginScreen.kt")
        assertTrue(login.contains("Exportar lista"))
        assertTrue(login.contains("Importar lista"))
        assertTrue(login.contains("CreateDocument"))
        assertTrue(login.contains("OpenDocument"))
    }

    @Test
    fun `nombre de la app Unique TV Player`() {
        val stringsFile = File(root, "../../../../res/values/strings.xml").canonicalFile
        assertTrue("strings.xml no encontrado en $stringsFile", stringsFile.exists())
        assertTrue(stringsFile.readText().contains("<string name=\"app_name\">Unique TV Player</string>"))
    }

    @Test
    fun `autoactualizacion por intervalo sin interferir con la reproduccion`() {
        val worker = read("service/CatalogWorker.kt")
        assertTrue(worker.contains("refreshAll(auto = true)"))
        assertTrue(worker.contains("status.value.playing"))
        assertTrue(worker.contains("container.catalog.isBusy()"))
        assertTrue(read("IptvApp.kt").contains("CatalogWorker.schedule(this)"))
    }

    @Test
    fun `navegacion y busqueda del catalogo con foco real`() {
        val catalog = read("ui/screens/CatalogScreen.kt")
        // Buscador: toque/ratón además del D-pad, y foco recuperado al cerrar el teclado.
        assertTrue(catalog.contains("detectTapGestures"))
        assertTrue(catalog.contains("focusRequester.requestFocus()"))
        assertTrue(catalog.contains("LaunchedEffect(keyboard.target)"))
        // Resalte de la cartulina enfocada (componente compartido con la búsqueda).
        assertTrue(read("ui/components/MiniPoster.kt").contains("animateFloatAsState(if (focused) 1.04f else 1f"))
        // El vaciado de la cuadrícula ya no pierde el scroll al volver de la ficha.
        assertFalse(catalog.contains("loading = true\n        items = emptyList()"))
        val detail = read("ui/components/VodDetailDialog.kt")
        assertTrue(detail.contains("focusRequester(rootFocus)"))
        // El fondo cierra con pointerInput (no focusable), no con clickable.
        assertTrue(detail.contains("detectTapGestures { onClose() }"))
    }

    @Test
    fun `acordeon de grupos y pegado fuera de xtream`() {
        assertTrue(read("ui/screens/SettingsScreen.kt").contains("expandedListKey"))
        val login = read("ui/screens/LoginScreen.kt")
        // Los campos M3U URL, M3U USB, portal, MAC y token aceptan pegar/arrastrar.
        assertTrue(login.split("credentialInput(CredentialField.SERVER)").size >= 4)
        assertTrue(login.contains("credentialInput(CredentialField.USER)"))
        assertTrue(login.contains("credentialInput(CredentialField.PASSWORD)"))
    }

    @Test
    fun `puntuaciones solo desde metadatos reales y validados`() {
        val rating = read("util/Rating.kt")
        assertTrue(rating.contains("fun cleanRating("))
        assertTrue(rating.contains("value > 10f"))
        val metadata = read("data/VodMetadataService.kt")
        assertTrue(metadata.contains("bestRating(item.rating, d.rating)"))
        assertTrue(metadata.contains("bestRating(item.rating, rating)"))
        assertTrue(metadata.contains("bestRating(item.rating, body.str(\"imdbRating\"))"))
    }
}
