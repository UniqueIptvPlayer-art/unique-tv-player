package com.jyan.nebulatv.data.db

/**
 * Orden del catálogo VOD compartido por la consulta Room y las pruebas SQLite.
 *
 * - NAME: por nombre.
 * - LIST: orden original del proveedor (por defecto).
 * - ADDED: fecha de incorporación, lo más nuevo primero.
 *
 * El item_key desempata siempre: dos páginas consecutivas no pueden repetir ni
 * saltarse una cartulina.
 */
object CatalogSortSql {
    const val ORDER_BY: String =
        "ORDER BY CASE :sort WHEN 'NAME' THEN i.name END COLLATE NOCASE ASC, " +
            "CASE :sort WHEN 'ADDED' THEN i.added_at END DESC, " +
            "CASE :sort WHEN 'LIST' THEN i.source_order END ASC, " +
            "i.name COLLATE NOCASE ASC, i.item_key ASC"

    /** Valores permitidos; cualquier otro cae en el orden de lista. */
    fun normalize(sort: String): String = when (sort.uppercase()) {
        "NAME" -> "NAME"
        "ADDED" -> "ADDED"
        else -> "LIST"
    }
}
