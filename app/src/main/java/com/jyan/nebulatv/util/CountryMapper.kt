package com.jyan.nebulatv.util

import java.text.Normalizer
import java.util.Locale

/**
 * Mapa central de países: código ISO -> nombre en español + bandera.
 *
 * Se usa para clasificar canales y VOD por el campo country del servidor,
 * por group-title/category_name y por el nombre del canal. Si un contenido
 * no contiene ningún código ni nombre de país, queda en "Otros países".
 */
object CountryMapper {
    const val OTHER = "Otros países"

    data class Info(val code: String, val name: String) {
        val flag: String get() = flagForCode(code)
    }

    private val names: Map<String, String> = linkedMapOf(
        "ES" to "España",
        "DE" to "Alemania",
        "IT" to "Italia",
        "US" to "Estados Unidos",
        "GB" to "Reino Unido",
        "FR" to "Francia",
        "PT" to "Portugal",
        "MX" to "México",
        "AR" to "Argentina",
        "BR" to "Brasil",
        "CO" to "Colombia",
        "CA" to "Canadá",
        "NL" to "Países Bajos",
        "BE" to "Bélgica",
        "CH" to "Suiza",
        "AT" to "Austria",
        "IE" to "Irlanda",
        "SE" to "Suecia",
        "NO" to "Noruega",
        "DK" to "Dinamarca",
        "FI" to "Finlandia",
        "IS" to "Islandia",
        "PL" to "Polonia",
        "CZ" to "Chequia",
        "SK" to "Eslovaquia",
        "HU" to "Hungría",
        "RO" to "Rumanía",
        "BG" to "Bulgaria",
        "GR" to "Grecia",
        "HR" to "Croacia",
        "SI" to "Eslovenia",
        "RS" to "Serbia",
        "BA" to "Bosnia y Herzegovina",
        "ME" to "Montenegro",
        "MK" to "Macedonia del Norte",
        "AL" to "Albania",
        "RU" to "Rusia",
        "UA" to "Ucrania",
        "BY" to "Bielorrusia",
        "LT" to "Lituania",
        "LV" to "Letonia",
        "EE" to "Estonia",
        "MD" to "Moldavia",
        "TR" to "Turquía",
        "CY" to "Chipre",
        "MT" to "Malta",
        "LU" to "Luxemburgo",
        "MC" to "Mónaco",
        "AD" to "Andorra",
        "LI" to "Liechtenstein",
        "SM" to "San Marino",
        "VA" to "Vaticano",
        "GI" to "Gibraltar",
        "CL" to "Chile",
        "PE" to "Perú",
        "VE" to "Venezuela",
        "EC" to "Ecuador",
        "UY" to "Uruguay",
        "PY" to "Paraguay",
        "BO" to "Bolivia",
        "CU" to "Cuba",
        "DO" to "República Dominicana",
        "PR" to "Puerto Rico",
        "GT" to "Guatemala",
        "CR" to "Costa Rica",
        "PA" to "Panamá",
        "HN" to "Honduras",
        "SV" to "El Salvador",
        "NI" to "Nicaragua",
        "HT" to "Haití",
        "JM" to "Jamaica",
        "TT" to "Trinidad y Tobago",
        "BS" to "Bahamas",
        "BB" to "Barbados",
        "BZ" to "Belice",
        "GY" to "Guyana",
        "SR" to "Surinam",
        "AU" to "Australia",
        "NZ" to "Nueva Zelanda",
        "JP" to "Japón",
        "CN" to "China",
        "KR" to "Corea del Sur",
        "KP" to "Corea del Norte",
        "IN" to "India",
        "PK" to "Pakistán",
        "BD" to "Bangladés",
        "LK" to "Sri Lanka",
        "NP" to "Nepal",
        "TH" to "Tailandia",
        "VN" to "Vietnam",
        "PH" to "Filipinas",
        "ID" to "Indonesia",
        "MY" to "Malasia",
        "SG" to "Singapur",
        "HK" to "Hong Kong",
        "TW" to "Taiwán",
        "MN" to "Mongolia",
        "KZ" to "Kazajistán",
        "UZ" to "Uzbekistán",
        "AF" to "Afganistán",
        "IR" to "Irán",
        "IQ" to "Irak",
        "IL" to "Israel",
        "SA" to "Arabia Saudí",
        "AE" to "Emiratos Árabes Unidos",
        "QA" to "Catar",
        "KW" to "Kuwait",
        "BH" to "Baréin",
        "OM" to "Omán",
        "YE" to "Yemen",
        "JO" to "Jordania",
        "LB" to "Líbano",
        "SY" to "Siria",
        "PS" to "Palestina",
        "EG" to "Egipto",
        "MA" to "Marruecos",
        "DZ" to "Argelia",
        "TN" to "Túnez",
        "LY" to "Libia",
        "SD" to "Sudán",
        "ET" to "Etiopía",
        "KE" to "Kenia",
        "NG" to "Nigeria",
        "GH" to "Ghana",
        "ZA" to "Sudáfrica",
        "SN" to "Senegal",
        "CI" to "Costa de Marfil",
        "CM" to "Camerún",
        "UG" to "Uganda",
        "TZ" to "Tanzania",
        "ZW" to "Zimbabue",
        "MZ" to "Mozambique",
        "AO" to "Angola",
        "MU" to "Mauricio",
        "MG" to "Madagascar",
    )

    /** Alias habituales de los proveedores. */
    private val aliases: Map<String, String> = mapOf(
        "UK" to "GB",
        "USA" to "US",
        "LAT" to "",
        "LATAM" to "",
        "LATINO" to "",
        "EU" to "",
        "EUROPE" to "",
        "EUROPA" to "",
    )

    private val keywords: List<Pair<String, String>> = listOf(
        "espana" to "ES", "spain" to "ES", "spanish" to "ES",
        "alemania" to "DE", "germany" to "DE", "deutschland" to "DE", "german" to "DE",
        "italia" to "IT", "italy" to "IT", "italian" to "IT",
        "estados unidos" to "US", "united states" to "US", "usa" to "US", "u s a" to "US", "american" to "US",
        "reino unido" to "GB", "united kingdom" to "GB", "inglaterra" to "GB", "england" to "GB", "britain" to "GB", "british" to "GB",
        "francia" to "FR", "france" to "FR", "french" to "FR",
        "portugal" to "PT", "portuguese" to "PT",
        "mexico" to "MX", "mexican" to "MX",
        "argentina" to "AR", "argentino" to "AR",
        "brasil" to "BR", "brazil" to "BR", "brazilian" to "BR",
        "colombia" to "CO",
        "canada" to "CA", "canadian" to "CA",
        "paises bajos" to "NL", "holanda" to "NL", "netherlands" to "NL", "dutch" to "NL",
        "belgica" to "BE", "belgium" to "BE", "belgian" to "BE",
        "suiza" to "CH", "switzerland" to "CH", "swiss" to "CH",
        "austria" to "AT", "austrian" to "AT",
        "irlanda" to "IE", "ireland" to "IE", "irish" to "IE",
        "suecia" to "SE", "sweden" to "SE", "swedish" to "SE",
        "noruega" to "NO", "norway" to "NO", "norwegian" to "NO",
        "dinamarca" to "DK", "denmark" to "DK", "danish" to "DK",
        "finlandia" to "FI", "finland" to "FI", "finnish" to "FI",
        "polonia" to "PL", "poland" to "PL", "polish" to "PL",
        "chequia" to "CZ", "czech" to "CZ",
        "eslovaquia" to "SK", "slovakia" to "SK",
        "hungria" to "HU", "hungary" to "HU",
        "rumania" to "RO", "romania" to "RO",
        "bulgaria" to "BG",
        "grecia" to "GR", "greece" to "GR", "greek" to "GR",
        "croacia" to "HR", "croatia" to "HR",
        "serbia" to "RS",
        "albania" to "AL",
        "rusia" to "RU", "russia" to "RU", "russian" to "RU",
        "ucrania" to "UA", "ukraine" to "UA",
        "turquia" to "TR", "turkey" to "TR", "turkish" to "TR",
        "chile" to "CL", "peru" to "PE", "venezuela" to "VE", "ecuador" to "EC",
        "uruguay" to "UY", "paraguay" to "PY", "bolivia" to "BO", "cuba" to "CU",
        "republica dominicana" to "DO", "puerto rico" to "PR",
        "guatemala" to "GT", "costa rica" to "CR", "panama" to "PA", "honduras" to "HN",
        "el salvador" to "SV", "nicaragua" to "NI",
        "australia" to "AU", "nueva zelanda" to "NZ", "new zealand" to "NZ",
        "japon" to "JP", "japan" to "JP", "japanese" to "JP",
        "china" to "CN", "chinese" to "CN",
        "corea" to "KR", "korea" to "KR", "korean" to "KR",
        "india" to "IN", "indian" to "IN",
        "pakistan" to "PK", "tailandia" to "TH", "thailand" to "TH",
        "filipinas" to "PH", "philippines" to "PH",
        "arabia saudi" to "SA", "saudi" to "SA",
        "emiratos arabes" to "AE", "emirates" to "AE",
        "marruecos" to "MA", "morocco" to "MA",
        "argelia" to "DZ", "algeria" to "DZ",
        "tunez" to "TN", "tunisia" to "TN",
        "egipto" to "EG", "egypt" to "EG",
        "israel" to "IL", "iran" to "IR", "irak" to "IQ", "iraq" to "IQ",
        "sudafrica" to "ZA", "south africa" to "ZA",
        "latinoamerica" to "", "latino" to "", "latam" to "",
    ).sortedByDescending { it.first.length }

    private val accents = Regex("\\p{M}+")
    private val nonAlnum = Regex("[^a-z0-9]+")
    private val token = Regex("(?<![A-Za-z0-9])([A-Za-z]{2,5})(?![A-Za-z0-9])")
    private val isoCodes: Set<String> by lazy { Locale.getISOCountries().toSet() }
    private val groupCache = HashMap<String, String>()

    fun norm(text: String): String {
        val plain = Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(accents, "")
            .lowercase(Locale.ROOT)
        return plain.replace(nonAlnum, " ").trim()
    }

    fun canonicalCode(raw: String?): String? {
        val value = raw?.trim()?.uppercase(Locale.ROOT) ?: return null
        if (value.isBlank()) return null
        aliases[value]?.let { mapped ->
            if (mapped.isBlank()) return null
            return mapped
        }
        if (value in names) return value
        if (value.length == 2 && value in isoCodes) return value
        return null
    }

    fun nameForCode(raw: String?): String? {
        val code = canonicalCode(raw) ?: return null
        names[code]?.let { return it }
        if (code.length == 2 && code in isoCodes) {
            val display = Locale("es", code).getDisplayCountry(Locale("es"))
            if (display.isNotBlank() && !display.equals(code, true)) return display
        }
        return null
    }

    fun flagForCode(raw: String?): String {
        val code = canonicalCode(raw)
        if (code == null) return "🌐"
        if (code.length != 2) return "🌎"
        val first = Character.toChars(0x1F1E6 + (code[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (code[1] - 'A'))
        return String(first) + String(second)
    }

    fun flagForName(name: String): String = flagForCode(codeForName(name))

    fun codeForName(name: String): String? {
        val raw = name.trim()
        if (raw.isBlank()) return null
        canonicalCode(raw)?.let { return it }
        val normalized = norm(raw)
        if (normalized.isBlank()) return null
        names.entries.firstOrNull { norm(it.value) == normalized }?.let { return it.key }
        keywords.firstOrNull { (key, _) -> key == normalized && key.isNotBlank() }?.let { return it.second }
        return null
    }

    fun isCountryOnly(text: String): Boolean {
        val normalized = norm(text)
        if (normalized.isBlank()) return false
        if (canonicalCode(text) != null) return true
        return names.values.any { norm(it) == normalized } ||
            keywords.any { (key, _) -> key.isNotBlank() && key == normalized }
    }

    fun display(name: String): String {
        val clean = name.ifBlank { OTHER }
        if (clean == OTHER) return "🌐 $OTHER"
        return "${flagForName(clean)} $clean"
    }

    private fun fromHint(hint: String): Info? {
        if (hint.isBlank()) return null
        hint.split(';', ',', '/', '|').map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
            canonicalCode(part)?.let { code ->
                nameForCode(code)?.let { return Info(code, it) }
            }
            val normalized = norm(part)
            keywords.firstOrNull { (key, _) -> key.isNotBlank() && (key == normalized || normalized.contains(" $key ")) }
                ?.let { (_, code) ->
                    if (code.isNotBlank()) nameForCode(code)?.let { return Info(code, it) }
                }
        }
        return null
    }

    private fun fromKeywords(text: String): Info? {
        if (text.isBlank()) return null
        val padded = " ${norm(text)} "
        keywords.firstOrNull { (key, _) -> key.isNotBlank() && padded.contains(" $key ") }
            ?.let { (_, code) ->
                if (code.isNotBlank()) nameForCode(code)?.let { return Info(code, it) }
            }
        return null
    }

    /**
     * Busca códigos de 2-5 letras en cualquier posición. En mayúsculas se aceptan
     * siempre; en minúsculas solo si están entre separadores ("| es |", "es -",
     * "[es]") para no confundir palabras normales como "es" o "de".
     */
    private fun fromCodes(text: String): Info? {
        if (text.isBlank()) return null
        token.findAll(text).forEach { match ->
            val raw = match.groupValues[1]
            val code = canonicalCode(raw) ?: return@forEach
            val before = text.substring(0, match.range.first).trimEnd().lastOrNull()
            val after = text.substring(match.range.last + 1).trimStart().firstOrNull()
            val strong = (before != null && before in charArrayOf('[', '(', '|', ':', '/', '»')) ||
                (after != null && after in charArrayOf(']', ')', '|', ':', '/', '»', '-', '–', '—')) ||
                (match.range.first == 0 && after == '-')
            if (raw == raw.uppercase(Locale.ROOT) || raw == raw.lowercase(Locale.ROOT) && strong) {
                nameForCode(code)?.let { return Info(code, it) }
            }
        }
        return null
    }

    private fun fromTvgId(tvgId: String): Info? {
        if (tvgId.isBlank()) return null
        val parts = tvgId.lowercase(Locale.ROOT).split('.', '-', '_', ':', '/')
        parts.forEach { part ->
            canonicalCode(part)?.let { code ->
                nameForCode(code)?.let { return Info(code, it) }
            }
        }
        return null
    }

    fun detect(
        hint: String,
        group: String,
        name: String,
        tvgId: String = "",
        useNameKeywords: Boolean = true,
    ): Info {
        fromHint(hint)?.let { return it }

        val byGroup = synchronized(groupCache) {
            groupCache.getOrPut(group) {
                (fromCodes(group) ?: fromKeywords(group))?.code.orEmpty() + "|" +
                    (fromCodes(group) ?: fromKeywords(group))?.name.orEmpty()
            }
        }
        if (byGroup.isNotBlank() && byGroup != "|") {
            val code = byGroup.substringBefore('|')
            val country = byGroup.substringAfter('|')
            if (country.isNotBlank()) return Info(code, country)
        }

        fromCodes(name)?.let { return it }
        fromTvgId(tvgId)?.let { return it }
        if (useNameKeywords) fromKeywords(name)?.let { return it }
        return Info("", OTHER)
    }
}
