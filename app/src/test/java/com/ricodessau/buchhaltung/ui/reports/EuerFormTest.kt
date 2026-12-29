package com.ricodessau.buchhaltung.ui.reports

import com.ricodessau.buchhaltung.data.transaction.Transaction
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EuerFormTest {

    private fun entry(type: String, category: String, amount: Double, vat: Double = 0.0) = Transaction(
        date = "2026-05-01", type = type, category = category, description = "Test <A>", amount = amount, vatAmount = vat
    )

    private fun EuerForm.values() = (income + expenses).associate { it.kz to it.amount.toPlainString() }

    @Test
    fun smallBusinessUsesGrossAmountsAndLine12() {
        val form = EuerForm.create(
            2026,
            listOf(
                entry("income", "Betriebseinnahmen", 1000.0),
                entry("income", "Privateinlagen", 50.0),
                entry("expense", "Bürobedarf", 119.0, vat = 19.0),
                entry("expense", "Privatentnahmen", 200.0),
                entry("expense", "Einkommensteuer-Vorauszahlung", 100.0)
            ),
            smallBusiness = true
        )
        assertEquals(mapOf(111 to "1000.00", 229 to "119.00"), form.values())
        assertEquals(12, form.income.single().line)
        assertEquals(BigDecimal("881.00"), form.profit.amount)
        assertEquals(98, form.profit.line)
        assertEquals(BigDecimal("300.00"), form.withdrawals.amount)
        assertEquals(BigDecimal("50.00"), form.deposits.amount)
    }

    @Test
    fun regularTaxationSeparatesInputVat() {
        val form = EuerForm.create(
            2026,
            listOf(
                entry("income", "Betriebseinnahmen", 1000.0),
                entry("income", "Umsatzsteuer (vereinnahmt)", 190.0),
                entry("expense", "Bürobedarf", 119.0, vat = 19.0),
                entry("expense", "Vorsteuer (gezahlt)", 10.0, vat = 10.0),
                entry("expense", "Bewirtung", 119.0, vat = 19.0)
            ),
            smallBusiness = false
        )
        assertEquals(
            mapOf(112 to "1000.00", 140 to "190.00", 185 to "48.00", 229 to "100.00", 175 to "70.00"),
            form.values()
        )
        assertEquals(BigDecimal("30.00"), form.nonDeductibleEntertainment)
        assertEquals(BigDecimal("972.00"), form.profit.amount)
    }

    @Test
    fun profitMatchesReportScreenForEveryCategory() {
        val all = TaxCategories.INCOME.map { entry("income", it, 100.0) } +
            TaxCategories.EXPENSE.map { entry("expense", it, 10.0) }
        listOf(true, false).forEach { smallBusiness ->
            val form = EuerForm.create(2026, all, smallBusiness)
            assertEquals(EuerCalculator.summarize(all).profit, form.profit.amount.toDouble(), 0.001)
            assertTrue(form.hints.none { it.contains("unbekannt") })
        }
    }

    @Test
    fun lineNumbersFollowTheYearOfTheForm() {
        val expected = mapOf(100 to (27 to 29), 280 to (43 to 44), 199 to (75 to 76), 219 to (97 to 98), 159 to (23 to 23))
        expected.forEach { (kz, lines) ->
            assertEquals(lines.first, EuerForm.lineNumber(kz, 2025))
            assertEquals(lines.second, EuerForm.lineNumber(kz, 2026))
        }
        assertEquals(null, EuerForm.lineNumber(100, 2027))
    }

    @Test
    fun documentsContainResultAndEscapeText() {
        val entries = listOf(entry("income", "Betriebseinnahmen", 1234.5))
        val form = EuerForm.create(2026, entries, smallBusiness = true)
        val taxpayer = Taxpayer("Firma & Co", "Max Muster", "Weg 1, 06862 Dessau", "", "IT", freelancer = false)
        val euer = TaxDocuments.euer(form, taxpayer, entries, unbookedInvoices = 2)
        assertTrue(euer.contains("1.234,50 €"))
        assertTrue(euer.contains("Test &lt;A&gt;"))
        assertTrue(euer.contains("Steuernummer fehlt"))
        assertTrue(TaxDocuments.taxReturn(form, taxpayer, 0).contains("Anlage G"))
    }
}
