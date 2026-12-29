package com.ricodessau.buchhaltung.automation

import com.ricodessau.buchhaltung.data.invoice.Invoice
import com.ricodessau.buchhaltung.data.invoice.InvoiceBooking
import com.ricodessau.buchhaltung.data.transaction.Transaction
import com.ricodessau.buchhaltung.ui.reports.EuerCalculator
import com.ricodessau.buchhaltung.ui.reports.TaxCategories
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import kotlin.math.abs

/** Vorschlag für einen Kontoumsatz. Gebucht wird erst, was der Nutzer bestätigt. */
data class ImportProposal(
    val key: String,
    val line: BankLine,
    /** Offene Rechnung, die dieser Eingang bezahlt; null = normale Buchung. */
    val invoice: Invoice? = null,
    val category: String? = null,
    val vatRate: Int = 0,
    val selected: Boolean = false,
    val note: String = ""
) {
    val isIncome: Boolean get() = line.amount.signum() > 0
    val isReady: Boolean get() = invoice != null || category != null
}

object BankMatcher {

    fun propose(
        lines: List<BankLine>,
        transactions: List<Transaction>,
        invoices: List<Invoice>,
        ownerName: String = ""
    ): List<ImportProposal> {
        val importedKeys = transactions.map { it.importKey }.filter { it.isNotEmpty() }.toSet()
        val movements = existingMovements(transactions).toMutableList()
        val openInvoices = invoices.filter { it.status.lowercase() !in listOf("bezahlt", "paid", "storniert", "cancelled") }.toMutableList()
        val paidUnbooked = invoices.filter { invoice ->
            InvoiceBooking.isPaid(invoice.status) && transactions.none { it.invoiceId == invoice.id }
        }
        val occurrences = mutableMapOf<String, Int>()

        return lines.map { line ->
            val base = listOf(line.date, line.amount.setScale(2, RoundingMode.HALF_UP).toPlainString(), line.name, line.purpose).joinToString("|")
            // Zwei gleiche Umsätze am selben Tag sind möglich und bekommen eigene Schlüssel.
            val occurrence = (occurrences[base] ?: 0) + 1
            occurrences[base] = occurrence
            val key = sha256("$base|$occurrence")
            key to line
        }.filterNot { (key, _) -> key in importedKeys }.map { (key, line) ->
            val proposal = ImportProposal(key, line, category = suggestCategory(line, transactions, ownerName))
            val duplicate = movements.filter { it.matches(line) }.minByOrNull { abs(IsoDate.daysBetween(it.date, line.date)) }
            if (duplicate != null) {
                movements.remove(duplicate)
                return@map proposal.copy(note = "Wahrscheinlich schon gebucht: ${duplicate.label}")
            }
            if (!proposal.isIncome) {
                return@map if (proposal.category == null) proposal.copy(note = "Bitte Kategorie wählen")
                else proposal.copy(selected = proposal.category != EuerCalculator.PRIVATE_WITHDRAWAL)
            }
            proposeIncome(proposal, openInvoices, paidUnbooked)
        }
    }

    private fun proposeIncome(proposal: ImportProposal, open: MutableList<Invoice>, paidUnbooked: List<Invoice>): ImportProposal {
        val line = proposal.line
        val text = "${line.name} ${line.purpose}"
        val byNumber = open.filter { mentionsNumber(text, it.number) }
        byNumber.firstOrNull { cents(it.grossAmount) == cents(line.amount) }?.let {
            open.remove(it)
            return proposal.copy(invoice = it, selected = true, note = "Rechnungsnummer und Betrag stimmen überein")
        }
        byNumber.firstOrNull()?.let {
            return proposal.copy(note = "Nennt Rechnung ${it.number}, aber der Betrag weicht ab. Bitte prüfen.")
        }
        paidUnbooked.firstOrNull { mentionsNumber(text, it.number) }?.let {
            return proposal.copy(note = "Rechnung ${it.number} ist schon bezahlt. Bitte dort „Als Einnahme buchen“ wählen.")
        }
        val byAmount = open.filter { cents(it.grossAmount) == cents(line.amount) && it.date <= line.date }
        byAmount.filter { sharesName(line.name, it.customer) }.singleOrNull()?.let {
            open.remove(it)
            return proposal.copy(invoice = it, selected = true, note = "Kunde und Betrag stimmen überein")
        }
        if (byAmount.isNotEmpty()) {
            return proposal.copy(invoice = byAmount.singleOrNull(), note = "Der Betrag passt zu Rechnung ${byAmount.joinToString(" oder ") { it.number }}. Bitte prüfen.")
        }
        return proposal.copy(note = "Keine passende Rechnung gefunden")
    }

    // ---------- Schon vorhandene Buchungen

    private data class Movement(val date: String, val income: Boolean, val cents: BigDecimal, val label: String) {
        fun matches(line: BankLine): Boolean =
            income == (line.amount.signum() > 0) && cents == cents(line.amount.abs()) && abs(IsoDate.daysBetween(date, line.date)) <= 5
    }

    private fun existingMovements(transactions: List<Transaction>): List<Movement> {
        // Aus einem früheren Import stammende Buchungen gehören schon zu einem anderen Umsatz.
        val (linked, single) = transactions.filter { it.importKey.isEmpty() && IsoDate.isValid(it.date) }.partition { it.invoiceId != 0 }
        return single.map { Movement(it.date, it.type == "income", cents(BigDecimal.valueOf(it.amount)), "${it.category} vom ${it.date}") } +
            linked.groupBy { it.invoiceId }.values.map { group ->
                val sum = group.fold(BigDecimal.ZERO) { total, entry -> total + BigDecimal.valueOf(entry.amount) }
                Movement(group.first().date, true, cents(sum), "Rechnung ${group.first().receiptNumber}")
            }
    }

    // ---------- Kategorien

    private val EXPENSE_RULES = listOf(
        "Buchführungskosten" to listOf("steuerberat", "steuerkanzlei", "lexware", "datev"),
        "Bankgebühren" to listOf("kontoführung", "kontofuehrung", "entgeltabschluss", "rechnungsabschluss", "abrechnung kontoentgelt", "bankentgelt"),
        "Telefon & Internet" to listOf("telekom", "vodafone", "telefonica", "1&1", "congstar", "drillisch", "o2"),
        "Software, Hosting & EDV" to listOf("hetzner", "ionos", "strato", "netcup", "all-inkl", "hosting", "domain", "github", "jetbrains", "adobe", "microsoft", "google cloud", "google workspace", "firebase", "openai", "anthropic"),
        "Fahrtkosten / Kfz" to listOf("aral", "shell", "esso", "totalenergies", "tankstelle", "db vertrieb", "deutsche bahn"),
        "Verpackung & Versand" to listOf("dhl", "hermes", "dpd", "gls", "deutsche post"),
        "Versicherungen" to listOf("versicherung", "allianz", "huk", "hiscox", "exali"),
        "Werbekosten" to listOf("google ads", "meta platforms", "facebook", "vistaprint", "flyeralarm"),
        "Miete & Pacht" to listOf("miete", "pacht", "gewerbemiete"),
        "Bürobedarf" to listOf("bürobedarf", "buerobedarf", "staples", "viking", "otto office")
    )

    private fun suggestCategory(line: BankLine, transactions: List<Transaction>, ownerName: String): String? {
        val income = line.amount.signum() > 0
        val type = if (income) "income" else "expense"
        val name = line.name.lowercase()
        val text = "$name ${line.purpose.lowercase()}"

        if (listOf("finanzamt", "finanzkasse", "landeshauptkasse").any { it in text }) {
            return when {
                containsWord(text, listOf("umsatzsteuer", "ust", "umst")) -> if (income) "Umsatzsteuer-Erstattung vom Finanzamt" else "Umsatzsteuer-Zahlung ans Finanzamt"
                !income && containsWord(text, listOf("einkommensteuer", "est", "eink.st")) -> EuerCalculator.INCOME_TAX_PREPAYMENT
                else -> null
            }
        }
        // Gelernt: Was beim letzten Mal für denselben Partner gewählt wurde.
        if (name.length >= 4) {
            transactions.filter { it.type == type && it.importKey.isNotEmpty() && it.invoiceId == 0 && it.description.orEmpty().lowercase().startsWith(name) }
                .maxByOrNull { it.date }?.let { return it.category }
        }
        if (ownerName.length >= 4 && name == ownerName.lowercase()) {
            return if (income) EuerCalculator.PRIVATE_DEPOSIT else EuerCalculator.PRIVATE_WITHDRAWAL
        }
        if (income) return TaxCategories.REVENUE
        return EXPENSE_RULES.firstOrNull { (_, words) -> containsWord(text, words) }?.first
    }

    /** Kurze Wörter müssen allein stehen, sonst fände „o2“ auch „co2“. */
    private fun containsWord(text: String, words: List<String>): Boolean = words.any { word ->
        if (word.length > 5) word in text
        else Regex("(?<![\\p{L}\\d])" + Regex.escape(word) + "(?![\\p{L}\\d])").containsMatchIn(text)
    }

    /** Findet „2026-001“ auch als „2026 001“, aber nicht „2026-1“ in „2026-12“. */
    fun mentionsNumber(text: String, number: String): Boolean {
        val groups = Regex("[\\p{L}\\d]+").findAll(number).map { Regex.escape(it.value) }.toList()
        if (groups.sumOf { it.length } - groups.size * 4 < 3) return false
        val pattern = groups.joinToString("[^\\p{L}\\d]*", prefix = "(?<!\\d)", postfix = "(?!\\d)")
        return Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    private val NAME_NOISE = setOf("gmbh", "ohg", "gbr", "ag", "kg", "ug", "ev", "co", "und", "der", "die", "herr", "frau", "firma")

    private fun sharesName(a: String, b: String): Boolean {
        fun words(value: String) = Regex("\\p{L}{3,}").findAll(value.lowercase()).map { it.value }.filterNot { it in NAME_NOISE }.toSet()
        val customer = words(b)
        return customer.isNotEmpty() && words(a).containsAll(customer)
    }

    private fun cents(value: Double): BigDecimal = cents(BigDecimal.valueOf(value))
    private fun cents(value: BigDecimal): BigDecimal = value.setScale(2, RoundingMode.HALF_UP)

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
}
