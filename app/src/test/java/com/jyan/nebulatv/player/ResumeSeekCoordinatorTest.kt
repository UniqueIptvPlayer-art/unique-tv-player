package com.jyan.nebulatv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Reanudación de VOD: un solo salto, solo con línea de tiempo, conservado en
 * reintentos y mirrors, sin pisar el progreso válido.
 */
class ResumeSeekCoordinatorTest {

    @Test
    fun `no salta antes de tener linea de tiempo`() {
        val c = ResumeSeekCoordinator()
        c.start(60_000)
        assertTrue(c.hasPending)
        // Aún sin READY no se puede pedir ningún salto.
        assertFalse(c.canSaveProgress())
        assertEquals(ResumeSeekCoordinator.Decision.Seek(60_000), c.onTimelineReady(120_000, seekable = true))
    }

    @Test
    fun `un solo salto por intento`() {
        val c = ResumeSeekCoordinator()
        c.start(60_000)
        assertEquals(ResumeSeekCoordinator.Decision.Seek(60_000), c.onTimelineReady(120_000, true))
        assertEquals(ResumeSeekCoordinator.Decision.None, c.onTimelineReady(120_000, true))
    }

    @Test
    fun `tras aplicar el salto ya se puede guardar progreso`() {
        val c = ResumeSeekCoordinator()
        c.start(60_000)
        c.onTimelineReady(120_000, true)
        assertFalse(c.canSaveProgress())
        c.onSeekApplied()
        assertTrue(c.canSaveProgress())
        assertFalse(c.hasPending)
    }

    @Test
    fun `un contenido no buscable se rinde con aviso honesto`() {
        val c = ResumeSeekCoordinator()
        c.start(60_000)
        val decision = c.onTimelineReady(120_000, seekable = false)
        assertTrue(decision is ResumeSeekCoordinator.Decision.GiveUp)
        assertFalse(c.hasPending)
        assertTrue(c.canSaveProgress())
    }

    @Test
    fun `un progreso al final se descarta y empieza desde cero`() {
        val c = ResumeSeekCoordinator()
        c.start(119_500)
        assertTrue(c.onTimelineReady(120_000, true) is ResumeSeekCoordinator.Decision.GiveUp)
    }

    @Test
    fun `un reintento rearma el mismo salto pendiente`() {
        val c = ResumeSeekCoordinator()
        c.start(60_000)
        c.onTimelineReady(120_000, true)
        c.onRetry()
        assertEquals(ResumeSeekCoordinator.Decision.Seek(60_000), c.onTimelineReady(120_000, true))
    }

    @Test
    fun `un mirror no pierde la posicion pendiente`() {
        val c = ResumeSeekCoordinator()
        c.start(42_000)
        assertEquals(42_000L, c.resumeForRetry(currentPosition = 0L))
        c.onRetry()
        assertEquals(42_000L, c.resumeForRetry(currentPosition = 1_000L))
    }

    @Test
    fun `error permanente resuelve sin dejar el salto colgado`() {
        val c = ResumeSeekCoordinator()
        c.start(60_000)
        c.onPermanentFailure()
        assertFalse(c.hasPending)
        assertTrue(c.canSaveProgress())
    }

    @Test
    fun `sin progreso previo no hay nada pendiente`() {
        val c = ResumeSeekCoordinator()
        c.start(0)
        assertTrue(c.resolved)
        assertEquals(ResumeSeekCoordinator.Decision.None, c.onTimelineReady(120_000, true))
    }
}
