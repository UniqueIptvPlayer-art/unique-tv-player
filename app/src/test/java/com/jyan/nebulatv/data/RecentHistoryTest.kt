package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.Profile
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Historial reciente: máximo 3, sin duplicados, lo último primero y por tipo. */
class RecentHistoryTest {

    @Test
    fun `lo ultimo queda primero y sin duplicados`() {
        var list = emptyList<String>()
        list = RecentHistory.merge(list, "a")
        list = RecentHistory.merge(list, "b")
        list = RecentHistory.merge(list, "a")
        assertEquals(listOf("a", "b"), list)
    }

    @Test
    fun `nunca guarda mas de tres`() {
        var list = emptyList<String>()
        listOf("a", "b", "c", "d").forEach { list = RecentHistory.merge(list, it) }
        assertEquals(listOf("d", "c", "b"), list)
    }

    @Test
    fun `un id vacio no borra el historial`() {
        val list = RecentHistory.merge(listOf("a", "b"), "  ")
        assertEquals(listOf("a", "b"), list)
    }

    @Test
    fun `cada tipo tiene su propio historial y el perfil antiguo sigue cargando`() {
        // JSON guardado por una versión anterior, sin los campos nuevos.
        val old = """{"id":"p1","name":"Ana","favorites":["fav1"]}"""
        val profile = Json { ignoreUnknownKeys = true }.decodeFromString<Profile>(old)
        assertEquals(emptyList<String>(), profile.recentChannels)
        assertEquals(emptyList<String>(), profile.recentMovies)
        assertEquals(emptyList<String>(), profile.recentSeries)
        assertEquals("LIST", profile.vodSort)
        assertEquals(listOf("fav1"), profile.favorites)

        val updated = profile.copy(
            recentChannels = RecentHistory.merge(profile.recentChannels, "canal"),
            recentMovies = RecentHistory.merge(profile.recentMovies, "peli"),
            recentSeries = RecentHistory.merge(profile.recentSeries, "serie"),
        )
        assertEquals(listOf("canal"), updated.recentChannels)
        assertEquals(listOf("peli"), updated.recentMovies)
        assertEquals(listOf("serie"), updated.recentSeries)
        assertTrue(updated.recentChannels != updated.recentMovies)
    }
}
