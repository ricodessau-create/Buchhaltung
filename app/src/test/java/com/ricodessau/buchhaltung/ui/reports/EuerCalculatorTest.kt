package com.ricodessau.buchhaltung.ui.reports

import com.ricodessau.buchhaltung.data.transaction.Transaction
import org.junit.Assert.assertEquals
import org.junit.Test

class EuerCalculatorTest {

    private fun entry(type: String, category: String, amount: Double, prepayment: Boolean = false) =
        Transaction(
            date = "2026-12-10", type = type, category = category,
            description = null, amount = amount, isTaxPrepayment = prepayment
        )

    @Test
    fun privateMovementsAndIncomeTaxDoNotChangeProfit() {
        val summary = EuerCalculator.summarize(
            listOf(
                entry("income", "Betriebseinnahmen", 1000.0),
                entry("income", "Privateinlagen", 500.0),
                entry("expense", "Bürobedarf", 200.0),
                entry("expense", "Privatentnahmen", 300.0),
                entry("expense", "Einkommensteuer-Vorauszahlung", 100.0),
                entry("expense", "Sonstige Ausgaben", 50.0, prepayment = true)
            )
        )
        assertEquals(1000.0, summary.income, 0.001)
        assertEquals(200.0, summary.expense, 0.001)
        assertEquals(800.0, summary.profit, 0.001)
        assertEquals(500.0, summary.privateDeposits, 0.001)
        assertEquals(300.0, summary.privateWithdrawals, 0.001)
        assertEquals(150.0, summary.incomeTaxPrepayments, 0.001)
    }

    @Test
    fun collectedVatAndPaidInputVatCount() {
        val summary = EuerCalculator.summarize(
            listOf(
                entry("income", "Betriebseinnahmen", 100.0),
                entry("income", "Umsatzsteuer (vereinnahmt)", 19.0),
                entry("expense", "Vorsteuer (gezahlt)", 9.0)
            )
        )
        assertEquals(110.0, summary.profit, 0.001)
    }
}
