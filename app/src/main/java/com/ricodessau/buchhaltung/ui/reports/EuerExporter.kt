package com.ricodessau.buchhaltung.ui.reports

import com.ricodessau.buchhaltung.data.CompanyPreferences
import com.ricodessau.buchhaltung.data.transaction.Transaction
import com.ricodessau.buchhaltung.ui.escapeHtml

object EuerExporter {

    val EINNAHMEN_KATEGORIEN = listOf(
        "Betriebseinnahmen",
        "Umsatzsteuer (vereinnahmt)",
        "Sonstige Einnahmen",
        EuerCalculator.PRIVATE_DEPOSIT
    )

    val AUSGABEN_KATEGORIEN = listOf(
        "Wareneinkauf",
        "Personalkosten",
        "Miete & Pacht",
        "Bürobedarf",
        "Telefon & Internet",
        "Fahrtkosten / Kfz",
        "Reisekosten",
        "Werbekosten",
        "Versicherungen",
        "Buchführungskosten",
        "Abschreibungen (AfA)",
        "Zinsen & Bankgebühren",
        "Vorsteuer (gezahlt)",
        EuerCalculator.INCOME_TAX_PREPAYMENT,
        "Sonstige Ausgaben",
        EuerCalculator.PRIVATE_WITHDRAWAL
    )

    fun generateMonthHtml(
        transactions: List<Transaction>,
        displayMonth: String,
        company: CompanyPreferences
    ): String = generateHtml(transactions, displayMonth, company)

    fun generateYearHtml(
        transactions: List<Transaction>,
        year: String,
        company: CompanyPreferences
    ): String = generateHtml(transactions, "Geschäftsjahr $year", company)

    private fun generateHtml(
        transactions: List<Transaction>,
        periodLabel: String,
        company: CompanyPreferences
    ): String {
        val companyName = company.name.ifEmpty { "Mein Unternehmen" }.escapeHtml()
        val taxId = company.taxId.escapeHtml()

        val summary        = EuerCalculator.summarize(transactions)
        val einnahmen      = summary.businessIncome
        val ausgaben       = summary.businessExpenses
        val totalEinnahmen = summary.income
        val totalAusgaben  = summary.expense
        val gewinn         = summary.profit

        val nichtBetrieblich = listOf(
            "Privateinlagen" to summary.privateDeposits,
            "Privatentnahmen" to summary.privateWithdrawals,
            "Einkommensteuer-Vorauszahlungen" to summary.incomeTaxPrepayments
        ).filter { it.second > 0 }

        fun gruppieren(list: List<Transaction>): Map<String, Double> =
            list.groupBy { it.category }
                .mapValues { (_, v) -> v.sumOf { it.amount } }
                .toSortedMap()

        fun tabelleHtml(grouped: Map<String, Double>, total: Double, color: String): String {
            val rows = grouped.entries.joinToString("\n") { (cat, sum) ->
                "<tr><td>${cat.escapeHtml()}</td><td class=\"right\">${"%.2f".format(sum)} €</td></tr>"
            }
            return rows + "\n<tr class=\"total-row\"><td><strong>Gesamt</strong></td>" +
                "<td class=\"right\" style=\"color:$color\"><strong>${"%.2f".format(total)} €</strong></td></tr>"
        }

        val gewinnColor = if (gewinn >= 0) "#16A34A" else "#DC2626"
        val gewinnLabel = if (gewinn >= 0) "Gewinn" else "Verlust"

        return """
        <!DOCTYPE html><html><head><meta charset="UTF-8">
        <style>
          body{margin:0;padding:0;background:#e0e0e0;font-family:'Helvetica Neue',Arial,sans-serif;font-size:13px;color:#1a1a1a}
          .page{width:794px;min-height:1123px;background:#fff;margin:24px auto;padding:60px 64px;box-sizing:border-box}
          .header{display:flex;justify-content:space-between;margin-bottom:32px;border-bottom:2px solid #2563EB;padding-bottom:16px}
          .company-name{font-size:20px;font-weight:bold;color:#2563EB}
          h2{font-size:16px;color:#2563EB;margin:24px 0 8px 0}
          table{width:100%;border-collapse:collapse;margin-bottom:16px}
          th{background:#2563EB;color:#fff;padding:8px 12px;text-align:left;font-size:12px}
          th.right{text-align:right}
          td{padding:8px 12px;border-bottom:1px solid #e5e7eb;font-size:13px}
          td.right{text-align:right}
          tr.total-row td{border-top:2px solid #e5e7eb;background:#f9fafb}
          .summary-box{background:#f9fafb;border:1px solid #e5e7eb;border-radius:8px;padding:20px;margin-top:24px}
          .summary-row{display:flex;justify-content:space-between;padding:6px 0;font-size:14px;border-bottom:1px solid #e5e7eb}
          .summary-row.final{font-size:18px;font-weight:bold;color:$gewinnColor;border-bottom:none;margin-top:8px}
          .highlight-box{background:#fefce8;border:1px solid #fde047;border-radius:6px;padding:12px 16px;margin-top:16px;font-size:13px}
          .footer{margin-top:48px;font-size:11px;color:#9ca3af;border-top:1px solid #e5e7eb;padding-top:12px}
          .disclaimer{font-size:10px;color:#9ca3af;margin-top:8px;font-style:italic}
        </style></head><body>
        <div class="page">
          <div class="header">
            <div>
              <div class="company-name">$companyName</div>
              <div style="font-size:12px;color:#6b7280;margin-top:4px;">Einnahmen- und Ausgabenübersicht</div>
              ${if (taxId.isNotEmpty()) """<div style="font-size:11px;color:#6b7280;">St-Nr.: $taxId</div>""" else ""}
            </div>
            <div style="text-align:right;font-size:12px;color:#6b7280;">
              <div style="font-size:14px;font-weight:bold;">${periodLabel.escapeHtml()}</div>
              <div>Erstellt: ${java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.GERMAN).format(java.util.Date())}</div>
            </div>
          </div>
          <h2>Betriebseinnahmen</h2>
          <table><thead><tr><th>Kategorie</th><th class="right">Betrag</th></tr></thead>
          <tbody>${tabelleHtml(gruppieren(einnahmen), totalEinnahmen, "#16A34A")}</tbody></table>
          <h2>Betriebsausgaben</h2>
          <table><thead><tr><th>Kategorie</th><th class="right">Betrag</th></tr></thead>
          <tbody>${tabelleHtml(gruppieren(ausgaben), totalAusgaben, "#DC2626")}</tbody></table>
          ${if (nichtBetrieblich.isNotEmpty()) """
          <div class="highlight-box">
            <strong>Nicht im Ergebnis enthalten</strong> (privat bzw. nicht betrieblich abzugsfähig):<br>
            ${nichtBetrieblich.joinToString("<br>") { (name, sum) -> "$name: ${"%.2f".format(sum)} €" }}
          </div>""" else ""}
          <div class="summary-box">
            <div class="summary-row"><span>Summe Betriebseinnahmen</span><span style="color:#16A34A">${"%.2f".format(totalEinnahmen)} €</span></div>
            <div class="summary-row"><span>Summe Betriebsausgaben</span><span style="color:#DC2626">${"%.2f".format(totalAusgaben)} €</span></div>
            <div class="summary-row final"><span>$gewinnLabel</span><span>${"%.2f".format(gewinn)} €</span></div>
          </div>
          <div class="footer">$companyName · Übersicht ${periodLabel.escapeHtml()}${if (taxId.isNotEmpty()) " · St-Nr.: $taxId" else ""}</div>
          <div class="disclaimer">Diese vereinfachte Buchungsübersicht ist keine amtliche EÜR und keine Steuererklärung. Steuerliche Einordnung, Umsatzsteuer, Privatanteile und Belege müssen gesondert geprüft werden.</div>
        </div></body></html>
        """.trimIndent()
    }
}
