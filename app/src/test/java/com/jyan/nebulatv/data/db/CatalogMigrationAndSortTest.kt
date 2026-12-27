package com.jyan.nebulatv.data.db

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Migración Room 3 → 4 y orden paginado, sobre SQLite real (JDBC).
 *
 * El contenedor es ARM64 y Room nativo solo está disponible para x86_64, así
 * que se ejecuta exactamente el mismo SQL que la migración y la consulta usa
 * la misma cláusula ORDER BY que el DAO.
 */
class CatalogMigrationAndSortTest {

    private lateinit var file: File
    private lateinit var db: Connection

    /** Esquema V3 tal y como existía antes de añadir source_order/added_at. */
    private fun createV3Schema() {
        db.createStatement().use { st ->
            st.execute(
                """
                CREATE TABLE catalog_items (
                    item_key TEXT NOT NULL,
                    playlist_id TEXT NOT NULL,
                    generation_id TEXT NOT NULL,
                    name TEXT NOT NULL,
                    stream_id TEXT NOT NULL,
                    category_id TEXT NOT NULL,
                    category_name TEXT NOT NULL,
                    type TEXT NOT NULL,
                    logo TEXT NOT NULL,
                    epg_id TEXT NOT NULL,
                    epg_name TEXT NOT NULL,
                    url TEXT NOT NULL,
                    country TEXT NOT NULL,
                    country_code TEXT NOT NULL,
                    country_name TEXT NOT NULL,
                    group_name TEXT NOT NULL,
                    genre TEXT NOT NULL,
                    year TEXT NOT NULL,
                    description TEXT NOT NULL,
                    playlist_updated INTEGER NOT NULL,
                    payload TEXT NOT NULL,
                    PRIMARY KEY (playlist_id, generation_id, type, item_key)
                )
                """.trimIndent(),
            )
        }
    }

    private fun insert(key: String, name: String, order: Int, added: Long, payload: String = "p-$key") {
        db.prepareStatement(
            """
            INSERT OR REPLACE INTO catalog_items (
                item_key, playlist_id, generation_id, name, stream_id, category_id, category_name,
                type, logo, epg_id, epg_name, url, country, country_code, country_name,
                group_name, genre, year, description, playlist_updated, source_order, added_at, payload
            ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """.trimIndent(),
        ).use { ps ->
            val values = listOf<Any>(
                key, "pl", "g", name, "s", "c", "Cine", "movie", "", "", "", "http://x/$key",
                "", "", "", "", "", "", "", 1L, order, added, payload,
            )
            values.forEachIndexed { i, v ->
                when (v) {
                    is Long -> ps.setLong(i + 1, v)
                    is Int -> ps.setInt(i + 1, v)
                    else -> ps.setString(i + 1, v.toString())
                }
            }
            ps.executeUpdate()
        }
    }

    private fun page(sort: String, offset: Int, limit: Int): List<String> {
        val sql = "SELECT i.item_key FROM catalog_items i " +
            CatalogSortSql.ORDER_BY.replace(":sort", "?") + " LIMIT ? OFFSET ?"
        return db.prepareStatement(sql).use { ps ->
            ps.setString(1, sort)
            ps.setString(2, sort)
            ps.setString(3, sort)
            ps.setInt(4, limit)
            ps.setInt(5, offset)
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.getString(1)) }
            }
        }
    }

    @Before
    fun open() {
        Class.forName("org.sqlite.JDBC")
        file = File.createTempFile("nebula-migration", ".db")
        db = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
        createV3Schema()
        insertOld("a", "Zeta")
        insertOld("b", "Alfa")
    }

    /** Inserta como lo haría la V3: sin las columnas nuevas. */
    private fun insertOld(key: String, name: String) {
        db.prepareStatement(
            "INSERT INTO catalog_items (item_key, playlist_id, generation_id, name, stream_id, category_id, " +
                "category_name, type, logo, epg_id, epg_name, url, country, country_code, country_name, " +
                "group_name, genre, year, description, playlist_updated, payload) " +
                "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        ).use { ps ->
            listOf<Any>("$key", "pl", "g", name, "s", "c", "Cine", "movie", "", "", "", "http://x/$key",
                "", "", "", "", "", "", "", 1L, "viejo-$key").forEachIndexed { i, v ->
                if (v is Long) ps.setLong(i + 1, v) else ps.setString(i + 1, v.toString())
            }
            ps.executeUpdate()
        }
    }

    @After
    fun close() {
        runCatching { db.close() }
        file.delete()
    }

    @Test
    fun `migracion 3 a 4 conserva filas y rellena valores por defecto`() {
        CatalogMigrations.V3_TO_V4.forEach { db.createStatement().use { st -> st.execute(it) } }

        db.createStatement().use { st ->
            st.executeQuery("SELECT item_key, payload, source_order, added_at FROM catalog_items ORDER BY item_key").use { rs ->
                val rows = buildList {
                    while (rs.next()) add(listOf(rs.getString(1), rs.getString(2), rs.getInt(3).toString(), rs.getLong(4).toString()))
                }
                assertEquals(
                    listOf(
                        listOf("a", "viejo-a", "0", "0"),
                        listOf("b", "viejo-b", "0", "0"),
                    ),
                    rows,
                )
            }
        }
        // Después de migrar se pueden guardar los metadatos nuevos.
        insert("c", "Beta", 7, 1234L)
        db.createStatement().use { st ->
            st.executeQuery("SELECT source_order, added_at FROM catalog_items WHERE item_key = 'c'").use { rs ->
                assertTrue(rs.next())
                assertEquals(7, rs.getInt(1))
                assertEquals(1234L, rs.getLong(2))
            }
        }
    }

    @Test
    fun `orden nombre lista y anadidos recorren todas las paginas sin repetir`() {
        CatalogMigrations.V3_TO_V4.forEach { db.createStatement().use { st -> st.execute(it) } }
        // a y b ya existen; se reescriben sus metadatos y se añaden c, d, e.
        insert("a", "Zeta", 0, 100L)
        insert("b", "Alfa", 1, 300L)
        insert("c", "Beta", 2, 200L)
        insert("d", "Alfa", 3, 400L)
        insert("e", "Gamma", 4, 50L)

        assertEquals(listOf("a", "b", "c", "d", "e"), page("LIST", 0, 100))
        assertEquals(listOf("b", "d", "c", "e", "a"), page("NAME", 0, 100))
        assertEquals(listOf("d", "b", "c", "a", "e"), page("ADDED", 0, 100))

        listOf("LIST", "NAME", "ADDED").forEach { sort ->
            val full = page(sort, 0, 100)
            val paged = (0 until full.size step 2).flatMap { offset -> page(sort, offset, 2) }
            assertEquals("Las páginas de $sort deben reconstruir el orden completo", full, paged)
            assertEquals("Sin duplicados en $sort", full.size, paged.toSet().size)
        }
    }

    @Test
    fun `un valor de orden desconocido usa el orden de lista`() {
        assertEquals("LIST", CatalogSortSql.normalize(""))
        assertEquals("LIST", CatalogSortSql.normalize("reciente"))
        assertEquals("NAME", CatalogSortSql.normalize("name"))
        assertEquals("ADDED", CatalogSortSql.normalize("Added"))
    }
}
