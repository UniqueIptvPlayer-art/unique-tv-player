package com.jyan.nebulatv.data.db

import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.VodItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogRowMapperTest {

    @Test
    fun `canal se serializa y recupera sin perder campos`() {
        val channel = Channel(
            id = "m3u-1",
            name = "Canal",
            streamId = "s1",
            categoryId = "deportes",
            logo = "http://logo",
            group = "Deportes",
            streamUrl = "http://stream/1.ts",
            epgId = "ep1",
            epgName = "Canal EPG",
            catchup = true,
            country = "España",
            countryCode = "ES",
            countryName = "España",
            genre = "Deportes",
        )

        val row = CatalogRowMapper.rowFor("pl", "g", "live", channel, 123L)
        assertEquals("live", row.type)
        assertEquals("m3u-1", row.itemKey)
        assertEquals("Deportes", row.categoryName)
        assertEquals(123L, row.playlistUpdated)
        assertEquals(channel, CatalogRowMapper.decodeChannel(row.payload))
    }

    @Test
    fun `vod se serializa con el tipo de la seccion`() {
        val movie = VodItem(
            id = "xvod-1",
            name = "Peli",
            category = "Cine",
            year = "2024",
            description = "Sinopsis",
        )
        val series = movie.copy(id = "xser-1", isSeries = true)

        val movieRow = CatalogRowMapper.rowFor("pl", "g", "movie", movie, 1L)
        val seriesRow = CatalogRowMapper.rowFor("pl", "g", "series", series, 1L)

        assertEquals("movie", movieRow.type)
        assertEquals("series", seriesRow.type)
        assertEquals(movie, CatalogRowMapper.decodeVod(movieRow.payload))
        assertEquals(series, CatalogRowMapper.decodeVod(seriesRow.payload))
    }

    @Test
    fun `un tipo no soportado falla en vez de descartarse`() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            CatalogRowMapper.rowFor("pl", "g", "live", Any(), 1L)
        }
        assertTrue(error.message.orEmpty().contains("no soportado"))
    }

    @Test
    fun `un payload corrupto se detecta y no se usa`() {
        assertNull(CatalogRowMapper.decodeChannel("{no es json"))
        assertNull(CatalogRowMapper.decodeVod(""))
    }

    @Test
    fun `clasificacion y claves normalizadas`() {
        assertEquals("series", CatalogRowMapper.classifyVod("Series", "http://x/video/1.mp4"))
        assertEquals("series", CatalogRowMapper.classifyVod("General", "http://x/series/1"))
        assertEquals("movie", CatalogRowMapper.classifyVod("Películas", "http://x/video/1.mp4"))
        assertEquals("movie", CatalogRowMapper.classifyVod("General", "http://x/movie/1.mkv"))
        assertEquals("live", CatalogRowMapper.classifyVod("Deportes", "http://x/live/1.ts"))
        assertEquals("deportes-espana", CatalogRowMapper.categoryKey("Deportes España"))
        assertEquals("canal", CatalogRowMapper.streamIdFrom("http://x/live/canal.ts?token=1", "fallback"))
    }
}
