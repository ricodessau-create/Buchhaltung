package com.ricodessau.buchhaltung.automation

import com.ricodessau.buchhaltung.data.invoice.Invoice
import com.ricodessau.buchhaltung.data.transaction.Transaction
import com.ricodessau.buchhaltung.ui.reports.EuerCalculator
import com.ricodessau.buchhaltung.ui.reports.EuerForm

data class YearEndItem(val done: Boolean, val text: String)

/** Prüft, ob ein Jahr bereit für EÜR und Steuererklärung ist. */
object YearEndCheck {

    fun run(
        year: Int,
        entries: List<Transaction>,
        invoices: List<Invoice>,
        missingSettings: List<String>,
        smallBusiness: Boolean,
        today: String
    ): List<YearEndItem> = buildList {
        add(if (missingSettings.isEmpty()) YearEndItem(true, "Angaben zum Betrieb sind vollständig")
            else YearEndItem(false, "In den Einstellungen fehlt: ${missingSettings.joinToString(", ")}"))

        val lastMonth = when {
            today < "$year-01-01" -> 0
            today.startsWith("$year-") -> today.substring(5, 7).toInt()
            else -> 12
        }
        val empty = (1..lastMonth).filter { month -> entries.none { it.date.startsWith(IsoDate.of(year, month, 1).take(7)) } }
        add(if (empty.isEmpty()) YearEndItem(true, "In jedem Monat gibt es Buchungen")
            else YearEndItem(false, "Monate ohne Buchungen: ${empty.joinToString(", ") { it.toString().padStart(2, '0') }}. Fehlen Kontoumsätze?"))

        val withoutReceipt = entries.count {
            it.type == "expense" && it.receiptPath.isEmpty() && it.receiptNumber.isBlank() &&
                it.category != EuerCalculator.PRIVATE_WITHDRAWAL && it.category != EuerCalculator.INCOME_TAX_PREPAYMENT && !it.isTaxPrepayment
        }
        add(if (withoutReceipt == 0) YearEndItem(true, "Alle Ausgaben haben einen Beleg oder eine Belegnummer")
            else YearEndItem(false, "$withoutReceipt Ausgabe(n) ohne Belegfoto oder Belegnummer"))

        val unbooked = invoices.count { invoice ->
            invoice.status.lowercase() in listOf("bezahlt", "paid") &&
                invoice.paymentDate.ifBlank { invoice.date }.startsWith("$year-") && entries.none { it.invoiceId == invoice.id }
        }
        if (unbooked > 0) add(YearEndItem(false, "$unbooked bezahlte Rechnung(en) sind nicht automatisch gebucht"))

        val open = invoices.count {
            it.date.startsWith("$year-") && it.status.lowercase() !in listOf("bezahlt", "paid", "storniert", "cancelled")
        }
        if (open > 0) add(YearEndItem(false, "$open Rechnung(en) aus $year sind noch offen. Sie zählen erst im Jahr der Zahlung."))

        EuerForm.create(year, entries, smallBusiness).hints.forEach { add(YearEndItem(false, it)) }
    }

    /**
     * Kennung der fälligen Erinnerung oder null. Zwei Termine: Januar und, falls das Jahr
     * noch nicht erledigt ist, Juni. Verpasste Termine werden bis Ende Juli nachgeholt.
     */
    fun reminderDue(today: String, closedYear: Int, lastReminder: String, hasEntries: Boolean): String? {
        val year = today.take(4).toInt() - 1
        val month = today.substring(5, 7).toInt()
        if (closedYear >= year || !hasEntries || month > 7) return null
        val key = "$year-${if (month < 6) 1 else 2}"
        return key.takeIf { it > lastReminder }
    }
}
