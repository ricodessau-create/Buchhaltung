package com.ricodessau.buchhaltung.data.invoice

import com.ricodessau.buchhaltung.data.transaction.Transaction
import java.math.BigDecimal
import java.math.RoundingMode

/** Leitet aus einer Rechnung die zugehörigen Einnahme-Buchungen ab. */
object InvoiceBooking {

    enum class Action { WRITE, REMOVE, KEEP }

    fun isPaid(status: String): Boolean = status.lowercase() in listOf("bezahlt", "paid")

    /**
     * Rechnungen, die schon vor Einführung der automatischen Buchung bezahlt waren, wurden
     * möglicherweise von Hand gebucht. Sie bleiben unberührt (KEEP), damit nichts doppelt zählt.
     */
    fun actionFor(previousStatus: String?, newStatus: String, alreadyBooked: Boolean): Action = when {
        !isPaid(newStatus) -> Action.REMOVE
        alreadyBooked -> Action.WRITE
        previousStatus != null && isPaid(previousStatus) -> Action.KEEP
        else -> Action.WRITE
    }

    fun entriesFor(invoice: Invoice): List<Transaction> {
        val gross = cents(invoice.grossAmount)
        val net = if (invoice.showVat) cents(invoice.netAmount) else gross
        val vat = gross - net
        val date = invoice.paymentDate.ifBlank { invoice.date }

        fun entry(category: String, amount: BigDecimal) = Transaction(
            date = date,
            type = "income",
            category = category,
            description = "Rechnung ${invoice.number} – ${invoice.customer}",
            amount = amount.toDouble(),
            receiptNumber = invoice.number,
            invoiceId = invoice.id
        )

        return buildList {
            add(entry("Betriebseinnahmen", net))
            if (vat.signum() > 0) add(entry("Umsatzsteuer (vereinnahmt)", vat))
        }
    }

    private fun cents(value: Double): BigDecimal =
        BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP)
}
