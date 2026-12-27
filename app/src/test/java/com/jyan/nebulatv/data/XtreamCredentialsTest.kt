package com.jyan.nebulatv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XtreamCredentialsTest {

    @Test
    fun `url get php con usuario y contrasena en la query`() {
        val c = XtreamCredentialsParser.parse(
            "http://proveedor.example:8080/get.php?username=juan&password=secreto&type=m3u_plus",
        )
        assertEquals("http://proveedor.example:8080", c.server)
        assertEquals("juan", c.username)
        assertEquals("secreto", c.password)
        assertTrue(c.complete)
    }

    @Test
    fun `url con credenciales embebidas`() {
        val c = XtreamCredentialsParser.parse("http://juan:secreto@proveedor.example:2095/player_api.php")
        assertEquals("http://proveedor.example:2095", c.server)
        assertEquals("juan", c.username)
        assertEquals("secreto", c.password)
    }

    @Test
    fun `bloque etiquetado en varias lineas`() {
        val c = XtreamCredentialsParser.parse(
            """
            Servidor: http://proveedor.example:8080
            Usuario: juan
            Contraseña: secreto
            """.trimIndent(),
        )
        assertEquals("http://proveedor.example:8080", c.server)
        assertEquals("juan", c.username)
        assertEquals("secreto", c.password)
    }

    @Test
    fun `bloque con url y dos lineas sueltas`() {
        val c = XtreamCredentialsParser.parse("http://proveedor.example:8080\njuan\nsecreto")
        assertEquals("http://proveedor.example:8080", c.server)
        assertEquals("juan", c.username)
        assertEquals("secreto", c.password)
    }

    @Test
    fun `bloque json`() {
        val c = XtreamCredentialsParser.parse("""{"server":"http://proveedor.example:8080","username":"juan","password":"secreto"}""")
        assertEquals("http://proveedor.example:8080", c.server)
        assertEquals("juan", c.username)
        assertEquals("secreto", c.password)
    }

    @Test
    fun `host y puerto sin esquema se normalizan`() {
        val c = XtreamCredentialsParser.parse("proveedor.example:8080 juan secreto")
        assertEquals("http://proveedor.example:8080", c.server)
        assertEquals("juan", c.username)
        assertEquals("secreto", c.password)
    }

    @Test
    fun `una url sola no inventa usuario ni contrasena`() {
        val c = XtreamCredentialsParser.parse("http://proveedor.example:8080")
        assertEquals("http://proveedor.example:8080", c.server)
        assertEquals("", c.username)
        assertEquals("", c.password)
        assertFalse(c.complete)
    }

    @Test
    fun `un unico dato no se reparte`() {
        val c = XtreamCredentialsParser.parse("juan")
        assertEquals(1, c.componentCount)
        assertEquals("juan", c.username)
    }

    @Test
    fun `la contrasena nunca aparece al imprimir`() {
        val c = XtreamCredentials(server = "http://x", username = "u", password = "secreto")
        assertFalse(c.toString().contains("secreto"))
    }
}
