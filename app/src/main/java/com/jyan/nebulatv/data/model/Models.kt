package com.jyan.nebulatv.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class AccountType { XTREAM, M3U_URL, M3U_FILE, STALKER }

@Serializable
data class Playlist(
    val id: String,
    var name: String,
    var type: AccountType = AccountType.M3U_URL,
    var server: String = "",
    var username: String = "",
    var password: String = "",
    var m3uUrl: String = "",
    var localPath: String = "",
    var epgUrl: String = "",
    var portalUrl: String = "",
    var mac: String = "",
    var token: String = "",
    var locked: Boolean = false,
    var enabled: Boolean = true,
    var channels: List<Channel> = emptyList(),
    var movies: List<VodItem> = emptyList(),
    var series: List<VodItem> = emptyList(),
    var categories: List<String> = emptyList(),
    /** AHORA = cada arranque, 24H = una vez al día, NUNCA = solo manual. */
    var updateInterval: String = "24H",
    var lastUpdated: Long = 0L,
    /** Bloques ocultos/deshabilitados: "PAÍS|ES", "GÉNERO|Deportes", etc. */
    var blockedBlocks: List<String> = emptyList(),
    /** 2 = datos con categorías y países ya resueltos. Menos de 2 => se vuelve a descargar solo. */
    var dataVersion: Int = 0,
    /** Vencimiento de la cuenta en epoch ms; null o 0 = no informado ("No disponible"). */
    var expiresAt: Long? = null,
)

@Serializable
data class Channel(
    val id: String,
    val name: String,
    /** Identificador original del servidor (stream_id de Xtream). */
    val streamId: String = "",
    /** Identificador original de la categoría del servidor. */
    val categoryId: String = "",
    val logo: String = "",
    val group: String = "",
    val streamUrl: String = "",
    val epgId: String = "",
    /** Nombre alternativo del EPG (tvg-name). Permite asociar la guía cuando falta tvg-id. */
    val epgName: String = "",
    val userAgent: String = "",
    val headers: Map<String, String> = emptyMap(),
    val catchup: Boolean = false,
    val mirrorUrls: List<String> = emptyList(),
    val adult: Boolean = false,
    val country: String = "",
    /** Código ISO normalizado (ES, DE, US…). Se guarda también en Room. */
    val countryCode: String = "",
    /** Nombre en español normalizado (España, Alemania…). Se guarda también en Room. */
    val countryName: String = "",
    val genre: String = "",
)

@Serializable
data class VodItem(
    val id: String,
    val name: String,
    /** Identificador original del servidor (stream_id / series_id). */
    val streamId: String = "",
    /** Identificador original de la categoría del servidor. */
    val categoryId: String = "",
    val poster: String = "",
    val backdrop: String = "",
    val description: String = "",
    val year: String = "",
    val duration: String = "",
    val quality: String = "",
    val rating: String = "",
    val category: String = "",
    val streamUrl: String = "",
    val headers: Map<String, String> = emptyMap(),
    val isSeries: Boolean = false,
    val seasons: List<Season> = emptyList(),
    val country: String = "",
    val countryCode: String = "",
    val countryName: String = "",
    val genre: String = "",
    val director: String = "",
    val cast: String = "",
    val trailer: String = "",
)

@Serializable
data class Season(
    val number: Int,
    val episodes: List<Episode> = emptyList(),
)

@Serializable
data class Episode(
    val id: String,
    val name: String,
    val number: Int,
    val description: String = "",
    val streamUrl: String = "",
    val poster: String = "",
    val duration: String = "",
)

@Serializable
data class Program(
    val channelId: String,
    val title: String,
    val description: String = "",
    val start: Long = 0L,
    val end: Long = 0L,
    val category: String = "",
    val icon: String = "",
    val catchupUrl: String = "",
) {
    val isLive: Boolean
        get() = System.currentTimeMillis() in start until end
}

@Serializable
data class Profile(
    val id: String,
    val name: String,
    val pin: String = "",
    val kids: Boolean = false,
    val blockedCategories: List<String> = emptyList(),
    val favorites: List<String> = emptyList(),
    /** Últimos 3 canales realmente reproducidos en este perfil (ids estables). */
    val recentChannels: List<String> = emptyList(),
    /** Últimas 3 películas realmente reproducidas en este perfil (ids estables). */
    val recentMovies: List<String> = emptyList(),
    /** Últimas 3 series realmente reproducidas en este perfil (ids estables). */
    val recentSeries: List<String> = emptyList(),
    /** Orden del catálogo VOD persistido por perfil: LIST, NAME o ADDED. */
    val vodSort: String = "LIST",
)

@Serializable
data class Recording(
    val id: String,
    val name: String,
    val url: String,
    val filePath: String = "",
    val startTime: Long = 0L,
    val durationMinutes: Int = 0,
    val done: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
)

@Serializable
data class PlaybackProgress(
    val key: String,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class AppSettings(
    val bufferMs: Int = 3000,
    val bufferUserSet: Boolean = false,
    val hardwareAcceleration: Boolean = true,
    val decoder: String = "HW",
    val audioPassthrough: Boolean = false,
    val playerMode: String = "INTERNAL",
    val externalPlayer: String = "VLC",
    val mouseSpeed: String = "NORMAL",
    val cursorSize: String = "GRANDE",
    val rightClickBack: Boolean = true,
    val timezoneOffsetMinutes: Int = 0,
    val epgUrl: String = "",
    val openLastChannel: Boolean = false,
    val lastChannelId: String = "",
    val screensaverMinutes: Int = 0,
    val quality: String = "AUTO",
    val subtitleSize: Float = 30f,
    val aspectRatio: String = "AUTO",
    val audioDelayMs: Int = 0,
    val autoNextChannel: Boolean = true,
    val volume: Float = 1f,
    val activeProfileId: String = "main",
    val pin: String = "",
    val lastServer: String = "",
    val lastUsername: String = "",
    val lastPassword: String = "",
    val limit1080p: Boolean = true,
    val antiFreeze: Boolean = true,
    val autoFrameRate: Boolean = false,
    val bufferSeconds: Int = 5,
    val epgHours: Int = 6,
    val epgFontSize: String = "MEDIANO",
    /** Escala de la interfaz: AUTO, MUY_PEQUENO, PEQUENO, MEDIO, GRANDE o MUY_GRANDE. */
    val uiScale: String = "AUTO",
    /** Grupos de TV en vivo ocultos por el usuario (Ajustes → General → Gestionar grupos). */
    /** Compatibilidad: selección antigua de TV; se une a [hiddenLiveGroups]. */
    val hiddenGroups: Set<String> = emptySet(),
    val hiddenLiveGroups: Set<String> = emptySet(),
    val hiddenMovieGroups: Set<String> = emptySet(),
    val hiddenSeriesGroups: Set<String> = emptySet(),
    val showChannelNumber: Boolean = true,
    val recordingFolder: String = "INTERNO",
    val epgAutoUpdateHours: Int = 3,
    /** Idioma preferido de audio y subtítulos ("" = automático según el sistema). */
    val audioLanguage: String = "",
    val subtitleLanguage: String = "",
    val subtitlesEnabled: Boolean = false,
    /** Clave gratuita de The Movie Database para completar sinopsis, reparto y póster. */
    val tmdbApiKey: String = "",
    /** Clave de OMDb usada como último respaldo de sinopsis. */
    val omdbApiKey: String = "",
    /** Base del último Release de GitHub; el botón descarga $base/NebulaTV.apk y .zip. */
    val updateBaseUrl: String = "https://github.com/jyan/NebulaTV/releases/latest/download",
    /** Idioma de la interfaz ("" = seguir el sistema; por defecto inglés). */
    val uiLanguage: String = "en",
    /** Tamaño y desfase de subtítulos y estilo ( COLOR|SIZE|BACKGROUND|EDGE ). */
    val subtitleOffsetMs: Int = 0,
    val subtitleStyle: String = "BLANCO|28|NEGRO|NINGUNO",
    /** Margen inferior de los subtítulos en % de la altura (0 = pegado abajo, 50 = mitad). */
    val subtitleBottom: Int = 12,
    /** Ajustes de imagen del reproductor (persistentes). Valores neutros por defecto. */
    val imageBrightness: Float = 0f,   // -0.5 .. 0.5
    val imageContrast: Float = 1f,     // 0.5 .. 1.5
    val imageSharpness: Float = 0f,    // 0 .. 1
    val imageWarmth: Float = 0f,       // -1 .. 1 (frío .. cálido)
    val imageSaturation: Float = 1f,   // 0 .. 2 (blanco y negro .. colores intensos)
)

val DefaultProfiles = listOf(
    Profile(id = "main", name = "Principal"),
    Profile(id = "kids", name = "Niños", kids = true, blockedCategories = listOf("Adultos", "XXX", "18+")),
    Profile(id = "guest", name = "Invitado"),
)

/** Cabeceras para reproducir: el User-Agent solo se envía si el canal trae uno (antes iba vacío y muchos servidores lo rechazaban). */
fun Channel.playHeaders(): Map<String, String> =
    if (userAgent.isBlank()) headers else headers + ("User-Agent" to userAgent)

private val GenericGenres = setOf(
    "vod", "movie", "movies", "film", "films", "cinema", "video", "videos",
    "pelicula", "película", "peliculas", "películas", "cine",
    "serie", "series", "sin género", "sin genero", "unknown", "n/a", "otros", "other",
    "películas y series", "peliculas y series", "movies and series", "tv shows", "shows", "contenido",
)

/**
 * Género real de una ficha: se limpian prefijos de país/idioma y se descartan
 * carpetas de la lista o etiquetas genéricas. NUNCA se inventa un género por
 * palabras de la sinopsis o del título: si no hay uno real, devuelve vacío.
 */
fun VodItem.displayGenre(): String {
    for (raw in listOf(genre, category)) {
        val real = splitLabels(raw).mapNotNull { cleanGenreLabel(it) }
        if (real.isNotEmpty()) return real.distinct().joinToString(", ")
    }
    return ""
}

/** true solo cuando hay un género real que mostrar (la UI oculta "Género:" si no). */
fun VodItem.hasRealGenre(): Boolean = displayGenre().isNotBlank()

private fun splitLabels(raw: String): List<String> =
    raw.split('|', '/', ',', '·', '+').map { it.trim() }.filter { it.isNotEmpty() }

/** "VOD", "Movies" o "Películas" no son un género real. */
private fun isGenericGenre(raw: String): Boolean = raw.trim().lowercase() in GenericGenres

/** Géneros reconocibles en español, inglés y variantes habituales de proveedores. */
private val KnownGenres = setOf(
    "acción", "accion", "aventura", "adventure", "animación", "animacion", "animation", "anime", "animado",
    "bélica", "belica", "biografía", "biografia", "biography", "catástrofe", "catastrofe", "ciencia ficción",
    "ciencia ficcion", "science fiction", "sci-fi", "sci fi", "comedia", "comedy", "crimen", "crime",
    "documental", "documentary", "drama", "familia", "family", "fantasía", "fantasia", "fantasy",
    "guerra", "war", "historia", "history", "misterio", "mystery", "música", "musica", "music", "musical",
    "romance", "romántico", "romantico", "suspense", "thriller", "terror", "horror", "western", "deporte",
    "deportes", "sport", "sports", "infantil", "kids", "short", "corto", "telenovela", "reality", "talk",
    "news", "noticias", "soap", "adult", "adulto", "adultos", "erótico", "erotico", "erotic", "superhéroes",
    "superheroes", "superhero", "policiaco", "policíaco", "policiaca", "policíaca", "kaiju", "zombi", "zombie",
)

private fun isKnownGenre(raw: String): Boolean = raw.trim().lowercase() in KnownGenres

/** Palabras que delatan una carpeta/sección de la lista, no un género. */
private val FolderWords = setOf(
    "movie", "movies", "pelicula", "peliculas", "película", "películas", "vod", "series", "serie",
    "latest", "new", "nuevo", "nuevos", "nuevas", "estrenos", "canales", "channels", "tv", "video",
    "videos", "contenido", "content", "cine", "ultimos", "últimos",
)

/**
 * Un nombre de carpeta/sección de la lista ("EN - LATEST MOVIES", "VOD", "2026")
 * no es un género. Los géneros conocidos nunca se consideran carpeta.
 */
private fun looksLikeFolder(raw: String): Boolean {
    val v = raw.trim()
    if (v.isBlank() || isKnownGenre(v) || isGenericGenre(v)) return false
    if (v.matches(Regex("^\\d{4}$"))) return true
    if (Regex("^[A-Za-z]{2,3}\\s*[-|:]").containsMatchIn(v)) return true
    val words = v.lowercase().split(Regex("[\\s_|/\\-]+")).filter { it.isNotEmpty() }
    if (words.any { it in FolderWords }) return true
    return Regex("^[A-Z0-9 &_|/-]{5,}$").matches(v) && v.any { it.isLetter() }
}

/**
 * Limpia UNA etiqueta de género: "EN - Horror" o "ES | Terror" -> "Horror" /
 * "Terror". Devuelve null para genéricos y carpetas.
 */
private fun cleanGenreLabel(raw: String): String? {
    val value = raw.trim()
    if (value.isBlank()) return null
    // "Sci-Fi" ya es un género: no se parte por el guion.
    if (isKnownGenre(value)) return value
    val label = value
        .replace(Regex("^[A-Za-z]{2,3}\\s*[-|:]\\s*"), "")
        .trim()
        .ifBlank { value }
    // Un código suelto de idioma/país ("ES", "EN", "spa") no es un género.
    if (isLanguageTag(label)) return null
    return label.takeIf { !isGenericGenre(it) && !looksLikeFolder(it) }
}

/** true para códigos ISO de idioma/país ("EN", "spa"): nunca son un género. */
fun isLanguageTag(raw: String): Boolean = raw.trim().lowercase() in LanguageTags

/** Códigos ISO de idioma que algunos proveedores ponen como etiqueta de género. */
private val LanguageTags = setOf(
    "es", "en", "fr", "de", "it", "pt", "ru", "ar", "zh", "ca", "gl", "eu", "nl", "pl", "tr",
    "ja", "ko", "hi", "sv", "no", "da", "fi", "el", "cs", "ro", "hu", "uk", "he", "th", "vi",
    "id", "ms", "fa", "bg", "hr", "sr", "sl", "lt", "lv", "et", "is", "sq", "mk", "bs", "az", "ka", "hy",
    "spa", "eng", "fra", "fre", "ger", "deu", "ita", "por", "rus", "ara", "chi", "zho", "jpn", "kor",
)
