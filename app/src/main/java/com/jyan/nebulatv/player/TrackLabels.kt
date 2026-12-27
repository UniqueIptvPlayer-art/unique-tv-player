package com.jyan.nebulatv.player

import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import com.jyan.nebulatv.util.tr

/**
 * Nombres legibles de idioma a partir del código real (ISO 639 / BCP-47).
 * Si el código falta, es `und` o no se conoce, se informa «Idioma no identificado»:
 * nunca se adivina el idioma.
 */
fun languageName(code: String?): String {
    val primary = code?.trim()?.substringBefore('-')?.substringBefore('_')?.trim()?.lowercase().orEmpty()
    // Nombres completos que a veces llegan como etiqueta de pista ("Spanish", "Español"…).
    FullLanguageNames[primary]?.let { return it }
    return when (primary) {
        // ISO 639-2/3 habituales en streams IPTV.
        "spa" -> "Español"
        "eng" -> "Inglés"
        "fra", "fre" -> "Francés"
        "deu", "ger" -> "Alemán"
        "ita" -> "Italiano"
        "por" -> "Portugués"
        "cat" -> "Catalán"
        "glg" -> "Gallego"
        "eus", "baq" -> "Euskera"
        "nld", "dut" -> "Neerlandés"
        "rus" -> "Ruso"
        "pol" -> "Polaco"
        "tur" -> "Turco"
        "ara" -> "Árabe"
        "hin" -> "Hindi"
        "jpn" -> "Japonés"
        "kor" -> "Coreano"
        "zho", "chi" -> "Chino"
        "swe" -> "Sueco"
        "nor" -> "Noruego"
        "dan" -> "Danés"
        "fin" -> "Finés"
        "ell", "gre" -> "Griego"
        "ces", "cze" -> "Checo"
        "ron", "rum" -> "Rumano"
        "hun" -> "Húngaro"
        "ukr" -> "Ucraniano"
        "heb" -> "Hebreo"
        "tha" -> "Tailandés"
        "vie" -> "Vietnamita"
        "ind" -> "Indonesio"
        "msa", "may" -> "Malayo"
        "fas", "per" -> "Persa"
        "es" -> "Español"
        "en" -> "Inglés"
        "fr" -> "Francés"
        "de" -> "Alemán"
        "it" -> "Italiano"
        "pt" -> "Portugués"
        "ca" -> "Catalán"
        "gl" -> "Gallego"
        "eu" -> "Euskera"
        "nl" -> "Neerlandés"
        "ru" -> "Ruso"
        "pl" -> "Polaco"
        "tr" -> "Turco"
        "ar" -> "Árabe"
        "hi" -> "Hindi"
        "ja" -> "Japonés"
        "ko" -> "Coreano"
        "zh" -> "Chino"
        "sv" -> "Sueco"
        "no", "nb", "nn" -> "Noruego"
        "da" -> "Danés"
        "fi" -> "Finés"
        "el" -> "Griego"
        "cs" -> "Checo"
        "sk" -> "Eslovaco"
        "ro" -> "Rumano"
        "hu" -> "Húngaro"
        "uk" -> "Ucraniano"
        "he" -> "Hebreo"
        "th" -> "Tailandés"
        "vi" -> "Vietnamita"
        "id" -> "Indonesio"
        "ms" -> "Malayo"
        "fa" -> "Persa"
        "bg" -> "Búlgaro"
        "hr" -> "Croata"
        "sr" -> "Serbio"
        "sl" -> "Esloveno"
        "lt" -> "Lituano"
        "lv" -> "Letón"
        "et" -> "Estonio"
        "is" -> "Islandés"
        "sq" -> "Albanés"
        "mk" -> "Macedonio"
        "bs" -> "Bosnio"
        "az" -> "Azerí"
        "ka" -> "Georgiano"
        "hy" -> "Armenio"
        else -> {
            // Cualquier código ISO válido (p. ej. "sw", "tl"): nombre real del idioma,
            // nunca se inventa para códigos inválidos ("xyz", "und").
            val display = runCatching {
                java.util.Locale.forLanguageTag(primary).getDisplayLanguage(java.util.Locale("es"))
            }.getOrNull().orEmpty()
            if (display.isNotBlank() && !display.equals(primary, true) && !display.equals("und", true)) {
                display.replaceFirstChar { it.uppercase() }
            } else {
                tr("Idioma no identificado")
            }
        }
    }
}

/** Etiquetas que algunas listas ponen como idioma en vez del código ISO. */
private val FullLanguageNames = mapOf(
    "spanish" to "Español", "español" to "Español", "espanol" to "Español",
    "english" to "Inglés", "inglés" to "Inglés", "ingles" to "Inglés",
    "french" to "Francés", "français" to "Francés", "frances" to "Francés",
    "german" to "Alemán", "deutsch" to "Alemán", "alemán" to "Alemán", "aleman" to "Alemán",
    "italian" to "Italiano", "italiano" to "Italiano",
    "portuguese" to "Portugués", "português" to "Portugués", "portugues" to "Portugués",
    "catalan" to "Catalán", "català" to "Catalán",
    "russian" to "Ruso", "русский" to "Ruso",
    "arabic" to "Árabe", "العربية" to "Árabe",
    "chinese" to "Chino", "中文" to "Chino",
)

/** Códec legible a partir del MIME real de la pista. */
fun codecName(format: Format): String {
    val mime = format.sampleMimeType.orEmpty()
    val base = when {
        mime == MimeTypes.AUDIO_AAC || mime.contains("mp4a") -> "AAC"
        mime == MimeTypes.AUDIO_AC3 -> "AC3"
        mime == MimeTypes.AUDIO_E_AC3 || mime == MimeTypes.AUDIO_E_AC3_JOC -> "EAC3"
        mime == MimeTypes.AUDIO_OPUS -> "Opus"
        mime == MimeTypes.AUDIO_VORBIS -> "Vorbis"
        mime == MimeTypes.AUDIO_MPEG -> "MP3"
        mime == MimeTypes.AUDIO_FLAC -> "FLAC"
        mime == MimeTypes.AUDIO_ALAC -> "ALAC"
        mime == MimeTypes.AUDIO_DTS || mime.contains("dts") -> "DTS"
        mime == MimeTypes.AUDIO_TRUEHD -> "TrueHD"
        mime == MimeTypes.TEXT_VTT -> "VTT"
        mime == MimeTypes.APPLICATION_SUBRIP -> "SRT"
        mime == MimeTypes.TEXT_SSA -> "SSA"
        mime == MimeTypes.APPLICATION_TTML || mime.contains("ttml") -> "TTML"
        mime.contains("subrip") -> "SRT"
        mime.contains("mov_text") -> "MOV_TEXT"
        mime.startsWith("video/avc") || mime.contains("avc") -> "H.264"
        mime.contains("hevc") || mime.contains("h265") -> "H.265"
        mime.contains("av01") -> "AV1"
        mime.contains("vp9") -> "VP9"
        mime.contains("vp8") -> "VP8"
        mime.contains("mpeg2video") -> "MPEG-2"
        mime.startsWith("audio/") -> mime.removePrefix("audio/").uppercase()
        mime.startsWith("video/") -> mime.removePrefix("video/").uppercase()
        mime.startsWith("text/") || mime.startsWith("application/") -> mime.substringAfter('/').uppercase()
        else -> ""
    }
    val profile = format.codecs?.takeIf { it.isNotBlank() && !it.equals(base, true) }
    return listOfNotNull(base.takeIf { it.isNotBlank() }, profile).joinToString(" ")
}

/** «mono», «estéreo», «5.1»… a partir del número real de canales. */
fun channelLayout(count: Int): String = when (count) {
    0 -> ""
    1 -> "mono"
    2 -> tr("estéreo")
    6 -> "5.1"
    8 -> "7.1"
    else -> "$count ${tr("canales")}"
}
