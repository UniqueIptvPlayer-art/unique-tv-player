package com.jyan.nebulatv.player

import org.junit.Assert.assertEquals
import org.junit.Test

class TrackLabelsTest {

    @Test
    fun `codigos de idioma reales se muestran legibles`() {
        assertEquals("Español", languageName("es"))
        assertEquals("Español", languageName("spa"))
        assertEquals("Inglés", languageName("en-US"))
        assertEquals("Inglés", languageName("eng"))
        assertEquals("Francés", languageName("fr"))
        assertEquals("Alemán", languageName("de"))
        assertEquals("Portugués", languageName("pt-BR"))
    }

    @Test
    fun `idioma desconocido nunca se adivina`() {
        assertEquals("Idioma no identificado", languageName(null))
        assertEquals("Idioma no identificado", languageName(""))
        assertEquals("Idioma no identificado", languageName("und"))
        assertEquals("Idioma no identificado", languageName("xyz"))
    }

    @Test
    fun `canales de audio se describen de forma legible`() {
        assertEquals("", channelLayout(0))
        assertEquals("mono", channelLayout(1))
        assertEquals("estéreo", channelLayout(2))
        assertEquals("5.1", channelLayout(6))
        assertEquals("7.1", channelLayout(8))
        assertEquals("3 canales", channelLayout(3))
    }
}
