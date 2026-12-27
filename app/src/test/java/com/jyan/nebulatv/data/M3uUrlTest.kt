package com.jyan.nebulatv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class M3uUrlTest {
    @Test
    fun `una direccion sin protocolo recibe http`() {
        assertEquals("http://proveedor.example:8080/lista.m3u", M3uUrl.normalize("  proveedor.example:8080/lista.m3u \n"))
        assertEquals("https://proveedor.example/a.m3u", M3uUrl.normalize("https://proveedor.example/a.m3u"))
        assertEquals("", M3uUrl.normalize("   "))
    }

    @Test
    fun `un enlace get_php contiene la cuenta xtream`() {
        val account = M3uUrl.xtreamAccount("proveedor.example:8080/get.php?username=ana&password=c1ave&type=m3u_plus")!!
        assertEquals("http://proveedor.example:8080", account.server)
        assertEquals("ana", account.username)
        assertEquals("c1ave", account.password)
    }

    @Test
    fun `otros enlaces no se convierten`() {
        assertNull(M3uUrl.xtreamAccount("http://proveedor.example/lista.m3u"))
        assertNull(M3uUrl.xtreamAccount("http://proveedor.example/get.php?type=m3u_plus"))
    }
}
