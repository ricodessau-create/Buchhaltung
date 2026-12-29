package com.ricodessau.buchhaltung.ui.invoice

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InvoiceTotalsTest {

    @Test
    fun calculatesVatPerRate() {
        val totals = InvoiceTotals.calculate(
            listOf(
                InvoiceLineItem("A", 1.0, 100.0, 19.0),
                InvoiceLineItem("B", 2.0, 50.0, 7.0)
            ),
            showVat = true
        )
        assertEquals(BigDecimal("200.00"), totals.net)
        assertEquals(BigDecimal("226.00"), totals.gross)
        assertEquals(listOf(BigDecimal("19.00"), BigDecimal("7.00")), totals.taxLines.map { it.tax })
    }

    @Test
    fun roundsToCents() {
        val totals = InvoiceTotals.calculate(listOf(InvoiceLineItem("A", 3.0, 33.33, 19.0)), true)
        assertEquals(BigDecimal("99.99"), totals.net)
        assertEquals(BigDecimal("118.99"), totals.gross)
    }

    @Test
    fun smallBusinessInvoiceHasNoVat() {
        val totals = InvoiceTotals.calculate(listOf(InvoiceLineItem("A", 1.0, 119.0, 19.0)), false)
        assertEquals(BigDecimal("119.00"), totals.gross)
        assertTrue(totals.taxLines.isEmpty())
    }
}
