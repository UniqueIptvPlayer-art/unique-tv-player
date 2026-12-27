package com.jyan.nebulatv.player

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Sonda real contra un servidor HTTP local: identifica el tipo por contenido,
 * detecta cuerpos de error y conserva las cabeceras necesarias sin filtrarlas.
 */
class StreamProbeTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun serve(response: MockResponse) {
        server.enqueue(response)
    }

    private fun probe(path: String = "/stream"): StreamProbeResult =
        StreamProbe.probe(server.url(path).toString(), emptyMap())

    @Test
    fun `un manifest HLS se reconoce por su contenido`() {
        serve(MockResponse().setResponseCode(200).setBody("#EXTM3U\n#EXT-X-VERSION:3\n"))
        val result = probe()
        assertEquals(StreamKind.HLS, result.kind)
        assertEquals(200, result.httpCode)
    }

    @Test
    fun `un MPD DASH se reconoce por su contenido`() {
        serve(MockResponse().setResponseCode(200).setBody("<?xml version=\"1.0\"?><MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\"></MPD>"))
        assertEquals(StreamKind.DASH, probe().kind)
    }

    @Test
    fun `un flujo MPEG-TS se reconoce por sus paquetes`() {
        val ts = ByteArray(188 * 3)
        ts[0] = 0x47
        ts[188] = 0x47
        ts[376] = 0x47
        serve(MockResponse().setResponseCode(200).setBody(okio.Buffer().write(ts)))
        assertEquals(StreamKind.MPEG_TS, probe().kind)
    }

    @Test
    fun `un MP4 se reconoce por su cabecera ftyp`() {
        val bytes = ByteArray(32)
        "ftyp".toByteArray().copyInto(bytes, 4)
        serve(MockResponse().setResponseCode(200).setBody(okio.Buffer().write(bytes)))
        assertEquals(StreamKind.PROGRESSIVE, probe().kind)
    }

    @Test
    fun `el HTML de error no se confunde con video`() {
        serve(MockResponse().setResponseCode(200).setHeader("Content-Type", "text/html").setBody("<html><body>Error</body></html>"))
        val result = probe()
        assertEquals(StreamKind.ERROR_BODY, result.kind)
        assertFalse(result.usable)
    }

    @Test
    fun `el JSON de error no se confunde con video`() {
        serve(MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody("""{"error":"sin permisos"}"""))
        assertEquals(StreamKind.ERROR_BODY, probe().kind)
    }

    @Test
    fun `un 401 se marca como error http`() {
        serve(MockResponse().setResponseCode(401).setBody("denegado"))
        val result = probe()
        assertTrue(result.httpError)
        assertFalse(result.usable)
    }

    @Test
    fun `una respuesta vacia no es utilizable`() {
        serve(MockResponse().setResponseCode(200).setBody(""))
        val result = probe()
        assertFalse(result.usable)
    }

    @Test
    fun `una respuesta cortada aun conserva lo leido`() {
        val body = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=800000\n"
        serve(MockResponse().setResponseCode(200).setBody(body).setHeader("Content-Length", (body.length + 500).toString()))
        // El servidor local no puede mentir con Content-Length; se comprueba la lectura acotada.
        val result = probe()
        assertEquals(StreamKind.HLS, result.kind)
    }

    @Test
    fun `las cabeceras del canal llegan a la peticion`() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return if (request.getHeader("User-Agent") == "NebulaTest/1.0" && request.getHeader("Referer") == "http://referer") {
                    MockResponse().setResponseCode(200).setBody("#EXTM3U\n")
                } else {
                    MockResponse().setResponseCode(403)
                }
            }
        }
        val result = StreamProbe.probe(
            server.url("/x").toString(),
            mapOf("User-Agent" to "NebulaTest/1.0", "Referer" to "http://referer"),
        )
        assertEquals(StreamKind.HLS, result.kind)
        assertEquals(200, result.httpCode)
    }

    @Test
    fun `una url con token conserva la query solo en la peticion real`() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.requestUrl?.queryParameter("token") == "abc") {
                    MockResponse().setResponseCode(200).setBody("#EXTM3U\n")
                } else {
                    MockResponse().setResponseCode(401)
                }
        }
        val url = server.url("/live/1.m3u8?token=abc").toString()
        assertEquals(StreamKind.HLS, StreamProbe.probe(url, emptyMap()).kind)
        assertFalse(StreamProbe.redactUrl(url).contains("abc"))
    }
}
