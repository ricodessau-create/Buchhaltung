package com.ricodessau.buchhaltung.ui.invoice

import java.io.File
import java.math.BigDecimal
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XRechnungUblGeneratorTest {

    private fun sampleDocument() = XRechnungDocument(
        invoiceNumber = "TEST-2026-001",
        issueDate = "2026-12-10",
        deliveryDate = "2026-12-09",
        dueDate = "2026-12-24",
        buyerReference = "KUNDENREFERENZ-001",
        seller = XRechnungParty(
            name = "Muster GmbH",
            street = "Musterstraße 1",
            postalCode = "10115",
            city = "Berlin",
            countryCode = "DE",
            email = "rechnung@muster.example",
            taxNumberOrVatId = "DE123456789",
            contactName = "Erika Muster",
            phone = "+49 30 1234567"
        ),
        buyer = XRechnungParty(
            name = "Beispielkunde GmbH",
            street = "Beispielweg 2",
            postalCode = "20095",
            city = "Hamburg",
            countryCode = "DE",
            email = "buchhaltung@beispiel.example"
        ),
        lines = listOf(
            XRechnungLine(
                description = "Beratungsleistung",
                quantity = BigDecimal("2"),
                unitPrice = BigDecimal("50.00"),
                taxRate = BigDecimal("19")
            )
        ),
        showVat = true,
        iban = "DE89370400440532013000",
        netAmount = BigDecimal("100.00"),
        grossAmount = BigDecimal("119.00")
    )

    @Test
    fun generatesWellFormedUblAndKoSitFixture() {
        val document = sampleDocument()
        assertTrue(XRechnungUblGenerator.validate(document).isEmpty())

        val xml = XRechnungUblGenerator.generate(document)
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
        val parsed = factory.newDocumentBuilder().parse(xml.byteInputStream())
        assertEquals("Invoice", parsed.documentElement.localName)
        assertEquals(
            "urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0",
            parsed.getElementsByTagNameNS(
                "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2",
                "CustomizationID"
            ).item(0).textContent
        )

        writeFixture("valid-xrechnung", document)
    }

    /** Weitere Praxisfälle, die die CI ebenfalls mit dem KoSIT-Validator prüft. */
    @Test
    fun writesFixturesForOtherTaxCases() {
        val base = sampleDocument()
        val taxNumberSeller = base.seller.copy(taxNumberOrVatId = "114/123/45678")
        writeFixture("steuernummer", base.copy(seller = taxNumberSeller))
        writeFixture(
            "kleinunternehmer",
            base.copy(seller = taxNumberSeller, showVat = false, grossAmount = BigDecimal("100.00"))
        )
        writeFixture(
            "mehrere-steuersaetze",
            base.copy(
                lines = base.lines + XRechnungLine("Fachbuch", BigDecimal("3"), BigDecimal("9.99"), BigDecimal("7")),
                netAmount = BigDecimal("129.97"),
                grossAmount = BigDecimal("151.07")
            )
        )
        writeFixture("altbestand-ohne-leistungsdatum", base.copy(deliveryDate = ""))
    }

    private fun writeFixture(name: String, document: XRechnungDocument) {
        assertEquals(emptyList<String>(), XRechnungUblGenerator.validate(document))
        val fixture = File("build/generated-xrechnung/$name.xml")
        fixture.parentFile?.mkdirs()
        fixture.writeText(XRechnungUblGenerator.generate(document), Charsets.UTF_8)
        assertTrue(fixture.length() > 0)
    }

    @Test
    fun refusesMissingMandatorySellerAndPaymentData() {
        val base = sampleDocument()
        val errors = XRechnungUblGenerator.validate(
            base.copy(
                seller = base.seller.copy(contactName = "", phone = "", taxNumberOrVatId = ""),
                buyer = base.buyer.copy(email = ""),
                iban = ""
            )
        )
        listOf("Ansprechpartner", "Telefonnummer", "Steuernummer", "IBAN", "E-Mail").forEach { field ->
            assertTrue(field, errors.any { it.contains(field) })
        }
    }

    @Test
    fun checksIbanChecksum() {
        assertTrue(XRechnungUblGenerator.isValidIban("DE89 3704 0044 0532 0130 00"))
        assertFalse(XRechnungUblGenerator.isValidIban("DE88 3704 0044 0532 0130 00"))
    }

    @Test
    fun refusesIncompleteBuyerAddressAndReference() {
        val invalid = sampleDocument().copy(
            buyerReference = "",
            buyer = sampleDocument().buyer.copy(postalCode = "", city = "")
        )
        val errors = XRechnungUblGenerator.validate(invalid)
        assertTrue(errors.any { it.contains("Kundenreferenz") })
        assertTrue(errors.any { it.contains("Postleitzahl") })
        assertTrue(errors.any { it.contains("Ort") })
    }

    @Test
    fun escapesXmlSpecialCharacters() {
        val xml = XRechnungUblGenerator.generate(
            sampleDocument().copy(
                lines = listOf(
                    XRechnungLine(
                        description = "Service & Beratung <Premium>",
                        quantity = BigDecimal("1"),
                        unitPrice = BigDecimal("100.00"),
                        taxRate = BigDecimal("19")
                    )
                )
            )
        )
        assertTrue(xml.contains("Service &amp; Beratung &lt;Premium&gt;"))
    }
}
