package com.jyan.nebulatv.util

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

/** La app muestra SIEMPRE la hora en formato de 24 horas. */
class ClockFormatTest {
    @Test
    fun `las diez y cincuenta y ocho de la noche se muestran como 22 58`() {
        val original = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        try {
            val time = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(2026, Calendar.DECEMBER, 22, 22, 58, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            assertEquals("22:58", formatClock(time))
        } finally {
            TimeZone.setDefault(original)
        }
    }
}
