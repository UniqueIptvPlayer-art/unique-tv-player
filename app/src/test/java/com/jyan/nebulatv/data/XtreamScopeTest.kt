package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.AccountType
import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.Playlist
import com.jyan.nebulatv.data.model.VodItem
import kotlinx.coroutines.runBlocking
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
import java.util.Collections

/** El alcance parcial no consulta ni sustituye las secciones no elegidas. */
class XtreamScopeTest {

    private lateinit var server: MockWebServer
    private val requested = Collections.synchronizedList(mutableListOf<String>())

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.requestUrl
                val action = url?.queryParameter("action")
                requested += action ?: "account"
                val body = when (action) {
                    null -> """{"user_info":{"auth":1,"status":"Active"}}"""
                    "get_live_categories" -> """[{"category_id":"1","category_name":"TV"}]"""
                    "get_vod_categories" -> """[{"category_id":"2","category_name":"Cine"}]"""
                    "get_series_categories" -> """[{"category_id":"3","category_name":"Series"}]"""
                    "get_live_streams" -> """[{"stream_id":"1","name":"Canal","category_id":"1"}]"""
                    "get_vod_streams" -> """[{"stream_id":"10","name":"Peli","category_id":"2"}]"""
                    "get_series" -> """[{"series_id":"20","name":"Serie","category_id":"3"}]"""
                    else -> "[]"
                }
                return MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(body)
            }
        }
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
        username = "u",
        password = "p",
    )

    private fun run(scope: Set<String>): Triple<Int, Int, Int> = runBlocking {
        var live = 0
        var movie = 0
        var series = 0
        XtreamApi.streamCatalog(playlist(), scope = scope, onItem = { type, item ->
            when (type) {
                "live" -> { assertTrue(item is Channel); live++ }
                "movie" -> { assertTrue(item is VodItem); movie++ }
                "series" -> { assertTrue((item as VodItem).isSeries); series++ }
            }
        })
        Triple(live, movie, series)
    }

    @Test
    fun `solo TV no consulta peliculas ni series`() {
        val (live, movie, series) = run(setOf("live"))
        assertEquals(1, live)
        assertEquals(0, movie)
        assertEquals(0, series)
        assertTrue(requested.contains("get_live_streams"))
        assertFalse(requested.contains("get_vod_streams"))
        assertFalse(requested.contains("get_series"))
        assertFalse(requested.contains("get_vod_categories"))
        assertFalse(requested.contains("get_series_categories"))
    }

    @Test
    fun `solo peliculas no consulta TV ni series`() {
        val (live, movie, series) = run(setOf("movie"))
        assertEquals(0, live)
        assertEquals(1, movie)
        assertEquals(0, series)
        assertTrue(requested.contains("get_vod_streams"))
        assertFalse(requested.contains("get_live_streams"))
        assertFalse(requested.contains("get_series"))
    }

    @Test
    fun `solo series no consulta TV ni peliculas`() {
        val (live, movie, series) = run(setOf("series"))
        assertEquals(0, live)
        assertEquals(0, movie)
        assertEquals(1, series)
        assertTrue(requested.contains("get_series"))
        assertFalse(requested.contains("get_live_streams"))
        assertFalse(requested.contains("get_vod_streams"))
    }

    @Test
    fun `todo consulta las tres secciones`() {
        val (live, movie, series) = run(setOf("live", "movie", "series"))
        assertEquals(1, live)
        assertEquals(1, movie)
        assertEquals(1, series)
    }
}
