package com.ricodessau.buchhaltung.automation

import com.ricodessau.buchhaltung.data.recurring.RecurringTemplate
import org.junit.Assert.assertEquals
import org.junit.Test

class RecurringPlannerTest {

    private fun template(day: Int, lastMonth: String) = RecurringTemplate(
        type = "expense", category = "Miete & Pacht", description = "", amount = 100.0, vatAmount = 0.0,
        isTaxPrepayment = false, dayOfMonth = day, lastMonth = lastMonth
    )

    @Test
    fun booksOnlyWhenDayIsReached() {
        assertEquals(emptyList<String>(), RecurringPlanner.dueDates(template(15, "2026-12"), "2027-01-14"))
        assertEquals(listOf("2027-01-15"), RecurringPlanner.dueDates(template(15, "2026-12"), "2027-01-15"))
        assertEquals(emptyList<String>(), RecurringPlanner.dueDates(template(15, "2027-01"), "2027-01-20"))
    }

    @Test
    fun catchesUpAndShortensMonths() {
        assertEquals(
            listOf("2027-12-31", "2028-01-31", "2028-02-29", "2028-03-31"),
            RecurringPlanner.dueDates(template(31, "2027-11"), "2028-04-10")
        )
    }

    @Test
    fun futureStartBooksNothing() {
        assertEquals(emptyList<String>(), RecurringPlanner.dueDates(template(1, "2027-05"), "2027-02-01"))
    }
}
