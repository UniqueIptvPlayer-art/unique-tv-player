package com.jyan.nebulatv.util

import java.util.Locale

/**
 * Puntuación real y limpia ("7.5") a partir de lo que traiga el proveedor
 * (Xtream, M3U) o un metadato (TMDb/OMDb). Devuelve "" si falta, es 0, no es
 * numérica o está fuera de la escala 0..10: nunca se inventa una puntuación.
 */
fun cleanRating(raw: String): String {
    val text = raw.trim()
    if (text.isBlank()) return ""
    val match = Regex("""-?\d+(?:[.,]\d+)?""").find(text) ?: return ""
    val value = match.value.replace(',', '.').toFloatOrNull() ?: return ""
    if (value <= 0f || value > 10f) return ""
    return if (value % 1f == 0f) value.toInt().toString() else String.format(Locale.US, "%.1f", value)
}

/** Igual que [cleanRating] pero con la estrella, lista para una cartulina. */
fun ratingLabel(raw: String): String = cleanRating(raw).let { if (it.isBlank()) "" else "★ $it" }
