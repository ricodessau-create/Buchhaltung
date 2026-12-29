package com.ricodessau.buchhaltung.ui.reports

import com.ricodessau.buchhaltung.data.transaction.Transaction
import java.math.BigDecimal
import java.math.RoundingMode

data class EuerFormLine(val kz: Int, val line: Int?, val label: String, val amount: BigDecimal)

/** Werte für die amtliche Anlage EÜR, aus den Buchungen eines Kalenderjahres. */
data class EuerForm(
    val year: Int,
    val smallBusiness: Boolean,
    val income: List<EuerFormLine>,
    val expenses: List<EuerFormLine>,
    val totalIncome: EuerFormLine,
    val totalExpenses: EuerFormLine,
    val profit: EuerFormLine,
    val withdrawals: EuerFormLine,
    val deposits: EuerFormLine,
    /** Nicht abziehbare 30 % der Bewirtung; eigenes Feld neben Kz 175. */
    val nonDeductibleEntertainment: BigDecimal,
    val incomeTaxPrepayments: BigDecimal,
    val hints: List<String>
) {
    fun amountOf(kz: Int): BigDecimal =
        (income + expenses).firstOrNull { it.kz == kz }?.amount ?: BigDecimal.ZERO.setScale(2)

    companion object {
        /** Zeilen des Vordrucks 2026 (BMF-Schreiben vom 1.9.2026) in Reihenfolge des Formulars. */
        private val LINES_2026 = linkedMapOf(
            111 to (12 to "Betriebseinnahmen als umsatzsteuerlicher Kleinunternehmer"),
            112 to (15 to "Umsatzsteuerpflichtige Betriebseinnahmen"),
            103 to (16 to "Umsatzsteuerfreie oder nicht umsatzsteuerbare Betriebseinnahmen"),
            140 to (17 to "Vereinnahmte Umsatzsteuer"),
            141 to (18 to "Vom Finanzamt erstattete Umsatzsteuer"),
            102 to (19 to "Veräußerung oder Entnahme von Anlagevermögen"),
            159 to (23 to "Summe Betriebseinnahmen"),
            100 to (29 to "Waren, Rohstoffe und Hilfsstoffe"),
            110 to (30 to "Bezogene Fremdleistungen"),
            120 to (31 to "Ausgaben für eigenes Personal"),
            130 to (34 to "AfA auf bewegliche Wirtschaftsgüter"),
            132 to (37 to "Geringwertige Wirtschaftsgüter"),
            150 to (40 to "Miete/Pacht für Geschäftsräume"),
            280 to (44 to "Telekommunikation"),
            221 to (45 to "Übernachtungs- und Reisenebenkosten"),
            281 to (46 to "Fortbildungskosten"),
            194 to (47 to "Rechts- und Steuerberatung, Buchführung"),
            223 to (50 to "Beiträge, Gebühren, Abgaben und Versicherungen"),
            228 to (51 to "Laufende EDV-Kosten"),
            229 to (52 to "Arbeitsmittel (Bürobedarf, Porto, Fachliteratur)"),
            227 to (54 to "Verpackung und Transport"),
            224 to (55 to "Werbekosten"),
            234 to (57 to "Übrige Schuldzinsen"),
            185 to (58 to "Gezahlte abziehbare Vorsteuerbeträge"),
            186 to (59 to "An das Finanzamt gezahlte Umsatzsteuer"),
            183 to (61 to "Übrige unbeschränkt abziehbare Betriebsausgaben"),
            175 to (64 to "Bewirtungsaufwendungen, abziehbar (70 %)"),
            171 to (65 to "Verpflegungsmehraufwendungen"),
            163 to (67 to "Tagespauschale für die häusliche Wohnung"),
            145 to (70 to "Kfz: Steuern, Versicherungen und Maut"),
            146 to (71 to "Sonstige tatsächliche Fahrtkosten"),
            147 to (72 to "Fahrten mit nicht betrieblichem Kfz (Nutzungseinlage)"),
            199 to (76 to "Summe Betriebsausgaben"),
            219 to (98 to "Steuerpflichtiger Gewinn/Verlust"),
            122 to (107 to "Entnahmen"),
            123 to (108 to "Einlagen")
        )

        /** Für andere Jahre null: Dann gilt nur die Kennzahl, die Zeile steht im Vordruck. */
        fun lineNumber(kz: Int, year: Int): Int? {
            val line2026 = LINES_2026.getValue(kz).first
            return when (year) {
                2026 -> line2026
                2025 -> when {
                    kz == 100 -> 27
                    line2026 > 29 -> line2026 - 1
                    else -> line2026
                }
                else -> null
            }
        }

        fun create(year: Int, transactions: List<Transaction>, smallBusiness: Boolean): EuerForm {
            val summary = EuerCalculator.summarize(transactions)
            val hints = linkedSetOf<String>()
            val incomeSums = mutableMapOf<Int, BigDecimal>()
            val expenseSums = mutableMapOf<Int, BigDecimal>()
            fun MutableMap<Int, BigDecimal>.addTo(kz: Int, amount: BigDecimal) {
                if (amount.signum() != 0) this[kz] = (this[kz] ?: BigDecimal.ZERO) + amount
            }

            summary.businessIncome.forEach { entry ->
                val kz = TaxCategories.incomeField(entry.category, smallBusiness)
                if (kz == null) hints += "Einnahme-Kategorie „${entry.category}“ ist unbekannt und wurde den Betriebseinnahmen zugerechnet."
                if (entry.category == TaxCategories.OTHER_INCOME && !smallBusiness) {
                    hints += "„Sonstige Einnahmen“ stehen bei den umsatzsteuerfreien Einnahmen. Umsatzsteuerpflichtige gehören zu Kz 112."
                }
                incomeSums.addTo(kz ?: TaxCategories.incomeField(TaxCategories.REVENUE, smallBusiness)!!, cents(entry.amount))
            }

            var nonDeductible = BigDecimal.ZERO.setScale(2)
            summary.businessExpenses.forEach { entry ->
                val deductible = cents(EuerCalculator.deductible(entry))
                nonDeductible += cents(entry.amount) - deductible
                var kz = TaxCategories.expenseField(entry.category)
                if (kz == null) hints += "Ausgabe-Kategorie „${entry.category}“ ist unbekannt und steht bei den übrigen Betriebsausgaben."
                if (entry.category == TaxCategories.LEGACY_INTEREST_AND_FEES) {
                    hints += "Alte Buchungen „Zinsen & Bankgebühren“ stehen bei den übrigen Betriebsausgaben. Schuldzinsen daraus gehören zu Kz 234."
                }
                if (smallBusiness && kz == TaxCategories.KZ_INPUT_VAT) {
                    // Ohne Vorsteuerabzug ist die gezahlte Steuer Teil der Kosten.
                    kz = TaxCategories.KZ_OTHER_EXPENSE
                    hints += "Als Kleinunternehmer hast du keinen Vorsteuerabzug. Buchungen „Vorsteuer (gezahlt)“ stehen bei den übrigen Betriebsausgaben; besser ist es, Ausgaben brutto zu buchen."
                }
                val vat = if (smallBusiness) BigDecimal.ZERO else cents(entry.vatAmount)
                expenseSums.addTo(kz ?: TaxCategories.KZ_OTHER_EXPENSE, deductible - vat)
                expenseSums.addTo(TaxCategories.KZ_INPUT_VAT, vat)
            }

            if (130 in expenseSums) hints += "Für Abschreibungen (AfA) verlangt das Finanzamt zusätzlich die Anlage AVEÜR."
            if (smallBusiness && 140 in incomeSums) {
                hints += "Es ist vereinnahmte Umsatzsteuer gebucht, obwohl die Kleinunternehmerregelung eingestellt ist. Bitte prüfen."
            }

            fun line(kz: Int, amount: BigDecimal) =
                EuerFormLine(kz, lineNumber(kz, year), LINES_2026.getValue(kz).second, amount.setScale(2))
            fun lines(sums: Map<Int, BigDecimal>) =
                LINES_2026.keys.filter { it in sums }.map { line(it, sums.getValue(it)) }

            val totalIncome = incomeSums.values.fold(BigDecimal.ZERO) { a, b -> a + b }
            val totalExpenses = expenseSums.values.fold(BigDecimal.ZERO) { a, b -> a + b }
            val prepayments = cents(summary.incomeTaxPrepayments)
            return EuerForm(
                year = year,
                smallBusiness = smallBusiness,
                income = lines(incomeSums),
                expenses = lines(expenseSums),
                totalIncome = line(159, totalIncome),
                totalExpenses = line(199, totalExpenses),
                profit = line(219, totalIncome - totalExpenses),
                // Einkommensteuer ist privat; vom Geschäftskonto gezahlt ist sie eine Entnahme.
                withdrawals = line(122, cents(summary.privateWithdrawals) + prepayments),
                deposits = line(123, cents(summary.privateDeposits)),
                nonDeductibleEntertainment = nonDeductible,
                incomeTaxPrepayments = prepayments,
                hints = hints.toList()
            )
        }

        private fun cents(value: Double): BigDecimal =
            BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP)
    }
}
