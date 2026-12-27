package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.PlaybackProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumePolicyTest {

    private fun progress(position: Long, duration: Long = 0L) =
        PlaybackProgress(key = "xvod-1", positionMs = position, durationMs = duration)

    @Test
    fun `sin progreso no se ofrece reanudar`() {
        assertEquals(0L, ResumePolicy.validResumeMs(null))
    }

    @Test
    fun `menos de 30 segundos no se ofrece reanudar`() {
        assertEquals(0L, ResumePolicy.validResumeMs(progress(29_999)))
    }

    @Test
    fun `mas de 30 segundos se ofrece continuar`() {
        assertEquals(120_000L, ResumePolicy.validResumeMs(progress(120_000, duration = 3_600_000)))
    }

    @Test
    fun `casi al final se considera completado y no se reanuda`() {
        assertEquals(0L, ResumePolicy.validResumeMs(progress(3_500_000, duration = 3_600_000)))
    }

    @Test
    fun `duracion desconocida permite continuar`() {
        assertEquals(60_000L, ResumePolicy.validResumeMs(progress(60_000, duration = 0)))
    }

    @Test
    fun `grupos se comparan sin distinguir mayusculas y se unen sin duplicados`() {
        val hidden = setOf("Deportes")
        assertTrue(GroupFilter.isHidden("deportes", hidden))
        assertFalse(GroupFilter.isHidden("Cine", hidden))

        val merged = GroupFilter.merge(
            listOf("Deportes" to 10, "deportes" to 5, "Cine" to 3, "" to 1),
        )
        assertEquals(listOf("Cine", "Deportes", "Sin grupo"), merged.map { it.name })
        assertEquals(15, merged.first { it.name == "Deportes" }.count)
    }
}
