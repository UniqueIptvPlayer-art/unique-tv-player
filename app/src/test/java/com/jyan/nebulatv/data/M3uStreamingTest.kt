package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.VodItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.io.Reader

class M3uStreamingTest {

    private fun m3u(count: Int, playlist: String = "pl"): String = buildString {
        appendLine("#EXTM3U url-tvg=\"http://epg.example/guia.xml\"")
        repeat(count) { i ->
            appendLine("""#EXTINF:-1 tvg-id="id$i" tvg-name="EPG $i" tvg-logo="http://logo/$i.png" group-title="Deportes",Canal $i""")
            appendLine("http://example.test/live/$i.ts")
        }
    }

    /** Reader que expone cuántos caracteres se han consumido realmente. */
    private class TrackingReader(private val text: String) : Reader() {
        var consumed = 0
            private set

        override fun read(cbuf: CharArray, off: Int, len: Int): Int {
            if (consumed >= text.length) return -1
            val n = minOf(len, text.length - consumed)
            text.toCharArray(cbuf, off, consumed, consumed + n)
            consumed += n
            return n
        }

        override fun close() = Unit
    }

    @Test
    fun `lista grande se emite mientras se lee, sin acumular`() = runBlocking {
        val content = m3u(5_000)
        val reader = TrackingReader(content)
        var emitted = 0
        var consumedAtFirstItem = -1
        var first: Channel? = null
        var last: Channel? = null

        val total = M3uParser.streamReader(reader, "pl", onItem = { type, item ->
            assertEquals("live", type)
            val channel = item as Channel
            if (emitted == 0) {
                consumedAtFirstItem = reader.consumed
                first = channel
            }
            last = channel
            emitted++
        })

        assertEquals(5_000, total)
        assertEquals(5_000, emitted)
        assertTrue("El primer elemento debe llegar antes de leer todo", consumedAtFirstItem < content.length / 2)
        assertEquals("Canal 0", first?.name)
        assertEquals("id4999", last?.epgId)
        assertEquals("http://logo/4999.png", last?.logo)
    }

    @Test
    fun `metadatos completos se conservan`() = runBlocking {
        val content = """
            #EXTM3U url-tvg="http://epg.example/guia.xml,http://otra/x.xml"
            #EXTINF:-1 tvg-id="ES1" tvg-name="La 1" tvg-logo="http://logo/1.png" group-title="España" catchup="default",
            #KODIPROP:http-user-agent=NebulaTest/1.0
            #EXTVLCOPT:http-referrer=http://referer.test
            http://example.test/live/1.ts
        """.trimIndent()
        var epg = ""
        var channel: Channel? = null

        M3uParser.streamReader(
            content.reader(),
            "pl",
            onItem = { _, item -> channel = item as Channel },
            onEpgUrl = { epg = it },
        )

        assertEquals("http://epg.example/guia.xml", epg)
        val c = channel!!
        assertEquals("La 1", c.name)
        assertEquals("ES1", c.epgId)
        assertEquals("La 1", c.epgName)
        assertEquals("http://logo/1.png", c.logo)
        assertEquals("España", c.group)
        assertEquals("http://example.test/live/1.ts", c.streamUrl)
        assertEquals("NebulaTest/1.0", c.userAgent)
        assertEquals("http://referer.test", c.headers["referrer"])
        assertTrue(c.catchup)
    }

    @Test
    fun `metadatos incompletos no impiden emitir`() = runBlocking {
        val content = """
            #EXTINF:-1,
            http://example.test/video/sin-nombre.mp4
        """.trimIndent()
        var channel: Channel? = null
        M3uParser.streamReader(content.reader(), "pl", onItem = { _, item -> channel = item as Channel })

        assertEquals("sin-nombre.mp4", channel?.name)
        assertEquals("General", channel?.group)
        assertEquals("", channel?.logo)
        assertEquals("http://example.test/video/sin-nombre.mp4", channel?.streamUrl)
    }

    @Test
    fun `una linea mala no descarta el resto`() = runBlocking {
        val content = """
            #EXTM3U
            #EXTINF:-1,Bueno 1
            http://example.test/1.ts
            #EXTINF:-1,Roto
            esto-no-es-una-url
            #EXTINF:-1,Bueno 2
            http://example.test/2.ts
            #EXTINF:-1,Bueno 3
            rtmp://example.test/3
        """.trimIndent()
        val names = mutableListOf<String>()
        val total = M3uParser.streamReader(content.reader(), "pl", onItem = { _, item ->
            names += (item as Channel).name
        })

        assertEquals(3, total)
        assertEquals(listOf("Bueno 1", "Bueno 2", "Bueno 3"), names)
    }

    @Test
    fun `clasificacion de peliculas y series por grupo y ruta`() = runBlocking {
        val content = """
            #EXTINF:-1 group-title="Películas",Una peli
            http://example.test/movie/1.mp4
            #EXTINF:-1 group-title="Series",Una serie
            http://example.test/video/2.mp4
            #EXTINF:-1 group-title="General",Serie por ruta
            http://example.test/series/3
            #EXTINF:-1 group-title="Cine",Otra peli
            http://example.test/video/4.mp4
        """.trimIndent()
        val byType = mutableMapOf<String, MutableList<Any>>()
        M3uParser.streamReader(content.reader(), "pl", onItem = { type, item ->
            byType.getOrPut(type) { mutableListOf() } += item
        })

        assertEquals(2, byType["movie"]?.size)
        assertEquals(2, byType["series"]?.size)
        assertTrue((byType["movie"]!![0] as VodItem).id.startsWith("m3uvod-"))
        assertTrue((byType["series"]!![0] as VodItem).id.startsWith("m3user-"))
        assertTrue((byType["series"]!![0] as VodItem).isSeries)
    }

    private class FailingReader(
        private val text: String,
        private val failAfter: Int,
    ) : Reader() {
        private var consumed = 0

        override fun read(cbuf: CharArray, off: Int, len: Int): Int {
            if (consumed >= failAfter) throw IOException("Conexión perdida (simulada)")
            val n = minOf(len, text.length - consumed, failAfter - consumed)
            if (n <= 0) throw IOException("Conexión perdida (simulada)")
            text.toCharArray(cbuf, off, consumed, consumed + n)
            consumed += n
            return n
        }

        override fun close() = Unit
    }

    @Test
    fun `un fallo de red a mitad de lista no finge exito`() = runBlocking {
        val content = m3u(1_000)
        val reader = FailingReader(content, content.length / 3)
        var emitted = 0
        val error = try {
            M3uParser.streamReader(reader, "pl", onItem = { _, _ -> emitted++ })
            null
        } catch (e: Exception) {
            e
        }
        assertTrue(error is IOException)
        assertTrue("Debe conservar los elementos ya emitidos", emitted > 0)
        assertTrue("No debe llegar al final", emitted < 1_000)
    }

    @Test
    fun `lista vacia informa error en vez de fingir exito`() = runBlocking {
        val error = try {
            M3uParser.streamReader("#EXTM3U\n".reader(), "pl", onItem = { _, _ -> })
            null
        } catch (e: Exception) {
            e
        }
        assertTrue(error is EmptyListException)
    }

    @Test
    fun `cancelar detiene la emision en el elemento actual`() = runBlocking {
        val content = m3u(2_000)
        var emitted = 0
        val job = launch(Dispatchers.Default) {
            M3uParser.streamReader(content.reader(), "pl", onItem = { _, _ ->
                emitted++
                if (emitted == 10) currentCoroutineContext().cancel()
            })
        }
        withTimeout(10_000) { job.join() }

        assertTrue(job.isCancelled)
        assertEquals(10, emitted)
        assertFalse(emitted >= 2_000)
    }
}
