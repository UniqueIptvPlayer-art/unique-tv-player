package com.jyan.nebulatv.data

import com.jyan.nebulatv.data.model.Channel
import com.jyan.nebulatv.data.model.Episode
import com.jyan.nebulatv.data.model.Playlist
import com.jyan.nebulatv.data.model.Program
import com.jyan.nebulatv.data.model.Season
import com.jyan.nebulatv.data.model.VodItem

/** Catálogo de prueba incluido para que la guía sea usable sin credenciales. */
object MockCatalog {
    private const val HLS = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
    private const val MP4 = "https://storage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
    private const val MP4_2 = "https://storage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4"
    private const val MP4_3 = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"

    val groups = listOf("Todos", "Favoritos", "Deportes", "Noticias", "Cine", "Documentales", "Infantil", "Internacional")

    private data class Seed(val name: String, val group: String, val url: String, val country: String, val genre: String)

    private val seeds = listOf(
        Seed("Nebula Sports 1", "Deportes", HLS, "Internacional", "Deportes"),
        Seed("Nebula Sports 2", "Deportes", MP4_3, "Internacional", "Deportes"),
        Seed("Fútbol Total", "Deportes", MP4, "España", "Fútbol"),
        Seed("Motor TV", "Deportes", MP4_2, "Internacional", "Motor"),
        Seed("Nebula News", "Noticias", HLS, "Internacional", "Noticias"),
        Seed("Noticias 24", "Noticias", MP4_3, "España", "Noticias"),
        Seed("Mundo Ahora", "Noticias", MP4, "Internacional", "Noticias"),
        Seed("Cine Nebula", "Cine", MP4, "Internacional", "Cine"),
        Seed("Cine Acción", "Cine", MP4_2, "EE.UU.", "Acción"),
        Seed("Cine Clásico", "Cine", MP4_3, "España", "Clásicos"),
        Seed("Docu Tierra", "Documentales", MP4_2, "Internacional", "Naturaleza"),
        Seed("Historia Viva", "Documentales", MP4, "España", "Historia"),
        Seed("Ciencia Hoy", "Documentales", MP4_3, "Internacional", "Ciencia"),
        Seed("Kids Planet", "Infantil", MP4, "Internacional", "Infantil"),
        Seed("Dibujos Plus", "Infantil", MP4_3, "España", "Animación"),
        Seed("Cuentos TV", "Infantil", MP4_2, "Internacional", "Infantil"),
        Seed("Internacional 1", "Internacional", HLS, "Internacional", "General"),
        Seed("Internacional 2", "Internacional", MP4_2, "Reino Unido", "General"),
        Seed("Europa TV", "Internacional", MP4, "Europa", "General"),
        Seed("América TV", "Internacional", MP4_3, "América", "General"),
    )

    fun playlist(): Playlist = Playlist(
        id = "nebula-demo",
        name = "NebulaTV Demo (20 canales)",
        type = com.jyan.nebulatv.data.model.AccountType.M3U_URL,
        channels = seeds.mapIndexed { index, seed ->
            Channel(
                id = "demo-ch-${index + 1}",
                name = seed.name,
                group = seed.group,
                logo = "",
                streamUrl = seed.url,
                epgId = seed.name,
                catchup = index % 3 == 0,
                country = seed.country,
                genre = seed.genre,
            )
        },
        movies = listOf(
            VodItem(
                id = "demo-movie-1", name = "Big Buck Bunny", year = "2008", duration = "10 min",
                quality = "HD", rating = "7.9", category = "Animación", genre = "Animación", country = "Internacional",
                description = "Un conejo gigante y amable se enfrenta a tres traviesos roedores en un bosque lleno de color.",
                streamUrl = MP4,
                poster = "https://storage.googleapis.com/gtv-videos-bucket/sample/images/BigBuckBunny.jpg",
            ),
            VodItem(
                id = "demo-movie-2", name = "Elephants Dream", year = "2006", duration = "11 min",
                quality = "HD", rating = "7.2", category = "Ciencia ficción", genre = "Ciencia ficción", country = "Europa",
                description = "Dos personajes exploran una máquina en un mundo onírico y surrealista.",
                streamUrl = MP4_2,
                poster = "https://storage.googleapis.com/gtv-videos-bucket/sample/images/ElephantsDream.jpg",
            ),
            VodItem(
                id = "demo-movie-3", name = "For Bigger Blazes", year = "2015", duration = "1 min",
                quality = "HD", rating = "6.5", category = "Acción", genre = "Acción", country = "EE.UU.",
                description = "Acción a gran escala en un formato breve y trepidante.",
                streamUrl = MP4_3,
                poster = "https://storage.googleapis.com/gtv-videos-bucket/sample/images/ForBiggerBlazes.jpg",
            ),
            VodItem(
                id = "demo-movie-4", name = "Sintel", year = "2010", duration = "15 min",
                quality = "HD", rating = "8.0", category = "Aventura", genre = "Aventura", country = "Internacional",
                description = "Una joven guerrera busca a su dragón perdido en tierras heladas.",
                streamUrl = MP4,
                poster = "https://storage.googleapis.com/gtv-videos-bucket/sample/images/Sintel.jpg",
            ),
            VodItem(
                id = "demo-movie-5", name = "Tears of Steel", year = "2012", duration = "12 min",
                quality = "HD", rating = "7.1", category = "Ciencia ficción", genre = "Ciencia ficción", country = "Europa",
                description = "En un futuro distópico, un grupo se reúne para salvar la ciudad.",
                streamUrl = MP4_2,
                poster = "https://storage.googleapis.com/gtv-videos-bucket/sample/images/TearsOfSteel.jpg",
            ),
        ),
        series = listOf(
            VodItem(
                id = "demo-serie-1", name = "Nebula Stories", year = "2026", duration = "30 min",
                quality = "HD", rating = "8.4", category = "Series", genre = "Drama", country = "España",
                isSeries = true,
                description = "Historias breves de personajes que cambian de vida en una sola noche.",
                poster = "https://storage.googleapis.com/gtv-videos-bucket/sample/images/BigBuckBunny.jpg",
                seasons = listOf(
                    Season(1, listOf(
                        Episode("demo-ep-1-1", "El comienzo", 1, "Todo empieza con una decisión.", MP4, "", "10 min"),
                        Episode("demo-ep-1-2", "La firma", 2, "Una señal inesperada cambia el rumbo.", MP4_2, "", "11 min"),
                        Episode("demo-ep-1-3", "El regreso", 3, "Los secretos salen a la luz.", MP4_3, "", "12 min"),
                    )),
                    Season(2, listOf(
                        Episode("demo-ep-2-1", "Nuevo mundo", 1, "Una segunda oportunidad.", MP4, "", "10 min"),
                    )),
                ),
            ),
        ),
        categories = groups,
    )

    fun epg(): Map<String, List<Program>> {
        val now = System.currentTimeMillis()
        val slot = 30 * 60_000L
        val titles = listOf(
            "Programa actual", "Noticias internacionales", "Noticias de la mañana", "Documental especial", "Cine de la noche",
            "Deportes en directo", "Entretenimiento", "Serie del momento", "Dibujos animados", "Música y mucho más",
        )
        return seeds.mapIndexed { index, seed ->
            val channelId = "demo-ch-${index + 1}"
            val base = now - slot
            channelId to (0 until 4).map { i ->
                val start = base + i * 2 * slot
                Program(
                    channelId = channelId,
                    title = titles[(index + i) % titles.size],
                    description = "Programación de prueba de NEBULA TV para ${seed.name}.",
                    start = start,
                    end = start + 2 * slot,
                    category = seed.genre,
                    catchupUrl = if (i == 0 && index % 3 == 0) seed.url else "",
                )
            }
        }.toMap()
    }
}
