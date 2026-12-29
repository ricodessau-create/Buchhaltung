package com.ricodessau.buchhaltung.automation

import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BankStatementParserTest {

    private fun parse(text: String) = BankStatementParser.parse(text.toByteArray())

    @Test
    fun readsSparkasseInWindowsEncoding() {
        val csv = "\"Auftragskonto\";\"Buchungstag\";\"Valutadatum\";\"Buchungstext\";\"Verwendungszweck\";\"Beguenstigter/Zahlungspflichtiger\";\"Kontonummer\";\"BLZ\";\"Betrag\";\"Waehrung\";\"Info\"\r\n" +
            "\"DE1\";\"05.03.26\";\"05.03.26\";\"GUTSCHRIFT\";\"Rechnung 2026-001; danke\";\"Müller GmbH\";\"DE2\";\"X\";\"1.234,56\";\"EUR\";\"Umsatz gebucht\"\r\n" +
            "\"DE1\";\"06.03.26\";\"06.03.26\";\"LASTSCHRIFT\";\"Abo\";\"Hetzner\";\"DE3\";\"X\";\"-12,50\";\"EUR\";\"Umsatz vorgemerkt\"\r\n"
        val result = BankStatementParser.parse(csv.toByteArray(charset("windows-1252")))
        assertEquals(listOf(BankLine("2026-03-05", BigDecimal("1234.56"), "Müller GmbH", "Rechnung 2026-001; danke")), result.lines)
        assertEquals(1, result.skipped)
    }

    @Test
    fun readsDkbWithPreambleAndTwoNameColumns() {
        val result = parse(
            "\uFEFF\"Girokonto\";\"DE1\"\n\"Kontostand vom 01.04.2026:\";\"5,00 €\"\n\"\"\n" +
                "\"Buchungsdatum\";\"Wertstellung\";\"Status\";\"Zahlungspflichtige*r\";\"Zahlungsempfänger*in\";\"Verwendungszweck\";\"Umsatztyp\";\"IBAN\";\"Betrag (€)\"\n" +
                "\"02.04.26\";\"02.04.26\";\"Gebucht\";\"Ich\";\"Telekom\";\"Mobilfunk\";\"Ausgang\";\"DE2\";\"-39,95\"\n" +
                "\"03.04.26\";\"03.04.26\";\"Gebucht\";\"Kunde\";\"Ich\";\"Danke\";\"Eingang\";\"DE2\";\"100\"\n"
        )
        assertEquals(listOf("Telekom", "Kunde"), result.lines.map { it.name })
        assertEquals(listOf(BigDecimal("-39.95"), BigDecimal("100")), result.lines.map { it.amount })
    }

    @Test
    fun readsIngAndN26() {
        val ing = parse(
            "Umsatzanzeige;Datei erstellt am: 01.05.2026\n\n" +
                "Buchung;Wertstellungsdatum;Auftraggeber/Empfänger;Buchungstext;Verwendungszweck;Saldo;Währung;Betrag;Währung\n" +
                "30.04.2026;30.04.2026;Strato;Lastschrift;Domain;1.000,00;EUR;-4,00;EUR\n"
        )
        assertEquals(BankLine("2026-04-30", BigDecimal("-4.00"), "Strato", "Domain"), ing.lines.single())
        val n26 = parse(
            "\"Booking Date\",\"Value Date\",\"Partner Name\",\"Partner Iban\",Type,\"Payment Reference\",\"Account Name\",\"Amount (EUR)\"\n" +
                "2026-05-02,2026-05-02,\"Kunde, Eins\",DE1,Income,\"RE 7\",Haupt,1250.5\n"
        )
        assertEquals(BankLine("2026-05-02", BigDecimal("1250.5"), "Kunde, Eins", "RE 7"), n26.lines.single())
    }

    @Test
    fun readsCamtAlsoFromZip() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.052.001.08"><BkToCstmrAcctRpt><Rpt>
            <Ntry><Amt Ccy="EUR">119.00</Amt><CdtDbtInd>CRDT</CdtDbtInd><Sts><Cd>BOOK</Cd></Sts><BookgDt><Dt>2026-06-01</Dt></BookgDt>
              <NtryDtls><TxDtls><RltdPties><Dbtr><Pty><Nm>Kunde AG</Nm></Pty></Dbtr><Cdtr><Pty><Nm>Ich</Nm></Pty></Cdtr></RltdPties>
              <RmtInf><Ustrd>Rechnung</Ustrd><Ustrd>2026-002</Ustrd></RmtInf></TxDtls></NtryDtls></Ntry>
            <Ntry><Amt Ccy="EUR">9.90</Amt><CdtDbtInd>DBIT</CdtDbtInd><Sts>BOOK</Sts><BookgDt><Dt>2026-06-02</Dt></BookgDt><AddtlNtryInf>Entgelt</AddtlNtryInf></Ntry>
            <Ntry><Amt Ccy="EUR">1.00</Amt><CdtDbtInd>DBIT</CdtDbtInd><Sts>PDNG</Sts></Ntry>
            </Rpt></BkToCstmrAcctRpt></Document>""".trim()
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { it.putNextEntry(ZipEntry("auszug.xml")); it.write(xml.toByteArray()); it.closeEntry() }
        }.toByteArray()
        listOf(xml.toByteArray(), zip).forEach { bytes ->
            val result = BankStatementParser.parse(bytes)
            assertEquals(BankLine("2026-06-01", BigDecimal("119.00"), "Kunde AG", "Rechnung 2026-002"), result.lines[0])
            assertEquals(BankLine("2026-06-02", BigDecimal("-9.90"), "", "Entgelt"), result.lines[1])
            assertEquals(1, result.skipped)
        }
    }

    @Test
    fun readsSeparateDebitAndCreditColumns() {
        val result = parse("Buchungstag;Verwendungszweck;Soll;Haben\n01.02.2026;A;5,00;\n02.02.2026;B;;7,00\nkaputt;C;1,00;\n")
        assertEquals(listOf(BigDecimal("-5.00"), BigDecimal("7.00")), result.lines.map { it.amount })
        assertEquals(1, result.unreadable)
    }

    @Test
    fun understandsAmountNotations() {
        mapOf("1.234,56" to "1234.56", "-1,234.56" to "-1234.56", "12,50-" to "-12.50", "+7" to "7", "1.234" to "1234", "0,05 €" to "0.05", "-,50" to "-0.50")
            .forEach { (text, expected) -> assertEquals(BigDecimal(expected), BankStatementParser.parseAmount(text)) }
        assertEquals(null, BankStatementParser.parseAmount("k. A."))
    }

    @Test
    fun rejectsUnknownFiles() {
        listOf("Hallo Welt", "%PDF-1.7", "<html></html>", "<!DOCTYPE x [<!ENTITY a 'b'>]><x>&a;</x>").forEach { text ->
            assertTrue(text, runCatching { parse(text) }.exceptionOrNull() is BankFormatException)
        }
    }
}
