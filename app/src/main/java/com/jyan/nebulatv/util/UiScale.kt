package com.jyan.nebulatv.util

/**
 * Factor de escala de toda la interfaz.
 *
 * Cada TV box informa de una densidad y un tamaño de pantalla distintos; con
 * [AUTO] se reduce la interfaz en pantallas pequeñas (en dp) para que el texto
 * no quede enorme ni recortado. El usuario puede forzar el tamaño en Ajustes.
 */
fun uiScaleFactor(choice: String, screenWidthDp: Int): Float = when (choice) {
    "MUY_PEQUENO" -> 0.70f
    "PEQUENO" -> 0.85f
    "MEDIO" -> 1.00f
    "GRANDE" -> 1.15f
    "MUY_GRANDE" -> 1.30f
    else -> when {
        screenWidthDp < 700 -> 0.70f
        screenWidthDp < 1000 -> 0.85f
        else -> 1.00f
    }
}
