package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.PlaybackProgress

/**
 * Regla única de reanudación de VOD: solo se ofrece continuar si hay más de
 * 30 s vistos y menos del 95 % de la duración (cuando se conoce). Al final de
 * una reproducción el progreso se borra, así que nunca se reanuda desde el final.
 */
object ResumePolicy {
    const val MIN_RESUME_MS = 30_000L
    const val COMPLETE_FRACTION = 0.95

    fun validResumeMs(progress: PlaybackProgress?): Long {
        if (progress == null) return 0L
        if (progress.positionMs < MIN_RESUME_MS) return 0L
        if (progress.durationMs > 0 && progress.positionMs >= progress.durationMs * COMPLETE_FRACTION) return 0L
        return progress.positionMs
    }
}
