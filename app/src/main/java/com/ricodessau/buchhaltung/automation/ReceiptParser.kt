package com.ricodessau.buchhaltung.automation

import java.math.BigDecimal
import kotlin.math.abs

/** Eine erkannte Textzeile mit ihrer Lage auf dem Foto. */
data class OcrLine(val text: String, val left: Int, val top: Int, val bottom: Int)

data class ReceiptData(val merchant: String, val date: String?, val amount: BigDecimal?)

/** Sucht Händler, Datum und Gesamtbetrag im Text eines Belegs. */
object ReceiptParser {

    private val AMOUNT = Regex("(?<![\\d.,])(\\d{1,3}(?:[. ]\\d{3})+|\\d{1,6})\\s?[,.]\\s?(\\d{2})(?![\\d%]|[.,]\\d|\\s?%)")
    private val DATE = Regex("(?<!\\d)(\\d{1,2})\\s?\\.\\s?(\\d{1,2})\\s?\\.\\s?(\\d{4}|\\d{2})(?!\\d)|(?<!\\d)(\\d{4})-(\\d{2})-(\\d{2})(?!\\d)")
    private val STRONG_TOTAL = listOf("gesamtbetrag", "endbetrag", "rechnungsbetrag", "zu zahlen", "zahlbetrag", "gesamtsumme")
    private val TOTAL = listOf("summe", "gesamt", "total", "betrag")
    private val NOT_TOTAL = listOf("zwischensumme", "netto", "mwst", "ust", "steuer", "rückgeld", "ruckgeld", "gegeben", "rabatt", "erspar", "punkte", "pfand")

    fun parse(lines: List<OcrLine>, today: String): ReceiptData {
        val rows = joinRows(lines)
        return ReceiptData(findMerchant(rows), findDate(rows, today), findAmount(rows))
    }

    /** Beschriftung und Betrag erkennt die Kamera oft getrennt; gleiche Höhe heißt gleiche Zeile. */
    fun joinRows(lines: List<OcrLine>): List<String> {
        val rows = mutableListOf<MutableList<OcrLine>>()
        lines.sortedBy { it.top + it.bottom }.forEach { line ->
            val center = (line.top + line.bottom) / 2
            val row = rows.lastOrNull()?.takeIf { existing ->
                val first = existing.first()
                abs(center - (first.top + first.bottom) / 2) <= maxOf(4, minOf(line.bottom - line.top, first.bottom - first.top) / 2)
            }
            if (row != null) row.add(line) else rows.add(mutableListOf(line))
        }
        return rows.map { row -> row.sortedBy { it.left }.joinToString(" ") { it.text.trim() } }
    }

    private fun findAmount(rows: List<String>): BigDecimal? {
        val candidates = rows.filter { row -> NOT_TOTAL.none { it in row.lowercase() } }
        listOf(STRONG_TOTAL, TOTAL).forEach { words ->
            candidates.filter { row -> words.any { it in row.lowercase() } }
                .flatMap(::amounts).maxOrNull()?.let { return it }
        }
        // Ohne beschriftete Summe wäre jeder Betrag geraten.
        return null
    }

    private fun amounts(row: String): List<BigDecimal> = AMOUNT.findAll(row.replace(DATE, " "))
        .mapNotNull { (it.groupValues[1].filter(Char::isDigit) + "." + it.groupValues[2]).toBigDecimalOrNull() }
        .filter { it.signum() > 0 }.toList()

    private fun findDate(rows: List<String>, today: String): String? = rows.asSequence()
        .flatMap { DATE.findAll(it) }
        .mapNotNull { match ->
            val g = match.groupValues
            if (g[1].isNotEmpty()) {
                IsoDate.ofOrNull(if (g[3].length == 2) 2000 + g[3].toInt() else g[3].toInt(), g[2].toInt(), g[1].toInt())
            } else {
                IsoDate.ofOrNull(g[4].toInt(), g[5].toInt(), g[6].toInt())
            }
        }
        // Zukünftige Daten sind Garantie- oder Zahlungsfristen, sehr alte Lesefehler.
        .firstOrNull { it <= today && IsoDate.daysBetween(it, today) <= 3 * 366 }

    private fun findMerchant(rows: List<String>): String = rows.take(6)
        .firstOrNull { row -> row.count { it.isLetter() } >= 3 && row.count { it.isLetter() } > row.count { it.isDigit() } }
        ?.take(60).orEmpty()
}
