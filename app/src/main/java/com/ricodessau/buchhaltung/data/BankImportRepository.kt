package com.ricodessau.buchhaltung.data

import androidx.room.withTransaction
import com.ricodessau.buchhaltung.automation.BankLine
import com.ricodessau.buchhaltung.automation.BankMatcher
import com.ricodessau.buchhaltung.automation.ImportProposal
import com.ricodessau.buchhaltung.data.invoice.InvoiceBooking
import com.ricodessau.buchhaltung.ui.reports.EuerCalculator
import com.ricodessau.buchhaltung.ui.reports.TaxCategories
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.coroutines.flow.first

class BankImportRepository(private val db: AppDatabase) {

    suspend fun propose(lines: List<BankLine>, ownerName: String): List<ImportProposal> =
        BankMatcher.propose(lines, db.transactionDao().getAll().first(), db.invoiceDao().getAll().first(), ownerName)

    /** Bucht alle ausgewählten Vorschläge gemeinsam oder, bei einem Fehler, keinen. */
    suspend fun book(proposals: List<ImportProposal>): Int = db.withTransaction {
        proposals.count { it.selected && it.isReady && book(it) }
    }

    private suspend fun book(proposal: ImportProposal): Boolean {
        val transactions = db.transactionDao()
        if (transactions.countByImportKey(proposal.key) > 0) return false

        if (proposal.invoice != null) {
            val invoice = db.invoiceDao().getById(proposal.invoice.id) ?: return false
            if (InvoiceBooking.isPaid(invoice.status)) return false
            InvoiceRepository(db).update(invoice.copy(status = "bezahlt", paymentDate = proposal.line.date))
            transactions.setImportKey(invoice.id, proposal.key)
            return true
        }

        val category = proposal.category ?: return false
        val amount = proposal.line.amount.abs().setScale(2, RoundingMode.HALF_UP)
        val vat = when {
            proposal.isIncome || proposal.vatRate == 0 -> BigDecimal.ZERO
            else -> amount.multiply(BigDecimal(proposal.vatRate)).divide(BigDecimal(100 + proposal.vatRate), 2, RoundingMode.HALF_UP)
        }
        transactions.insert(
            Transaction(
                date = proposal.line.date,
                type = if (proposal.isIncome) "income" else "expense",
                category = category,
                description = listOf(proposal.line.name, proposal.line.purpose).filter { it.isNotEmpty() }
                    .joinToString(" – ").take(200).ifEmpty { null },
                amount = amount.toDouble(),
                isTaxPrepayment = category == EuerCalculator.INCOME_TAX_PREPAYMENT,
                vatAmount = if (category == TaxCategories.INPUT_VAT) amount.toDouble() else vat.toDouble(),
                importKey = proposal.key
            )
        )
        return true
    }
}
