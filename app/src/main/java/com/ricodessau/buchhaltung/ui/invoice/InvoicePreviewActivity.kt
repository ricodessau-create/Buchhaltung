package com.ricodessau.buchhaltung.ui.invoice

import android.content.Intent
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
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

        // Firmenname – Fallback falls noch nicht eingetragen
        val companyName = company.name.ifEmpty { "Mein Unternehmen" }

        // Kontaktzeile unter dem Firmennamen
        val contactLine = listOf(company.street, company.city, company.phone, company.email)
            .filter { it.isNotEmpty() }
            .joinToString(" · ")

        // Fußzeile mit Bankverbindung / Steuernummer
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
              box-shadow: 0 4px 24px rgba(0,0,0,0.18);
            }
            .header {
              display: flex;
              justify-content: space-between;
              align-items: flex-start;
              margin-bottom: 48px;
              border-bottom: 3px solid #2563EB;
              padding-bottom: 24px;
            }
            .company-block { max-width: 55%; }
            .company-name {
              font-size: 26px;
              font-weight: 700;
              color: #2563EB;
              letter-spacing: 0.5px;
            }
            .company-contact {
              font-size: 11px;
              color: #666;
              margin-top: 4px;
              line-height: 1.5;
            }
            .invoice-meta { text-align: right; }
            .invoice-meta h2 { margin: 0 0 8px 0; font-size: 20px; color: #2563EB; }
            .invoice-meta p  { margin: 2px 0; font-size: 12px; color: #555; }
            .recipient-box   { margin-bottom: 40px; }
            .recipient-box .label {
              font-size: 10px;
              text-transform: uppercase;
              letter-spacing: 1px;
              color: #888;
              margin-bottom: 4px;
            }
            .recipient-box .name { font-size: 15px; font-weight: 600; }
            table { width: 100%; border-collapse: collapse; margin-bottom: 24px; }
            thead tr { background: #2563EB; color: #ffffff; }
            thead th {
              padding: 10px 12px;
              text-align: left;
              font-weight: 600;
              font-size: 12px;
            }
            thead th.right { text-align: right; }
            tbody tr:nth-child(even) { background: #f3f4f6; }
            tbody td { padding: 10px 12px; border-bottom: 1px solid #e5e7eb; }
            tbody td.right { text-align: right; }
            .totals { width: 300px; margin-left: auto; margin-bottom: 40px; }
            .totals-row {
              display: flex;
              justify-content: space-between;
              padding: 5px 0;
              font-size: 13px;
              border-bottom: 1px solid #e5e7eb;
            }
            .totals-row.grand {
              font-weight: 700;
              font-size: 16px;
              border-bottom: 2px solid #2563EB;
              padding: 8px 0;
              color: #2563EB;
            }
            .status-badge {
              display: inline-block;
              padding: 6px 18px;
              border-radius: 999px;
              font-weight: 700;
              font-size: 13px;
              color: #ffffff;
              background: $statusColor;
              margin-bottom: 40px;
            }
            .footer {
              padding-top: 24px;
              border-top: 1px solid #e5e7eb;
              font-size: 11px;
              color: #888;
              text-align: center;
              line-height: 1.8;
            }
          </style>
        </head>
        <body>
          <div class="page">

            <div class="header">
              <div class="company-block">
                <div class="company-name">$companyName</div>
                ${if (contactLine.isNotEmpty()) "<div class=\"company-contact\">$contactLine</div>" else ""}
              </div>
              <div class="invoice-meta">
                <h2>Rechnung</h2>
                <p><strong>Nr.:</strong> $number</p>
                <p><strong>Datum:</strong> $date</p>
              </div>
            </div>

            <div class="recipient-box">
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
    // Drucken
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
    // WebView → PDF-Datei → Teilen via FileProvider
    // ─────────────────────────────────────────────────────────────────────

    private fun exportPdfAndShare(number: String) {
        val file = File(cacheDir, "Rechnung_$number.pdf")

        val printAttrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setResolution(PrintAttributes.Resolution("pdf", "pdf", 300, 300))
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        val printAdapter = webView.createPrintDocumentAdapter("Rechnung_$number")

        printAdapter.onLayout(
            null,
            printAttrs,
            null,
            object : PrintDocumentAdapter.LayoutResultCallback() {
                override fun onLayoutFinished(info: android.print.PrintDocumentInfo, changed: Boolean) {
                    try {
                        val pfd = ParcelFileDescriptor.open(
                            file,
                            ParcelFileDescriptor.MODE_READ_WRITE or
                            ParcelFileDescriptor.MODE_CREATE     or
                            ParcelFileDescriptor.MODE_TRUNCATE
                        )
                        printAdapter.onWrite(
                            arrayOf(PageRange.ALL_PAGES),
                            pfd,
                            CancellationSignal(),
                            object : PrintDocumentAdapter.WriteResultCallback() {
                                override fun onWriteFinished(pages: Array<out PageRange>) {
                                    pfd.close()
                                    runOnUiThread { sharePdfFile(file, number) }
                                }
                                override fun onWriteFailed(error: CharSequence?) {
                                    pfd.close()
                                    runOnUiThread {
                                        Toast.makeText(
                                            this@InvoicePreviewActivity,
                                            "PDF-Export fehlgeschlagen",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        )
                    } catch (e: Exception) {
                        Toast.makeText(
                            this@InvoicePreviewActivity,
                            "Fehler: ${e.message}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            null
        )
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
