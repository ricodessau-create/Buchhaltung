package com.ricodessau.buchhaltung.ui.reports

import com.ricodessau.buchhaltung.data.transaction.Transaction

data class EuerSummary(
    val businessIncome: List<Transaction>,
    val businessExpenses: List<Transaction>,
    val privateDeposits: Double,
    val privateWithdrawals: Double,
    val incomeTaxPrepayments: Double
) {
    val income: Double = businessIncome.sumOf { it.amount }
    val expense: Double = businessExpenses.sumOf { it.amount }
    val profit: Double = income - expense
}

/** Trennt betriebliche Vorgänge von privaten, die den Gewinn nicht verändern dürfen. */
object EuerCalculator {

    const val PRIVATE_DEPOSIT = "Privateinlagen"
    const val PRIVATE_WITHDRAWAL = "Privatentnahmen"
    const val INCOME_TAX_PREPAYMENT = "Einkommensteuer-Vorauszahlung"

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
