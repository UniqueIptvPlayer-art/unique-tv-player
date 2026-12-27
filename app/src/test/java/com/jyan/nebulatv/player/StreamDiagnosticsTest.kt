package com.jyan.nebulatv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamDiagnosticsTest {

    @Test
    fun `la url se redacta sin usuario contrasena ni query`() {
        val raw = "http://servidor.example:8080/live/juan/secreto/12345.ts?token=abc123&user=juan"
        val safe = StreamProbe.redactUrl(raw)
        assertEquals("http://servidor.example:8080/…/12345.ts", safe)
        assertFalse(safe.contains("juan"))
        assertFalse(safe.contains("secreto"))
        assertFalse(safe.contains("token"))
        assertFalse(safe.contains("abc123"))
    }

    @Test
    fun `una url corta conserva su unico segmento`() {
        assertEquals("https://host.example/manifest.m3u8", StreamProbe.redactUrl("https://host.example/manifest.m3u8?x=1"))
    }

    @Test
    fun `los mensajes de error no filtran credenciales`() {
        val message = "Unable to connect to http://host/live/usuario/clave/9.ts after 8 s"
        val clean = StreamProbe.sanitizeMessage(message)
        assertFalse(clean.contains("usuario"))
        assertFalse(clean.contains("clave"))
        assertTrue(clean.contains("host"))
        assertTrue(clean.contains("9.ts"))
    }

    @Test
    fun `una url invalida no rompe la redaccion`() {
        assertEquals("(URL no válida)", StreamProbe.redactUrl("no es una url"))
    }
}
