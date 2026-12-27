package com.jyan.nebulatv.util

/**
 * Pone el género que trae el proveedor («Horror», «Terror», «Acción», «Action»…) en el idioma
 * elegido para la interfaz. Solo traduce los géneros conocidos; cualquier otra etiqueta se
 * deja tal cual, nunca se inventa un género.
 */
object GenreNames {
    /** Sinónimo en minúsculas -> clave española de la tabla de traducciones. */
    private val canonical: Map<String, String> = buildMap {
        fun add(key: String, vararg names: String) = names.forEach { put(it, key) }
        add("Acción", "acción", "accion", "action")
        add("Aventura", "aventura", "adventure")
        add("Animación", "animación", "animacion", "animation", "animado")
        add("Comedia", "comedia", "comedy")
        add("Crimen", "crimen", "crime")
        add("Documental", "documental", "documentary")
        add("Drama", "drama")
        add("Familia", "familia", "family")
        add("Fantasía", "fantasía", "fantasia", "fantasy")
        add("Terror", "terror", "horror")
        add("Misterio", "misterio", "mystery")
        add("Música", "música", "musica", "music")
        add("Romance", "romance", "romántico", "romantico", "romantic")
        add("Ciencia ficción", "ciencia ficción", "ciencia ficcion", "science fiction", "sci-fi", "sci fi")
        add("Suspense", "suspense", "thriller")
        add("Guerra", "guerra", "war", "bélica", "belica")
        add("Western", "western")
        add("Historia", "historia", "history")
        add("Biografía", "biografía", "biografia", "biography")
        add("Infantil", "infantil", "kids")
        add("Deportes", "deporte", "deportes", "sport", "sports")
        add("Musical", "musical")
        add("Noticias", "noticias", "news")
        add("Corto", "corto", "short")
        add("Catástrofe", "catástrofe", "catastrofe", "disaster")
    }

    /** «Horror, Thriller» -> «Terror, Suspense» (es) / «Horror, Thriller» (en) / «Horreur, Thriller» (fr). */
    fun localize(raw: String): String {
        if (raw.isBlank()) return raw
        return raw.split(",").joinToString(", ") { part ->
            val label = part.trim()
            val key = canonical[label.lowercase()]
            if (key == null) label else tr(key)
        }
    }
}
