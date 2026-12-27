package com.jyan.nebulatv.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** Solo se muestra una puntuación real y numérica; nunca una inventada. */
class RatingTest {

    @Test
    fun `normaliza formatos reales`() {
        assertEquals("7.5", cleanRating("7.5"))
        assertEquals("7.5", cleanRating("7,5"))
        assertEquals("8", cleanRating("8"))
        assertEquals("7.5", cleanRating("7.5/10"))
        assertEquals("9.1", cleanRating("IMDb 9.1"))
    }

    @Test
    fun `descarta valores ausentes o invalidos`() {
        assertEquals("", cleanRating(""))
        assertEquals("", cleanRating("   "))
        assertEquals("", cleanRating("N/A"))
        assertEquals("", cleanRating("0"))
        assertEquals("", cleanRating("0.0"))
        assertEquals("", cleanRating("-1"))
        assertEquals("", cleanRating("sin datos"))
        // Fuera de la escala 0..10 no es una nota fiable: no se muestra.
        assertEquals("", cleanRating("85"))
    }

    @Test
    fun `la etiqueta de cartulina solo aparece con nota real`() {
        assertEquals("★ 7.5", ratingLabel("7.5"))
        assertEquals("", ratingLabel("N/A"))
        assertEquals("", ratingLabel(""))
    }
}
