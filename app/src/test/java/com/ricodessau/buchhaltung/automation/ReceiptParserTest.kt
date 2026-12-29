package com.ricodessau.buchhaltung.automation

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiptParserTest {

    private fun rows(vararg rows: String) = rows.mapIndexed { i, text -> OcrLine(text, 0, i * 40, i * 40 + 30) }

    @Test
    fun readsShopReceipt() {
        val result = ReceiptParser.parse(
            rows("Baumarkt Dessau", "Musterweg 1", "Schrauben 4,99 A", "Zwischensumme 24,98", "SUMME EUR 24,98", "Gegeben Bar 50,00", "Rückgeld 25,02", "MwSt 19,00% 3,99", "12.11.26 14:33"),
            today = "2026-12-29"
        )
        assertEquals(ReceiptData("Baumarkt Dessau", "2026-11-12", BigDecimal("24.98")), result)
    }

    @Test
    fun joinsLabelAndAmountOnSameHeight() {
        val lines = listOf(OcrLine("1.299,00 €", 400, 203, 231), OcrLine("Gesamtbetrag", 10, 200, 230), OcrLine("Technik AG", 10, 0, 30), OcrLine("Netto 1.091,60", 10, 160, 190))
        assertEquals(BigDecimal("1299.00"), ReceiptParser.parse(lines, "2026-12-29").amount)
    }

    @Test
    fun ignoresFutureDatesAndDoesNotGuessAmount() {
        val result = ReceiptParser.parse(rows("Laden", "Garantie bis 01.01.2030", "Artikel 5,00", "Datum 2026-02-28"), "2026-12-29")
        assertEquals("2026-02-28", result.date)
        assertEquals(null, result.amount)
    }
}
