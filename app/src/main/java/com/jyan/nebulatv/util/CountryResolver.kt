package com.jyan.nebulatv.util

/**
 * Detección de país basada en el mapa central [CountryMapper].
 * Se conserva esta fachada para no tocar los puntos donde ya se usaba.
 */
object CountryResolver {
    const val OTHER = CountryMapper.OTHER

    fun detect(
        hint: String,
        group: String,
        name: String,
        tvgId: String = "",
        useNameKeywords: Boolean = true,
    ): CountryMapper.Info = CountryMapper.detect(hint, group, name, tvgId, useNameKeywords)

    fun resolve(
        hint: String,
        group: String,
        name: String,
        tvgId: String = "",
        useNameKeywords: Boolean = true,
    ): String = detect(hint, group, name, tvgId, useNameKeywords).name

    fun codeOf(country: String): String =
        CountryMapper.codeForName(country) ?: CountryMapper.canonicalCode(country) ?: "··"

    fun flagOf(country: String): String = CountryMapper.flagForName(country)

    /** Quita el prefijo de país de una categoría: "ES | DEPORTES" -> "DEPORTES". */
    fun cleanGroup(group: String): String {
        var text = group.trim()
        val bracketPrefix = Regex("""^\s*[\[\(\|]\s*([A-Za-z]{2,5})\s*[\]\)\|]\s*""")
        val dashPrefix = Regex("""^\s*([A-Za-z]{2,5})\s*(?:[-–—:|/»]\s*)+""")
        val bracket = bracketPrefix.find(text)
        if (bracket != null && CountryMapper.canonicalCode(bracket.groupValues[1]) != null) {
            text = text.substring(bracket.range.last + 1)
        } else {
            val dash = dashPrefix.find(text)
            if (dash != null && CountryMapper.canonicalCode(dash.groupValues[1]) != null) {
                text = text.substring(dash.range.last + 1)
            }
        }
        text = text.trim().trim('|', '-', ':', '·', '»', ' ').trim()
            .replace(Regex("""\s{2,}"""), " ")
        return text.ifBlank { group.trim().ifBlank { "General" } }
    }
}
