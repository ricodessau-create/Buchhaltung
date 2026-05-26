package com.ricodessau.buchhaltung.ui.invoice

import android.content.Intent
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.ricodessau.buchhaltung.R

class InvoicePreviewActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_invoice_preview)

        // Rechnungsdaten aus Intent lesen
        val number   = intent.getStringExtra("invoice_number")   ?: ""
        val date     = intent.getStringExtra("invoice_date")     ?: ""
        val customer = intent.getStringExtra("invoice_customer") ?: ""
        val net      = intent.getDoubleExtra("invoice_net",   0.0)
        val tax      = intent.getDoubleExtra("invoice_tax",  19.0)
        val gross    = intent.getDoubleExtra("invoice_gross", 0.0)
        val status   = intent.getStringExtra("invoice_status")   ?: ""

        // Toolbar / Zurück
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbarPreview)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Rechnung $number"

        // WebView konfigurieren
        webView = findViewById(R.id.webViewInvoice)
        webView.settings.apply {
            builtInZoomControls  = true   // Pinch-to-Zoom aktiviert
            displayZoomControls  = false  // +/- Tasten ausblenden
            useWideViewPort      = true   // A4-Breite berücksichtigen
            loadWithOverviewMode = true   // Beim Start komplett herausgezoomt
        }

        // HTML erzeugen und laden
        val html = generateInvoiceHtml(number, date, customer, net, tax, gross, status)
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)

        // Drucken
        findViewById<MaterialButton>(R.id.btnPrint).setOnClickListener {
            printInvoice(number)
        }

        // E-Mail
        findViewById<MaterialButton>(R.id.btnEmail).setOnClickListener {
            emailInvoice(number, date, customer, net, tax, gross, status)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    // ───────────────────────────────────────────────────────────────────────
    // HTML-Rechnung im A4-Look erzeugen
    // ───────────────────────────────────────────────────────────────────────

    private fun generateInvoiceHtml(
        number: String, date: String, customer: String,
        net: Double, tax: Double, gross: Double, status: String
    ): String {
        val taxAmount = gross - net
        val statusColor = when (status.lowercase()) {
            "bezahlt", "paid"           -> "#16A34A"
            "storniert", "cancelled"    -> "#DC2626"
            else                        -> "#2563EB"  // offen = blau
        }

        return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="UTF-8">
          <meta name="viewport" content="width=device-width, initial-scale=1.0">
          <style>
            /* A4: 210mm × 297mm – im WebView als Referenzbreite simuliert */
            body {
              margin: 0;
              padding: 0;
              background: #e0e0e0;
              font-family: 'Helvetica Neue', Arial, sans-serif;
              font-size: 13px;
              color: #1a1a1a;
            }
            .page {
              width: 794px;          /* ≈ A4 bei 96 dpi */
              min-height: 1123px;    /* ≈ A4-Höhe */
              background: #ffffff;
              margin: 24px auto;
              padding: 60px 64px;
              box-sizing: border-box;
              box-shadow: 0 4px 24px rgba(0,0,0,0.18);
            }
            /* ── Kopfzeile ── */
            .header {
              display: flex;
              justify-content: space-between;
              align-items: flex-start;
              margin-bottom: 48px;
              border-bottom: 3px solid #2563EB;
              padding-bottom: 24px;
            }
            .company-name {
              font-size: 28px;
              font-weight: 700;
              color: #2563EB;
              letter-spacing: 1px;
            }
            .invoice-meta {
              text-align: right;
            }
            .invoice-meta h2 {
              margin: 0 0 8px 0;
              font-size: 20px;
              color: #2563EB;
            }
            .invoice-meta p {
              margin: 2px 0;
              font-size: 12px;
              color: #555;
            }
            /* ── Empfänger ── */
            .recipient-box {
              margin-bottom: 40px;
            }
            .recipient-box .label {
              font-size: 10px;
              text-transform: uppercase;
              letter-spacing: 1px;
              color: #888;
              margin-bottom: 4px;
            }
            .recipient-box .name {
              font-size: 15px;
              font-weight: 600;
            }
            /* ── Tabelle ── */
            table {
              width: 100%;
              border-collapse: collapse;
              margin-bottom: 24px;
            }
            thead tr {
              background: #2563EB;
              color: #ffffff;
            }
            thead th {
              padding: 10px 12px;
              text-align: left;
              font-weight: 600;
              font-size: 12px;
            }
            thead th.right { text-align: right; }
            tbody tr:nth-child(even) { background: #f3f4f6; }
            tbody td {
              padding: 10px 12px;
              border-bottom: 1px solid #e5e7eb;
            }
            tbody td.right { text-align: right; }
            /* ── Summenblock ── */
            .totals {
              width: 300px;
              margin-left: auto;
              margin-bottom: 40px;
            }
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
            /* ── Status-Badge ── */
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
            /* ── Fußzeile ── */
            .footer {
              margin-top: auto;
              padding-top: 24px;
              border-top: 1px solid #e5e7eb;
              font-size: 11px;
              color: #888;
              text-align: center;
            }
          </style>
        </head>
        <body>
          <div class="page">

            <!-- Kopfzeile -->
            <div class="header">
              <div class="company-name">Buchhaltung</div>
              <div class="invoice-meta">
                <h2>Rechnung</h2>
                <p><strong>Nr.:</strong> $number</p>
                <p><strong>Datum:</strong> $date</p>
              </div>
            </div>

            <!-- Empfänger -->
            <div class="recipient-box">
              <div class="label">Rechnungsempfänger</div>
              <div class="name">$customer</div>
            </div>

            <!-- Positionen -->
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

            <!-- Summen -->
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

            <!-- Status -->
            <div>
              <span class="status-badge">
                ${status.replaceFirstChar { it.uppercase() }}
              </span>
            </div>

            <!-- Fußzeile -->
            <div class="footer">
              Vielen Dank für Ihr Vertrauen. · Bitte überweisen Sie den Betrag
              innerhalb von 14 Tagen.
            </div>

          </div>
        </body>
        </html>
        """.trimIndent()
    }

    // ───────────────────────────────────────────────────────────────────────
    // Drucken
    // ───────────────────────────────────────────────────────────────────────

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

    // ───────────────────────────────────────────────────────────────────────
    // Per E-Mail versenden (plain text)
    // ───────────────────────────────────────────────────────────────────────

    private fun emailInvoice(
        number: String, date: String, customer: String,
        net: Double, tax: Double, gross: Double, status: String
    ) {
        val taxAmount = gross - net
        val body = buildString {
            appendLine("Rechnung $number")
            appendLine("=".repeat(30))
            appendLine("Datum:    $date")
            appendLine("Kunde:    $customer")
            appendLine()
            appendLine("Netto:    ${"%.2f".format(net)} €")
            appendLine("MwSt (${"%.0f".format(tax)} %): ${"%.2f".format(taxAmount)} €")
            appendLine("Brutto:   ${"%.2f".format(gross)} €")
            appendLine()
            appendLine("Status:   ${status.replaceFirstChar { it.uppercase() }}")
        }

        val emailIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Rechnung $number")
            putExtra(Intent.EXTRA_TEXT, body)
        }
        startActivity(Intent.createChooser(emailIntent, "Rechnung versenden"))
    }
}
