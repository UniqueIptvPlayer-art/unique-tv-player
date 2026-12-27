package com.jyan.nebulatv.ui

/** Orden único de prioridad del botón Atrás para mando, ratón y gesto del sistema. */
enum class BackTarget {
    CLOSE_KEYBOARD,
    CLOSE_MENU,
    CLOSE_DIALOG,
    EXIT_IMMERSIVE,
    PLAYER_TO_MINI,
    NAVIGATE_BACK,
    CONFIRM_EXIT,
}

fun resolveBackTarget(
    hasKeyboard: Boolean,
    hasMenu: Boolean,
    hasDialog: Boolean,
    immersive: Boolean,
    inPlayer: Boolean,
    canNavigateBack: Boolean,
): BackTarget = when {
    hasKeyboard -> BackTarget.CLOSE_KEYBOARD
    hasMenu -> BackTarget.CLOSE_MENU
    hasDialog -> BackTarget.CLOSE_DIALOG
    immersive -> BackTarget.EXIT_IMMERSIVE
    inPlayer -> BackTarget.PLAYER_TO_MINI
    canNavigateBack -> BackTarget.NAVIGATE_BACK
    else -> BackTarget.CONFIRM_EXIT
}
