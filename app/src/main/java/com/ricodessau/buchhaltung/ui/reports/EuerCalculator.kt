package com.ricodessau.buchhaltung.ui.reports

import com.ricodessau.buchhaltung.data.transaction.Transaction
import java.math.BigDecimal
import java.math.RoundingMode

data class EuerSummary(
    val businessIncome: List<Transaction>,
    val businessExpenses: List<Transaction>,
    val privateDeposits: Double,
    val privateWithdrawals: Double,
    val incomeTaxPrepayments: Double
) {
    val income: Double = businessIncome.sumOf { it.amount }
    /** Nur der abziehbare Teil, siehe [EuerCalculator.deductible]. */
    val expense: Double = businessExpenses.sumOf { EuerCalculator.deductible(it) }
    val profit: Double = income - expense
}

/** Trennt betriebliche Vorgänge von privaten, die den Gewinn nicht verändern dürfen. */
object EuerCalculator {

    const val PRIVATE_DEPOSIT = "Privateinlagen"
    const val PRIVATE_WITHDRAWAL = "Privatentnahmen"
    const val INCOME_TAX_PREPAYMENT = "Einkommensteuer-Vorauszahlung"

    /** Bewirtung ist nur zu 70 % abziehbar (§ 4 Abs. 5 Nr. 2 EStG), die Vorsteuer daraus ganz. */
    fun deductible(expense: Transaction): Double {
        if (expense.category != TaxCategories.ENTERTAINMENT) return expense.amount
        val vat = BigDecimal.valueOf(expense.vatAmount)
        return (BigDecimal.valueOf(expense.amount) - vat)
            .multiply(BigDecimal("0.70"))
            .setScale(2, RoundingMode.HALF_UP)
            .add(vat)
            .toDouble()
    }

    fun summarize(transactions: List<Transaction>): EuerSummary {
        val (deposits, income) = transactions.filter { it.type == "income" }
            .partition { it.category == PRIVATE_DEPOSIT }
        val (prepayments, otherExpenses) = transactions.filter { it.type == "expense" }
            .partition { it.isTaxPrepayment || it.category == INCOME_TAX_PREPAYMENT }
        val (withdrawals, expenses) = otherExpenses.partition { it.category == PRIVATE_WITHDRAWAL }
        return EuerSummary(
            businessIncome = income,
            businessExpenses = expenses,
            privateDeposits = deposits.sumOf { it.amount },
            privateWithdrawals = withdrawals.sumOf { it.amount },
            incomeTaxPrepayments = prepayments.sumOf { it.amount }
        )
    }
}
