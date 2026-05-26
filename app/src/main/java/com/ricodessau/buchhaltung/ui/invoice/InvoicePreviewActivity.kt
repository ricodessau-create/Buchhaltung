package com.ricodessau.buchhaltung.ui.invoice

import android.content.Intent
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.ricodessau.buchhaltung.R
import com.ricodessau.buchhaltung.data.CompanyPreferences
import android.webkit.WebView
import java.io.File

class InvoicePreviewActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_invoice_preview)

        // Rechnungsdaten aus Intent
        val number   = intent.getStringExtra("invoice_number")   ?: ""
        val date     = intent.getStringExtra("invoice_date")     ?: ""
        val customer = intent.getStringExtra("invoice_customer") ?: ""
        val net      = intent.getDoubleExtra("invoice_net",   0.0)
        val tax      = intent.getDoubleExtra("invoice_tax",  19.0)
        val gross    = intent.getDoubleExtra("invoice_gross", 0.0)
        val status   = intent.getStringExtra("invoice_status")   ?: ""

        // Firmendaten aus SharedPreferences
        val company = CompanyPreferences(this)

        // Toolbar
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbarPreview)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Rechnung $number"

        // WebView konfigurieren
        webView = findViewById(R.id.webViewInvoice)
        webView.settings.apply {
            builtInZoomControls  = true
            displayZoomControls  = false
            useWideViewPort      = true
            loadWithOverviewMode = true
        }

        val html = generateInvoiceHtml(number, date, customer, net, tax, gross, status, company)
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)

        // Drucken
        findViewById<MaterialButton>(R.id.btnPrint).setOnClickListener {
            printInvoice(number)
        }

        // Als PDF versenden
        findViewById<MaterialButton>(R.id.btnEmail).setOnClickListener {
            exportPdfAndShare(number)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    // ─────────────────────────────────────────────────────────────────────
    // HTML-Rechnung im A4-Look mit Firmendaten
    // ─────────────────────────────────────────────────────────────────────

    private fun generateInvoiceHtml(
        number: String, date: String, customer: String,
        net: Double, tax: Double, gross: Double, status: String,
        company: CompanyPreferences
    ): String {
        val taxAmount   = gross - net
        val statusColor = when (status.lowercase()) {
            "bezahlt", "paid"        -> "#16A34A"
            "storniert", "cancelled" -> "#DC2626"
            else                     -> "#2563EB"
        }

        val companyName = company.name.ifEmpty { "Mein Unternehmen" }

        val contactLine = listOf(company.street, company.city, company.phone, company.email)
            .filter { it.isNotEmpty() }
            .joinToString(" · ")

        val footerParts = mutableListOf<String>()
        if (company.iban.isNotEmpty()) {
            val bankPart = if (company.bank.isNotEmpty()) "IBAN: ${company.iban} (${company.bank})"
                           else "IBAN: ${company.iban}"
            footerParts += bankPart
        }
        if (company.taxId.isNotEmpty()) footerParts += "St-Nr.: ${company.taxId}"
        val footerLine = footerParts.joinToString("  ·  ")

        return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="UTF-8">
          <meta name="viewport" content="width=device-width, initial-scale=1.0">
          <style>
            body {
              margin: 0; padding: 0;
              background: #e0e0e0;
              font-family: 'Helvetica Neue', Arial, sans-serif;
              font-size: 13px;
              color: #1a1a1a;
            }
            .page {
              width: 794px;
              min-height: 1123px;
              background: #ffffff;
              margin: 24px auto;
              padding: 60px 64px;
              box-sizing: border-box;
            }
            .header { display: flex; justify-content: space-between; margin-bottom: 40px; }
            .company-name { font-size: 22px; font-weight: bold; color: #2563EB; }
            .contact-line { font-size: 11px; color: #6b7280; margin-top: 4px; }
            .invoice-meta { text-align: right; }
            .invoice-meta .label { font-size: 11px; color: #6b7280; }
            .invoice-meta .value { font-size: 13px; font-weight: bold; }
            .recipient { margin-bottom: 32px; }
            .recipient .label { font-size: 11px; color: #6b7280; text-transform: uppercase; letter-spacing: 0.05em; }
            .recipient .name  { font-size: 15px; font-weight: bold; margin-top: 4px; }
            table { width: 100%; border-collapse: collapse; margin-bottom: 24px; }
            th { background: #2563EB; color: #fff; padding: 10px 12px; text-align: left; font-size: 12px; }
            th.right, td.right { text-align: right; }
            td { padding: 10px 12px; border-bottom: 1px solid #e5e7eb; font-size: 13px; }
            .totals { width: 280px; margin-left: auto; margin-bottom: 24px; }
            .totals-row { display: flex; justify-content: space-between; padding: 6px 0; font-size: 13px; border-bottom: 1px solid #e5e7eb; }
            .totals-row.grand { font-weight: bold; font-size: 15px; color: #2563EB; border-bottom: 2px solid #2563EB; }
            .status-badge {
              display: inline-block; padding: 4px 14px; border-radius: 999px;
              font-size: 12px; font-weight: bold; letter-spacing: 0.04em;
              background: ${statusColor}22; color: $statusColor;
            }
            .footer { margin-top: 48px; font-size: 11px; color: #9ca3af; border-top: 1px solid #e5e7eb; padding-top: 12px; }
          </style>
        </head>
        <body>
          <div class="page">

            <div class="header">
              <div>
                <div class="company-name">$companyName</div>
                ${if (contactLine.isNotEmpty()) """<div class="contact-line">$contactLine</div>""" else ""}
              </div>
              <div class="invoice-meta">
                <div class="label">Rechnungsnummer</div>
                <div class="value">$number</div>
                <div class="label" style="margin-top:8px">Datum</div>
                <div class="value">$date</div>
              </div>
            </div>

            <div class="recipient">
              <div class="label">Rechnungsempfänger</div>
              <div class="name">$customer</div>
            </div>

            <table>
              <thead>
                <tr>
                  <th>Beschreibung</th>
                  <th class="right">Betrag (netto)</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <td>Leistung gemäß Vereinbarung</td>
                  <td class="right">${"%.2f".format(net)} €</td>
                </tr>
              </tbody>
            </table>

            <div class="totals">
              <div class="totals-row">
                <span>Nettobetrag</span>
                <span>${"%.2f".format(net)} €</span>
              </div>
              <div class="totals-row">
                <span>MwSt. (${"%.0f".format(tax)} %)</span>
                <span>${"%.2f".format(taxAmount)} €</span>
              </div>
              <div class="totals-row grand">
                <span>Gesamtbetrag</span>
                <span>${"%.2f".format(gross)} €</span>
              </div>
            </div>

            <div>
              <span class="status-badge">
                ${status.replaceFirstChar { it.uppercase() }}
              </span>
            </div>

            <div class="footer">
              Vielen Dank für Ihr Vertrauen. · Bitte überweisen Sie den Rechnungsbetrag
              innerhalb von 14 Tagen.
              ${if (footerLine.isNotEmpty()) "<br>$footerLine" else ""}
            </div>

          </div>
        </body>
        </html>
        """.trimIndent()
    }

    // ─────────────────────────────────────────────────────────────────────
    // Drucken über System-Druckdialog
    // ─────────────────────────────────────────────────────────────────────

    private fun printInvoice(number: String) {
        val printManager = getSystemService(PRINT_SERVICE) as PrintManager
        val jobName      = "Rechnung_$number"
        val printAdapter = webView.createPrintDocumentAdapter(jobName)
        printManager.print(
            jobName,
            printAdapter,
            PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .build()
        )
    }

    // ─────────────────────────────────────────────────────────────────────
    // WebView → PDF via PdfDocument → Teilen via FileProvider
    // ─────────────────────────────────────────────────────────────────────

    private fun exportPdfAndShare(number: String) {
        val file = File(cacheDir, "Rechnung_$number.pdf")

        try {
            // A4 in typografischen Punkten (72 dpi): 595 × 842
            val pageWidthPt  = 595
            val pageHeightPt = 842

            val pdfDocument = PdfDocument()
            val pageInfo    = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, 1).create()
            val page        = pdfDocument.startPage(pageInfo)

            val canvas = page.canvas
            // WebView-Inhalt skaliert auf A4-Breite zeichnen
            if (webView.width > 0) {
                val scale = pageWidthPt.toFloat() / webView.width
                canvas.scale(scale, scale)
            }
            webView.draw(canvas)

            pdfDocument.finishPage(page)
            file.outputStream().use { pdfDocument.writeTo(it) }
            pdfDocument.close()

            sharePdfFile(file, number)
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "PDF-Export fehlgeschlagen: ${e.message}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun sharePdfFile(file: File, number: String) {
        val uri = FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_SUBJECT, "Rechnung $number")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Rechnung als PDF versenden"))
    }
}
