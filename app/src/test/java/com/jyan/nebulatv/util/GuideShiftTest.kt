package com.jyan.nebulatv.util

import com.jyan.nebulatv.data.model.Program
import org.junit.Assert.assertEquals
import org.junit.Test

/** El desfase de la guía mueve inicio y fin a la vez (una hora, doce horas...). */
class GuideShiftTest {
    private fun program(start: Long) = Program(channelId = "c1", title = "Programa", start = start, end = start + 1_800_000L)

    @Test
    fun `sin desfase no cambia nada`() {
        val list = listOf(program(1_000_000L))
        assertEquals(list, GuideShift.apply(list, 0))
    }

    @Test
    fun `una hora adelanta inicio y fin`() {
        val shifted = GuideShift.apply(listOf(program(1_000_000L)), 60).single()
        assertEquals(1_000_000L + 3_600_000L, shifted.start)
        assertEquals(1_000_000L + 3_600_000L + 1_800_000L, shifted.end)
    }

    @Test
    fun `doce horas atrasadas mueven la guia medio dia`() {
        val shifted = GuideShift.apply(listOf(program(43_200_000L)), -720).single()
        assertEquals(43_200_000L - 12 * 3_600_000L, shifted.start)
    }
}
