package com.jyan.nebulatv.entitlement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de la lógica de la prueba de 48 horas y la licencia (sin Android). */
class EntitlementLogicTest {
    private val day = Entitlement.DAY_MS
    private val start = 1_700_000_000_000L

    @Test
    fun `sin copias guardadas no hay estado`() {
        assertNull(EntitlementLogic.merge(emptyList()))
        assertNull(EntitlementLogic.merge(listOf(LicenseSnapshot())))
    }

    @Test
    fun `al juntar copias manda la prueba mas antigua y el ultimo reloj`() {
        val merged = EntitlementLogic.merge(
            listOf(
                LicenseSnapshot(trialStart = start + day, lastSeen = start),
                LicenseSnapshot(trialStart = start, lastSeen = start + 2 * day),
                LicenseSnapshot(trialStart = start + day, lastSeen = start, proToken = "UIP1.x.y"),
            ),
        )
        assertEquals(start, merged?.trialStart)
        assertEquals(start + 2 * day, merged?.lastSeen)
        assertEquals("UIP1.x.y", merged?.proToken)
    }

    @Test
    fun `atrasar el reloj no regala dias`() {
        assertEquals(start + 5 * day, EntitlementLogic.effectiveNow(start + 5 * day, start + 2 * day))
        assertEquals(start + 5 * day, EntitlementLogic.effectiveNow(start + day, start + 5 * day))
    }

    @Test
    fun `durante la prueba quedan dias y no esta caducada`() {
        val state = EntitlementLogic.state(
            LicenseSnapshot(trialStart = start, lastSeen = start),
            now = start + 2 * Entitlement.HOUR_MS,
            proValid = false,
        )
        assertTrue(state.trialActive)
        assertFalse(state.expired)
        assertEquals(46, state.hoursLeft)
    }

    @Test
    fun `al cumplir las 48 horas la prueba termina`() {
        val state = EntitlementLogic.state(
            LicenseSnapshot(trialStart = start, lastSeen = start),
            now = start + Entitlement.TRIAL_HOURS * Entitlement.HOUR_MS,
            proValid = false,
        )
        assertFalse(state.trialActive)
        assertTrue(state.expired)
        assertEquals(0, state.daysLeft)
    }

    @Test
    fun `una licencia valida manda sobre la prueba`() {
        val state = EntitlementLogic.state(
            LicenseSnapshot(trialStart = start, lastSeen = start),
            now = start + 30 * day,
            proValid = true,
        )
        assertTrue(state.pro)
        assertFalse(state.expired)
        assertFalse(state.trialActive)
    }

    @Test
    fun `con la prueba terminada solo se permite el elemento registrado`() {
        val allowed = setOf("canal-1")
        assertTrue(trialAllows("canal-1", "canal-1", "", allowed))
        assertFalse(trialAllows("canal-2", "canal-2", "", allowed))
        assertTrue(trialAllows("otra-clave", "canal-1", "", allowed))
        assertTrue(trialAllows("episodio-9", "", "serie-1", setOf("serie-1")))
        assertTrue(trialAllows("lo-que-sea", "", "", null))
        assertFalse(trialAllows("x", "y", "z", emptySet()))
    }

    @Test
    fun `el estado guardado se codifica y se lee igual`() {
        val snapshot = LicenseSnapshot(trialStart = start, lastSeen = start + day, proToken = "UIP1.abc.def")
        assertEquals(snapshot, LicenseSnapshot.decode(snapshot.encode()))
        assertNull(LicenseSnapshot.decode("basura"))
        assertNull(LicenseSnapshot.decode("1|2"))
    }
}
