package com.jyan.nebulatv.data.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** El porcentaje de la barra es siempre un 0..100 medido, nunca inventado. */
class CatalogProgressTest {

    @Test
    fun `completado es cien por cien`() {
        assertEquals(100, CatalogProgress(state = GenerationState.COMPLETED).percent)
        assertEquals(100, CatalogProgress(state = GenerationState.COMPLETED, sectionsTotal = 3, sectionsDone = 2).percent)
    }

    @Test
    fun `con tamano de bytes el porcentaje sale de los bytes leidos`() {
        assertEquals(25, CatalogProgress(totalBytes = 1_000, bytesRead = 250).percent)
        assertEquals(100, CatalogProgress(totalBytes = 1_000, bytesRead = 1_000).percent)
        // Nunca supera el 100 aunque el servidor informe de menos bytes de los leídos.
        assertEquals(100, CatalogProgress(totalBytes = 1_000, bytesRead = 1_500).percent)
    }

    @Test
    fun `sin bytes avanza por secciones terminadas`() {
        assertEquals(0, CatalogProgress(sectionsTotal = 3, sectionsDone = 0).percent)
        assertEquals(33, CatalogProgress(sectionsTotal = 3, sectionsDone = 1).percent)
        assertEquals(66, CatalogProgress(sectionsTotal = 3, sectionsDone = 2).percent)
    }

    @Test
    fun `sin datos medibles no se inventa un porcentaje`() {
        assertNull(CatalogProgress().percent)
    }
}
