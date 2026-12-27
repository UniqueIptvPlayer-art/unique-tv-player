package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.VodItem
import com.jyan.nebulatv.data.model.displayGenre
import com.jyan.nebulatv.data.model.hasRealGenre
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayGenreTest {
    private fun item(genre: String, category: String, name: String = "Título", description: String = "") =
        VodItem(id = "x", name = name, description = description, genre = genre, category = category)

    @Test
    fun `usa el genero real del proveedor`() {
        assertEquals("Acción", item("Acción", "Películas").displayGenre())
    }

    @Test
    fun `nunca muestra VOD como genero`() {
        assertEquals("", item("VOD", "VOD").displayGenre())
        assertEquals("", item("", "Películas").displayGenre())
        assertEquals("", item("Movie", "").displayGenre())
    }

    @Test
    fun `si falta genero usa la categoria real`() {
        assertEquals("Terror", item("", "Terror").displayGenre())
    }

    @Test
    fun `extrae el genero real de etiquetas compuestas`() {
        assertEquals("Acción", item("VOD | Acción", "Películas").displayGenre())
        assertEquals("Comedia", item("", "VOD / Comedia").displayGenre())
        // Un género con guion no se parte: Sci-Fi sigue siendo Sci-Fi.
        assertEquals("Sci-Fi", item("Sci-Fi", "Películas").displayGenre())
    }

    @Test
    fun `limpia prefijos de pais o idioma`() {
        assertEquals("Horror", item("EN - Horror", "").displayGenre())
        assertEquals("Terror", item("", "ES | Terror").displayGenre())
        assertEquals("Comedia", item("EN - Comedia", "Películas").displayGenre())
        assertTrue(item("EN - Horror", "").hasRealGenre())
    }

    @Test
    fun `nunca inventa Drama por la palabra family de la sinopsis`() {
        val movie = item(
            genre = "", category = "",
            name = "Unholy Night",
            description = "A family gathering turns deadly when an ancient evil awakens.",
        )
        assertEquals("", movie.displayGenre())
        assertFalse(movie.hasRealGenre())
    }

    @Test
    fun `nunca devuelve carpetas como genero`() {
        assertEquals("", item("", "EN - LATEST MOVIES").displayGenre())
        assertEquals("", item("VOD", "VOD").displayGenre())
        assertEquals("", item("", "2026").displayGenre())
        assertEquals("", item("", "PELÍCULAS").displayGenre())
    }
}
