package com.ricodessau.buchhaltung.ui.invoice

import android.content.Intent
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintManager
import android.webkit.WebView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.ricodessau.buchhaltung.R
import com.ricodessau.buchhaltung.ui.escapeHtml
import com.ricodessau.buchhaltung.data.CompanyPreferences
import org.json.JSONArray
import java.io.File

class InvoicePreviewActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_invoice_preview)

        val number          = intent.getStringExtra("invoice_number")           ?: ""
        val date            = intent.getStringExtra("invoice_date")             ?: ""
        val dueDate         = intent.getStringExtra("invoice_due_date")         ?: ""
        val paymentDate     = intent.getStringExtra("invoice_payment_date")     ?: ""
        val customer        = intent.getStringExtra("invoice_customer")         ?: ""
        val customerAddress = intent.getStringExtra("invoice_customer_address") ?: ""
        val customerEmail   = intent.getStringExtra("invoice_customer_email")   ?: ""
        val net             = intent.getDoubleExtra("invoice_net",   0.0)
        val tax             = intent.getDoubleExtra("invoice_tax",  19.0)
        val gross           = intent.getDoubleExtra("invoice_gross", 0.0)
        val status          = intent.getStringExtra("invoice_status")           ?: ""
        val itemsJson       = intent.getStringExtra("invoice_items")            ?: ""
        val reminderLevel   = intent.getIntExtra("invoice_reminder_level", 0)

        val company = CompanyPreferences(this)

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbarPreview)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Rechnung $number"

        webView = findViewById(R.id.webViewInvoice)
        webView.settings.apply {
            builtInZoomControls  = true
            displayZoomControls  = false
            useWideViewPort      = true
            loadWithOverviewMode = true
        }

        val html = generateInvoiceHtml(
            number, date, dueDate, paymentDate,
            customer, customerAddress, customerEmail,
            net, tax, gross, status, itemsJson, reminderLevel, company
        )
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)

        findViewById<MaterialButton>(R.id.btnPrint).setOnClickListener { printInvoice(number) }
        findViewById<MaterialButton>(R.id.btnEmail).setOnClickListener { exportPdfAndShare(number) }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    private fun deserializeItems(json: String): List<InvoiceLineItem> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                if (obj.has("p")) {
                    InvoiceLineItem(
                        description = obj.getString("d"),
                        qty         = obj.optDouble("q", 1.0),
                        unitPrice   = obj.getDouble("p"),
                        taxRate     = obj.optDouble("t", 19.0)
                    )
                } else {
                    InvoiceLineItem(
                        description = obj.getString("d"),
                        qty         = 1.0,
                        unitPrice   = obj.getDouble("a"),
                        taxRate     = 19.0
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun generateInvoiceHtml(
        number: String, date: String, dueDate: String, paymentDate: String,
        customer: String, customerAddress: String, customerEmail: String,
        net: Double, tax: Double, gross: Double, status: String,
        itemsJson: String, reminderLevel: Int,
        company: CompanyPreferences
    ): String {
        val showMwst    = company.showMwst
        val statusColor = when (status.lowercase()) {
            "bezahlt", "paid"        -> "#16A34A"
            "storniert", "cancelled" -> "#DC2626"
            else                     -> "#2563EB"
        }
        val companyName = company.name.ifEmpty { "Mein Unternehmen" }.escapeHtml()
        val contactLine = listOf(company.street, company.city, company.phone, company.email)
            .filter { it.isNotEmpty() }.joinToString(" · ").escapeHtml()
        val footerParts = mutableListOf<String>()
        if (company.iban.isNotEmpty()) {
            footerParts += if (company.bank.isNotEmpty())
                "IBAN: ${company.iban.escapeHtml()} (${company.bank.escapeHtml()})" else "IBAN: ${company.iban.escapeHtml()}"
        }
        if (company.taxId.isNotEmpty()) footerParts += "St-Nr.: ${company.taxId}"
        val footerLine = footerParts.joinToString("  ·  ").escapeHtml()

        val items = deserializeItems(itemsJson)
        val taxHeader   = if (showMwst) "<th class=\"right\">MwSt.</th>" else ""
        val tableHeader = "<tr><th>Beschreibung</th><th class=\"right\">Menge</th><th class=\"right\">Einzelpreis</th>$taxHeader<th class=\"right\">Netto</th></tr>"

        val tableRows = if (items.isNotEmpty()) {
            items.joinToString("\n") { item ->
                val lineNet  = item.qty * item.unitPrice
                val taxCell  = if (showMwst) "<td class=\"right\">${"%.0f".format(item.taxRate)} %</td>" else ""
                "<tr><td>${(item.description.ifEmpty { "–" }).escapeHtml()}</td>" +
                "<td class=\"right\">${"%.2f".format(item.qty)}</td>" +
                "<td class=\"right\">${"%.2f".format(item.unitPrice)} €</td>" +
                "$taxCell<td class=\"right\">${"%.2f".format(lineNet)} €</td></tr>"
            }
        } else {
            "<tr><td colspan=\"4\">Leistung gemäß Vereinbarung</td><td class=\"right\">${"%.2f".format(net)} €</td></tr>"
        }

        val taxAmount = gross - net
        val mwstBlock = if (showMwst) """
            <div class="totals-row"><span>MwSt. (gewichtet)</span><span>${"%.2f".format(taxAmount)} €</span></div>
            <div class="totals-row grand"><span>Gesamtbetrag (brutto)</span><span>${"%.2f".format(gross)} €</span></div>
        """.trimIndent() else """
            <div class="totals-row grand"><span>Gesamtbetrag</span><span>${"%.2f".format(net)} €</span></div>
        """.trimIndent()

        val kleinunternehmerHinweis = if (!showMwst) """
            <div style="margin-top:16px;font-size:11px;color:#6b7280;border:1px solid #e5e7eb;border-radius:6px;padding:10px;">
              Gemäß § 19 UStG wird keine Umsatzsteuer berechnet.
            </div>
        """.trimIndent() else ""

        val mahnBanner = when (reminderLevel) {
            1 -> """<div style="background:#fef3c7;border:1px solid #f59e0b;border-radius:6px;padding:10px;margin-bottom:16px;font-weight:bold;color:#92400e;">📬 ERSTE MAHNUNG</div>"""
            2 -> """<div style="background:#fee2e2;border:1px solid #ef4444;border-radius:6px;padding:10px;margin-bottom:16px;font-weight:bold;color:#991b1b;">📬 ZWEITE MAHNUNG</div>"""
            else -> ""
        }

        val dueDateLine   = if (dueDate.isNotEmpty()) """<div class="label" style="margin-top:8px">Fällig am</div><div class="value">${dueDate.escapeHtml()}</div>""" else ""
        val paymentLine   = if (paymentDate.isNotEmpty()) """<div class="label" style="margin-top:8px;color:#16A34A">Bezahlt am</div><div class="value" style="color:#16A34A">${paymentDate.escapeHtml()}</div>""" else ""
        val customerBlock = buildString {
            append("""<div class="name">${customer.escapeHtml()}</div>""")
            if (customerAddress.isNotEmpty()) append("""<div style="font-size:12px;color:#6b7280;margin-top:2px;">${customerAddress.escapeHtml()}</div>""")
            if (customerEmail.isNotEmpty())   append("""<div style="font-size:12px;color:#6b7280;">${customerEmail.escapeHtml()}</div>""")
        }

        return """
        <!DOCTYPE html><html><head><meta charset="UTF-8">
        <meta name="viewport" content="width=device-width, initial-scale=1.0">
        <style>
          body{margin:0;padding:0;background:#e0e0e0;font-family:'Helvetica Neue',Arial,sans-serif;font-size:13px;color:#1a1a1a}
          .page{width:794px;min-height:1123px;background:#fff;margin:24px auto;padding:60px 64px;box-sizing:border-box}
          .header{display:flex;justify-content:space-between;margin-bottom:40px}
          .company-name{font-size:22px;font-weight:bold;color:#2563EB}
          .contact-line{font-size:11px;color:#6b7280;margin-top:4px}
          .invoice-meta{text-align:right}
          .invoice-meta .label{font-size:11px;color:#6b7280}
          .invoice-meta .value{font-size:13px;font-weight:bold}
          .recipient{margin-bottom:32px}
          .recipient .label{font-size:11px;color:#6b7280;text-transform:uppercase;letter-spacing:0.05em}
          .recipient .name{font-size:15px;font-weight:bold;margin-top:4px}
          table{width:100%;border-collapse:collapse;margin-bottom:24px}
          th{background:#2563EB;color:#fff;padding:10px 12px;text-align:left;font-size:12px}
          th.right,td.right{text-align:right}
          td{padding:10px 12px;border-bottom:1px solid #e5e7eb;font-size:13px}
          .totals{width:320px;margin-left:auto;margin-bottom:24px}
          .totals-row{display:flex;justify-content:space-between;padding:6px 0;font-size:13px;border-bottom:1px solid #e5e7eb}
          .totals-row.grand{font-weight:bold;font-size:15px;color:#2563EB;border-bottom:2px solid #2563EB}
          .status-badge{display:inline-block;padding:4px 14px;border-radius:999px;font-size:12px;font-weight:bold;background:${statusColor}22;color:$statusColor}
          .footer{margin-top:48px;font-size:11px;color:#9ca3af;border-top:1px solid #e5e7eb;padding-top:12px}
        </style></head><body>
        <div class="page">
          $mahnBanner
          <div class="header">
            <div>
              <div class="company-name">$companyName</div>
              ${if (contactLine.isNotEmpty()) """<div class="contact-line">$contactLine</div>""" else ""}
            </div>
            <div class="invoice-meta">
              <div class="label">Rechnungsnummer</div><div class="value">${number.escapeHtml()}</div>
              <div class="label" style="margin-top:8px">Datum</div><div class="value">${date.escapeHtml()}</div>
              $dueDateLine
              $paymentLine
            </div>
          </div>
          <div class="recipient">
            <div class="label">Rechnungsempfänger</div>
            $customerBlock
          </div>
          <table><thead>$tableHeader</thead><tbody>$tableRows</tbody></table>
          <div class="totals">
            <div class="totals-row"><span>Nettobetrag</span><span>${"%.2f".format(net)} €</span></div>
            $mwstBlock
          </div>
          $kleinunternehmerHinweis
          <div style="margin-top:16px"><span class="status-badge">${status.replaceFirstChar { it.uppercase() }.escapeHtml()}</span></div>
          <div class="footer">
            Vielen Dank für Ihr Vertrauen. · Bitte überweisen Sie den Rechnungsbetrag innerhalb von 14 Tagen.
            ${if (footerLine.isNotEmpty()) "<br>$footerLine" else ""}
          </div>
        </div></body></html>
        """.trimIndent()
    }

    private fun printInvoice(number: String) {
        val printManager = getSystemService(PRINT_SERVICE) as PrintManager
        val jobName = "Rechnung_$number"
        printManager.print(jobName, webView.createPrintDocumentAdapter(jobName),
            PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }

    private fun exportPdfAndShare(number: String) {
        val safeName = number.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val file = File(cacheDir, "Rechnung_$safeName.pdf")
        val descriptor = try {
            ParcelFileDescriptor.open(
                file,
                ParcelFileDescriptor.MODE_CREATE or
                    ParcelFileDescriptor.MODE_TRUNCATE or
                    ParcelFileDescriptor.MODE_READ_WRITE
            )
        } catch (error: Exception) {
            Toast.makeText(this, "PDF-Datei konnte nicht erstellt werden.", Toast.LENGTH_SHORT).show()
            return
        }

        val printAdapter = webView.createPrintDocumentAdapter("Rechnung_$safeName")
        val printAttributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setResolution(PrintAttributes.Resolution("pdf", "PDF", 300, 300))
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        printAdapter.onLayout(
            null,
            printAttributes,
            CancellationSignal(),
            object : PrintDocumentAdapter.LayoutResultCallback() {
                override fun onLayoutFinished(info: android.print.PrintDocumentInfo, changed: Boolean) {
                    printAdapter.onWrite(
                        arrayOf(PageRange.ALL_PAGES),
                        descriptor,
                        CancellationSignal(),
                        object : PrintDocumentAdapter.WriteResultCallback() {
                            override fun onWriteFinished(pages: Array<PageRange>) {
                                descriptor.close()
                                sharePdfFile(file, number)
                            }

                            override fun onWriteFailed(error: CharSequence?) {
                                descriptor.close()
                                file.delete()
                                Toast.makeText(
                                    this@InvoicePreviewActivity,
                                    "PDF-Export fehlgeschlagen: ${error ?: "Unbekannter Fehler"}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }

                            override fun onWriteCancelled() {
                                descriptor.close()
                                file.delete()
                            }
                        }
                    )
                }

                override fun onLayoutFailed(error: CharSequence?) {
                    descriptor.close()
                    file.delete()
                    Toast.makeText(
                        this@InvoicePreviewActivity,
                        "PDF-Layout fehlgeschlagen: ${error ?: "Unbekannter Fehler"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            Bundle()
        )
    }

    private fun sharePdfFile(file: File, number: String) {
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_SUBJECT, "Rechnung $number")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, "Rechnung als PDF versenden"))
    }
}
