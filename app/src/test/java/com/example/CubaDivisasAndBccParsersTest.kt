package com.example

import com.example.data.remote.parser.BccRatesParser
import com.example.data.remote.parser.CubaDivisasParser
import com.example.data.remote.parser.HtmlExtractionUtils
import com.example.domain.model.BankRate
import com.example.domain.model.DataSourceType
import com.example.domain.model.ParseException
import com.example.ui.screens.orderFormalEntityGroups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class CubaDivisasAndBccParsersTest {

    private val refNow: ZonedDateTime =
        ZonedDateTime.of(2026, 4, 15, 14, 0, 0, 0, HtmlExtractionUtils.HAVANA)

    @Test
    fun `cubadivisas parses html table, invalid rows filtered, and 30d history table`() {
        val html = """
            <html>
              <head><meta property="article:modified_time" content="2026-04-15T10:30:00-04:00"/></head>
              <body>
                <h1>Tasas de cambio en Cuba hoy</h1>
                <table>
                  <thead>
                    <tr><th>Moneda</th><th>Tasa CUP</th><th>Cambio</th></tr>
                  </thead>
                  <tbody>
                    <tr><td>USD</td><td>365.00 CUP</td><td>+3.00</td></tr>
                    <tr><td>EUR</td><td>382.50 CUP</td><td>-1.50</td></tr>
                    <tr><td>MLC</td><td>265.00 CUP</td><td>0.00</td></tr>
                    <tr><td>CAD</td><td>0.00 CUP</td><td>0.00</td></tr>
                  </tbody>
                </table>
                <h2>Historial 30 días</h2>
                <table>
                  <thead>
                    <tr><th>Fecha</th><th>USD</th><th>EUR</th></tr>
                  </thead>
                  <tbody>
                    <tr><td>2026-04-14</td><td>362.00</td><td>384.00</td></tr>
                    <tr><td>2026-04-10</td><td>358.00</td><td>380.00</td></tr>
                    <tr><td>2026-02-01</td><td>310.00</td><td>320.00</td></tr>
                  </tbody>
                </table>
              </body>
            </html>
        """.trimIndent()

        val snap = CubaDivisasParser.parse(html, fetchedAt = refNow)
        assertEquals(DataSourceType.CUBADIVISAS, snap.source)
        assertFalse(snap.isInformalApproximate)
        assertEquals(3, snap.informal.size)

        val usd = snap.informal.first { it.code == "USD" }
        assertEquals(365.0, usd.cup, 0.001)
        assertEquals(3.0, usd.delta24h ?: 0.0, 0.001)

        val eur = snap.informal.first { it.code == "EUR" }
        assertEquals(382.5, eur.cup, 0.001)
        assertEquals(-1.5, eur.delta24h ?: 0.0, 0.001)

        // El registro de febrero (>30 días) debe descartarse
        assertTrue(snap.historicalInformal.any { it.code == "USD" && it.cup == 362.0 })
        assertTrue(snap.historicalInformal.any { it.code == "USD" && it.cup == 358.0 })
        assertFalse(snap.historicalInformal.any { it.cup == 310.0 })
    }

    @Test
    fun `cubadivisas parses dom cards and embedded chartjs script`() {
        val html = """
            <html>
              <body>
                <p>Actualizado 15 de abril de 2026 a las 09:15 a. m.</p>
                <div class="rates-grid">
                  <div class="rate-card">1 USD = 368 CUP +2.5</div>
                  <div class="rate-card">1 Tarjeta Clásica = 355 CUP -1.0</div>
                </div>
                <script>
                  new Chart(ctx, {
                    type: 'line',
                    data: {
                      labels: ["2026-04-11", "2026-04-12", "2026-04-13"],
                      datasets: [
                        { label: "USD", data: [360, 363, 365.5] }
                      ]
                    }
                  });
                </script>
              </body>
            </html>
        """.trimIndent()

        val snap = CubaDivisasParser.parse(html, fetchedAt = refNow)
        assertEquals(2, snap.informal.size)
        assertEquals(368.0, snap.informal.first { it.code == "USD" }.cup, 0.001)
        assertEquals(355.0, snap.informal.first { it.code == "CLA" }.cup, 0.001)

        val usdHistory = snap.historicalInformal.filter { it.code == "USD" }
        assertEquals(3, usdHistory.size)
        assertEquals(360.0, usdHistory.first().cup, 0.001)
        assertEquals(365.5, usdHistory.last().cup, 0.001)
    }

    @Test(expected = ParseException::class)
    fun `cubadivisas throws ParseException when page contains no valid rates`() {
        CubaDivisasParser.parse("<html><body><p>Mantenimiento</p></body></html>", fetchedAt = refNow)
    }

    @Test
    fun `bcc parses multi-segment tables and chartjs 30d time series`() {
        val html = """
            <html>
              <body>
                <h1>Tasas de cambio vigentes</h1>
                <p>Vigente desde: 15/04/2026</p>
                <section>
                  <h2>Segmento II - Mercado para la Población</h2>
                  <table>
                    <thead>
                      <tr><th>Moneda</th><th>Código</th><th>Tasa Oficial</th><th>Compra</th><th>Venta</th></tr>
                    </thead>
                    <tbody>
                      <tr><td>Dólar estadounidense</td><td>USD</td><td>24.00</td><td>110.40</td><td>123.60</td></tr>
                      <tr><td>Euro</td><td>EUR</td><td>26.15</td><td>120.50</td><td>134.10</td></tr>
                      <tr><td>Dólar canadiense</td><td>CAD</td><td>17.50</td><td>80.10</td><td>89.40</td></tr>
                    </tbody>
                  </table>
                </section>
                <section>
                  <h2>Segmento III - Tasa Especial</h2>
                  <table>
                    <thead>
                      <tr><th>Moneda</th><th>Tasa Vigente</th></tr>
                    </thead>
                    <tbody>
                      <tr><td>USD</td><td>412.50</td></tr>
                      <tr><td>EUR</td><td>446.20</td></tr>
                    </tbody>
                  </table>
                </section>
                <script>
                  new Chart(ctx, {
                    type: 'line',
                    data: {
                      labels: ["2026-04-12", "2026-04-13", "2026-04-14", "2026-01-10"],
                      datasets: [
                        { label: "USD Población", data: [120.0, 121.5, 123.6, 110.0] }
                      ]
                    }
                  });
                </script>
              </body>
            </html>
        """.trimIndent()

        val snap = BccRatesParser.parse(html, fetchedAt = refNow)
        assertEquals(DataSourceType.BCC, snap.source)
        assertTrue(snap.formal.isNotEmpty())

        val popUsd = snap.formal.first {
            it.entity.contains(BccRatesParser.SEGMENT_POPULATION) && it.currency == "USD"
        }
        assertEquals(110.40, popUsd.buy, 0.001)
        assertEquals(123.60, popUsd.sell, 0.001)

        val specialUsd = snap.formal.first {
            it.entity.contains(BccRatesParser.SEGMENT_SPECIAL) && it.currency == "USD"
        }
        assertEquals(412.50, specialUsd.buy, 0.001)
        assertEquals(412.50, specialUsd.sell, 0.001)

        // Debe incluir puntos históricos recientes del gráfico y descartar enero (>30 días)
        val popHistory = snap.historicalOfficial.filter {
            it.currency == "USD" && it.segment == BccRatesParser.SEGMENT_POPULATION
        }
        assertTrue(popHistory.any { it.cup == 120.0 })
        assertTrue(popHistory.any { it.cup == 121.5 })
        assertFalse(snap.historicalOfficial.any { it.cup == 110.0 })
    }

    @Test(expected = ParseException::class)
    fun `bcc throws ParseException when no valid rates exist`() {
        BccRatesParser.parse("<html><body><table><tr><td>USD</td><td>0.00</td></tr></table></body></html>", refNow)
    }

    @Test
    fun `bcc parses api json schema with all currencies and 30d history`() {
        val activeJson = """
            {
              "fecha": "2026-04-15",
              "tasas": [
                { "codigoMoneda": "USD", "segmento": "Oficial", "valor": 24.0 },
                { "codigoMoneda": "USD", "segmento": "Población", "valor": 120.0 },
                { "codigoMoneda": "USD", "segmento": "Especial", "valor": 412.5 },
                { "codigoMoneda": "EUR", "segmento": "Población", "valor": 134.1 },
                { "codigoMoneda": "CAD", "segmento": "Población", "valor": 89.4 },
                { "codigoMoneda": "GBP", "segmento": "Población", "valor": 152.0 },
                { "codigoMoneda": "MLC", "segmento": "Población", "valor": 120.0 },
                { "codigoMoneda": "MXN", "segmento": "Población", "valor": 7.1 },
                { "codigoMoneda": "JPY", "segmento": "Población", "valor": 0.85 },
                { "codigoMoneda": "RUB", "segmento": "Población", "valor": 1.32 }
              ]
            }
        """.trimIndent()
        val historyJson = """
            [
              { "fecha": "2026-04-10", "codigoMoneda": "USD", "segmento": "Población", "valor": 118.5 },
              { "fecha": "2026-04-14", "codigoMoneda": "EUR", "segmento": "Población", "valor": 133.0 },
              { "fecha": "2026-01-01", "codigoMoneda": "USD", "segmento": "Población", "valor": 110.0 }
            ]
        """.trimIndent()

        val snap = BccRatesParser.parseJson(activeJson, fetchedAt = refNow, historyJsonRaw = historyJson)
        assertEquals(10, snap.formal.size)
        val currencies = snap.formal.map { it.currency }.toSet()
        assertEquals(setOf("USD", "EUR", "CAD", "GBP", "MLC", "MXN", "JPY", "RUB"), currencies)

        val usdPop = snap.formal.first {
            it.currency == "USD" && it.entity.contains(BccRatesParser.SEGMENT_POPULATION)
        }
        assertEquals(120.0, usdPop.sell, 0.001)

        assertTrue(snap.historicalOfficial.any { it.currency == "USD" && it.cup == 118.5 })
        assertTrue(snap.historicalOfficial.any { it.currency == "EUR" && it.cup == 133.0 })
        assertFalse(snap.historicalOfficial.any { it.cup == 110.0 })
    }

    @Test
    fun `bcc parses html table when currency code sits after country and currency name columns`() {
        val html = """
            <html><body>
              <p>Vigente desde: 15/04/2026</p>
              <table>
                <thead>
                  <tr>
                    <th>País</th>
                    <th>Moneda</th>
                    <th>Código</th>
                    <th>Tasa Oficial</th>
                    <th>Población</th>
                    <th>Especial</th>
                  </tr>
                </thead>
                <tbody>
                  <tr><td>EE.UU.</td><td>Dólar</td><td>USD</td><td>24.00</td><td>120.00</td><td>412.50</td></tr>
                  <tr><td>Zona Euro</td><td>Euro</td><td>EUR</td><td>26.15</td><td>134.10</td><td>446.20</td></tr>
                  <tr><td>Canadá</td><td>Dólar canadiense</td><td>CAD</td><td>17.50</td><td>89.40</td><td>295.00</td></tr>
                  <tr><td>Reino Unido</td><td>Libra esterlina</td><td>GBP</td><td>30.20</td><td>152.00</td><td>510.00</td></tr>
                  <tr><td>Cuba</td><td>Moneda Libremente Convertible</td><td>MLC</td><td>24.00</td><td>120.00</td><td>265.00</td></tr>
                </tbody>
              </table>
            </body></html>
        """.trimIndent()

        val snap = BccRatesParser.parse(html, fetchedAt = refNow)
        val currencies = snap.formal.map { it.currency }.toSet()
        assertEquals(setOf("USD", "EUR", "CAD", "GBP", "MLC"), currencies)
        assertTrue(snap.formal.any { it.currency == "GBP" && it.sell == 152.00 && it.entity.contains(BccRatesParser.SEGMENT_POPULATION) })
        assertTrue(snap.formal.any { it.currency == "USD" && it.sell == 412.50 && it.entity.contains(BccRatesParser.SEGMENT_SPECIAL) })
    }

    @Test
    fun `bcc parses live api activas schema with fechaDia and tasaOficial_tasaPublica_tasaEspecial`() {
        val activeJson = """
            {
              "fechaDia": "2026-04-15",
              "tasas": [
                { "codigoMoneda": "USD", "tasaOficial": 24.0, "tasaPublica": 120.0, "tasaEspecial": 412.5 },
                { "codigoMoneda": "EUR", "tasaOficial": 26.15, "tasaPublica": 134.1, "tasaEspecial": 446.2 },
                { "codigoMoneda": "CAD", "tasaOficial": 17.5, "tasaPublica": 89.4, "tasaEspecial": 295.0 },
                { "codigoMoneda": "GBP", "tasaOficial": 30.2, "tasaPublica": 152.0, "tasaEspecial": 510.0 },
                { "codigoMoneda": "MXN", "tasaOficial": 1.3, "tasaPublica": 7.1, "tasaEspecial": 22.8 }
              ]
            }
        """.trimIndent()
        val eurHistoryJson = """
            [
              { "fecha": "2026-04-13", "tasaOficial": 26.0, "tasaPublica": 133.2, "tasaEspecial": 442.0 },
              { "fecha": "2026-04-14", "tasaOficial": 26.1, "tasaPublica": 133.8, "tasaEspecial": 445.0 }
            ]
        """.trimIndent()

        val eurPoints = BccRatesParser.parseHistoryJson(eurHistoryJson, refNow, currencyHint = "EUR")
        val snap = BccRatesParser.parseJson(activeJson, fetchedAt = refNow, extraHistoryPoints = eurPoints)

        assertTrue(snap.isFormalApproximate)
        assertEquals(2026, snap.formalTimestamp?.year)
        assertEquals(4, snap.formalTimestamp?.monthValue)
        assertEquals(15, snap.formalTimestamp?.dayOfMonth)
        assertEquals(15, snap.formal.size)
        assertEquals(setOf("USD", "EUR", "CAD", "GBP", "MXN"), snap.formal.map { it.currency }.toSet())

        assertTrue(snap.formal.any { it.entity.contains(BccRatesParser.SEGMENT_DEFAULT) && it.currency == "EUR" && it.sell == 26.15 })
        assertTrue(snap.formal.any { it.entity.contains(BccRatesParser.SEGMENT_POPULATION) && it.currency == "GBP" && it.sell == 152.0 })
        assertTrue(snap.formal.any { it.entity.contains(BccRatesParser.SEGMENT_SPECIAL) && it.currency == "MXN" && it.sell == 22.8 })

        assertTrue(snap.historicalOfficial.any { it.currency == "EUR" && it.segment == BccRatesParser.SEGMENT_POPULATION && it.cup == 133.2 })
        assertTrue(snap.historicalOfficial.any { it.currency == "EUR" && it.segment == BccRatesParser.SEGMENT_SPECIAL && it.cup == 445.0 })
    }

    @Test
    fun `bcc parses columnar bc_gob_cu html table with rowspan operations and MLC body label`() {
        val html = """
            <html><body>
              <p>Vigente desde: 15/04/2026</p>
              <table>
                <thead>
                  <tr>
                    <th>Institución</th>
                    <th>Operación</th>
                    <th>Tipo</th>
                    <th>EUR</th>
                    <th>USD</th>
                    <th>CAD</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td>BCC</td>
                    <td>Tasas oficiales</td>
                    <td>Transferencia cuentas MLC</td>
                    <td>994.9302</td>
                    <td>922.0000</td>
                    <td>641.7931</td>
                  </tr>
                  <tr>
                    <td rowspan="2">Población</td>
                    <td>Compra</td>
                    <td>Efectivo</td>
                    <td>130.50</td>
                    <td>110.40</td>
                    <td>80.10</td>
                  </tr>
                  <tr>
                    <td>Venta</td>
                    <td>Efectivo</td>
                    <td>140.20</td>
                    <td>123.60</td>
                    <td>89.40</td>
                  </tr>
                </tbody>
              </table>
            </body></html>
        """.trimIndent()

        val snap = BccRatesParser.parse(html, fetchedAt = refNow)
        val currencies = snap.formal.map { it.currency }.toSet()
        assertEquals(setOf("EUR", "USD", "CAD"), currencies)
        assertFalse("Must not collapse columnar currencies into single MLC row", "MLC" in currencies)

        val officialUsd = snap.formal.first {
            it.entity.contains(BccRatesParser.SEGMENT_DEFAULT) && it.currency == "USD"
        }
        assertEquals(922.0, officialUsd.buy, 0.001)
        assertEquals(922.0, officialUsd.sell, 0.001)

        val popEur = snap.formal.first {
            it.entity.contains(BccRatesParser.SEGMENT_POPULATION) && it.currency == "EUR"
        }
        assertEquals(130.50, popEur.buy, 0.001)
        assertEquals(140.20, popEur.sell, 0.001)
    }

    @Test
    fun `orderFormalEntityGroups orders Especial Poblacion Oficial descending by highest rate`() {
        val formalRates = listOf(
            BankRate(entity = "${BccRatesParser.BCC_ENTITY_PREFIX} · ${BccRatesParser.SEGMENT_DEFAULT}", currency = "USD", buy = 24.0, buyDelta = null, sell = 24.0, sellDelta = null, timestamp = refNow),
            BankRate(entity = "${BccRatesParser.BCC_ENTITY_PREFIX} · ${BccRatesParser.SEGMENT_POPULATION}", currency = "USD", buy = 110.4, buyDelta = null, sell = 123.6, sellDelta = null, timestamp = refNow),
            BankRate(entity = "${BccRatesParser.BCC_ENTITY_PREFIX} · ${BccRatesParser.SEGMENT_SPECIAL}", currency = "USD", buy = 412.5, buyDelta = null, sell = 412.5, sellDelta = null, timestamp = refNow),
            BankRate(entity = "${BccRatesParser.BCC_ENTITY_PREFIX} · ${BccRatesParser.SEGMENT_SPECIAL}", currency = "EUR", buy = 446.2, buyDelta = null, sell = 446.2, sellDelta = null, timestamp = refNow),
            BankRate(entity = "${BccRatesParser.BCC_ENTITY_PREFIX} · ${BccRatesParser.SEGMENT_DEFAULT}", currency = "EUR", buy = 26.15, buyDelta = null, sell = 26.15, sellDelta = null, timestamp = refNow)
        )

        val ordered = orderFormalEntityGroups(formalRates)
        assertEquals(3, ordered.size)
        assertTrue(ordered[0].first.contains(BccRatesParser.SEGMENT_SPECIAL))
        assertTrue(ordered[1].first.contains(BccRatesParser.SEGMENT_POPULATION))
        assertTrue(ordered[2].first.contains(BccRatesParser.SEGMENT_DEFAULT))
    }
}
