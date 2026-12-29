package com.ricodessau.buchhaltung.data.invoice

import com.ricodessau.buchhaltung.data.invoice.InvoiceBooking.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class InvoiceBookingTest {

    private val invoice = Invoice(
        id = 7, number = "2026-001", date = "2026-11-30", paymentDate = "2026-12-05",
        customer = "Kunde", netAmount = 100.0, taxRate = 19.0, grossAmount = 119.0, status = "bezahlt"
    )

    @Test
    fun splitsNetAndVatOnPaymentDate() {
        val entries = InvoiceBooking.entriesFor(invoice)
        assertEquals(listOf("Betriebseinnahmen", "Umsatzsteuer (vereinnahmt)"), entries.map { it.category })
        assertEquals(listOf(100.0, 19.0), entries.map { it.amount })
        assertEquals(setOf("2026-12-05"), entries.map { it.date }.toSet())
        assertEquals(setOf(7), entries.map { it.invoiceId }.toSet())
    }

    @Test
    fun smallBusinessInvoiceHasOnlyOneEntry() {
        val entries = InvoiceBooking.entriesFor(invoice.copy(grossAmount = 100.0, showVat = false))
        assertEquals(listOf(100.0), entries.map { it.amount })
    }

    @Test
    fun bookingFollowsInvoiceStatus() {
        assertEquals(Action.WRITE, InvoiceBooking.actionFor(null, "bezahlt", false))
        assertEquals(Action.WRITE, InvoiceBooking.actionFor("offen", "bezahlt", false))
        assertEquals(Action.WRITE, InvoiceBooking.actionFor("bezahlt", "bezahlt", true))
        assertEquals(Action.REMOVE, InvoiceBooking.actionFor("bezahlt", "storniert", true))
        assertEquals(Action.REMOVE, InvoiceBooking.actionFor(null, "offen", false))
    }

    @Test
    fun previouslyPaidInvoiceIsNotBookedTwice() {
        assertEquals(Action.KEEP, InvoiceBooking.actionFor("bezahlt", "bezahlt", false))
    }
}
