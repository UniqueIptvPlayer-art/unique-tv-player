package com.jyan.nebulatv.ui

/**
 * Política de audio al navegar.
 *
 * Entrar en Ajustes o en sus subpantallas (listas, perfiles, grabaciones,
 * búsqueda, guía) pausa el audio de inmediato. NO se detiene ni se recrea el
 * reproductor: la miniatura queda en pausa con el mismo ExoPlayer y vuelve a
 * estar disponible sin reconectar ni reanudar sola.
 */
object UiPausePolicy {
    private val paused = setOf(
        Screen.SETTINGS,
        Screen.LISTS,
        Screen.PROFILES,
        Screen.RECORDINGS,
        Screen.SEARCH,
        Screen.EPG,
    )

    fun shouldPause(target: Screen): Boolean = target in paused

    /** Solo se pausa si hay algo cargado; nunca se crea un reproductor nuevo. */
    fun shouldPause(target: Screen, hasItem: Boolean, playing: Boolean): Boolean =
        hasItem && playing && shouldPause(target)
}
