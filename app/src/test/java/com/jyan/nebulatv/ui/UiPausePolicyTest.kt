package com.jyan.nebulatv.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Entrar en Ajustes o subpantallas pausa el audio; nunca lo reanuda solo. */
class UiPausePolicyTest {

    @Test
    fun `ajustes y subpantallas pausan`() {
        listOf(
            Screen.SETTINGS,
            Screen.LISTS,
            Screen.PROFILES,
            Screen.RECORDINGS,
            Screen.SEARCH,
            Screen.EPG,
        ).forEach { assertTrue("$it debe pausar", UiPausePolicy.shouldPause(it)) }
    }

    @Test
    fun `el reproductor y el catalogo no pausan`() {
        listOf(Screen.PLAYER, Screen.HOME, Screen.LIVE, Screen.MOVIES, Screen.SERIES, Screen.MULTIVIEW)
            .forEach { assertFalse("$it no debe pausar", UiPausePolicy.shouldPause(it)) }
    }

    @Test
    fun `solo pausa si hay algo cargado y sonando`() {
        assertTrue(UiPausePolicy.shouldPause(Screen.SETTINGS, hasItem = true, playing = true))
        assertFalse(UiPausePolicy.shouldPause(Screen.SETTINGS, hasItem = false, playing = true))
        assertFalse(UiPausePolicy.shouldPause(Screen.SETTINGS, hasItem = true, playing = false))
        assertFalse(UiPausePolicy.shouldPause(Screen.MOVIES, hasItem = true, playing = true))
    }
}
