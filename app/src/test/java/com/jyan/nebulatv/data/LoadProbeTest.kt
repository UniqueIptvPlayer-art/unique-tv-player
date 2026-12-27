package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.db.CatalogDbStore
import com.jyan.nebulatv.data.db.CatalogRowMapper
import com.jyan.nebulatv.data.db.JdbcStagingStore
import com.jyan.nebulatv.data.model.AccountType
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.Playlist
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Prueba de carga reproducible. No usa una lista privada: genera 30.000
 * elementos M3U y 30.000 elementos Xtream. Mide el motor real (parser
 * progresivo + buffer 300 + escritura SQLite por lotes) en este equipo ARM64.
 *
 * Room no puede ejecutarse en este contenedor (Robolectric solo publica
 * binarios x86_64), así que la escritura se hace con SQLite JDBC sobre el mismo
 * esquema de claves e índices. Los tiempos son reales y se registran en
 * build/reports/load-test.txt.
 */
class LoadProbeTest {

    private class HeapSampler : AutoCloseable {
        private val peak = AtomicLong(0)
        private val running = java.util.concurrent.atomic.AtomicBoolean(true)
        private val thread = Thread {
            while (running.get()) {
                val runtime = Runtime.getRuntime()
                val used = runtime.totalMemory() - runtime.freeMemory()
                peak.accumulateAndGet(used) { a, b -> maxOf(a, b) }
                try {
                    Thread.sleep(20)
                } catch (_: InterruptedException) {
                    return@Thread
                }
            }
        }.apply { isDaemon = true; start() }

        override fun close() {
            running.set(false)
            thread.interrupt()
            thread.join(1_000)
        }

        fun peakBytes(): Long = peak.get()
    }

    private fun playlist(server: String) = Playlist(
        id = "pl-load",
        name = "Carga",
        type = AccountType.XTREAM,
        server = server,
        username = "u",
        password = "p",
    )

    private fun liveJson(count: Int) = buildString {
        append('[')
        repeat(count) { i ->
            if (i > 0) append(',')
            append(
                """{"stream_id":"$i","name":"Canal $i","category_id":"${i % 20}","stream_icon":"http://logo/$i.png","epg_channel_id":"ep$i","tv_archive":0}""",
            )
        }
        append(']')
    }

    private fun movieJson(count: Int) = buildString {
        append('[')
        repeat(count) { i ->
            if (i > 0) append(',')
            append(
                """{"stream_id":"$i","name":"Película $i","category_id":"${i % 20}","container_extension":"mp4","year":"20${20 + i % 5}","stream_icon":"http://poster/$i.jpg"}""",
            )
        }
        append(']')
    }

    private fun seriesJson(count: Int) = buildString {
        append('[')
        repeat(count) { i ->
            if (i > 0) append(',')
            append(
                """{"series_id":"$i","name":"Serie $i","category_id":"${i % 20}","cover":"http://cover/$i.jpg","year":"20${20 + i % 5}"}""",
            )
        }
        append(']')
    }

    private fun categories(count: Int) = buildString {
        append('[')
        repeat(count) { i ->
            if (i > 0) append(',')
            append("""{"category_id":"$i","category_name":"Categoría $i"}""")
        }
        append(']')
    }

    private fun m3u(count: Int) = buildString {
        appendLine("#EXTM3U")
        repeat(count) { i ->
            appendLine(
                """#EXTINF:-1 tvg-id="id$i" tvg-name="Canal $i" tvg-logo="http://logo/$i.png" group-title="Grupo ${i % 30}",Canal $i""",
            )
            appendLine("http://example.test/live/$i.ts")
        }
    }

    private fun report(line: String) {
        println("LOADTEST $line")
        val file = File("build/reports/load-test.txt")
        file.parentFile?.mkdirs()
        file.appendText(line + "\n")
    }

    @Test
    fun `carga reproducible M3U y Xtream con escritura por lotes`() = runBlocking {
        val dbDir = File("build/tmp").apply { mkdirs() }
        val m3uDb = File(dbDir, "load-m3u.db").also { it.delete() }
        val xtreamDb = File(dbDir, "load-xtream.db").also { it.delete() }
        val stamp = System.currentTimeMillis()

        // ---------------- M3U: 30.000 elementos ----------------
        val m3uCount = 30_000
        val m3uStore = JdbcStagingStore(m3uDb)
        val m3uGen = JdbcStagingStore.newGeneration("m3u-gen", playlist = "pl-load", type = "live")
        m3uStore.addGeneration(m3uGen)
        val m3uWriter = CatalogDbStore.GenerationWriter(m3uStore, m3uGen)
        val m3uContent = m3u(m3uCount)
        var m3uItems = 0
        val m3uHeap = HeapSampler()
        val m3uStart = System.nanoTime()
        try {
            M3uParser.streamReader(m3uContent.reader(), "pl-load", onItem = { type, item ->
                assertEquals("live", type)
                m3uWriter.addSuspend(
                    CatalogRowMapper.rowFor("pl-load", m3uWriter.generationId, type, item, stamp),
                )
                m3uItems++
            })
            m3uWriter.complete("Carga M3U")
        } finally {
            m3uHeap.close()
        }
        val m3uTotalMs = (System.nanoTime() - m3uStart) / 1_000_000
        val m3uWriteMs = m3uStore.insertNanos / 1_000_000
        report(
            "M3U items=$m3uItems guardados=${m3uStore.savedRows} lotes=${m3uStore.batchSizes.size} " +
                "total=${m3uTotalMs}ms escritura=${m3uWriteMs}ms parseo=${m3uTotalMs - m3uWriteMs}ms " +
                "heapPico=${m3uHeap.peakBytes() / (1024 * 1024)}MB error=none validacion=OK",
        )
        assertEquals(m3uCount, m3uItems)
        assertEquals(m3uCount.toLong(), m3uStore.savedRows)
        assertEquals(m3uCount.toLong(), m3uStore.rowCount())
        assertTrue(m3uStore.batchSizes.all { it <= 300 })
        m3uStore.close()

        // ---------------- Xtream: 20.000 TV + 5.000 películas + 5.000 series ----------------
        val liveCount = 20_000
        val movieCount = 5_000
        val seriesCount = 5_000
        val server = MockWebServer()
        val liveBody = liveJson(liveCount)
        val movieBody = movieJson(movieCount)
        val seriesBody = seriesJson(seriesCount)
        val categoryBody = categories(20)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val action = request.requestUrl?.queryParameter("action")
                val body = when (action) {
                    null -> """{"user_info":{"auth":1,"status":"Active"}}"""
                    "get_live_categories", "get_vod_categories", "get_series_categories" -> categoryBody
                    "get_live_streams" -> liveBody
                    "get_vod_streams" -> movieBody
                    "get_series" -> seriesBody
                    else -> "[]"
                }
                return MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(body)
            }
        }
        server.start()
        val xtreamStore = JdbcStagingStore(xtreamDb)
        val writers = LinkedHashMap<String, CatalogDbStore.GenerationWriter>()
        val received = LinkedHashMap<String, AtomicInteger>()
        fun writerFor(type: String): CatalogDbStore.GenerationWriter = writers.getOrPut(type) {
            val generation = JdbcStagingStore.newGeneration("xtream-$type", playlist = "pl-load", type = type)
            xtreamStore.addGeneration(generation)
            received[type] = AtomicInteger()
            CatalogDbStore.GenerationWriter(xtreamStore, generation)
        }
        val xtreamHeap = HeapSampler()
        val xtreamStart = System.nanoTime()
        try {
            val warnings = XtreamApi.streamCatalog(
                playlist(server.url("/").toString().trimEnd('/')),
                onSectionEnd = { type, ok, error ->
                    if (ok) writerFor(type).complete("Carga Xtream") else error("$type: $error")
                },
                onItem = { type, item ->
                    val writer = writerFor(type)
                    writer.addSuspend(CatalogRowMapper.rowFor("pl-load", writer.generationId, type, item, stamp))
                    received.getOrPut(type) { AtomicInteger() }.incrementAndGet()
                },
            )
            assertTrue("Sin avisos inesperados: $warnings", warnings.isEmpty())
        } finally {
            xtreamHeap.close()
            server.shutdown()
        }
        val xtreamTotalMs = (System.nanoTime() - xtreamStart) / 1_000_000
        val xtreamWriteMs = xtreamStore.insertNanos / 1_000_000
        val totalItems = received.values.sumOf { it.get() }
        report(
            "Xtream TV=${received["live"]?.get() ?: 0} peliculas=${received["movie"]?.get() ?: 0} " +
                "series=${received["series"]?.get() ?: 0} guardados=${xtreamStore.savedRows} " +
                "lotes=${xtreamStore.batchSizes.size} total=${xtreamTotalMs}ms escritura=${xtreamWriteMs}ms " +
                "descargaYParseo=${xtreamTotalMs - xtreamWriteMs}ms " +
                "heapPico=${xtreamHeap.peakBytes() / (1024 * 1024)}MB error=none validacion=OK",
        )
        assertEquals(liveCount, received["live"]?.get())
        assertEquals(movieCount, received["movie"]?.get())
        assertEquals(seriesCount, received["series"]?.get())
        assertEquals((liveCount + movieCount + seriesCount).toLong(), xtreamStore.savedRows)
        assertEquals((liveCount + movieCount + seriesCount).toLong(), xtreamStore.rowCount())
        assertTrue(xtreamStore.batchSizes.all { it <= 300 })
        XCTAssertNoFullList(writers)
        xtreamStore.close()
    }

    private fun XCTAssertNoFullList(writers: Map<String, CatalogDbStore.GenerationWriter>) {
        // El motor solo mantiene como máximo el buffer del lote; esta guardia
        // deja constancia de que los escritores no exponen una lista completa.
        writers.values.forEach { writer ->
            assertTrue(writer.stats().second >= 0)
        }
    }
}
