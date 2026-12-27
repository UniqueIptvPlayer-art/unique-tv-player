package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.AccountType
import com.jyan.nebulatv.data.model.Playlist
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprueba que una lista M3U se guarde, se recupere y se interprete bien:
 * la playlist se serializa igual que en el almacén JSON de la app y el
 * contenido M3U se reparte en canales, películas y series.
 */
class M3uSaveLoadTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `una playlist M3U se guarda y se recupera con sus datos`() {
        val playlist = Playlist(
            id = "pl1",
            name = "Mi lista",
            type = AccountType.M3U_URL,
            m3uUrl = "http://proveedor.example:8080/get.php?username=a&password=b&type=m3u_plus",
            epgUrl = "http://proveedor.example/guia.xml",
        )
        val saved = json.encodeToString(Playlist.serializer(), playlist)
        val loaded = json.decodeFromString(Playlist.serializer(), saved)
        assertEquals(AccountType.M3U_URL, loaded.type)
        assertEquals(playlist.m3uUrl, loaded.m3uUrl)
        assertEquals(playlist.epgUrl, loaded.epgUrl)
        assertTrue(loaded.enabled)
    }

    @Test
    fun `una M3U con canales peliculas y series se interpreta bien`() {
        val content = """
            #EXTM3U url-tvg="http://epg.example/guia.xml"
            #EXTINF:-1 tvg-id="c1" tvg-name="EPG 1" group-title="Noticias",Canal Uno
            http://example.test/live/1.ts
            #EXTINF:-1 tvg-id="m1" group-title="Cine",Película Uno
            http://example.test/movie/1.mp4
            #EXTINF:-1 tvg-id="s1" group-title="Series",Serie Uno
            http://example.test/series/1.mkv
        """.trimIndent()
        val result = M3uParser.parseReader(content.reader(), "pl1")
        assertEquals(1, result.channels.size)
        assertEquals(1, result.movies.size)
        assertEquals(1, result.series.size)
        assertEquals("http://epg.example/guia.xml", result.epgUrl)
        assertEquals("Canal Uno", result.channels.first().name)
    }

    @Test
    fun `las credenciales incrustadas en la URL pasan a la cabecera Authorization`() {
        val request = M3uParser.requestFor("http://usuario:clave@proveedor.example:8080/lista.m3u", "UA")
        assertEquals("proveedor.example", request.url.host)
        assertEquals("http://proveedor.example:8080/lista.m3u", request.url.toString())
        assertEquals(okhttp3.Credentials.basic("usuario", "clave"), request.header("Authorization"))
        assertEquals("UA", request.header("User-Agent"))
    }

    @Test
    fun `una URL normal no lleva Authorization`() {
        val request = M3uParser.requestFor("http://proveedor.example/lista.m3u", "UA")
        assertEquals(null, request.header("Authorization"))
        assertEquals("http://proveedor.example/lista.m3u", request.url.toString())
    }
}
