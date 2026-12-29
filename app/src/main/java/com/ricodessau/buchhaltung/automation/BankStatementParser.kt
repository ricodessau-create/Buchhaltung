package com.ricodessau.buchhaltung.automation

import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** Ein Kontoumsatz; [amount] ist bei Abbuchungen negativ. */
data class BankLine(val date: String, val amount: BigDecimal, val name: String, val purpose: String)

data class BankStatement(
    val lines: List<BankLine>,
    /** Zeilen, die nicht lesbar waren. */
    val unreadable: Int = 0,
    /** Vorgemerkte Umsätze und Fremdwährungen. */
    val skipped: Int = 0
)

class BankFormatException(message: String) : Exception(message)

/** Liest Kontoauszüge als CSV (gängige deutsche Banken) oder CAMT-XML, auch in einer ZIP-Datei. */
object BankStatementParser {

    private const val MAX_BYTES = 20 * 1024 * 1024

    private val DATE = listOf("buchungstag", "buchungsdatum", "bookingdate", "buchung", "datum", "date", "wertstellung", "valutadatum", "valuta")
    private val AMOUNT = listOf("betrag", "betrageur", "umsatz", "umsatzineur", "umsatzeur", "amount", "amounteur")
    private val DEBIT = listOf("soll", "solleur", "belastung", "lastschrift")
    private val CREDIT = listOf("haben", "habeneur", "gutschrift")
    private val SIGN = listOf("sh", "sollhaben", "hs", "habensoll", "sollhabenkennzeichen")
    private val CURRENCY = listOf("waehrung", "currency")
    private val STATUS = listOf("status", "info")
    private val PAYER = listOf("zahlungspflichtiger", "auftraggeber")
    private val PAYEE = listOf("zahlungsempfaengerin", "zahlungsempfaenger", "beguenstigter", "empfaenger")
    private val NAME = listOf(
        "beguenstigterzahlungspflichtiger", "namezahlungsbeteiligter", "auftraggeberempfaenger",
        "beguenstigterauftraggeber", "auftraggeberbeguenstigter", "auftraggeberzahlungsempfaenger",
        "empfaengerauftraggeber", "empfaengerzahlungspflichtiger", "partnername", "payee", "name"
    )
    private val PURPOSE = listOf("verwendungszweck", "paymentreference", "vorgangverwendungszweck", "beschreibung", "buchungstext")

    fun parse(bytes: ByteArray): BankStatement {
        if (bytes.isEmpty()) throw BankFormatException("Die Datei ist leer.")
        if (bytes.size > MAX_BYTES) throw BankFormatException("Die Datei ist zu groß.")
        if (bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) return parseZip(bytes)
        if (bytes.size > 4 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "%PDF") {
            throw BankFormatException("Das ist eine PDF-Datei. Bitte im Online-Banking den Export als CSV oder CAMT wählen.")
        }
        val text = decode(bytes)
        return if (text.trimStart().startsWith("<")) parseCamt(bytes, text) else parseCsv(text)
    }

    // ---------- ZIP

    private fun parseZip(bytes: ByteArray): BankStatement {
        val parts = mutableListOf<BankStatement>()
        var total = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory || !Regex("(?i).+\\.(xml|csv)$").matches(entry.name)) continue
                val content = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val read = zip.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_BYTES) throw BankFormatException("Die ZIP-Datei ist zu groß.")
                    content.write(buffer, 0, read)
                }
                parts += parse(content.toByteArray())
            }
        }
        if (parts.isEmpty()) throw BankFormatException("In der ZIP-Datei ist kein Kontoauszug als CSV oder XML.")
        return BankStatement(parts.flatMap { it.lines }, parts.sumOf { it.unreadable }, parts.sumOf { it.skipped })
    }

    // ---------- CAMT

    private fun parseCamt(bytes: ByteArray, text: String): BankStatement {
        // Kontoauszüge brauchen keine DTD; sie wäre ein Einfallstor für manipulierte Dateien.
        if (text.contains("<!DOCTYPE", ignoreCase = true)) throw BankFormatException("Dieses XML-Format wird nicht unterstützt.")
        val document = try {
            DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
                .newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        } catch (e: Exception) {
            throw BankFormatException("Die XML-Datei ist beschädigt.")
        }
        val entries = document.documentElement.descendants("Ntry")
        if (entries.isEmpty() && document.documentElement.descendants("Stmt").isEmpty() && document.documentElement.descendants("Rpt").isEmpty()) {
            throw BankFormatException("Das ist kein CAMT-Kontoauszug.")
        }
        val lines = mutableListOf<BankLine>()
        var unreadable = 0
        var skipped = 0
        entries.forEach { entry ->
            val amountElement = entry.child("Amt")
            val status = entry.child("Sts")?.let { it.child("Cd")?.textContent ?: it.textContent }?.trim().orEmpty()
            if (status == "PDNG" || (amountElement?.getAttribute("Ccy") ?: "EUR") != "EUR") {
                skipped++
                return@forEach
            }
            val booking = entry.child("BookgDt") ?: entry.child("ValDt")
            val date = (booking?.child("Dt") ?: booking?.child("DtTm"))?.textContent?.trim()?.take(10).orEmpty()
            val value = amountElement?.textContent?.trim()?.toBigDecimalOrNull()
            if (value == null || !IsoDate.isValid(date)) {
                unreadable++
                return@forEach
            }
            val debit = entry.child("CdtDbtInd")?.textContent?.trim() == "DBIT"
            val names = entry.descendants("RltdPties").mapNotNull { parties ->
                val party = parties.child(if (debit) "Cdtr" else "Dbtr")
                (party?.child("Pty") ?: party)?.child("Nm")?.textContent
            }
            val purpose = entry.descendants("Ustrd").joinToString(" ") { it.textContent }
                .ifBlank { entry.child("AddtlNtryInf")?.textContent.orEmpty() }
            lines += BankLine(date, if (debit) value.negate() else value, clean(names.distinct().joinToString(", ")), clean(purpose))
        }
        return BankStatement(lines, unreadable, skipped)
    }

    private fun Element.child(name: String): Element? {
        var node = firstChild
        while (node != null) {
            if (node is Element && node.localName == name) return node
            node = node.nextSibling
        }
        return null
    }

    private fun Element.descendants(name: String): List<Element> {
        val nodes = getElementsByTagNameNS("*", name)
        return (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
    }

    // ---------- CSV

    private fun parseCsv(text: String): BankStatement {
        // Vor der Kopfzeile stehen je nach Bank Angaben zum Konto.
        val candidates = listOf(';', ',', '\t').mapNotNull { delimiter ->
            val rows = readCsv(text, delimiter)
            val header = rows.take(40).indexOfFirst { isHeader(it.map(::normalize)) }
            if (header >= 0) rows to header else null
        }
        val (rows, headerIndex) = candidates.maxByOrNull { (rows, index) -> rows[index].size }
            ?: throw BankFormatException("Das Format der Datei ist unbekannt. Bitte im Online-Banking den Export als CSV oder CAMT wählen.")
        val header = rows[headerIndex].map(::normalize)
        fun column(names: List<String>) = names.firstNotNullOfOrNull { name -> header.indexOf(name).takeIf { it >= 0 } }

        val dateColumn = column(DATE)!!
        val amountColumn = column(AMOUNT)
        val debitColumn = column(DEBIT)
        val creditColumn = column(CREDIT)
        val signColumn = column(SIGN)
        // Die Währung des Betrags steht dahinter; davor kann die des Saldos stehen (ING).
        val currencyColumn = header.indices.filter { header[it] in CURRENCY }
            .let { all -> all.firstOrNull { it > (amountColumn ?: -1) } ?: all.firstOrNull() }
        val statusColumn = column(STATUS)
        val nameColumn = column(NAME)
        val payerColumn = column(PAYER)
        val payeeColumn = column(PAYEE)
        val purposeColumn = column(PURPOSE)

        val lines = mutableListOf<BankLine>()
        var unreadable = 0
        var skipped = 0
        rows.drop(headerIndex + 1).forEach { row ->
            fun cell(index: Int?): String = index?.let { row.getOrNull(it) }?.trim().orEmpty()
            if (row.all { it.isBlank() }) return@forEach

            val currency = cell(currencyColumn).uppercase()
            if (cell(statusColumn).contains("vorgemerkt", ignoreCase = true) || (currency.isNotEmpty() && currency != "EUR" && currency != "€")) {
                skipped++
                return@forEach
            }
            val date = parseDate(cell(dateColumn))
            var amount = if (amountColumn != null) parseAmount(cell(amountColumn)) else {
                val debit = parseAmount(cell(debitColumn))?.abs()
                val credit = parseAmount(cell(creditColumn))?.abs()
                if (debit == null && credit == null) null else (credit ?: BigDecimal.ZERO) - (debit ?: BigDecimal.ZERO)
            }
            if (amount != null && cell(signColumn).uppercase() in listOf("S", "SOLL")) amount = amount.abs().negate()
            if (date == null || amount == null) {
                unreadable++
                return@forEach
            }
            if (amount.signum() == 0) return@forEach
            val name = cell(nameColumn).ifEmpty { cell(if (amount.signum() < 0) payeeColumn else payerColumn) }
            lines += BankLine(date, amount, clean(name), clean(cell(purposeColumn)))
        }
        return BankStatement(lines, unreadable, skipped)
    }

    private fun isHeader(cells: List<String>): Boolean =
        cells.any { it in DATE } && (cells.any { it in AMOUNT } || (cells.any { it in DEBIT } && cells.any { it in CREDIT }))

    /** „Betrag (€)“ → „betrag“, „Begünstigter/Zahlungspflichtiger“ → „beguenstigterzahlungspflichtiger“. */
    private fun normalize(cell: String): String =
        cell.lowercase().replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
            .replace("*r", "r").replace("*in", "in")
            .filter { it in 'a'..'z' || it in '0'..'9' }

    private fun readCsv(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() { row.add(cell.toString()); cell.setLength(0) }
        fun endRow() { endCell(); rows.add(row); row = mutableListOf() }
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                quoted && c == '"' -> quoted = false
                quoted -> cell.append(c)
                c == '"' && cell.isBlank() -> { cell.setLength(0); quoted = true }
                c == delimiter -> endCell()
                c == '\n' -> endRow()
                c == '\r' -> if (text.getOrNull(i + 1) != '\n') endRow()
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    fun parseDate(value: String): String? {
        Regex("^(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4}|\\d{2})\\b.*").matchEntire(value)?.let {
            val (day, month, year) = it.destructured
            return IsoDate.ofOrNull(if (year.length == 2) 2000 + year.toInt() else year.toInt(), month.toInt(), day.toInt())
        }
        return value.take(10).takeIf(IsoDate::isValid)
    }

    /** Versteht 1.234,56 · 1234.56 · -12,50 · 12,50- · 12,50 €. */
    fun parseAmount(value: String): BigDecimal? {
        val compact = value.replace('−', '-').filter { it.isDigit() || it in ",.-+" }
        val negative = compact.startsWith("-") || compact.endsWith("-")
        val number = compact.trim('-', '+')
        if (number.none { it.isDigit() } || number.any { it == '-' || it == '+' }) return null
        val comma = number.lastIndexOf(',')
        val dot = number.lastIndexOf('.')
        val decimal = when {
            comma >= 0 && dot >= 0 -> maxOf(comma, dot)
            comma >= 0 -> if (number.count { it == ',' } == 1) comma else -1
            // „1.234“ ist auf deutschen Auszügen ein Tausenderpunkt.
            dot >= 0 -> if (number.count { it == '.' } == 1 && number.length - dot - 1 != 3) dot else -1
            else -> -1
        }
        val digits = if (decimal < 0) number.filter { it.isDigit() }
                     else number.take(decimal).filter { it.isDigit() }.ifEmpty { "0" } + "." + number.drop(decimal + 1)
        val result = digits.trimEnd('.').toBigDecimalOrNull() ?: return null
        return if (negative) result.negate() else result
    }

    private fun decode(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
    } catch (e: CharacterCodingException) {
        String(bytes, Charset.forName("windows-1252"))
    }

    private fun clean(value: String): String = value.replace(Regex("\\s+"), " ").trim()
}
