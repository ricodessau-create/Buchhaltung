package com.ricodessau.buchhaltung.ui.invoice

import android.content.Intent
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.view.View
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.ricodessau.buchhaltung.R
import com.ricodessau.buchhaltung.ui.escapeHtml
import com.ricodessau.buchhaltung.ui.padForSystemBars
import com.ricodessau.buchhaltung.data.CompanyPreferences
import com.ricodessau.buchhaltung.data.invoice.InvoiceBooking
import org.json.JSONArray
import java.io.File
import java.math.BigDecimal
import kotlin.math.abs

class InvoicePreviewActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_invoice_preview)
        findViewById<View>(R.id.rootPreview).padForSystemBars()

        val number          = intent.getStringExtra("invoice_number")           ?: ""
        val date            = intent.getStringExtra("invoice_date")             ?: ""
        val deliveryDate    = intent.getStringExtra("invoice_delivery_date")    ?: ""
        val showVat         = intent.getBooleanExtra("invoice_show_vat", true)
        val dueDate         = intent.getStringExtra("invoice_due_date")         ?: ""
        val paymentDate     = intent.getStringExtra("invoice_payment_date")     ?: ""
        val customer        = intent.getStringExtra("invoice_customer")         ?: ""
        val customerAddress = intent.getStringExtra("invoice_customer_address") ?: ""
        val customerPostalCode = intent.getStringExtra("invoice_customer_postal_code") ?: ""
        val customerCity = intent.getStringExtra("invoice_customer_city") ?: ""
        val customerCountry = intent.getStringExtra("invoice_customer_country") ?: "DE"
        val buyerReference = intent.getStringExtra("invoice_buyer_reference") ?: ""
        val customerEmail   = intent.getStringExtra("invoice_customer_email")   ?: ""
        val net             = intent.getDoubleExtra("invoice_net",   0.0)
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
            number, date, deliveryDate, dueDate, paymentDate,
            customer, customerAddress, customerPostalCode, customerCity, customerCountry,
            customerEmail, net, gross, status, itemsJson, reminderLevel, showVat, company
        )
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)

        findViewById<MaterialButton>(R.id.btnPrint).setOnClickListener { printInvoice(number) }
        findViewById<MaterialButton>(R.id.btnEmail).setOnClickListener { exportPdfAndShare(number) }
        findViewById<MaterialButton>(R.id.btnEInvoice).setOnClickListener {
            exportXRechnungAndShare(
                number, date, deliveryDate, dueDate, customer, customerAddress, customerPostalCode,
                customerCity, customerCountry, customerEmail, buyerReference,
                net, gross, itemsJson, showVat, company
            )
        }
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
        number: String, date: String, deliveryDate: String, dueDate: String, paymentDate: String,
        customer: String, customerAddress: String, customerPostalCode: String,
        customerCity: String, customerCountry: String, customerEmail: String,
        net: Double, gross: Double, status: String,
        itemsJson: String, reminderLevel: Int, showVat: Boolean,
        company: CompanyPreferences
    ): String {
        val statusColor = when (status.lowercase()) {
            "bezahlt", "paid"        -> "#16A34A"
            "storniert", "cancelled" -> "#DC2626"
            else                     -> "#4C5BD4"
        }
        val companyName = company.name.ifEmpty { "Mein Unternehmen" }.escapeHtml()
        val sellerPostalCity = listOf(company.postalCode, company.city)
            .filter { it.isNotBlank() }.joinToString(" ")
        val contactLine = listOf(company.street, sellerPostalCity, company.phone, company.email)
            .filter { it.isNotEmpty() }.joinToString(" · ").escapeHtml()
        val footerParts = mutableListOf<String>()
        if (company.iban.isNotEmpty()) {
            footerParts += if (company.bank.isNotEmpty())
                "IBAN: ${company.iban} (${company.bank})" else "IBAN: ${company.iban}"
        }
        if (company.taxId.isNotEmpty()) footerParts +=
            (if (XRechnungUblGenerator.isGermanVatId(company.taxId)) "USt-IdNr.: " else "St-Nr.: ") + company.taxId
        val footerLine = footerParts.joinToString("  ·  ").escapeHtml()

        val items = deserializeItems(itemsJson)
        val taxHeader   = if (showVat) "<th class=\"right\">MwSt.</th>" else ""
        val tableHeader = "<tr><th>Beschreibung</th><th class=\"right\">Menge</th><th class=\"right\">Einzelpreis</th>$taxHeader<th class=\"right\">Netto</th></tr>"

        val tableRows = if (items.isNotEmpty()) {
            items.joinToString("\n") { item ->
                val lineNet  = item.qty * item.unitPrice
                val taxCell  = if (showVat) "<td class=\"right\">${rateLabel(BigDecimal.valueOf(item.taxRate))}</td>" else ""
                "<tr><td>${(item.description.ifEmpty { "–" }).escapeHtml()}</td>" +
                "<td class=\"right\">${"%.2f".format(item.qty)}</td>" +
                "<td class=\"right\">${"%.2f".format(item.unitPrice)} €</td>" +
                "$taxCell<td class=\"right\">${"%.2f".format(lineNet)} €</td></tr>"
            }
        } else {
            "<tr><td colspan=\"${if (showVat) 4 else 3}\">Leistung gemäß Vereinbarung</td><td class=\"right\">${"%.2f".format(net)} €</td></tr>"
        }

        val totals = InvoiceTotals.calculate(items, showVat)
        // Ältere Rechnungen ohne Einzelpositionen: nur die gespeicherte Steuersumme zeigen.
        val matchesStored = items.isNotEmpty() && abs(totals.gross.toDouble() - gross) <= 0.02
        val taxRows = if (matchesStored) {
            totals.taxLines.joinToString("\n") { line ->
                "<div class=\"totals-row\"><span>MwSt. ${rateLabel(line.rate)} auf ${"%.2f".format(line.net)} €</span>" +
                "<span>${"%.2f".format(line.tax)} €</span></div>"
            }
        } else {
            "<div class=\"totals-row\"><span>MwSt.</span><span>${"%.2f".format(gross - net)} €</span></div>"
        }
        val mwstBlock = if (showVat) """
            <div class="totals-row"><span>Nettobetrag</span><span>${"%.2f".format(net)} €</span></div>
            $taxRows
            <div class="totals-row grand"><span>Gesamtbetrag (brutto)</span><span>${"%.2f".format(gross)} €</span></div>
        """.trimIndent() else """
            <div class="totals-row grand"><span>Gesamtbetrag</span><span>${"%.2f".format(net)} €</span></div>
        """.trimIndent()

        val kleinunternehmerHinweis = if (!showVat) """
            <div style="margin-top:16px;font-size:11px;color:#6b7280;border:1px solid #e5e7eb;border-radius:6px;padding:10px;">
              Steuerfreier Umsatz nach § 19 UStG (Kleinunternehmerregelung).
            </div>
        """.trimIndent() else ""

        val mahnBanner = when (reminderLevel) {
            1 -> """<div style="background:#fef3c7;border:1px solid #f59e0b;border-radius:6px;padding:10px;margin-bottom:16px;font-weight:bold;color:#92400e;">📬 ERSTE MAHNUNG</div>"""
            2 -> """<div style="background:#fee2e2;border:1px solid #ef4444;border-radius:6px;padding:10px;margin-bottom:16px;font-weight:bold;color:#991b1b;">📬 ZWEITE MAHNUNG</div>"""
            else -> ""
        }

        val paymentText = when {
            InvoiceBooking.isPaid(status) -> "Der Rechnungsbetrag wurde bereits bezahlt."
            status.lowercase() in listOf("storniert", "cancelled") -> "Diese Rechnung wurde storniert."
            dueDate.isNotEmpty() -> "Bitte überweisen Sie den Rechnungsbetrag bis zum ${dueDate.escapeHtml()}."
            else -> "Bitte überweisen Sie den Rechnungsbetrag innerhalb von 14 Tagen."
        }
        val deliveryLine  = if (deliveryDate.isNotEmpty()) """<div class="label" style="margin-top:8px">Liefer-/Leistungsdatum</div><div class="value">${deliveryDate.escapeHtml()}</div>""" else ""
        val dueDateLine   = if (dueDate.isNotEmpty()) """<div class="label" style="margin-top:8px">Fällig am</div><div class="value">${dueDate.escapeHtml()}</div>""" else ""
        val paymentLine   = if (paymentDate.isNotEmpty()) """<div class="label" style="margin-top:8px;color:#16A34A">Bezahlt am</div><div class="value" style="color:#16A34A">${paymentDate.escapeHtml()}</div>""" else ""
        val customerBlock = buildString {
            append("""<div class="name">${customer.escapeHtml()}</div>""")
            if (customerAddress.isNotEmpty()) append("""<div style="font-size:12px;color:#6b7280;margin-top:2px;">${customerAddress.escapeHtml()}</div>""")
            val buyerPostalCity = listOf(customerPostalCode, customerCity)
                .filter { it.isNotBlank() }.joinToString(" ")
            if (buyerPostalCity.isNotEmpty()) append("""<div style="font-size:12px;color:#6b7280;">${buyerPostalCity.escapeHtml()}</div>""")
            if (customerCountry.isNotBlank() && customerCountry != "DE") {
                append("""<div style="font-size:12px;color:#6b7280;">${customerCountry.escapeHtml()}</div>""")
            }
            if (customerEmail.isNotEmpty()) append("""<div style="font-size:12px;color:#6b7280;">${customerEmail.escapeHtml()}</div>""")
        }

        return """
        <!DOCTYPE html><html><head><meta charset="UTF-8">
        <meta name="viewport" content="width=device-width, initial-scale=1.0">
        <style>
          body{margin:0;padding:0;background:#e0e0e0;font-family:'Helvetica Neue',Arial,sans-serif;font-size:13px;color:#1a1a1a}
          .page{width:794px;min-height:1123px;background:#fff;margin:24px auto;padding:60px 64px;box-sizing:border-box}
          .header{display:flex;justify-content:space-between;margin-bottom:40px}
          .company-name{font-size:22px;font-weight:bold;color:#4C5BD4}
          .contact-line{font-size:11px;color:#6b7280;margin-top:4px}
          .invoice-meta{text-align:right}
          .invoice-meta .label{font-size:11px;color:#6b7280}
          .invoice-meta .value{font-size:13px;font-weight:bold}
          .recipient{margin-bottom:32px}
          .recipient .label{font-size:11px;color:#6b7280;text-transform:uppercase;letter-spacing:0.05em}
          .recipient .name{font-size:15px;font-weight:bold;margin-top:4px}
          table{width:100%;border-collapse:collapse;margin-bottom:24px}
          th{background:#4C5BD4;color:#fff;padding:10px 12px;text-align:left;font-size:12px}
          th.right,td.right{text-align:right}
          td{padding:10px 12px;border-bottom:1px solid #e5e7eb;font-size:13px}
          .totals{width:320px;margin-left:auto;margin-bottom:24px}
          .totals-row{display:flex;justify-content:space-between;padding:6px 0;font-size:13px;border-bottom:1px solid #e5e7eb}
          .totals-row.grand{font-weight:bold;font-size:15px;color:#4C5BD4;border-bottom:2px solid #4C5BD4}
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
              $deliveryLine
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
            $mwstBlock
          </div>
          $kleinunternehmerHinweis
          <div style="margin-top:16px"><span class="status-badge">${status.replaceFirstChar { it.uppercase() }.escapeHtml()}</span></div>
          <div class="footer">
            Vielen Dank für Ihr Vertrauen. · $paymentText
            ${if (footerLine.isNotEmpty()) "<br>$footerLine" else ""}
          </div>
        </div></body></html>
        """.trimIndent()
    }

    private fun rateLabel(rate: BigDecimal): String =
        rate.stripTrailingZeros().toPlainString().replace('.', ',') + " %"

    private fun exportXRechnungAndShare(
        number: String,
        date: String,
        deliveryDate: String,
        dueDate: String,
        customer: String,
        customerStreet: String,
        customerPostalCode: String,
        customerCity: String,
        customerCountry: String,
        customerEmail: String,
        buyerReference: String,
        net: Double,
        gross: Double,
        itemsJson: String,
        showVat: Boolean,
        company: CompanyPreferences
    ) {
        try {
            val oldSellerCity = company.city.trim()
            val oldSellerAddress = Regex("^([0-9]{4,10})\\s+(.+)$").matchEntire(oldSellerCity)
            val sellerPostalCode = company.postalCode.ifBlank {
                oldSellerAddress?.groupValues?.get(1).orEmpty()
            }
            val sellerCity = if (company.postalCode.isBlank() && oldSellerAddress != null) {
                oldSellerAddress.groupValues[2]
            } else oldSellerCity

            val document = XRechnungDocument(
                invoiceNumber = number,
                issueDate = date,
                deliveryDate = deliveryDate,
                dueDate = dueDate,
                buyerReference = buyerReference,
                seller = XRechnungParty(
                    name = company.name,
                    street = company.street,
                    postalCode = sellerPostalCode,
                    city = sellerCity,
                    countryCode = company.countryCode,
                    email = company.email,
                    taxNumberOrVatId = company.taxId,
                    contactName = company.contactPerson.ifBlank { company.name },
                    phone = company.phone
                ),
                buyer = XRechnungParty(
                    name = customer,
                    street = customerStreet,
                    postalCode = customerPostalCode,
                    city = customerCity,
                    countryCode = customerCountry,
                    email = customerEmail
                ),
                lines = deserializeItems(itemsJson).map { item ->
                    XRechnungLine(
                        description = item.description,
                        quantity = BigDecimal.valueOf(item.qty),
                        unitPrice = BigDecimal.valueOf(item.unitPrice),
                        taxRate = BigDecimal.valueOf(item.taxRate)
                    )
                },
                showVat = showVat,
                iban = company.iban,
                netAmount = BigDecimal.valueOf(net),
                grossAmount = BigDecimal.valueOf(gross)
            )

            val errors = XRechnungUblGenerator.validate(document)
            if (errors.isNotEmpty()) {
                MaterialAlertDialogBuilder(this)
                    .setTitle("Für die E-Rechnung fehlt noch etwas")
                    .setMessage(errors.joinToString("\n") { "• $it" })
                    .setPositiveButton("OK", null)
                    .show()
                return
            }

            val xml = XRechnungUblGenerator.generate(document)
            val safeName = number.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val file = File(cacheDir, "XRechnung_$safeName.xml")
            file.writeText(xml, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "application/xml"
                putExtra(Intent.EXTRA_SUBJECT, "E-Rechnung $number (XRechnung)")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, "XRechnung versenden"))
        } catch (error: Exception) {
            Toast.makeText(
                this,
                "E-Rechnung konnte nicht erstellt werden: ${error.message ?: "Unbekannter Fehler"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun printInvoice(number: String) {
        val printManager = getSystemService(PRINT_SERVICE) as PrintManager
        val jobName = "Rechnung_$number"
        printManager.print(jobName, webView.createPrintDocumentAdapter(jobName),
            PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }

    private fun exportPdfAndShare(number: String) {
        webView.post {
            val viewWidth = webView.width
            val contentHeight = (webView.contentHeight * webView.scale).toInt()
            if (viewWidth <= 0 || contentHeight <= 0) {
                Toast.makeText(this, "Rechnung wird noch geladen. Bitte erneut versuchen.", Toast.LENGTH_SHORT).show()
                return@post
            }

            val safeName = number.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val file = File(cacheDir, "Rechnung_$safeName.pdf")
            val originalLayoutParams = webView.layoutParams
            val originalHeight = originalLayoutParams.height
            val pdfDocument = PdfDocument()

            try {
                webView.layoutParams = originalLayoutParams.apply { height = contentHeight }
                webView.measure(
                    View.MeasureSpec.makeMeasureSpec(viewWidth, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(contentHeight, View.MeasureSpec.EXACTLY)
                )
                webView.layout(0, 0, viewWidth, contentHeight)

                val pageWidth = 595
                val pageHeight = 842
                val scale = pageWidth.toFloat() / viewWidth.toFloat()
                val sourcePageHeight = (pageHeight / scale).toInt().coerceAtLeast(1)
                val pageCount = kotlin.math.ceil(contentHeight.toDouble() / sourcePageHeight).toInt().coerceAtLeast(1)

                for (pageIndex in 0 until pageCount) {
                    val page = pdfDocument.startPage(
                        PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                    )
                    page.canvas.save()
                    page.canvas.scale(scale, scale)
                    page.canvas.translate(0f, -pageIndex * sourcePageHeight.toFloat())
                    webView.draw(page.canvas)
                    page.canvas.restore()
                    pdfDocument.finishPage(page)
                }

                file.outputStream().use { output -> pdfDocument.writeTo(output) }
                sharePdfFile(file, number)
            } catch (error: Exception) {
                file.delete()
                Toast.makeText(
                    this,
                    "PDF-Export fehlgeschlagen: ${error.message ?: "Unbekannter Fehler"}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                pdfDocument.close()
                originalLayoutParams.height = originalHeight
                webView.layoutParams = originalLayoutParams
                webView.requestLayout()
            }
        }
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
