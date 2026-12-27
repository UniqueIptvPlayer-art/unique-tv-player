package com.jyan.nebulatv.entitlement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pruebas del cifrado de los datos de licencia (AES-GCM). */
class LicenseSealTest {
    private val key = LicenseSeal.deriveKey("unique-iptv-player", "com.jyan.nebulatv", "equipo-1", "licencia-v1")

    @Test
    fun `lo cifrado se descifra con la misma clave`() {
        val blob = LicenseSeal.seal(key, "1712345678|1712349999|")
        assertEquals("1712345678|1712349999|", LicenseSeal.open(key, blob))
    }

    @Test
    fun `otra clave no puede descifrar`() {
        val blob = LicenseSeal.seal(key, "dato secreto")
        val other = LicenseSeal.deriveKey("unique-iptv-player", "com.jyan.nebulatv", "equipo-2", "licencia-v1")
        assertNull(LicenseSeal.open(other, blob))
    }

    @Test
    fun `un dato manipulado no se acepta`() {
        val blob = LicenseSeal.seal(key, "dato secreto")
        val tampered = blob.dropLast(4) + "AAAA"
        assertNull(LicenseSeal.open(key, tampered))
        assertNull(LicenseSeal.open(key, "no-es-base64"))
        assertNull(LicenseSeal.open(key, ""))
    }

    @Test
    fun `cada cifrado es distinto aunque el dato sea igual`() {
        val a = LicenseSeal.seal(key, "igual")
        val b = LicenseSeal.seal(key, "igual")
        assertNotEquals(a, b)
        assertEquals("igual", LicenseSeal.open(key, a))
        assertEquals("igual", LicenseSeal.open(key, b))
    }
}
