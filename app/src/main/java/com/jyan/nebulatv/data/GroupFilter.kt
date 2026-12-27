package com.jyan.nebulatv.data

/** Utilidades puras de los gestores de grupos: sin Room ni Android. */
object GroupFilter {
    /**
     * Compara sin distinguir mayúsculas: «Deportes» y «deportes» son el mismo grupo.
     * Con [playlistId] también entiende la clave compuesta "playlistId::grupo"
     * (las entradas sin prefijo siguen aplicándose a todas las listas).
     */
    fun isHidden(name: String, hidden: Set<String>, playlistId: String = ""): Boolean {
        val composite = if (playlistId.isBlank()) null else "$playlistId::$name"
        return hidden.any {
            it.equals(name, ignoreCase = true) ||
                (composite != null && it.equals(composite, ignoreCase = true))
        }
    }

    /**
     * Cuenta (visibles, ocultos) sobre pares (idLista, nombre de grupo). Con idLista vacío solo valen
     * las claves sin prefijo; con idLista también la clave compuesta "idLista::grupo".
     */
    fun countVisibleHidden(rows: List<Pair<String, String>>, hidden: Set<String>): Pair<Int, Int> {
        val hiddenCount = rows.count { (playlistId, name) -> isHidden(name, hidden, playlistId) }
        return (rows.size - hiddenCount) to hiddenCount
    }

    /** Une variantes que solo difieren en mayúsculas/minúsculas y ordena alfabéticamente. */
    fun merge(rows: List<Pair<String, Int>>): List<GroupEntry> {
        val merged = LinkedHashMap<String, Pair<String, Int>>()
        rows.forEach { (rawName, count) ->
            val raw = rawName.ifBlank { "Sin grupo" }
            val key = raw.lowercase()
            val current = merged[key]
            merged[key] = if (current == null) raw to count else current.first to (current.second + count)
        }
        return merged.values
            .map { GroupEntry(it.first, it.second) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }
}
