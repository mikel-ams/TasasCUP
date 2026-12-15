package com.example

import com.example.data.remote.parser.ElToqueWebParser
import com.example.domain.model.ParseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElToqueWebParserTest {

    private fun readResource(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "Missing test resource: $name"
        }.bufferedReader().use { it.readText() }

    @Test
    fun `parses full sample html with informal formal and timestamps`() {
        val html = readResource("eltoque_sample.html")
        val snapshot = ElToqueWebParser.parse(html)

        // Informal timestamp: 13 de diciembre de 2026 a las 06:48 a. m.
        assertFalse(snapshot.isInformalApproximate)
        assertEquals(2026, snapshot.informalTimestamp.year)
        assertEquals(12, snapshot.informalTimestamp.monthValue)
        assertEquals(13, snapshot.informalTimestamp.dayOfMonth)
        assertEquals(6, snapshot.informalTimestamp.hour)
        assertEquals(48, snapshot.informalTimestamp.minute)

        // Formal timestamp: 13 de diciembre de 2026 a las 11:48 a. m.
        assertNotNull(snapshot.formalTimestamp)
        assertFalse(snapshot.isFormalApproximate)
        assertEquals(11, snapshot.formalTimestamp?.hour)
        assertEquals(48, snapshot.formalTimestamp?.minute)

        // Fila sin variación: USD 970.00 CUP
        val usd = snapshot.informal.first { it.code == "USD" }
        assertEquals(970.00, usd.cup, 0.001)
        assertNull(usd.delta24h)

        // Fila con variación: CAD 640.36 CUP +3.22
        val cad = snapshot.informal.first { it.code == "CAD" }
        assertEquals(640.36, cad.cup, 0.001)
        assertEquals(3.22, cad.delta24h ?: 0.0, 0.001)

        // ZELLE
        val zelle = snapshot.informal.first { it.code == "ZELLE" }
        assertEquals(1007.58, zelle.cup, 0.001)
        assertEquals(-6.48, zelle.delta24h ?: 0.0, 0.001)

        // Código pegado al nombre: 1 CLAClásica
        val cla = snapshot.informal.first { it.code == "CLA" }
        assertEquals("Clásica", cla.name)
        assertEquals(922.47, cla.cup, 0.001)
        assertEquals(-0.44, cla.delta24h ?: 0.0, 0.001)

        // Formal table: BPA 1 USD cell "941.95-1.35 980.40-1.40"
        val bpaUsd = snapshot.formal.first { it.entity == "BPA" && it.currency == "USD" }
        assertEquals(941.95, bpaUsd.buy, 0.001)
        assertEquals(-1.35, bpaUsd.buyDelta ?: 0.0, 0.001)
        assertEquals(980.40, bpaUsd.sell, 0.001)
        assertEquals(-1.40, bpaUsd.sellDelta ?: 0.0, 0.001)

        // Entity spacing normalization: BANMETEfectivo -> BANMET Efectivo
        assertTrue(snapshot.formal.any { it.entity == "BANMET Efectivo" })
        assertTrue(snapshot.formal.any { it.entity == "CADECA Casas de cambio" })
    }

    @Test
    fun `parses timestamps 06_48 am and 11_48 am accurately`() {
        val text = "Publicado: 13 de diciembre de 2026 a las 06:48 a. m. y formal 13 de diciembre de 2026 a las 11:48 a. m."
        val stamps = ElToqueWebParser.parseTimestamps(text)
        assertEquals(2, stamps.size)
        assertEquals(6, stamps[0].hour)
        assertEquals(48, stamps[0].minute)
        assertEquals(11, stamps[1].hour)
        assertEquals(48, stamps[1].minute)
    }

    @Test(expected = ParseException::class)
    fun `throws ParseException when html has no informal table`() {
        val html = readResource("eltoque_no_table.html")
        ElToqueWebParser.parse(html)
    }

    @Test
    fun `parses multiple formal tables with colspan headers rowspan operations and single rates`() {
        val html = """
            <html><body>
              <p>Publicado: 13 de diciembre de 2026 a las 06:48 a. m. y formal 13 de diciembre de 2026 a las 11:48 a. m.</p>
              <table>
                <tbody>
                  <tr><td>1 USD Dólar</td><td>365.00 CUP +2.00</td></tr>
                </tbody>
              </table>
              <table>
                <thead>
                  <tr>
                    <th rowspan="2">Entidad</th>
                    <th colspan="2">1USD</th>
                    <th colspan="2">1EUR</th>
                    <th colspan="2"><img alt="GBP" /></th>
                  </tr>
                  <tr>
                    <th>COMPRA</th><th>VENTA</th>
                    <th>COMPRA</th><th>VENTA</th>
                    <th>COMPRA</th><th>VENTA</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td>BPA</td>
                    <td>110.40</td><td>123.60</td>
                    <td>120.50</td><td>134.10</td>
                    <td>142.00</td><td>-</td>
                  </tr>
                </tbody>
              </table>
              <table>
                <thead>
                  <tr><th>Entidad</th><th>Operación</th><th>1 MLC</th><th>1 CAD</th></tr>
                </thead>
                <tbody>
                  <tr><td rowspan="2">CADECA Casas de cambio</td><td>COMPRA</td><td>109.20</td><td>80.10</td></tr>
                  <tr><td>VENTA</td><td>124.80</td><td>89.40</td></tr>
                </tbody>
              </table>
            </body></html>
        """.trimIndent()

        val snap = ElToqueWebParser.parse(html)
        val bpaUsd = snap.formal.first { it.entity == "BPA" && it.currency == "USD" }
        assertEquals(110.40, bpaUsd.buy, 0.001)
        assertEquals(123.60, bpaUsd.sell, 0.001)

        val bpaEur = snap.formal.first { it.entity == "BPA" && it.currency == "EUR" }
        assertEquals(120.50, bpaEur.buy, 0.001)
        assertEquals(134.10, bpaEur.sell, 0.001)

        val bpaGbp = snap.formal.first { it.entity == "BPA" && it.currency == "GBP" }
        assertEquals(142.00, bpaGbp.buy, 0.001)
        assertEquals(142.00, bpaGbp.sell, 0.001)

        // Segunda tabla formal (CADECA) también se conserva con MLC y CAD
        val cadecaMlc = snap.formal.first { it.entity == "CADECA Casas de cambio" && it.currency == "MLC" }
        assertEquals(109.20, cadecaMlc.buy, 0.001)
        assertEquals(124.80, cadecaMlc.sell, 0.001)

        val cadecaCad = snap.formal.first { it.entity == "CADECA Casas de cambio" && it.currency == "CAD" }
        assertEquals(80.10, cadecaCad.buy, 0.001)
        assertEquals(89.40, cadecaCad.sell, 0.001)
    }

    @Test
    fun `parses row-oriented formal table with entity and currency columns`() {
        val html = """
            <html><body>
              <p>Publicado: 13 de diciembre de 2026 a las 06:48 a. m.</p>
              <table>
                <tbody>
                  <tr><td>1 USD Dólar</td><td>365.00 CUP</td></tr>
                </tbody>
              </table>
              <table>
                <thead>
                  <tr><th>Entidad</th><th>Moneda</th><th>Compra</th><th>Venta</th></tr>
                </thead>
                <tbody>
                  <tr><td>BANDEC</td><td>USD</td><td>110.40</td><td>123.60</td></tr>
                  <tr><td>BANDEC</td><td>EUR</td><td>120.50</td><td>134.10</td></tr>
                  <tr><td>BANMET</td><td>CAD</td><td>80.20</td><td>89.50</td></tr>
                </tbody>
              </table>
            </body></html>
        """.trimIndent()

        val snap = ElToqueWebParser.parse(html)
        assertEquals(3, snap.formal.size)
        assertTrue(snap.formal.any { it.entity == "BANDEC" && it.currency == "USD" && it.buy == 110.40 })
        assertTrue(snap.formal.any { it.entity == "BANDEC" && it.currency == "EUR" && it.sell == 134.10 })
        assertTrue(snap.formal.any { it.entity == "BANMET" && it.currency == "CAD" && it.buy == 80.20 })
    }

    @Test
    fun `sanitizes control characters in formal entity names and preserves multiple currencies`() {
        val html = """
            <html><body>
              <p>Publicado: 13 de diciembre de 2026 a las 06:48 a. m.</p>
              <table>
                <tbody>
                  <tr><td>1 USD Dólar</td><td>365.00 CUP</td></tr>
                </tbody>
              </table>
              <table>
                <thead>
                  <tr><th>Entidad</th><th>1 USD</th><th>1 EUR</th></tr>
                </thead>
                <tbody>
                  <tr><td>${'\u0008'}BPA</td><td>110.40 123.60</td><td>120.50 134.10</td></tr>
                </tbody>
              </table>
            </body></html>
        """.trimIndent()

        val snap = ElToqueWebParser.parse(html)
        assertTrue(snap.formal.any { it.entity == "BPA" && it.currency == "USD" && it.buy == 110.40 })
        assertTrue(snap.formal.any { it.entity == "BPA" && it.currency == "EUR" && it.sell == 134.10 })
    }
}
