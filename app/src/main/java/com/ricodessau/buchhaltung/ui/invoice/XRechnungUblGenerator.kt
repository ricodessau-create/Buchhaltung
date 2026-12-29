package com.ricodessau.buchhaltung.ui.invoice

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.util.Locale

data class XRechnungParty(
    val name: String,
    val street: String,
    val postalCode: String,
    val city: String,
    val countryCode: String,
    val email: String,
    val taxNumberOrVatId: String = "",
    val contactName: String = "",
    val phone: String = ""
)

data class XRechnungLine(
    val description: String,
    val quantity: BigDecimal,
    val unitPrice: BigDecimal,
    val taxRate: BigDecimal
)

data class XRechnungDocument(
    val invoiceNumber: String,
    val issueDate: String,
    val deliveryDate: String,
    val dueDate: String,
    val buyerReference: String,
    val seller: XRechnungParty,
    val buyer: XRechnungParty,
    val lines: List<XRechnungLine>,
    val showVat: Boolean,
    val iban: String,
    val netAmount: BigDecimal,
    val grossAmount: BigDecimal
)

/**
 * Creates the UBL 2.1 syntax for XRechnung 3.0.
 * A generated file is not considered validated until it passes the official
 * KoSIT validator with the current XRechnung validation configuration.
 */
object XRechnungUblGenerator {

    private const val CUSTOMIZATION_ID =
        "urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0"
    private const val PROFILE_ID =
        "urn:fdc:peppol.eu:2017:poacc:billing:01:1.0"

    private data class TaxGroup(
        val category: String,
        val rate: BigDecimal,
        val taxableAmount: BigDecimal,
        val taxAmount: BigDecimal
    )

    fun validate(document: XRechnungDocument): List<String> {
        val errors = mutableListOf<String>()
        if (document.invoiceNumber.isBlank()) errors += "Rechnungsnummer fehlt."
        if (!isIsoDate(document.issueDate)) errors += "Rechnungsdatum muss im Format JJJJ-MM-TT vorliegen."
        if (document.dueDate.isNotBlank() && !isIsoDate(document.dueDate)) errors += "Fälligkeitsdatum ist ungültig."
        if (document.deliveryDate.isNotBlank() && !isIsoDate(document.deliveryDate)) errors += "Liefer-/Leistungsdatum ist ungültig."
        if (document.buyerReference.isBlank()) errors += "Kundenreferenz bzw. Leitweg-ID fehlt."
        validateParty("Rechnungssteller", document.seller, errors)
        validateParty("Rechnungsempfänger", document.buyer, errors)
        if (document.seller.contactName.isBlank()) errors += "Rechnungssteller: Ansprechpartner fehlt."
        if (document.seller.phone.count { it.isDigit() } < 3) errors += "Rechnungssteller: Telefonnummer fehlt."
        if (document.seller.taxNumberOrVatId.isBlank()) errors += "Rechnungssteller: Steuernummer oder USt-IdNr. fehlt."
        if (document.iban.isBlank()) errors += "Rechnungssteller: IBAN fehlt."
        else if (!isValidIban(document.iban)) errors += "Rechnungssteller: IBAN ist ungültig."
        if (document.lines.isEmpty()) errors += "Mindestens eine Rechnungsposition ist erforderlich."
        document.lines.forEachIndexed { index, line ->
            if (line.description.isBlank()) errors += "Beschreibung in Position ${index + 1} fehlt."
            if (line.quantity <= BigDecimal.ZERO) errors += "Menge in Position ${index + 1} muss größer 0 sein."
            if (line.unitPrice < BigDecimal.ZERO) errors += "Einzelpreis in Position ${index + 1} darf nicht negativ sein."
            if (line.taxRate < BigDecimal.ZERO || line.taxRate > BigDecimal("100")) {
                errors += "Steuersatz in Position ${index + 1} ist ungültig."
            }
        }
        if (document.netAmount <= BigDecimal.ZERO) errors += "Nettobetrag muss größer 0 sein."
        if (document.grossAmount <= BigDecimal.ZERO) errors += "Gesamtbetrag muss größer 0 sein."

        val computed = InvoiceTotals.calculateLines(document.lines, document.showVat)
        if (computed.net.subtract(money(document.netAmount)).abs() > BigDecimal("0.02")) {
            errors += "Positionssummen stimmen nicht mit dem gespeicherten Nettobetrag überein."
        }
        if (computed.gross.subtract(money(document.grossAmount)).abs() > BigDecimal("0.02")) {
            errors += "Steuer- oder Gesamtsumme stimmt nicht mit dem gespeicherten Rechnungsbetrag überein."
        }
        return errors
    }

    fun generate(document: XRechnungDocument): String {
        val errors = validate(document)
        require(errors.isEmpty()) { errors.joinToString("\n") }

        val lineNets = document.lines.map { InvoiceTotals.lineNet(it) }
        val taxGroups = document.lines.indices
            .groupBy { index ->
                val category = category(document.lines[index].taxRate, document.showVat)
                val rate = if (category == "E") BigDecimal.ZERO else document.lines[index].taxRate.stripTrailingZeros()
                category to rate
            }
            .map { (key, indices) ->
                val taxable = indices.fold(BigDecimal.ZERO) { sum, index -> sum + lineNets[index] }
                    .setScale(2, RoundingMode.HALF_UP)
                val tax = if (key.first == "S" || key.first == "Z") {
                    money(taxable.multiply(key.second).divide(BigDecimal("100"), 4, RoundingMode.HALF_UP))
                } else BigDecimal.ZERO.setScale(2)
                TaxGroup(key.first, key.second, taxable, tax)
            }
            .sortedWith(compareBy<TaxGroup> { it.category }.thenBy { it.rate })

        val totalTax = taxGroups.fold(BigDecimal.ZERO) { sum, group -> sum + group.taxAmount }
            .setScale(2, RoundingMode.HALF_UP)
        val net = lineNets.fold(BigDecimal.ZERO) { sum, amount -> sum + amount }
            .setScale(2, RoundingMode.HALF_UP)
        val payable = net.add(totalTax).setScale(2, RoundingMode.HALF_UP)

        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2" """)
            append("""xmlns:cac="urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2" """)
            append("""xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2">""")
            element("cbc:CustomizationID", CUSTOMIZATION_ID)
            element("cbc:ProfileID", PROFILE_ID)
            element("cbc:ID", document.invoiceNumber)
            element("cbc:IssueDate", document.issueDate)
            if (document.dueDate.isNotBlank()) element("cbc:DueDate", document.dueDate)
            element("cbc:InvoiceTypeCode", "380")
            element("cbc:DocumentCurrencyCode", "EUR")
            element("cbc:BuyerReference", document.buyerReference)

            append("<cac:AccountingSupplierParty><cac:Party>")
            element("cbc:EndpointID", document.seller.email, " schemeID=\"EM\"")
            appendParty(document.seller, true)
            append("</cac:Party></cac:AccountingSupplierParty>")

            append("<cac:AccountingCustomerParty><cac:Party>")
            if (document.buyer.email.isNotBlank()) {
                element("cbc:EndpointID", document.buyer.email, " schemeID=\"EM\"")
            }
            appendParty(document.buyer, false)
            append("</cac:Party></cac:AccountingCustomerParty>")

            if (document.deliveryDate.isNotBlank()) {
                append("<cac:Delivery>")
                element("cbc:ActualDeliveryDate", document.deliveryDate)
                append("</cac:Delivery>")
            }

            if (document.iban.isNotBlank()) {
                append("<cac:PaymentMeans>")
                element("cbc:PaymentMeansCode", "58")
                append("<cac:PayeeFinancialAccount>")
                element("cbc:ID", normalizeId(document.iban))
                append("</cac:PayeeFinancialAccount></cac:PaymentMeans>")
            }

            append("<cac:TaxTotal>")
            element("cbc:TaxAmount", amount(totalTax), " currencyID=\"EUR\"")
            taxGroups.forEach { group ->
                append("<cac:TaxSubtotal>")
                element("cbc:TaxableAmount", amount(group.taxableAmount), " currencyID=\"EUR\"")
                element("cbc:TaxAmount", amount(group.taxAmount), " currencyID=\"EUR\"")
                append("<cac:TaxCategory>")
                element("cbc:ID", group.category)
                element("cbc:Percent", decimal(group.rate))
                if (group.category == "E") {
                    element(
                        "cbc:TaxExemptionReason",
                        "Steuerbefreiung nach § 19 UStG (Kleinunternehmerregelung)"
                    )
                }
                append("<cac:TaxScheme>")
                element("cbc:ID", "VAT")
                append("</cac:TaxScheme></cac:TaxCategory>")
                append("</cac:TaxSubtotal>")
            }
            append("</cac:TaxTotal>")

            append("<cac:LegalMonetaryTotal>")
            element("cbc:LineExtensionAmount", amount(net), " currencyID=\"EUR\"")
            element("cbc:TaxExclusiveAmount", amount(net), " currencyID=\"EUR\"")
            element("cbc:TaxInclusiveAmount", amount(payable), " currencyID=\"EUR\"")
            element("cbc:PayableAmount", amount(payable), " currencyID=\"EUR\"")
            append("</cac:LegalMonetaryTotal>")

            document.lines.forEachIndexed { index, line ->
                val category = category(line.taxRate, document.showVat)
                append("<cac:InvoiceLine>")
                element("cbc:ID", (index + 1).toString())
                element("cbc:InvoicedQuantity", decimal(line.quantity), " unitCode=\"C62\"")
                element("cbc:LineExtensionAmount", amount(lineNets[index]), " currencyID=\"EUR\"")
                append("<cac:Item>")
                element("cbc:Name", line.description)
                append("<cac:ClassifiedTaxCategory>")
                element("cbc:ID", category)
                element("cbc:Percent", decimal(if (category == "E") BigDecimal.ZERO else line.taxRate))
                append("<cac:TaxScheme>")
                element("cbc:ID", "VAT")
                append("</cac:TaxScheme></cac:ClassifiedTaxCategory>")
                append("</cac:Item><cac:Price>")
                element("cbc:PriceAmount", decimal(line.unitPrice), " currencyID=\"EUR\"")
                append("</cac:Price></cac:InvoiceLine>")
            }
            append("</Invoice>")
        }
    }

    private fun StringBuilder.appendParty(party: XRechnungParty, seller: Boolean) {
        val taxId = party.taxNumberOrVatId.trim()
        val hasVatId = isGermanVatId(taxId)
        if (seller && !hasVatId) {
            // Ohne USt-IdNr. dient die Steuernummer auch als Verkäuferkennung (BR-CO-26).
            append("<cac:PartyIdentification>")
            element("cbc:ID", taxId)
            append("</cac:PartyIdentification>")
        }
        append("<cac:PartyName>")
        element("cbc:Name", party.name)
        append("</cac:PartyName>")
        append("<cac:PostalAddress>")
        element("cbc:StreetName", party.street)
        element("cbc:CityName", party.city)
        element("cbc:PostalZone", party.postalCode)
        append("<cac:Country>")
        element("cbc:IdentificationCode", party.countryCode.uppercase(Locale.ROOT))
        append("</cac:Country></cac:PostalAddress>")
        if (seller) {
            append("<cac:PartyTaxScheme>")
            element("cbc:CompanyID", if (hasVatId) normalizeId(taxId) else taxId)
            append("<cac:TaxScheme>")
            element("cbc:ID", if (hasVatId) "VAT" else "FC")
            append("</cac:TaxScheme></cac:PartyTaxScheme>")
        }
        append("<cac:PartyLegalEntity>")
        element("cbc:RegistrationName", party.name)
        append("</cac:PartyLegalEntity>")
        if (party.email.isNotBlank()) {
            append("<cac:Contact>")
            if (party.contactName.isNotBlank()) element("cbc:Name", party.contactName)
            if (party.phone.isNotBlank()) element("cbc:Telephone", party.phone)
            element("cbc:ElectronicMail", party.email)
            append("</cac:Contact>")
        }
    }

    private fun validateParty(label: String, party: XRechnungParty, errors: MutableList<String>) {
        if (party.name.isBlank()) errors += "$label: Name fehlt."
        if (party.street.isBlank()) errors += "$label: Straße und Hausnummer fehlen."
        if (party.postalCode.isBlank()) errors += "$label: Postleitzahl fehlt."
        if (party.city.isBlank()) errors += "$label: Ort fehlt."
        if (!Regex("^[A-Za-z]{2}$").matches(party.countryCode)) errors += "$label: ungültiger ISO-Ländercode."
        if (party.email.isNotBlank() && !Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(party.email)) {
            errors += "$label: E-Mail-Adresse ist ungültig."
        }
        if (party.email.isBlank()) {
            errors += "$label: E-Mail-Adresse als elektronische Adresse fehlt."
        }
    }

    private fun StringBuilder.element(name: String, value: String, attributes: String = "") {
        append("<").append(name).append(attributes).append(">")
        append(xmlEscape(value))
        append("</").append(name).append(">")
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun category(rate: BigDecimal, showVat: Boolean): String =
        if (!showVat) "E" else if (rate.compareTo(BigDecimal.ZERO) == 0) "Z" else "S"

    fun isGermanVatId(value: String): Boolean =
        Regex("^DE[0-9]{9}$").matches(normalizeId(value))

    /** Prüfziffer nach ISO 7064 (Modulo 97). */
    fun isValidIban(value: String): Boolean {
        val iban = normalizeId(value)
        if (!Regex("^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$").matches(iban)) return false
        val digits = (iban.drop(4) + iban.take(4)).map { Character.getNumericValue(it) }.joinToString("")
        return BigInteger(digits).mod(BigInteger.valueOf(97)) == BigInteger.ONE
    }

    private fun normalizeId(value: String): String =
        value.filterNot { it.isWhitespace() }.uppercase(Locale.ROOT)

    private fun isIsoDate(value: String): Boolean =
        Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(value)

    private fun money(value: BigDecimal): BigDecimal =
        value.setScale(2, RoundingMode.HALF_UP)

    private fun amount(value: BigDecimal): String = money(value).toPlainString()

    private fun decimal(value: BigDecimal): String =
        value.stripTrailingZeros().toPlainString().ifEmpty { "0" }
}
