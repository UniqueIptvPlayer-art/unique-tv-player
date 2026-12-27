package com.jyan.nebulatv

import com.jyan.nebulatv.data.GroupFilter
import com.jyan.nebulatv.util.GenreNames
import com.jyan.nebulatv.util.MoreTranslations
import com.jyan.nebulatv.util.Strings
import com.jyan.nebulatv.util.tr
import com.jyan.nebulatv.util.trf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.10.3 — idioma de Ajustes y de la cabecera del listado de películas, visibles + ocultos en el
 * gestor de grupos, género bajo cada cartulina e icono dorado en la barra principal.
 * Fijan decisiones sobre el código real; NO sustituyen a la prueba en el dispositivo.
 */
class V1103I18nGenreTest {

    private val srcRoot: File by lazy {
        listOf(File("src/main/java/com/jyan/nebulatv"), File("app/src/main/java/com/jyan/nebulatv"))
            .firstOrNull { it.isDirectory } ?: error("No se encuentra el código fuente")
    }
    private val resRoot: File by lazy { File(srcRoot, "../../../../res").canonicalFile }

    private fun read(relative: String): String = File(srcRoot, relative).readText()

    @After
    fun restoreLanguage() {
        Strings.setLanguage("es")
    }

    private val others = Strings.Supported.filter { it != "es" }

    @Test
    fun `la cabecera de orden del listado sale en el idioma elegido`() {
        Strings.setLanguage("en")
        assertEquals("SORT", tr("ORDEN"))
        assertEquals("List order", tr("Orden de lista"))
        assertEquals("Name", tr("Nombre"))
        assertEquals("Recently added", tr("Añadidos"))
        Strings.setLanguage("de")
        assertEquals("Listenreihenfolge", tr("Orden de lista"))
        Strings.setLanguage("es")
        assertEquals("Orden de lista", tr("Orden de lista"))
    }

    @Test
    fun `los textos de Ajustes y del listado se traducen a todos los idiomas`() {
        val keys = listOf(
            "ORDEN", "Orden de lista", "Añadidos", "Gestionar grupos de TV", "Gestionar grupos de películas",
            "Gestionar grupos de series", "Abrir el último canal al iniciar", "Borrar caché de imágenes",
            "Actualizar lista", "Reproducción", "Mando a distancia",
        )
        for (lang in others) {
            Strings.setLanguage(lang)
            for (key in keys) {
                assertNotEquals("«$key» sin traducir al «$lang»", key, tr(key))
            }
        }
    }

    @Test
    fun `la tabla nueva tiene los 9 idiomas, sin vacios y con los mismos huecos`() {
        val hole = Regex("""\{\d+\}""")
        val byKey = MoreTranslations.entries.groupBy { it.second }
        assertTrue("faltan traducciones", byKey.size > 200)
        for ((es, list) in byKey) {
            assertEquals("idiomas de «$es»", others.toSet(), list.map { it.first }.toSet())
            assertEquals("idioma repetido en «$es»", others.size, list.size)
            val holes = hole.findAll(es).map { it.value }.sorted().toList()
            for ((lang, _, text) in list) {
                assertTrue("traducción vacía «$es» / $lang", text.isNotBlank())
                assertEquals("huecos de «$es» / $lang", holes, hole.findAll(text).map { it.value }.sorted().toList())
            }
        }
    }

    @Test
    fun `trf traduce la plantilla pero nunca los datos del usuario`() {
        Strings.setLanguage("en")
        assertEquals("12 visible · 3 hidden", trf("{0} visibles · {1} ocultos", 12, 3))
        // El nombre de un grupo o de una lista llamado «Series» o «Todo» se queda como está.
        assertEquals("Show all · Series", trf("Mostrar todos · {0}", "Series"))
        Strings.setLanguage("es")
        assertEquals("12 visibles · 3 ocultos", trf("{0} visibles · {1} ocultos", 12, 3))
    }

    @Test
    fun `el genero sale en el idioma de la interfaz y lo desconocido no se toca`() {
        Strings.setLanguage("es")
        assertEquals("Terror, Suspense", GenreNames.localize("Horror, Thriller"))
        Strings.setLanguage("en")
        assertEquals("Horror", GenreNames.localize("Terror"))
        assertEquals("Action", GenreNames.localize("Acción"))
        assertEquals("Kaiju", GenreNames.localize("Kaiju"))
        Strings.setLanguage("fr")
        assertEquals("Horreur", GenreNames.localize("Terror"))
        assertEquals("", GenreNames.localize(""))
    }

    @Test
    fun `el gestor cuenta visibles y ocultos`() {
        // Una sola lista: claves sin prefijo, sin distinguir mayúsculas.
        val rows = listOf("" to "Cine", "" to "Series", "" to "Docs")
        assertEquals(2 to 1, GroupFilter.countVisibleHidden(rows, setOf("series")))
        assertEquals(3 to 0, GroupFilter.countVisibleHidden(rows, emptySet()))
        // Varias listas: la clave compuesta solo oculta el grupo de ESA lista.
        val multi = listOf("a" to "Cine", "b" to "Cine", "b" to "Docs")
        assertEquals(2 to 1, GroupFilter.countVisibleHidden(multi, setOf("a::Cine")))
    }

    @Test
    fun `Ajustes traduce al pintar y los nombres de lista o grupo no`() {
        val settings = read("ui/screens/SettingsScreen.kt")
        assertTrue(settings.contains("val rawTitle: Boolean = false"))
        assertTrue(settings.contains("if (row.rawTitle) row.title else tr(row.title)"))
        assertTrue(settings.contains("tr(row.value)"))
        // General muestra visibles Y ocultos de TV, películas y series.
        assertTrue(settings.contains("groupSummary(\"groups_live\""))
        assertTrue(settings.contains("groupSummary(\"groups_movie\""))
        assertTrue(settings.contains("groupSummary(\"groups_series\""))
        assertTrue(settings.contains("{0} visibles · {1} ocultos"))
        // Los textos originales en español siguen ahí (las pruebas antiguas los buscan).
        assertTrue(settings.contains("Gestionar grupos de TV"))
    }

    @Test
    fun `la cabecera de orden y los mensajes del listado pasan por la traduccion`() {
        val catalog = read("ui/screens/CatalogScreen.kt")
        assertTrue(catalog.contains("Text(tr(\"ORDEN\")"))
        assertTrue(catalog.contains("SortChip(tr(label), sort == value)"))
        assertTrue(catalog.contains("\"Orden de lista\""))
        assertTrue(catalog.contains("\"Añadidos\""))
        assertTrue(read("ui/components/Widgets.kt").contains("com.jyan.nebulatv.util.tr(text)"))
    }

    @Test
    fun `el genero va en su propia linea y se completa en segundo plano sin recargar el listado`() {
        val poster = read("ui/components/MiniPoster.kt")
        assertTrue(poster.contains("genreHint"))
        assertTrue(poster.contains("GenreNames.localize"))
        assertTrue(poster.contains("reserveGenreLine"))
        val catalog = read("ui/screens/CatalogScreen.kt")
        assertTrue(catalog.contains("container.metadata.quickGenre(movie)"))
        assertTrue(catalog.contains("genreHint = genreFill[item.id].orEmpty()"))
        // El guardado del género NO avisa al listado (nada de catalogChanged → sin parpadeo ni saltos).
        val repo = read("data/AppRepository.kt")
        val quiet = repo.substringAfter("fun saveVodGenreQuietly").substringBefore("fun updateSeriesSeasons")
        assertTrue(quiet.contains("saveVod("))
        assertTrue("el guardado silencioso no debe llamar a catalogChanged()", !quiet.contains("catalogChanged()"))
    }

    @Test
    fun `el icono dorado esta en la barra principal y es el icono de la app`() {
        assertTrue(read("ui/AppRoot.kt").contains("BrandLogoAuto()"))
        assertTrue(read("ui/components/BrandLogo.kt").contains("R.drawable.logo_unique"))
        assertTrue(File(resRoot, "drawable-nodpi/logo_unique.png").length() > 5_000)
        for (d in listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")) {
            assertTrue("falta primer plano $d", File(resRoot, "mipmap-$d/ic_launcher_foreground.png").length() > 1_000)
            assertTrue("falta monocromo $d", File(resRoot, "mipmap-$d/ic_launcher_monochrome.png").length() > 500)
        }
        val adaptive = File(resRoot, "mipmap-anydpi-v26/ic_launcher.xml").readText()
        assertTrue(adaptive.contains("@drawable/ic_launcher_bg"))
        assertTrue(adaptive.contains("@mipmap/ic_launcher_foreground"))
        assertTrue(adaptive.contains("@mipmap/ic_launcher_monochrome"))
        assertTrue(File(resRoot, "drawable/ic_launcher_bg.xml").exists())
    }
}
