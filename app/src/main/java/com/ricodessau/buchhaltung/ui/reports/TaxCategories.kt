package com.ricodessau.buchhaltung.ui.reports

/**
 * Buchungskategorien und ihr Feld in der Anlage EÜR. Zugeordnet wird über die Kennzahl (Kz),
 * weil sich die Zeilennummern des Vordrucks von Jahr zu Jahr verschieben.
 */
object TaxCategories {

    const val REVENUE = "Betriebseinnahmen"
    const val OTHER_INCOME = "Sonstige Einnahmen"
    const val VAT_COLLECTED = "Umsatzsteuer (vereinnahmt)"
    const val INPUT_VAT = "Vorsteuer (gezahlt)"
    const val ENTERTAINMENT = "Bewirtung"
    const val DEPRECIATION = "Abschreibungen (AfA)"
    const val OTHER_EXPENSE = "Sonstige Ausgaben"

    /** Nur noch in alten Buchungen: Zinsen und Gebühren gehören in verschiedene Zeilen. */
    const val LEGACY_INTEREST_AND_FEES = "Zinsen & Bankgebühren"

    const val KZ_SMALL_BUSINESS_REVENUE = 111
    const val KZ_TAXABLE_REVENUE = 112
    const val KZ_EXEMPT_REVENUE = 103
    const val KZ_INPUT_VAT = 185
    const val KZ_OTHER_EXPENSE = 183

    private val incomeFields = linkedMapOf(
        VAT_COLLECTED to 140,
        "Umsatzsteuer-Erstattung vom Finanzamt" to 141,
        "Verkauf von Anlagevermögen" to 102
    )

    private val expenseFields = linkedMapOf(
        "Wareneinkauf" to 100,
        "Fremdleistungen" to 110,
        "Personalkosten" to 120,
        "Miete & Pacht" to 150,
        "Bürobedarf" to 229,
        "Software, Hosting & EDV" to 228,
        "Telefon & Internet" to 280,
        "Fahrtkosten / Kfz" to 146,
        "Kfz-Steuer & Kfz-Versicherung" to 145,
        "Fahrten mit privatem Kfz (km-Pauschale)" to 147,
        "Reisekosten" to 221,
        "Verpflegungsmehraufwand" to 171,
        ENTERTAINMENT to 175,
        "Homeoffice-Tagespauschale" to 163,
        "Fortbildung" to 281,
        "Werbekosten" to 224,
        "Verpackung & Versand" to 227,
        "Versicherungen" to 223,
        "Buchführungskosten" to 194,
        "Geringwertige Wirtschaftsgüter" to 132,
        DEPRECIATION to 130,
        "Schuldzinsen" to 234,
        "Bankgebühren" to KZ_OTHER_EXPENSE,
        INPUT_VAT to KZ_INPUT_VAT,
        "Umsatzsteuer-Zahlung ans Finanzamt" to 186,
        OTHER_EXPENSE to KZ_OTHER_EXPENSE
    )

    val INCOME: List<String> =
        listOf(REVENUE) + incomeFields.keys + OTHER_INCOME + EuerCalculator.PRIVATE_DEPOSIT

    val EXPENSE: List<String> = expenseFields.keys.toList() +
        EuerCalculator.INCOME_TAX_PREPAYMENT + EuerCalculator.PRIVATE_WITHDRAWAL

    /** null = unbekannte Kategorie. */
    fun incomeField(category: String, smallBusiness: Boolean): Int? = when (category) {
        REVENUE -> if (smallBusiness) KZ_SMALL_BUSINESS_REVENUE else KZ_TAXABLE_REVENUE
        OTHER_INCOME -> if (smallBusiness) KZ_SMALL_BUSINESS_REVENUE else KZ_EXEMPT_REVENUE
        else -> incomeFields[category]
    }

    /** null = unbekannte Kategorie. */
    fun expenseField(category: String): Int? =
        if (category == LEGACY_INTEREST_AND_FEES) KZ_OTHER_EXPENSE else expenseFields[category]
}
