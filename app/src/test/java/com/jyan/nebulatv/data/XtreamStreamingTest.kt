package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.AccountType
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.Playlist
import com.jyan.nebulatv.data.model.VodItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class XtreamStreamingTest {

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

    private fun playlist() = Playlist(
        id = "pl",
        name = "Prueba",
        type = AccountType.XTREAM,
        server = server.url("/").toString().trimEnd('/'),
        username = "usuario",
        password = "clave",
    )

    private fun json(body: String, code: Int = 200): MockResponse =
        MockResponse()
            .setResponseCode(code)
            .setHeader("Content-Type", "application/json")
            .setBody(body)

    private fun serve(handler: (action: String?) -> MockResponse) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.requestUrl
                return handler(url?.queryParameter("action"))
            }
        }
    }

    private fun liveItem(i: Int) =
        """{"stream_id":"$i","name":"Canal $i","category_id":"1","stream_icon":"http://logo/$i.png","epg_channel_id":"ep$i","tv_archive":1}"""

    private fun liveArray(count: Int): String = buildString {
        append('[')
        repeat(count) { i ->
            if (i > 0) append(',')
            append(liveItem(i))
        }
        append(']')
    }

    private fun serveEmptySections(live: String, movie: String = "[]", series: String = "[]") {
        serve { action ->
            when (action) {
                null -> json("""{"user_info":{"auth":1,"status":"Active"}}""")
                "get_live_categories" -> json("""[{"category_id":"1","category_name":"Deportes"}]""")
                "get_vod_categories" -> json("""[{"category_id":"2","category_name":"Películas"}]""")
                "get_series_categories" -> json("""[{"category_id":"3","category_name":"Series"}]""")
                "get_live_streams" -> json(live)
                "get_vod_streams" -> json(movie)
                "get_series" -> json(series)
                else -> json("[]")
            }
        }
    }

    @Test
    fun `catalogo pequeno conserva categorias y campos`() = runBlocking {
        serveEmptySections(
            live = """[${liveItem(1)},{"stream_id":"2","name":"Canal 2","category_id":"1"}]""",
            movie = """[{"stream_id":"10","name":"Peli","category_id":"2","container_extension":"mkv","year":"2024"}]""",
            series = """[{"series_id":"20","name":"Serie","category_id":"3","cover":"http://cover/20.jpg"}]""",
        )
        val channels = mutableListOf<Channel>()
        val movies = mutableListOf<VodItem>()
        val series = mutableListOf<VodItem>()

        val warnings = XtreamApi.streamCatalog(playlist(), onItem = { type, item ->
            when (type) {
                "live" -> channels += item as Channel
                "movie" -> movies += item as VodItem
                "series" -> series += item as VodItem
            }
        })

        assertTrue(warnings.isEmpty())
        assertEquals(2, channels.size)
        assertEquals("Canal 1", channels[0].name)
        assertEquals("Deportes", channels[0].group)
        assertEquals("http://logo/1.png", channels[0].logo)
        assertEquals("ep1", channels[0].epgId)
        assertTrue(channels[0].catchup)
        assertEquals(1, movies.size)
        assertEquals("Películas", movies[0].category)
        assertEquals("2024", movies[0].year)
        assertEquals(1, series.size)
        assertEquals("http://cover/20.jpg", series[0].poster)
        assertTrue(series[0].isSeries)
    }

    @Test
    fun `catalogo grande se entrega elemento a elemento`() = runBlocking {
        serveEmptySections(live = liveArray(5_000))
        val received = AtomicInteger()
        var first = ""
        var last = ""

        val warnings = XtreamApi.streamCatalog(playlist(), onItem = { type, item ->
            if (type == "live") {
                val channel = item as Channel
                if (received.get() == 0) first = channel.name
                last = channel.name
                received.incrementAndGet()
            }
        })

        assertTrue(warnings.isEmpty())
        assertEquals(5_000, received.get())
        assertEquals("Canal 0", first)
        assertEquals("Canal 4999", last)
    }

    @Test
    fun `json truncado se detecta y no se activa la seccion`() = runBlocking {
        serveEmptySections(live = "[{\"stream_id\":\"1\",\"name\":\"A\"},{\"stream_id\":\"2\",\"name\":")
        val received = AtomicInteger()

        val warnings = XtreamApi.streamCatalog(playlist(), onItem = { type, _ ->
            if (type == "live") received.incrementAndGet()
        })

        assertTrue(received.get() < 2)
        assertTrue(warnings.any { it.startsWith("live:") && it.contains("incompleta", true) })
    }

    @Test
    fun `respuesta vacia se reporta como error`() = runBlocking {
        serve { action ->
            when (action) {
                null -> json("""{"user_info":{"auth":1,"status":"Active"}}""")
                else -> MockResponse().setResponseCode(200).setBody("")
            }
        }
        val error = try {
            XtreamApi.streamCatalog(playlist(), onItem = { _, _ -> })
            null
        } catch (e: Exception) {
            e
        }
        assertTrue(error is IllegalStateException)
        assertTrue(error?.message.orEmpty().contains("vacía", true))
    }

    @Test
    fun `http 401 no se reintenta y conserva el mensaje`() = runBlocking {
        serve { action ->
            if (action == null) json("""{"user_info":{"auth":1,"status":"Active"}}""")
            else json("""{"error":"no autorizado"}""", 401)
        }
        val error = try {
            XtreamApi.streamCatalog(playlist(), onItem = { _, _ -> })
            null
        } catch (e: Exception) {
            e
        }
        assertTrue(error is IllegalStateException)
        assertTrue(error?.message.orEmpty().contains("HTTP 401"))
    }

    @Test
    fun `red cortada a mitad de seccion se detecta`() = runBlocking {
        val complete = liveArray(200)
        val half = complete.substring(0, complete.length / 2)
        serve { action ->
            when (action) {
                null -> json("""{"user_info":{"auth":1,"status":"Active"}}""")
                "get_live_categories" -> json("""[{"category_id":"1","category_name":"Deportes"}]""")
                "get_vod_categories", "get_series_categories" -> json("[]")
                "get_live_streams" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(half)
                    .setHeader("Content-Length", complete.toByteArray().size.toString())
                "get_vod_streams", "get_series" -> json("[]")
                else -> json("[]")
            }
        }
        val warnings = XtreamApi.streamCatalog(playlist(), onItem = { _, _ -> })
        assertTrue(warnings.any { it.startsWith("live:") })
    }

    @Test
    fun `panel que solo responde por categoria usa el respaldo`() = runBlocking {
        serve { action ->
            when (action) {
                null -> json("""{"user_info":{"auth":1,"status":"Active"}}""")
                "get_live_categories" -> json("""[{"category_id":"10"},{"category_id":"20"}]""")
                "get_vod_categories", "get_series_categories" -> json("[]")
                "get_live_streams" -> json("[]")
                "get_vod_streams", "get_series" -> json("[]")
                else -> json("[]")
            }
        }
        // El respaldo por categoría no se distingue por action sola: se usa la
        // URL con category_id. Este dispatcher responde a ambas.
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.requestUrl ?: return json("[]")
                val action = url.queryParameter("action")
                val category = url.queryParameter("category_id")
                return when {
                    action == null -> json("""{"user_info":{"auth":1,"status":"Active"}}""")
                    action == "get_live_categories" -> json("""[{"category_id":"10"},{"category_id":"20"}]""")
                    action == "get_live_streams" && category == "10" -> json("[${liveItem(1)},${liveItem(2)}]")
                    action == "get_live_streams" && category == "20" -> json("[${liveItem(3)}]")
                    action == "get_live_streams" -> json("[]")
                    else -> json("[]")
                }
            }
        }
        val channels = mutableListOf<Channel>()
        XtreamApi.streamCatalog(playlist(), onItem = { type, item ->
            if (type == "live") channels += item as Channel
        })
        assertEquals(3, channels.size)
        assertEquals(listOf("Canal 1", "Canal 2", "Canal 3"), channels.map { it.name })
    }

    @Test
    fun `cancelar corta la descarga y no entrega el catalogo completo`() = runBlocking {
        serve { action ->
            when (action) {
                null -> json("""{"user_info":{"auth":1,"status":"Active"}}""")
                "get_live_categories" -> json("""[{"category_id":"1","category_name":"Deportes"}]""")
                "get_vod_categories", "get_series_categories" -> json("[]")
                "get_live_streams" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(liveArray(20_000))
                    .throttleBody(8 * 1024, 20, TimeUnit.MILLISECONDS)
                "get_vod_streams", "get_series" -> json("[]")
                else -> json("[]")
            }
        }
        val received = AtomicInteger()
        val firstItems = CountDownLatch(1)
        val job = launch(Dispatchers.IO) {
            XtreamApi.streamCatalog(playlist(), onItem = { type, _ ->
                if (type == "live") {
                    if (received.incrementAndGet() == 25) firstItems.countDown()
                }
            })
        }
        assertTrue(firstItems.await(20, TimeUnit.SECONDS))
        job.cancel()
        withTimeout(10_000) { job.join() }

        assertTrue(job.isCancelled)
        assertTrue(received.get() < 20_000)
        assertFalse(received.get() == 0)
    }
}
