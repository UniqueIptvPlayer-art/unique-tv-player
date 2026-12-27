package com.jyan.nebulatv.data

import java.net.URI

/** Credenciales Xtream detectadas en un texto pegado o arrastrado. */
data class XtreamCredentials(
    val server: String = "",
    val username: String = "",
    val password: String = "",
) {
    val componentCount: Int
        get() = listOf(server, username, password).count { it.isNotBlank() }

    val complete: Boolean
        get() = server.isNotBlank() && username.isNotBlank() && password.isNotBlank()

    /** Nunca se imprime la contraseña. */
    override fun toString(): String = "XtreamCredentials(server=$server, username=$username, password=***)"
}

/**
 * Interpreta un bloque de credenciales Xtream sin adivinar de más:
 * - URL con credenciales (`http://u:p@host:port`, `get.php?username=..&password=..`).
 * - Campos etiquetados (`Servidor: ...`, `Usuario: ...`, `Contraseña: ...`).
 * - Líneas o tokens sueltos en el orden servidor, usuario, contraseña.
 *
 * Solo devuelve lo que puede identificar; el texto individual lo decide la UI.
 * No registra ni expone las credenciales.
 */
object XtreamCredentialsParser {
    private val urlRegex = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val labelledRegex = Regex(
        """(?i)\b(servidor|server|host|url|usuario|username|user|login|contrase\S*|password|pass|clave)\b["']?\s*[:=]\s*("[^"]*"|'[^']*'|[^\s,;|]+)""",
    )

    fun parse(raw: String): XtreamCredentials {
        var text = raw.trim()
        if (text.isEmpty()) return XtreamCredentials()
        var server = ""
        var user = ""
        var pass = ""

        urlRegex.find(text)?.let { match ->
            val url = match.value
            text = text.replace(url, " ")
            val uri = runCatching { URI(url) }.getOrNull()
            if (uri != null) {
                val host = uri.host
                if (!host.isNullOrBlank()) {
                    server = buildString {
                        append(uri.scheme?.lowercase() ?: "http")
                        append("://")
                        append(host)
                        if (uri.port > 0) append(":").append(uri.port)
                    }
                }
                uri.userInfo?.split(":", limit = 2)?.let { parts ->
                    if (parts.isNotEmpty() && parts[0].isNotBlank()) user = parts[0]
                    if (parts.size > 1 && parts[1].isNotBlank()) pass = parts[1]
                }
                queryPairs(uri.rawQuery).forEach { (key, value) ->
                    when (key.lowercase()) {
                        "username", "user", "login" -> if (user.isBlank()) user = value
                        "password", "pass", "clave" -> if (pass.isBlank()) pass = value
                    }
                }
            }
        }

        val labelled = labelledRegex.findAll(text).toList()
        labelled.forEach { match ->
            val key = match.groupValues[1].lowercase()
            val value = match.groupValues[2].trim('"', '\'', ',', ';')
            if (value.isBlank()) return@forEach
            when {
                key.startsWith("serv") || key == "server" || key == "host" || key == "url" ->
                    if (server.isBlank()) server = normalizeServer(value)
                key.startsWith("user") || key == "usuario" || key == "login" -> if (user.isBlank()) user = value
                key.startsWith("pass") || key == "clave" || key.startsWith("contrase") ->
                    if (pass.isBlank()) pass = value
            }
        }
        labelled.forEach { text = text.replace(it.value, " ") }

        val tokens = text.split(Regex("""[\s,;|]+"""))
            .map { it.trim('"', '\'', ',', ';') }
            .filter { it.isNotBlank() && it != "-" }
        tokens.forEach { token ->
            when {
                server.isBlank() && looksLikeServer(token) -> server = normalizeServer(token)
                user.isBlank() && !token.contains("://") -> user = token
                pass.isBlank() && !token.contains("://") -> pass = token
            }
        }
        return XtreamCredentials(server, user, pass)
    }

    private fun looksLikeServer(token: String): Boolean =
        token.startsWith("http://", true) || token.startsWith("https://", true) ||
            token.contains('.') || token.matches(Regex("""[\w.-]+:\d{2,5}"""))

    private fun normalizeServer(value: String): String {
        val trimmed = value.trim().trimEnd('/')
        return when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            trimmed.isBlank() -> ""
            else -> "http://$trimmed"
        }
    }

    private fun queryPairs(query: String?): List<Pair<String, String>> {
        if (query.isNullOrBlank()) return emptyList()
        return query.split('&').mapNotNull { part ->
            val key = part.substringBefore('=', "").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val value = part.substringAfter('=', "")
            key to java.net.URLDecoder.decode(value, "UTF-8")
        }
    }
}
