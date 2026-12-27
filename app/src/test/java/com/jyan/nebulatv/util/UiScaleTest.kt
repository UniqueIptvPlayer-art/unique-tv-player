package com.jyan.nebulatv.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pruebas del factor de escala de la interfaz. */
class UiScaleTest {
    @Test
    fun `automatico reduce en pantallas pequenas`() {
        assertEquals(0.70f, uiScaleFactor("AUTO", 480), 0.001f)
        assertEquals(0.85f, uiScaleFactor("AUTO", 800), 0.001f)
        assertEquals(1.00f, uiScaleFactor("AUTO", 1280), 0.001f)
        assertEquals(1.00f, uiScaleFactor("AUTO", 1920), 0.001f)
    }

    @Test
    fun `el ajuste manual manda sobre el automatico`() {
        assertEquals(0.70f, uiScaleFactor("MUY_PEQUENO", 1920), 0.001f)
        assertEquals(0.85f, uiScaleFactor("PEQUENO", 1920), 0.001f)
        assertEquals(1.00f, uiScaleFactor("MEDIO", 480), 0.001f)
        assertEquals(1.15f, uiScaleFactor("GRANDE", 480), 0.001f)
        assertEquals(1.30f, uiScaleFactor("MUY_GRANDE", 480), 0.001f)
    }

    @Test
    fun `un valor desconocido se comporta como automatico`() {
        assertEquals(uiScaleFactor("AUTO", 800), uiScaleFactor("LO-QUE-SEA", 800), 0.001f)
    }
}
