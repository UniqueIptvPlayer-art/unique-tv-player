package com.jyan.nebulatv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.10.1 — fija sobre el código real las tres correcciones pedidas: lista visible al abrir,
 * sin destellos de imagen y canal que no se queda en «Cargando» (una sola conexión con el
 * proveedor y extractores TS/HLS tolerantes). Estas pruebas NO sustituyen a la prueba en el
 * dispositivo: solo impiden que alguien deshaga estas decisiones sin darse cuenta.
 */
class V1101PlaybackRegressionTest {

    private val root: File by lazy {
        listOf(File("src/main/java/com/jyan/nebulatv"), File("app/src/main/java/com/jyan/nebulatv"))
            .firstOrNull { it.isDirectory } ?: error("No se encuentra el código fuente")
    }

    private fun read(relative: String): String = File(root, relative).readText()

    @Test
    fun `una sola superficie de video al cambiar entre vista previa y pantalla completa`() {
        val shared = read("ui/components/SharedVideo.kt")
        assertFalse(shared.contains("key(useTexture)"))
        assertTrue(shared.contains("val useTexture = false"))
        assertFalse(shared.contains("View.GONE"))
        assertTrue(shared.contains("onRelease = { v -> v.player = null }"))
    }

    @Test
    fun `no se abren conexiones extra con el proveedor antes de reproducir`() {
        val manager = read("player/NebulaPlayerManager.kt")
        // preload ya no hace red.
        assertTrue(manager.contains("fun preload(urls: List<String>) = Unit"))
        assertFalse(manager.contains("preloadClient.newCall"))
        // play() ya no lanza la sonda previa: prepara directamente.
        val play = manager.substringAfter("fun play(item: PlayItem) {").substringBefore("private fun prepareWithProbe")
        assertFalse("play() no debe sondear antes de reproducir", play.contains("prepareWithProbe("))
        assertTrue(play.contains("prepare(item)"))
        // La pantalla en vivo no pide precarga.
        assertFalse(read("ui/screens/LiveTvScreen.kt").contains("container.player.preload("))
    }

    @Test
    fun `extractores TS y HLS toleran flujos IPTV reales`() {
        val manager = read("player/NebulaPlayerManager.kt")
        assertTrue(manager.contains("FLAG_ALLOW_NON_IDR_KEYFRAMES"))
        assertTrue(manager.contains("FLAG_DETECT_ACCESS_UNITS"))
        assertTrue(manager.contains(".setTsExtractorFlags(IPTV_TS_FLAGS)"))
        assertTrue(manager.contains("DefaultHlsExtractorFactory(IPTV_TS_FLAGS, true)"))
        // La fuente HLS sigue elegida por evidencia (pruebas anteriores).
        assertTrue(manager.contains("StreamKind.HLS -> HlsMediaSource"))
    }

    @Test
    fun `el tope de calidad no reinicia el decodificador si no hace falta`() {
        val manager = read("player/NebulaPlayerManager.kt")
        val cap = manager.substringAfter("private fun capVideoHeight()").substringBefore("fun applyNetworkCap")
        assertTrue(cap.contains("if (!anyAbove) return"))
    }

    @Test
    fun `el buffer de rebuffering nunca supera el minimo`() {
        val manager = read("player/NebulaPlayerManager.kt")
        assertTrue(manager.contains("val rebuffer = 3_000.coerceAtMost(minBuffer)"))
    }

    @Test
    fun `la lista guardada se abre al instante y en paralelo con la interfaz`() {
        val app = read("IptvApp.kt")
        assertTrue(app.contains("container.repository.loadAll()"))
        assertTrue(app.contains("Dispatchers.IO"))
        // La foto de lo último visto sigue pintándose en el primer fotograma.
        assertTrue(read("ui/screens/LiveTvScreen.kt").contains("container.snapshots.live"))
        assertTrue(read("ui/screens/CatalogScreen.kt").contains("container.snapshots.series"))
    }

    @Test
    fun `version 1_10_8 y mismo paquete para actualizar encima`() {
        val gradle = File(root, "../../../../../../build.gradle.kts").canonicalFile
        val text = if (gradle.exists()) gradle.readText() else File("build.gradle.kts").readText()
        assertTrue(text.contains("applicationId = \"com.jyan.nebulatv\""))
        assertTrue(text.contains("versionCode = 35"))
        assertTrue(text.contains("versionName = \"1.10.18\""))
    }
}
