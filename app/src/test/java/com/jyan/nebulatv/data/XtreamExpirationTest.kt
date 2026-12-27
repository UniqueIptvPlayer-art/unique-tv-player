package com.jyan.nebulatv.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class XtreamExpirationTest {
    private fun account(json: String) = Json.parseToJsonElement(json).jsonObject

    @Test
    fun `exp_date en segundos se convierte a milisegundos`() {
        val result = XtreamApi.parseExpiration(account("""{"exp_date":"1893456000"}"""))
        assertEquals(1_893_456_000_000L, result)
    }

    @Test
    fun `exp_date con fecha legible se interpreta en UTC`() {
        val result = XtreamApi.parseExpiration(account("""{"exp_date":"2030-01-01 00:00:00"}"""))
        assertEquals(1_893_456_000_000L, result)
    }

    @Test
    fun `cuenta sin vencimiento devuelve null y no inventa fecha`() {
        assertNull(XtreamApi.parseExpiration(account("""{"status":"Active"}""")))
        assertNull(XtreamApi.parseExpiration(account("""{"exp_date":"0"}""")))
        assertNull(XtreamApi.parseExpiration(account("""{"exp_date":null}""")))
        assertNull(XtreamApi.parseExpiration(account("""{"exp_date":"null"}""")))
    }

    @Test
    fun `texto no reconocido devuelve null`() {
        assertNull(XtreamApi.parseExpiration(account("""{"exp_date":"no disponible"}""")))
    }
}
