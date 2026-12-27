package com.jyan.nebulatv.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationBackTest {

    private fun resolve(
        keyboard: Boolean = false,
        menu: Boolean = false,
        dialog: Boolean = false,
        immersive: Boolean = false,
        player: Boolean = false,
        canGoBack: Boolean = false,
    ) = resolveBackTarget(keyboard, menu, dialog, immersive, player, canGoBack)

    @Test
    fun `el teclado y los dialogos se cierran antes de navegar`() {
        assertEquals(BackTarget.CLOSE_KEYBOARD, resolve(keyboard = true, player = true))
        assertEquals(BackTarget.CLOSE_MENU, resolve(menu = true))
        assertEquals(BackTarget.CLOSE_DIALOG, resolve(dialog = true))
    }

    @Test
    fun `atras sale primero del modo inmersivo`() {
        assertEquals(BackTarget.EXIT_IMMERSIVE, resolve(immersive = true, player = true))
    }

    @Test
    fun `en el reproductor vuelve a la pantalla anterior en miniatura`() {
        assertEquals(BackTarget.PLAYER_TO_MINI, resolve(player = true, canGoBack = true))
    }

    @Test
    fun `con pila navega y en la raiz pide confirmacion de salida`() {
        assertEquals(BackTarget.NAVIGATE_BACK, resolve(canGoBack = true))
        assertEquals(BackTarget.CONFIRM_EXIT, resolve(canGoBack = false))
    }
}
