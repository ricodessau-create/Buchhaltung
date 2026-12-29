package com.ricodessau.buchhaltung.automation

import com.ricodessau.buchhaltung.data.transaction.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YearEndCheckTest {

    @Test
    fun reportsGaps() {
        val entries = (1..12).filter { it != 8 }.map {
            Transaction(date = IsoDate.of(2026, it, 3), type = "expense", category = "Bürobedarf", description = null, amount = 5.0, receiptNumber = if (it == 1) "" else "B$it")
        }
        val open = YearEndCheck.run(2026, entries, emptyList(), listOf("Steuernummer"), true, "2027-01-05").filterNot { it.done }.map { it.text }
        assertEquals(3, open.size)
        assertTrue(open.any { it.contains("Steuernummer") })
        assertTrue(open.any { it.contains("08") })
        assertTrue(open.any { it.startsWith("1 Ausgabe") })
    }

    @Test
    fun remindsTwiceUntilClosed() {
        assertEquals("2026-1", YearEndCheck.reminderDue("2027-01-02", 0, "", true))
        assertEquals(null, YearEndCheck.reminderDue("2027-02-02", 0, "2026-1", true))
        assertEquals("2026-2", YearEndCheck.reminderDue("2027-06-01", 0, "2026-1", true))
        assertEquals(null, YearEndCheck.reminderDue("2027-06-01", 2026, "2026-1", true))
        assertEquals(null, YearEndCheck.reminderDue("2027-09-01", 0, "", true))
        assertEquals("2027-1", YearEndCheck.reminderDue("2028-01-01", 2026, "2026-2", true))
        assertEquals(null, YearEndCheck.reminderDue("2027-01-02", 0, "", false))
    }
}
