package com.ricodessau.buchhaltung.automation

import com.ricodessau.buchhaltung.data.recurring.RecurringTemplate
import com.ricodessau.buchhaltung.data.transaction.Transaction

object RecurringPlanner {

    /** Alle Termine nach [RecurringTemplate.lastMonth], die bis heute fällig waren. */
    fun dueDates(template: RecurringTemplate, today: String): List<String> {
        val first = IsoDate.monthIndex(template.lastMonth) + 1
        val last = IsoDate.monthIndex(today)
        return (first..last).map { index ->
            val year = index / 12
            val month = index % 12 + 1
            // Der 31. wird in kürzeren Monaten zum letzten Tag des Monats.
            IsoDate.of(year, month, minOf(template.dayOfMonth, IsoDate.daysInMonth(year, month)))
        }.filter { it <= today }
    }

    fun entry(template: RecurringTemplate, date: String) = Transaction(
        date = date,
        type = template.type,
        category = template.category,
        description = template.description.ifEmpty { null },
        amount = template.amount,
        isRecurring = true,
        recurringDay = template.dayOfMonth,
        isTaxPrepayment = template.isTaxPrepayment,
        vatAmount = template.vatAmount
    )
}
