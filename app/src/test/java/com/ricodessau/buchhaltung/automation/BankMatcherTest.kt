package com.ricodessau.buchhaltung.automation

import com.ricodessau.buchhaltung.data.invoice.Invoice
import com.ricodessau.buchhaltung.data.transaction.Transaction
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BankMatcherTest {

    private fun invoice(id: Int, number: String, amount: Double, customer: String = "Muster GmbH", status: String = "offen") = Invoice(
        id = id, number = number, date = "2026-05-01", customer = customer, netAmount = amount, taxRate = 0.0, grossAmount = amount, status = status
    )

    private fun line(amount: String, name: String = "", purpose: String = "", date: String = "2026-05-10") =
        BankLine(date, BigDecimal(amount), name, purpose)

    private fun entry(type: String, category: String, amount: Double, date: String, description: String? = null, importKey: String = "", invoiceId: Int = 0) =
        Transaction(date = date, type = type, category = category, description = description, amount = amount, importKey = importKey, invoiceId = invoiceId)

    @Test
    fun matchesInvoiceByNumberAndAmount() {
        val result = BankMatcher.propose(listOf(line("100.00", "Fremder", "RE 2026 001 danke")), emptyList(), listOf(invoice(1, "2026-001", 100.0))).single()
        assertEquals(1, result.invoice?.id)
        assertTrue(result.selected)
    }

    @Test
    fun differentAmountIsNeverSelected() {
        val result = BankMatcher.propose(listOf(line("90.00", "Muster GmbH", "2026-001")), emptyList(), listOf(invoice(1, "2026-001", 100.0))).single()
        assertEquals(null, result.invoice)
        assertFalse(result.selected)
    }

    @Test
    fun matchesByCustomerButOnlyHintsOnAmount() {
        val invoices = listOf(invoice(1, "2026-001", 100.0))
        assertTrue(BankMatcher.propose(listOf(line("100", "MUSTER GMBH")), emptyList(), invoices).single().selected)
        assertFalse(BankMatcher.propose(listOf(line("100", "Andere AG")), emptyList(), invoices).single().selected)
    }

    @Test
    fun oneInvoiceIsUsedOnlyOnce() {
        val result = BankMatcher.propose(List(2) { line("100", "Muster", "2026-001") }, emptyList(), listOf(invoice(1, "2026-001", 100.0)))
        assertEquals(listOf(1, null), result.map { it.invoice?.id })
    }

    @Test
    fun numberNeedsClearBoundaries() {
        assertTrue(BankMatcher.mentionsNumber("Rechnung 2026-1 vom", "2026-1"))
        assertFalse(BankMatcher.mentionsNumber("Rechnung 2026-12", "2026-1"))
        assertFalse(BankMatcher.mentionsNumber("Rate 7", "7"))
    }

    @Test
    fun recognisesExistingBookingOnce() {
        val rent = entry("expense", "Miete & Pacht", 500.0, "2026-05-08")
        val result = BankMatcher.propose(List(2) { line("-500.00", "Vermieter", "Miete Mai") }, listOf(rent), emptyList())
        assertTrue(result[0].note.contains("schon gebucht"))
        assertFalse(result[0].selected)
        assertTrue(result[1].selected)
        assertEquals("Miete & Pacht", result[1].category)
    }

    @Test
    fun addsNetAndVatOfBookedInvoice() {
        val booked = listOf(
            entry("income", "Betriebseinnahmen", 100.0, "2026-05-09", invoiceId = 3),
            entry("income", "Umsatzsteuer (vereinnahmt)", 19.0, "2026-05-09", invoiceId = 3)
        )
        assertTrue(BankMatcher.propose(listOf(line("119")), booked, emptyList()).single().note.contains("schon gebucht"))
    }

    @Test
    fun secondImportOfSameFileIsEmpty() {
        val lines = List(2) { line("-3.50", "Bäcker", "Kaffee") }
        val first = BankMatcher.propose(lines, emptyList(), emptyList())
        assertEquals(2, first.map { it.key }.toSet().size)
        val saved = first.map { entry("expense", "Bewirtung", 3.5, "2026-05-10", "Bäcker – Kaffee", it.key) }
        assertEquals(emptyList<ImportProposal>(), BankMatcher.propose(lines, saved, emptyList()))
    }

    @Test
    fun learnsCategoryAndLeavesUnknownOpen() {
        val saved = entry("expense", "Fortbildung", 20.0, "2026-04-01", "Kursanbieter X – Kurs", "abc")
        val result = BankMatcher.propose(
            listOf(line("-25", "Kursanbieter X"), line("-9", "Unbekannt"), line("-80", "Finanzamt Dessau", "ESt 2. VJ 26"), line("-40", "Telekom Deutschland GmbH")),
            listOf(saved), emptyList()
        )
        assertEquals(listOf("Fortbildung", null, "Einkommensteuer-Vorauszahlung", "Telefon & Internet"), result.map { it.category })
        assertFalse(result[1].selected)
    }
}
