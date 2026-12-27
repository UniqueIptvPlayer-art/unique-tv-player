package com.jyan.nebulatv.player

/**
 * Decide CUÁNDO se puede aplicar un salto de reanudación.
 *
 * Reglas que evitan el «Conectando» eterno y los saltos dobles:
 * - Nunca se salta antes de que ExoPlayer informe de una línea de tiempo
 *   preparada.
 * - Un mismo intento de preparación produce como máximo un salto.
 * - Un reintento o un cambio de mirror rearma el salto pendiente sin perderlo.
 * - Si el contenido no permite buscar, se rinde de forma honesta.
 * - Mientras hay un salto pendiente no se guarda progreso parcial que pueda
 *   pisar la posición válida del usuario.
 *
 * Sin dependencias de Android: se prueba con JUnit normal.
 */
class ResumeSeekCoordinator {
    /** Milisegundos pendientes; 0 = nada que reanudar. */
    var pendingMs: Long = 0L
        private set

    /** true cuando ya no hay nada pendiente (aplicado, descartado o inexistente). */
    var resolved: Boolean = true
        private set

    /** true cuando ya se emitió el salto de este intento. */
    var issued: Boolean = false
        private set

    val hasPending: Boolean get() = pendingMs > 0L && !resolved

    /** Nueva reproducción (no un reintento). */
    fun start(resumeMs: Long) {
        pendingMs = if (resumeMs > 0L) resumeMs else 0L
        resolved = pendingMs <= 0L
        issued = false
    }

    /** Reintento, mirror o cambio de decodificador: conserva lo pendiente. */
    fun onRetry() {
        issued = false
    }

    /** Reanudar desde una posición ya conocida (p. ej. tras reconectar). */
    fun arm(positionMs: Long) {
        pendingMs = if (positionMs > 1_000L) positionMs else 0L
        resolved = pendingMs <= 0L
        issued = false
    }

    /** Posición que debe pedirse en el siguiente prepare. */
    fun resumeForRetry(currentPosition: Long): Long =
        if (hasPending) pendingMs else currentPosition.coerceAtLeast(0L)

    sealed interface Decision {
        data object None : Decision
        data class Seek(val positionMs: Long) : Decision
        /** No se puede reanudar; se informa una sola vez y se sigue desde el inicio. */
        data class GiveUp(val reason: String) : Decision
    }

    /**
     * Llamar solo cuando el reproductor esté READY (línea de tiempo preparada).
     * [seekable] es la capacidad real declarada por el medio.
     */
    fun onTimelineReady(durationMs: Long, seekable: Boolean): Decision {
        if (!hasPending || issued) return Decision.None
        if (!seekable) {
            giveUp()
            return Decision.GiveUp("Este contenido no permite reanudar; se reproduce desde el inicio.")
        }
        if (durationMs > 0L && pendingMs >= durationMs - 1_000L) {
            giveUp()
            return Decision.GiveUp("El progreso guardado está al final; se reproduce desde el inicio.")
        }
        issued = true
        return Decision.Seek(pendingMs)
    }

    /** El reproductor aceptó el salto. */
    fun onSeekApplied() {
        pendingMs = 0L
        resolved = true
        issued = true
    }

    /** Error permanente: no tiene sentido seguir intentando reanudar. */
    fun onPermanentFailure() {
        giveUp()
    }

    /** Tiempo de espera agotado sin línea de tiempo: se rinde con mensaje honesto. */
    fun onNoTimelineTimeout() {
        giveUp()
    }

    /**
     * Solo se guarda progreso si no hay un salto pendiente: así una posición
     * inicial (0 s) no sobrescribe el avance válido del usuario.
     */
    fun canSaveProgress(): Boolean = resolved || pendingMs <= 0L

    private fun giveUp() {
        pendingMs = 0L
        resolved = true
    }
}
