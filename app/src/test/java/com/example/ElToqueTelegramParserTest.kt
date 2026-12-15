package com.example

import com.example.data.remote.parser.ElToqueTelegramParser
import com.example.domain.model.DataSourceType
import com.example.domain.model.ParseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ElToqueTelegramParserTest {

    private fun readResource(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "Missing test resource: $name"
        }.bufferedReader().use { it.readText() }

    @Test
    fun `parses latest telegram message with 4_12_2026 12_00am date and without MLC`() {
        val html = readResource("telegram_sample.html")
        val snapshot = ElToqueTelegramParser.parseHtml(html)

        assertEquals(DataSourceType.TELEGRAM, snapshot.source)
        assertFalse(snapshot.isInformalApproximate)

        // Fecha "4/12/2026 12:00am" => 2026-12-04 00:00 America/Havana
        assertEquals(2026, snapshot.informalTimestamp.year)
        assertEquals(12, snapshot.informalTimestamp.monthValue)
        assertEquals(4, snapshot.informalTimestamp.dayOfMonth)
        assertEquals(0, snapshot.informalTimestamp.hour)
        assertEquals(0, snapshot.informalTimestamp.minute)

        // Mensaje más reciente no incluye MLC
        assertTrue(snapshot.informal.none { it.code == "MLC" })

        val usd = snapshot.informal.first { it.code == "USD" }
        assertEquals(970.00, usd.cup, 0.001)
        assertEquals(3.00, usd.delta24h ?: 0.0, 0.001)

        val cad = snapshot.informal.first { it.code == "CAD" }
        assertEquals(640.36, cad.cup, 0.001)
        assertEquals(3.22, cad.delta24h ?: 0.0, 0.001)

        val zelle = snapshot.informal.first { it.code == "ZELLE" }
        assertEquals(1007.58, zelle.cup, 0.001)
        assertEquals(-6.48, zelle.delta24h ?: 0.0, 0.001)
    }

    @Test(expected = ParseException::class)
    fun `throws ParseException when telegram html contains no valid rate messages`() {
        val emptyHtml = "<html><body><div class='tgme_widget_message_text'>Hola Cuba</div></body></html>"
        ElToqueTelegramParser.parseHtml(emptyHtml)
    }
}
