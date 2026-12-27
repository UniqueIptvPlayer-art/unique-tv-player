package com.jyan.nebulatv.data

/** Utilidades puras para la URL de una lista M3U remota. */
object M3uUrl {
    /** Quita espacios y añade `http://` si se escribió la dirección sin protocolo. */
    fun normalize(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.isEmpty() || trimmed.contains("://")) trimmed else "http://$trimmed"
    }

    /**
     * Cuenta Xtream contenida en un enlace `.../get.php?username=..&password=..`, o null.
     * Sirve de respaldo cuando el panel bloquea la descarga M3U pero sí atiende Xtream Codes.
     */
    fun xtreamAccount(url: String): XtreamCredentials? {
        val full = normalize(url)
        if (!full.substringBefore('?').endsWith("/get.php", ignoreCase = true)) return null
        return runCatching { XtreamCredentialsParser.parse(full) }.getOrNull()?.takeIf { it.complete }
    }
}
