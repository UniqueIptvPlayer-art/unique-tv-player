package com.jyan.nebulatv.entitlement

import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Pruebas de la verificación offline de licencias Pro (firma RSA). */
class LicenseVerifierTest {
    private val packageName = "com.jyan.nebulatv"
    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    private fun token(payload: String, validSignature: Boolean = true): String {
        val bytes = payload.toByteArray()
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(keys.private)
            update(bytes)
            sign()
        }
        val sig = if (validSignature) signature else signature.copyOf().also { it[0] = (it[0] + 1).toByte() }
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return "UIP1.${encoder.encodeToString(bytes)}.${encoder.encodeToString(sig)}"
    }

    @Test
    fun `una licencia autentica de esta app es valida`() {
        val code = token("""{"v":1,"app":"$packageName","type":"pro","iat":1700000000}""")
        val payload = LicenseVerifier.verify(code, packageName, keys.public)
        assertNotNull(payload)
        assertEquals("pro", payload?.type)
    }

    @Test
    fun `una licencia de otra app no vale`() {
        val code = token("""{"v":1,"app":"com.otra.app","type":"pro","iat":1700000000}""")
        assertNull(LicenseVerifier.verify(code, packageName, keys.public))
    }

    @Test
    fun `una licencia manipulada no vale`() {
        val code = token("""{"v":1,"app":"$packageName","type":"pro","iat":1700000000}""", validSignature = false)
        assertNull(LicenseVerifier.verify(code, packageName, keys.public))
    }

    @Test
    fun `un contenido cambiado con la firma original no vale`() {
        val good = token("""{"v":1,"app":"$packageName","type":"pro","iat":1700000000}""")
        val parts = good.split('.')
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val changed = encoder.encodeToString("""{"v":1,"app":"$packageName","type":"pro","iat":9999999999}""".toByteArray())
        assertNull(LicenseVerifier.verify("UIP1.$changed.${parts[2]}", packageName, keys.public))
    }

    @Test
    fun `formatos invalidos no rompen`() {
        assertNull(LicenseVerifier.verify("", packageName, keys.public))
        assertNull(LicenseVerifier.verify("hola", packageName, keys.public))
        assertNull(LicenseVerifier.verify("UIP1.abc", packageName, keys.public))
        assertNull(LicenseVerifier.verify("UIP2.abc.def", packageName, keys.public))
        assertNull(LicenseVerifier.verify("UIP1.!!!.???", packageName, keys.public))
    }

    @Test
    fun `un tipo distinto de pro no vale`() {
        val code = token("""{"v":1,"app":"$packageName","type":"trial","iat":1700000000}""")
        assertNull(LicenseVerifier.verify(code, packageName, keys.public))
    }
}
