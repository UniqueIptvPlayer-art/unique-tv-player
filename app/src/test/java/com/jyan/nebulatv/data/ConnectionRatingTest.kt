package com.jyan.nebulatv.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Cada prueba se clasifica por separado y solo con sus propios datos medidos. */
class ConnectionRatingTest {

    @Test
    fun `conexion general segun velocidad y ping`() {
        assertEquals(ConnectionRating.VERY_GOOD, rateConnection(120f, 15))
        assertEquals(ConnectionRating.GOOD, rateConnection(30f, 60))
        assertEquals(ConnectionRating.NORMAL, rateConnection(8f, 120))
        assertEquals(ConnectionRating.BAD, rateConnection(1.5f, 250))
        assertEquals(ConnectionRating.VERY_BAD, rateConnection(0f, -1))
        // Sin ping medido manda solo la velocidad, sin penalizar.
        assertEquals(ConnectionRating.VERY_GOOD, rateConnection(80f, -1))
    }

    @Test
    fun `proveedor segun ping respuesta y rendimiento`() {
        assertEquals(ConnectionRating.VERY_GOOD, rateProvider(20, 180, 40f))
        assertEquals(ConnectionRating.GOOD, rateProvider(70, 600, 12f))
        assertEquals(ConnectionRating.NORMAL, rateProvider(140, 1_200, 5f))
        assertEquals(ConnectionRating.BAD, rateProvider(280, 2_500, 1.5f))
        assertEquals(ConnectionRating.VERY_BAD, rateProvider(900, 8_000, 0.1f))
    }

    @Test
    fun `una metrica desconocida no inventa resultados`() {
        // Sin ping ni respuesta, solo cuenta el rendimiento medido: con 20 Mbps
        // no se sube a "Muy buena" y sin descarga no se queda en "Normal".
        assertEquals(ConnectionRating.NORMAL, rateProvider(-1, -1, 20f))
        assertEquals(ConnectionRating.BAD, rateProvider(-1, -1, 0f))
    }

    @Test
    fun `las clasificaciones son independientes entre las dos pruebas`() {
        val internet = rateConnection(100f, 10)
        val provider = rateProvider(800, 5_000, 0.2f)
        assertEquals(ConnectionRating.VERY_GOOD, internet)
        assertEquals(ConnectionRating.VERY_BAD, provider)
    }
}
