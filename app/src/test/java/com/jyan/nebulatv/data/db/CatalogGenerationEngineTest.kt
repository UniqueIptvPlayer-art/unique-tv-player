package com.jyan.nebulatv.data.db

import com.jyan.nebulatv.data.engine.GenerationState
import com.jyan.nebulatv.data.model.Channel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CatalogGenerationEngineTest {

    private fun generation(
        id: String,
        status: String = GenerationState.DOWNLOADING.name,
        type: String = "live",
        playlist: String = "pl-1",
        startedAt: Long = 1_000L,
    ) = CatalogGenerationEntity(
        generationId = id,
        playlistId = playlist,
        contentType = type,
        status = status,
        startedAt = startedAt,
        finishedAt = 0L,
        itemsReceived = 0L,
        itemsSaved = 0L,
        batches = 0,
        error = "",
        validation = "",
    )

    private fun row(
        generationId: String,
        key: String,
        type: String = "live",
        playlist: String = "pl-1",
        name: String = key,
    ) = CatalogEntity(
        itemKey = key,
        playlistId = playlist,
        generationId = generationId,
        name = name,
        streamId = key,
        categoryId = "cat",
        categoryName = "General",
        type = type,
        logo = "",
        epgId = "",
        epgName = "",
        url = "http://example/$key",
        country = "",
        countryCode = "",
        countryName = "",
        groupName = "General",
        genre = "",
        year = "",
        description = "",
        playlistUpdated = 1L,
        payload = """{"id":"$key","name":"$name"}""",
    )

    @Test
    fun `lotes de 300 y activacion solo al completar`() = runBlocking {
        val store = FakeGenerationStore()
        val old = generation("old", GenerationState.COMPLETED.name)
        store.activateExisting(old)
        store.insertBatch(listOf(row("old", "viejo")))

        val gen = generation("new")
        store.generations[gen.generationId] = gen
        val writer = CatalogDbStore.GenerationWriter(store, gen)
        store.insertCalls = 0
        store.batchSizes.clear()

        repeat(299) { writer.addSuspend(row("new", "c$it")) }
        assertEquals(0, store.insertCalls)
        assertEquals(0L, writer.stats().second)
        assertEquals("old", store.active["pl-1" to "live"]?.generationId)

        writer.addSuspend(row("new", "c299"))
        assertEquals(1, store.insertCalls)
        assertEquals(listOf(300), store.batchSizes)
        assertEquals("old", store.active["pl-1" to "live"]?.generationId)
        assertEquals(300L, writer.stats().second)

        writer.addSuspend(row("new", "c300"))
        assertTrue(writer.complete("Prueba"))

        assertEquals(2, store.insertCalls)
        assertEquals(listOf(300, 1), store.batchSizes)
        assertEquals("new", store.active["pl-1" to "live"]?.generationId)
        assertEquals(301, store.itemsOf("new").size)
        // Tras activar, la generación anterior se elimina de forma controlada.
        assertTrue(store.itemsOf("old").isEmpty())
        val done = store.generations["new"]!!
        assertEquals(GenerationState.COMPLETED.name, done.status)
        assertEquals(301L, done.itemsReceived)
        assertEquals(301L, done.itemsSaved)
        assertEquals(2, done.batches)
        assertTrue(done.validation.contains("verificados 301"))
    }

    @Test
    fun `fallo de escritura no activa y conserva la generacion anterior`() = runBlocking {
        val store = FakeGenerationStore()
        val old = generation("old", GenerationState.COMPLETED.name)
        store.activateExisting(old)
        store.insertBatch(listOf(row("old", "viejo")))

        val gen = generation("new")
        store.generations[gen.generationId] = gen
        store.failNextBatches = 1
        val writer = CatalogDbStore.GenerationWriter(store, gen, batchSize = 2)

        var failure: Throwable? = null
        try {
            writer.addSuspend(row("new", "a"))
            writer.addSuspend(row("new", "b"))
        } catch (e: Throwable) {
            failure = e
        }
        assertTrue("La escritura debe fallar", failure is IOException)
        writer.fail("Disco lleno")

        assertEquals("old", store.active["pl-1" to "live"]?.generationId)
        assertEquals(1, store.itemsOf("old").size)
        assertEquals(0, store.itemsOf("new").size)
        assertEquals(GenerationState.FAILED.name, store.generations["new"]?.status)
    }

    @Test
    fun `una generacion sin filas no se activa`() = runBlocking {
        val store = FakeGenerationStore()
        val old = generation("old", GenerationState.COMPLETED.name)
        store.activateExisting(old)
        store.insertBatch(listOf(row("old", "viejo")))

        val gen = generation("vacia")
        store.generations[gen.generationId] = gen
        val writer = CatalogDbStore.GenerationWriter(store, gen)

        assertFalse(writer.complete())
        assertEquals("old", store.active["pl-1" to "live"]?.generationId)
        assertEquals(GenerationState.COMPLETED.name, store.generations["vacia"]?.status)
        assertEquals(0, store.itemsOf("vacia").size)
    }

    @Test
    fun `cancelar borra staging y conserva la lista activa`() = runBlocking {
        val store = FakeGenerationStore()
        val old = generation("old", GenerationState.COMPLETED.name)
        store.activateExisting(old)
        store.insertBatch(listOf(row("old", "viejo")))

        val gen = generation("cancel")
        store.generations[gen.generationId] = gen
        val writer = CatalogDbStore.GenerationWriter(store, gen, batchSize = 2)
        writer.addSuspend(row("cancel", "a"))
        writer.addSuspend(row("cancel", "b"))
        assertEquals(2, store.itemsOf("cancel").size)
        writer.cancel()

        assertEquals(0, store.itemsOf("cancel").size)
        assertEquals(GenerationState.CANCELLED.name, store.generations["cancel"]?.status)
        assertEquals("old", store.active["pl-1" to "live"]?.generationId)
        assertEquals(1, store.itemsOf("old").size)
    }

    @Test
    fun `elementos identicos se guardan una sola vez`() = runBlocking {
        val store = FakeGenerationStore()
        val gen = generation("dup")
        store.generations[gen.generationId] = gen
        val writer = CatalogDbStore.GenerationWriter(store, gen)

        repeat(3) { writer.addSuspend(row("dup", "mismo")) }
        assertTrue(writer.complete())

        assertEquals(1, store.itemsOf("dup").size)
        assertEquals(3L, writer.stats().first)
        assertEquals(1L, store.generations["dup"]?.itemsSaved)
        assertEquals("mismo", store.itemsOf("dup").single().itemKey)
    }

    @Test
    fun `actualizar solo TV conserva las generaciones de peliculas y series`() = runBlocking {
        val store = FakeGenerationStore()
        val liveOld = generation("live-old", GenerationState.COMPLETED.name, type = "live")
        val movie = generation("movie-old", GenerationState.COMPLETED.name, type = "movie")
        val series = generation("series-old", GenerationState.COMPLETED.name, type = "series")
        store.activateExisting(liveOld, "live")
        store.activateExisting(movie, "movie")
        store.activateExisting(series, "series")
        store.insertBatch(listOf(row("live-old", "canal-viejo", type = "live")))
        store.insertBatch(listOf(row("movie-old", "peli", type = "movie")))
        store.insertBatch(listOf(row("series-old", "serie", type = "series")))

        val liveNew = generation("live-new", type = "live")
        store.generations[liveNew.generationId] = liveNew
        val writer = CatalogDbStore.GenerationWriter(store, liveNew)
        writer.addSuspend(row("live-new", "canal-nuevo", type = "live"))
        assertTrue(writer.complete())

        assertEquals("live-new", store.active["pl-1" to "live"]?.generationId)
        assertEquals("movie-old", store.active["pl-1" to "movie"]?.generationId)
        assertEquals("series-old", store.active["pl-1" to "series"]?.generationId)
        assertEquals(1, store.itemsOf("movie-old").size)
        assertEquals(1, store.itemsOf("series-old").size)
        assertEquals(1, store.itemsOf("live-new").size)
    }

    @Test
    fun `un fallo parcial conserva la generacion anterior de ese tipo`() = runBlocking {
        val store = FakeGenerationStore()
        val liveOld = generation("live-old", GenerationState.COMPLETED.name, type = "live")
        val movieOld = generation("movie-old", GenerationState.COMPLETED.name, type = "movie")
        store.activateExisting(liveOld, "live")
        store.activateExisting(movieOld, "movie")
        store.insertBatch(listOf(row("live-old", "canal", type = "live")))
        store.insertBatch(listOf(row("movie-old", "peli", type = "movie")))

        val liveNew = generation("live-new", type = "live")
        store.generations[liveNew.generationId] = liveNew
        val writer = CatalogDbStore.GenerationWriter(store, liveNew, batchSize = 2)
        writer.addSuspend(row("live-new", "a", type = "live"))
        writer.addSuspend(row("live-new", "b", type = "live"))
        writer.fail("Conexión perdida")

        assertEquals("live-old", store.active["pl-1" to "live"]?.generationId)
        assertEquals("movie-old", store.active["pl-1" to "movie"]?.generationId)
        assertEquals(1, store.itemsOf("live-old").size)
        assertEquals(1, store.itemsOf("movie-old").size)
        assertEquals(0, store.itemsOf("live-new").size)
    }

    @Test
    fun `la misma identidad en dos listas no se sobrescribe`() = runBlocking {
        val store = FakeGenerationStore()
        val genA = generation("gen-a", playlist = "pl-a")
        val genB = generation("gen-b", playlist = "pl-b")
        store.generations[genA.generationId] = genA
        store.generations[genB.generationId] = genB
        val writerA = CatalogDbStore.GenerationWriter(store, genA)
        val writerB = CatalogDbStore.GenerationWriter(store, genB)

        writerA.addSuspend(row("gen-a", "m3u-1", playlist = "pl-a", name = "Canal A"))
        writerB.addSuspend(row("gen-b", "m3u-1", playlist = "pl-b", name = "Canal B"))
        assertTrue(writerA.complete())
        assertTrue(writerB.complete())

        assertEquals(1, store.itemsOf("gen-a").size)
        assertEquals(1, store.itemsOf("gen-b").size)
        assertEquals("Canal A", store.itemsOf("gen-a").single().name)
        assertEquals("Canal B", store.itemsOf("gen-b").single().name)
        assertEquals("gen-a", store.active["pl-a" to "live"]?.generationId)
        assertEquals("gen-b", store.active["pl-b" to "live"]?.generationId)
    }

    @Test
    fun `recuperacion tras cierre inesperado conserva el catalogo activo`() = runBlocking {
        val store = FakeGenerationStore()
        val old = generation("old", GenerationState.COMPLETED.name)
        store.activateExisting(old)
        store.insertBatch(listOf(row("old", "viejo")))

        val stale = generation("stale", GenerationState.DOWNLOADING.name)
        store.generations[stale.generationId] = stale
        store.insertBatch(listOf(row("stale", "a"), row("stale", "b")))

        val recovered = CatalogRecovery.run(store, now = 9_000L)

        assertEquals(1, recovered)
        assertEquals(GenerationState.FAILED.name, store.generations["stale"]?.status)
        assertEquals(0, store.itemsOf("stale").size)
        assertEquals("old", store.active["pl-1" to "live"]?.generationId)
        assertEquals(1, store.itemsOf("old").size)
    }

    @Test
    fun `recuperacion activa la ultima generacion completa si falta el puntero`() = runBlocking {
        val store = FakeGenerationStore()
        val complete = generation("complete", GenerationState.COMPLETED.name)
        store.generations[complete.generationId] = complete
        store.insertBatch(listOf(row("complete", "a")))

        assertEquals(0, CatalogRecovery.run(store, now = 9_000L))
        assertEquals("complete", store.active["pl-1" to "live"]?.generationId)
    }

    @Test
    fun `recuperacion elimina punteros huerfanos y no activa generaciones incompletas`() = runBlocking {
        val store = FakeGenerationStore()
        store.active["pl-1" to "live"] =
            CatalogActiveEntity("pl-1", "live", "no-existe", 1L)
        val failed = generation("failed", GenerationState.FAILED.name)
        store.generations[failed.generationId] = failed

        assertEquals(0, CatalogRecovery.run(store, now = 9_000L))
        assertNull(store.active["pl-1" to "live"])
    }

    @Test
    fun `la validacion usa el recuento real de la base`() = runBlocking {
        val store = FakeGenerationStore()
        val gen = generation("count")
        store.generations[gen.generationId] = gen
        val writer = CatalogDbStore.GenerationWriter(store, gen, batchSize = 10)
        repeat(7) { writer.addSuspend(row("count", "c$it")) }
        assertTrue(writer.complete("Validación"))
        assertTrue(store.countCalls > 0)
        assertEquals(7, store.itemsOf("count").size)
        assertNotNull(store.active["pl-1" to "live"])
    }
}
