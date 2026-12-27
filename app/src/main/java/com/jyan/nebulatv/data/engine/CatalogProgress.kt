package com.jyan.nebulatv.data.engine

/** Estado de una generación, tal como se guarda en Room y se muestra en la UI. */
enum class GenerationState { PENDING, DOWNLOADING, VALIDATING, COMPLETED, FAILED, CANCELLED }

/** Sección del catálogo que se está procesando. */
enum class CatalogSection(val label: String) {
    CONNECTING("Conectando"),
    LIVE("TV en vivo"),
    MOVIES("Películas"),
    SERIES("Series"),
    M3U("Lista M3U"),
    EPG("Guía EPG"),
    FINISHING("Finalizando"),
}

/**
 * Progreso real del motor. Todos los campos proceden de la descarga en curso:
 * elementos recibidos, guardados, lotes, bytes y tiempos medidos. Nunca se
 * simula ni se interpola.
 */
data class CatalogProgress(
    val playlistId: String = "",
    val playlistName: String = "",
    val connectionType: String = "",
    val section: CatalogSection = CatalogSection.CONNECTING,
    val state: GenerationState = GenerationState.PENDING,
    val received: Long = 0L,
    val saved: Long = 0L,
    val batches: Int = 0,
    val startedAt: Long = 0L,
    val updatedAt: Long = 0L,
    val finishedAt: Long = 0L,
    val bytesRead: Long = 0L,
    val totalBytes: Long = -1L,
    val error: String = "",
    val validation: String = "",
    val previousAvailable: Boolean = false,
    val warnings: List<String> = emptyList(),
    val currentSectionSaved: Long = 0L,
    val currentSectionBatches: Int = 0,
    /** Elementos recibidos en la sección en curso (total conocido si aplica). */
    val currentSectionTotal: Long = 0L,
    /** Secciones ya terminadas y secciones totales (TV/Películas/Series). */
    val sectionsDone: Int = 0,
    val sectionsTotal: Int = 0,
) {
    val finished: Boolean
        get() = state == GenerationState.COMPLETED ||
            state == GenerationState.FAILED ||
            state == GenerationState.CANCELLED

    val elapsedMs: Long
        get() = when {
            startedAt <= 0L -> 0L
            finishedAt > 0L -> finishedAt - startedAt
            else -> (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
        }

    /** Velocidad real de elementos por segundo desde el inicio. */
    val itemsPerSecond: Double
        get() = elapsedMs.takeIf { it > 0L }?.let { received * 1000.0 / it } ?: 0.0

    /** Velocidad de red en bytes/s, solo si el servidor informó un tamaño fiable. */
    val bytesPerSecond: Double
        get() = elapsedMs.takeIf { it > 0L }?.let { bytesRead * 1000.0 / it } ?: 0.0

    /**
     * Porcentaje real 0..100 que se muestra junto a la barra:
     *  - 100 al completar.
     *  - por bytes descargados cuando el servidor informa del tamaño (suave).
     *  - por secciones terminadas cuando no hay tamaño (hitos reales: 0, 33… 100).
     * Nunca es un valor inventado: sale de contadores medidos.
     */
    val percent: Int?
        get() {
            if (state == GenerationState.COMPLETED) return 100
            if (totalBytes > 0L) return (bytesRead * 100 / totalBytes).toInt().coerceIn(0, 100)
            if (sectionsTotal > 0) return ((sectionsDone * 100) / sectionsTotal).coerceIn(0, 100)
            return null
        }

    /**
     * Tiempo restante estimado en ms, o null si aún no hay datos fiables.
     * Se calcula con la velocidad real: bytes descargados, elementos
     * guardados o porcentaje conocido, en ese orden.
     */
    val etaMs: Long?
        get() {
            if (finished) return 0L
            val elapsed = elapsedMs
            if (elapsed <= 0L) return null
            if (totalBytes > 0L && bytesRead > 0L) {
                val bytesPerMs = bytesRead.toDouble() / elapsed
                if (bytesPerMs > 0) return ((totalBytes - bytesRead).coerceAtLeast(0L) / bytesPerMs).toLong()
            }
            if (received > saved && saved > 0L) {
                val msPerItem = elapsed.toDouble() / saved
                return ((received - saved) * msPerItem).toLong()
            }
            val pct = percent
            if (pct != null && pct in 1..99) return elapsed * (100 - pct) / pct
            return null
        }

    val stateLabel: String
        get() = when (state) {
            GenerationState.PENDING -> "En cola"
            GenerationState.DOWNLOADING -> "Descargando"
            GenerationState.VALIDATING -> "Validando"
            GenerationState.COMPLETED -> "Completado"
            GenerationState.FAILED -> "Error"
            GenerationState.CANCELLED -> "Cancelado"
        }
}

/** Resultado de una actualización completa de una lista. */
data class CatalogOutcome(
    val playlistId: String,
    val success: Boolean,
    val cancelled: Boolean,
    val counts: Map<String, Int>,
    val warnings: List<String>,
    val error: String = "",
)
