package com.ricodessau.buchhaltung.ui.reports

import com.ricodessau.buchhaltung.data.transaction.Transaction
import com.ricodessau.buchhaltung.ui.escapeHtml
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Taxpayer(
    val companyName: String,
    val ownerName: String,
    val address: String,
    val taxNumber: String,
    val businessType: String,
    val freelancer: Boolean
)

/** Druckfertige Unterlagen: Werte der Anlage EÜR und Übertragungsblatt zur Steuererklärung. */
object TaxDocuments {

    fun euer(form: EuerForm, taxpayer: Taxpayer, transactions: List<Transaction>, unbookedInvoices: Int): String =
        document("Anlage EÜR ${form.year}", taxpayer, euerBody(form, taxpayer, unbookedInvoices) + journal(transactions))

    fun taxReturn(form: EuerForm, taxpayer: Taxpayer, unbookedInvoices: Int): String =
        document("Steuererklärung ${form.year}", taxpayer, taxReturnBody(form, taxpayer) + hints(form, taxpayer, unbookedInvoices))

    private fun euerBody(form: EuerForm, taxpayer: Taxpayer, unbookedInvoices: Int): String {
        val entertainment = if (form.nonDeductibleEntertainment.signum() > 0) {
            row(EuerForm.lineNumber(175, form.year), 165, "Bewirtungsaufwendungen, nicht abziehbar (nicht in der Summe)", form.nonDeductibleEntertainment)
        } else ""
        val lineHint = if (form.profit.line == null) {
            "<p class=\"note\">Für ${form.year} kennt die App die Zeilennummern nicht. Bitte die Felder über die Kennzahl (Kz) suchen.</p>"
        } else ""
        return """
        <p class="note"><strong>So verwendest du dieses Blatt:</strong> In Mein ELSTER die „Anlage EÜR ${form.year}“ öffnen und die Beträge in die genannten Zeilen eintragen.
        Das Blatt ist kein amtlicher Vordruck. Die Anlage EÜR muss elektronisch übermittelt werden; Papier nimmt das Finanzamt nur auf Antrag in Härtefällen an.</p>
        $lineHint
        <h2>Allgemeine Angaben</h2>
        <table>
          ${fact("Einkunftsart", if (taxpayer.freelancer) "3 = Selbständige Arbeit" else "2 = Gewerbebetrieb")}
          ${fact("Art des Betriebs", taxpayer.businessType.ifBlank { "– bitte ergänzen –" })}
          ${fact("Umsatzsteuer", if (form.smallBusiness) "Kleinunternehmer (§ 19 UStG)" else "Regelbesteuerung")}
        </table>
        <h2>1. Betriebseinnahmen</h2>
        ${amountTable(form.income.joinToString("") { row(it) } + row(form.totalIncome, total = true))}
        <h2>2. Betriebsausgaben</h2>
        ${amountTable(form.expenses.joinToString("") { row(it) } + entertainment + row(form.totalExpenses, total = true))}
        <h2>3. Gewinn</h2>
        ${amountTable(row(form.profit, total = true))}
        <h2>5. Entnahmen und Einlagen</h2>
        ${amountTable(row(form.withdrawals) + row(form.deposits))}
        ${hints(form, taxpayer, unbookedInvoices)}
        """
    }

    private fun taxReturnBody(form: EuerForm, taxpayer: Taxpayer): String {
        val annex = if (taxpayer.freelancer) "Anlage S" else "Anlage G"
        val field = if (taxpayer.freelancer) "Gewinn aus freiberuflicher Tätigkeit" else "Gewinn als Einzelunternehmer, 1. Betrieb"
        val vatBlock = if (form.smallBusiness) {
            """<p>Als Kleinunternehmer gibst du seit 2024 in der Regel <strong>keine</strong> Umsatzsteuererklärung mehr ab.
            Ausnahmen sind eine Aufforderung durch das Finanzamt sowie Steuer aus Leistungen ausländischer Anbieter (§ 13b UStG) oder EU-Einkäufen.</p>"""
        } else {
            val collected = form.amountOf(140)
            val input = form.amountOf(185)
            val paid = form.amountOf(186) - form.amountOf(141)
            """<p>Eine Umsatzsteuererklärung ist nötig. Vergleichswerte aus deinen Buchungen:</p>
            <table>
              ${fact("Vereinnahmte Umsatzsteuer", euro(collected))}
              ${fact("Abziehbare Vorsteuer", euro(input))}
              ${fact("Umsatzsteuer für das Jahr", euro(collected - input))}
              ${fact("Im Jahr an das Finanzamt gezahlt (abzüglich Erstattungen)", euro(paid))}
            </table>"""
        }
        val tradeTax = if (taxpayer.freelancer) {
            "<p>Freiberufler zahlen keine Gewerbesteuer.</p>"
        } else {
            "<p>Der Freibetrag für Einzelunternehmen beträgt 24.500 € Gewerbeertrag. Dein Gewinn liegt " +
                (if (form.profit.amount > BigDecimal("24500")) "<strong>darüber: Eine Gewerbesteuererklärung ist nötig.</strong>"
                 else "nicht darüber. Eine Erklärung brauchst du dann in der Regel nur nach Aufforderung.") + "</p>"
        }
        return """
        <p class="note"><strong>So verwendest du dieses Blatt:</strong> Es enthält alles, was Novus Ledger zu deiner Steuererklärung beitragen kann.
        Mit Gewinneinkünften gibst du die Erklärung elektronisch über Mein ELSTER ab. Private Angaben kennt die App nicht; sie stehen unten als Checkliste.</p>
        <h2>Einkommensteuer: $annex</h2>
        <table>
          ${fact(field, euro(form.profit.amount))}
          ${fact("Bezeichnung des Betriebs", taxpayer.businessType.ifBlank { "– bitte ergänzen –" })}
          ${fact("Herkunft", "Anlage EÜR ${form.year}" + (form.profit.line?.let { ", Zeile $it" } ?: "") + ", Kz 219")}
        </table>
        <p>Die Anlage EÜR muss zusätzlich übermittelt werden.</p>
        <h2>Einkommensteuer-Vorauszahlungen</h2>
        <table>${fact("Im Jahr ${form.year} gebucht", euro(form.incomeTaxPrepayments))}</table>
        <p>Das Finanzamt rechnet Vorauszahlungen selbst an. Vergleiche den Betrag mit dem Steuerbescheid.</p>
        <h2>Umsatzsteuer</h2>
        $vatBlock
        <h2>Gewerbesteuer</h2>
        $tradeTax
        <h2>Checkliste: von dir zu ergänzen</h2>
        <ul class="check">
          <li>Hauptvordruck: Steuer-ID, Geburtsdatum, Familienstand, Religion, Bankverbindung</li>
          <li>Anlage Vorsorgeaufwand: Kranken-, Pflege-, Renten- und Haftpflichtversicherung</li>
          <li>Anlage N: Lohn, falls du auch angestellt bist</li>
          <li>Anlage Kind, falls du Kinder hast</li>
          <li>Anlage Sonderausgaben: Spenden, Kirchensteuer</li>
          <li>Haushaltsnahe Dienstleistungen und Handwerkerkosten</li>
          <li>Weitere Einkünfte, zum Beispiel Kapitalerträge oder Vermietung</li>
        </ul>
        """
    }

    private fun hints(form: EuerForm, taxpayer: Taxpayer, unbookedInvoices: Int): String {
        val all = buildList {
            if (taxpayer.taxNumber.isBlank()) add("Die Steuernummer fehlt in den Einstellungen.")
            if (taxpayer.ownerName.isBlank()) add("Dein Name fehlt in den Einstellungen (Feld Ansprechpartner).")
            if (unbookedInvoices > 0) add("$unbookedInvoices bezahlte Rechnung(en) aus einer älteren App-Version sind nicht automatisch gebucht. Bitte prüfen, ob sie von Hand erfasst wurden.")
            addAll(form.hints)
            add("Nicht erfasst werden Geschenke, Arbeitszimmer, private Kfz-Nutzung und Investitionsabzugsbeträge. Falls zutreffend, in ELSTER ergänzen.")
        }
        return "<section><h2>Bitte prüfen</h2><ul>" + all.joinToString("") { "<li>${it.escapeHtml()}</li>" } + "</ul></section>"
    }

    private fun journal(transactions: List<Transaction>): String {
        val rows = transactions.sortedWith(compareBy({ it.date }, { it.id })).joinToString("") {
            val sign = if (it.type == "income") "" else "−"
            "<tr><td class=\"nowrap\">${germanDate(it.date).escapeHtml()}</td><td class=\"nowrap\">${it.receiptNumber.escapeHtml()}</td><td>${it.category.escapeHtml()}</td>" +
                "<td>${(it.description ?: "").escapeHtml()}</td><td class=\"right\">$sign${euro(BigDecimal.valueOf(it.amount))}</td></tr>"
        }
        return "<div class=\"break\"></div><h2>Einzelaufstellung der Buchungen</h2>" +
            "<table><thead><tr><th>Datum</th><th>Beleg</th><th>Kategorie</th><th>Beschreibung</th><th class=\"right\">Betrag</th></tr></thead><tbody>$rows</tbody></table>"
    }

    private fun germanDate(iso: String): String =
        iso.split("-").takeIf { it.size == 3 }?.reversed()?.joinToString(".") ?: iso

    private fun amountTable(rows: String) =
        "<table><thead><tr><th class=\"num\">Zeile</th><th class=\"num\">Kz</th><th>Bezeichnung</th><th class=\"right\">Betrag</th></tr></thead><tbody>$rows</tbody></table>"

    private fun row(line: EuerFormLine, total: Boolean = false) = row(line.line, line.kz, line.label, line.amount, total)

    private fun row(line: Int?, kz: Int, label: String, amount: BigDecimal, total: Boolean = false): String =
        "<tr${if (total) " class=\"total\"" else ""}><td class=\"num\">${line ?: "–"}</td><td class=\"num\">$kz</td>" +
            "<td>${label.escapeHtml()}</td><td class=\"right\">${euro(amount)}</td></tr>"

    private fun fact(label: String, value: String) =
        "<tr><td>${label.escapeHtml()}</td><td class=\"right\"><strong>${value.escapeHtml()}</strong></td></tr>"

    private fun euro(amount: BigDecimal): String =
        String.format(Locale.GERMANY, "%,.2f €", amount).replace("-", "−")

    private fun document(title: String, taxpayer: Taxpayer, body: String): String {
        val name = listOf(taxpayer.ownerName, taxpayer.companyName).filter { it.isNotBlank() }.distinct().joinToString(" · ")
        val today = SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN).format(Date())
        return """
        <!DOCTYPE html><html lang="de"><head><meta charset="UTF-8"><meta name="viewport" content="width=794">
        <style>
          @page{size:A4;margin:16mm 15mm}
          body{margin:0;background:#fff;color:#1a1a1a;font-family:Roboto,Arial,sans-serif;font-size:14px;line-height:1.4}
          .page{max-width:680px;margin:0 auto}
          h1{font-size:23px;margin:0 0 4px}
          p{margin:4px 0}
          h2{font-size:16px;margin:14px 0 4px;break-after:avoid}
          .head{border-bottom:2px solid #1a1a1a;padding-bottom:10px;margin-bottom:12px}
          .note{background:#f3f4f6;padding:10px 12px;margin:0 0 10px}
          table{width:100%;border-collapse:collapse}
          th{text-align:left;font-size:12px;border-bottom:1px solid #1a1a1a;padding:4px 6px}
          td{border-bottom:1px solid #d1d5db;padding:3px 6px;vertical-align:top}
          tr,section{break-inside:avoid}
          .nowrap{white-space:nowrap}
          .num{width:42px}
          .right{text-align:right;white-space:nowrap}
          .total td{font-weight:bold;border-top:1px solid #1a1a1a;border-bottom:2px solid #1a1a1a}
          ul{margin:0;padding-left:20px} li{margin:3px 0}
          .check{list-style:none;padding:0} .check li:before{content:"☐ "}
          .break{break-before:page}
        </style></head><body><div class="page">
          <div class="head"><h1>${title.escapeHtml()}</h1>
            <div>${name.escapeHtml()}</div>
            <div>${taxpayer.address.escapeHtml()}</div>
            <div>Steuernummer: ${taxpayer.taxNumber.ifBlank { "– fehlt –" }.escapeHtml()} · Erstellt am $today mit Novus Ledger</div>
          </div>
          $body
        </div></body></html>
        """.trimIndent()
    }
}
