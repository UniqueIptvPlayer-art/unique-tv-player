package com.jyan.nebulatv.data

/**
 * Clasificación legible de una medición de red. Cada prueba (conexión general
 * y servidor del proveedor) se clasifica por separado con sus propios datos.
 */
enum class ConnectionRating(val label: String) {
    VERY_GOOD("Muy buena"),
    GOOD("Buena"),
    NORMAL("Normal"),
    BAD("Mala"),
    VERY_BAD("Muy mala"),
}

/**
 * Conexión general a Internet: manda la velocidad de descarga medida y, como
 * matiz, el ping. Un ping desconocido (-1) no penaliza.
 */
fun rateConnection(downloadMbps: Float, pingMs: Long): ConnectionRating {
    if (downloadMbps <= 0f) return ConnectionRating.VERY_BAD
    val ping = pingMs.takeIf { it >= 0L }
    return when {
        downloadMbps >= 50f && (ping == null || ping <= 40L) -> ConnectionRating.VERY_GOOD
        downloadMbps >= 20f && (ping == null || ping <= 80L) -> ConnectionRating.GOOD
        downloadMbps >= 5f && (ping == null || ping <= 150L) -> ConnectionRating.NORMAL
        downloadMbps >= 1f || (ping != null && ping <= 400L) -> ConnectionRating.BAD
        else -> ConnectionRating.VERY_BAD
    }
}

/**
 * Servidor del proveedor: se puntúan por separado la latencia TCP (ping), el
 * tiempo de respuesta HTTP y el rendimiento real; la clasificación es su media.
 * Una métrica no medida no se inventa: cuenta como neutra.
 */
fun rateProvider(pingMs: Long, responseMs: Long, downloadMbps: Float): ConnectionRating {
    val pingScore = when {
        pingMs < 0L -> 2
        pingMs <= 40L -> 4
        pingMs <= 80L -> 3
        pingMs <= 150L -> 2
        pingMs <= 300L -> 1
        else -> 0
    }
    val responseScore = when {
        responseMs < 0L -> 2
        responseMs <= 300L -> 4
        responseMs <= 800L -> 3
        responseMs <= 1_500L -> 2
        responseMs <= 3_000L -> 1
        else -> 0
    }
    val speedScore = when {
        downloadMbps >= 25f -> 4
        downloadMbps >= 10f -> 3
        downloadMbps >= 4f -> 2
        downloadMbps >= 1f -> 1
        else -> 0
    }
    val average = (pingScore + responseScore + speedScore) / 3.0
    return when {
        average >= 3.5 -> ConnectionRating.VERY_GOOD
        average >= 2.75 -> ConnectionRating.GOOD
        average >= 1.75 -> ConnectionRating.NORMAL
        average >= 0.75 -> ConnectionRating.BAD
        else -> ConnectionRating.VERY_BAD
    }
}
