package com.jyan.nebulatv.data

/**
 * Historial corto de lo realmente reproducido, por perfil y por tipo.
 *
 * Solo se guardan identificadores estables (nunca URLs, usuarios, contraseñas
 * ni cabeceras). El último elemento reproducido queda primero, sin duplicados
 * y con un máximo de tres entradas por tipo.
 */
object RecentHistory {
    const val MAX = 3

    fun merge(existing: List<String>, id: String, max: Int = MAX): List<String> {
        if (max <= 0) return emptyList()
        if (id.isBlank()) return existing.filter { it.isNotBlank() }.distinct().take(max)
        return (listOf(id) + existing.filter { it.isNotBlank() && it != id })
            .distinct()
            .take(max)
    }
}
