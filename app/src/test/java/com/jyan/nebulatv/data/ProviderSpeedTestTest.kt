package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.AccountType
import com.jyan.nebulatv.data.model.Playlist
import org.junit.Assert.assertEquals
import org.junit.Test

/** El sondeo usa el servidor real de la lista, sin credenciales ni rutas privadas. */
class ProviderSpeedTestTest {

    private fun playlist(type: AccountType, server: String = "", m3u: String = "", portal: String = "", local: String = "") =
        Playlist(
            id = "p1",
            name = "Lista",
            type = type,
            server = server,
            m3uUrl = m3u,
            portalUrl = portal,
            localPath = local,
        )

    @Test
    fun `xtream sondea player_api con y sin esquema`() {
        assertEquals(
            "http://proveedor.tv:8080/player_api.php",
            ProviderSpeedTest.probeUrl(playlist(AccountType.XTREAM, server = "proveedor.tv:8080")),
        )
        assertEquals(
            "https://proveedor.tv/player_api.php",
            ProviderSpeedTest.probeUrl(playlist(AccountType.XTREAM, server = "https://proveedor.tv/")),
        )
    }

    @Test
    fun `m3u sondea su url y stalker su portal`() {
        assertEquals(
            "http://lista.example/get.php?type=m3u_plus",
            ProviderSpeedTest.probeUrl(playlist(AccountType.M3U_URL, m3u = "http://lista.example/get.php?type=m3u_plus")),
        )
        assertEquals(
            "http://portal.example:8080/c",
            ProviderSpeedTest.probeUrl(playlist(AccountType.STALKER, portal = "http://portal.example:8080/c/")),
        )
    }

    @Test
    fun `un archivo local no tiene servidor que medir`() {
        assertEquals("", ProviderSpeedTest.probeUrl(playlist(AccountType.M3U_FILE, local = "content://lista.m3u")))
    }

    @Test
    fun `el resumen y el detalle no exponen credenciales`() {
        val result = ProviderSpeedResult(
            host = "proveedor.tv", port = 8080, scheme = "http", ip = "10.0.0.1",
            tcpMs = 12, responseMs = 240, downloadMbps = 85.3f, bytes = 1_024,
            httpCode = 200, serverHeader = "nginx",
        )
        assertEquals(true, result.ok)
        assertEquals("ping 12 ms · respuesta 240 ms · 85.3 Mbps · HTTP 200 · nginx", result.summary())
        val detail = result.detail()
        assertEquals(true, detail.contains("http://proveedor.tv:8080"))
        assertEquals(true, detail.contains("10.0.0.1"))
        assertEquals(false, detail.contains("usuario"))
        assertEquals(false, detail.contains("password"))
    }
}
