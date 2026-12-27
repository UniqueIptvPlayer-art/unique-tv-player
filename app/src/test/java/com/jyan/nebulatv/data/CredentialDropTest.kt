package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.AccountType
import com.jyan.nebulatv.data.model.Playlist
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Arrastrar y soltar credenciales Xtream: reparto de bloques, dato único,
 * selección de campo por coordenadas y persistencia tras cambiar de pantalla.
 */
class CredentialDropTest {

    private val serverBox = DropBox(0f, 0f, 600f, 80f)
    private val userBox = DropBox(0f, 100f, 600f, 180f)
    private val passBox = DropBox(0f, 200f, 600f, 280f)

    private fun boxes() = mapOf(
        CredentialField.SERVER to serverBox,
        CredentialField.USER to userBox,
        CredentialField.PASSWORD to passBox,
    )

    @After
    fun cleanRouter() {
        CredentialDropRouter.detach()
        CredentialDropRouter.clearFields()
    }

    @Test
    fun `un bloque completo se reparte en servidor usuario y contrasena`() {
        val draft = CredentialDraft()
        val result = draft.applyDrop("http://mi-proveedor.tv:8080 usuario1 clave1", CredentialField.SERVER)
        assertTrue(result.block)
        assertEquals("http://mi-proveedor.tv:8080", result.values[CredentialField.SERVER])
        assertEquals("usuario1", result.values[CredentialField.USER])
        assertEquals("clave1", result.values[CredentialField.PASSWORD])
        val applied = draft.with(result.values)
        assertEquals("http://mi-proveedor.tv:8080", applied.server)
        assertEquals("usuario1", applied.username)
        assertEquals("clave1", applied.password)
    }

    @Test
    fun `un bloque etiquetado sin servidor no inventa servidor`() {
        val result = CredentialDraft()
            .applyDrop("usuario: ana\ncontraseña: secreta", CredentialField.SERVER)
        assertTrue(result.block)
        assertEquals("ana", result.values[CredentialField.USER])
        assertEquals("secreta", result.values[CredentialField.PASSWORD])
        assertNull(result.values[CredentialField.SERVER])
    }

    @Test
    fun `un dato suelto se escribe solo en el campo de destino`() {
        listOf(CredentialField.SERVER, CredentialField.USER, CredentialField.PASSWORD).forEach { target ->
            val result = CredentialDraft().applyDrop("dato-suelto", target)
            assertFalse(result.block)
            assertEquals(mapOf(target to "dato-suelto"), result.values)
        }
    }

    @Test
    fun `soltar sobre usuario no toca servidor ni contrasena`() {
        val draft = CredentialDraft("http://servidor", "viejo", "secreta")
        val applied = draft.with(draft.applyDrop("nuevoUsuario", CredentialField.USER).values)
        assertEquals("http://servidor", applied.server)
        assertEquals("nuevoUsuario", applied.username)
        assertEquals("secreta", applied.password)
    }

    @Test
    fun `un texto vacio no cambia nada`() {
        val draft = CredentialDraft("s", "u", "p")
        val result = draft.applyDrop("   \n  ", CredentialField.SERVER)
        assertFalse(result.changed)
        assertTrue(result.values.isEmpty())
        assertEquals(draft, draft.with(result.values))
    }

    @Test
    fun `se indica si el valor ya estaba`() {
        val draft = CredentialDraft("s", "u", "p")
        val same = draft.applyDrop("u", CredentialField.USER)
        assertFalse(same.changed)
        val different = draft.applyDrop("otro", CredentialField.USER)
        assertTrue(different.changed)
    }

    @Test
    fun `por coordenadas gana el campo real y no un contenedor padre`() {
        val container = DropBox(0f, 0f, 1000f, 800f)
        val field = DropBox(10f, 10f, 300f, 60f)
        val map = mapOf(
            CredentialField.SERVER to container,
            CredentialField.USER to field,
        )
        assertEquals(CredentialField.USER, CredentialDrop.fieldAt(20f, 20f, map))
        // Fuera del campo pequeño pero dentro del contenedor: gana el contenedor.
        assertEquals(CredentialField.SERVER, CredentialDrop.fieldAt(500f, 500f, map))
        assertNull(CredentialDrop.fieldAt(-5f, -5f, map))
    }

    @Test
    fun `un rectangulo vacio no captura coordenadas`() {
        val empty = DropBox(10f, 10f, 10f, 10f)
        assertFalse(empty.isValid)
        assertNull(CredentialDrop.fieldAt(10f, 10f, mapOf(CredentialField.SERVER to empty)))
    }

    @Test
    fun `el router solo entrega cuando hay campo debajo y pantalla conectada`() {
        CredentialDropRouter.register(CredentialField.PASSWORD, passBox)
        var received: Pair<String, CredentialField>? = null
        CredentialDropRouter.attach { text, field -> received = text to field }

        assertTrue(CredentialDropRouter.handleDrop(50f, 250f, "clave"))
        assertEquals("clave" to CredentialField.PASSWORD, received)

        received = null
        // Fuera de las casillas: no se consume, el texto sigue su curso normal.
        assertFalse(CredentialDropRouter.handleDrop(50f, 500f, "otro"))
        assertNull(received)

        // Sin pantalla conectada no se consume nada.
        CredentialDropRouter.detach()
        assertFalse(CredentialDropRouter.handleDrop(50f, 250f, "tarde"))
        assertNull(received)
    }

    @Test
    fun `tras cambiar de pantalla y guardar los valores siguen intactos`() {
        val draft = CredentialDraft()
            .with(draftWith("http://host:25461 usuario clave").values)

        // «Cambio de pantalla»: se guarda un snapshot y se reconstruye el borrador.
        val snapshot = draft.snapshot()
        val restored = CredentialDraft.from(snapshot)
        assertEquals(draft, restored)

        // «Guardar»: la lista persistida lleva exactamente esos valores.
        val playlist = Playlist(
            id = "p1",
            name = "Cuenta",
            type = AccountType.XTREAM,
            server = restored.server,
            username = restored.username,
            password = restored.password,
        )
        assertEquals("http://host:25461", playlist.server)
        assertEquals("usuario", playlist.username)
        assertEquals("clave", playlist.password)
        // Nunca se imprime la contraseña.
        assertFalse(snapshot.toString().contains("clave"))
    }

    private fun draftWith(raw: String): CredentialAssignment =
        CredentialDraft().applyDrop(raw, CredentialField.SERVER)
}
