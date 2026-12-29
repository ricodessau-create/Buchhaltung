package com.ricodessau.buchhaltung.ui.vat

import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.ricodessau.buchhaltung.R
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.CompanyPreferences
import com.ricodessau.buchhaltung.ui.escapeHtml
import com.ricodessau.buchhaltung.databinding.FragmentVatBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class VatFragment : Fragment() {

    private var _binding: FragmentVatBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: VatViewModel

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVatBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val db = AppDatabase.get(requireContext())
        viewModel = VatViewModel(db.invoiceDao(), db.transactionDao())

        binding.btnPrevMonth.setOnClickListener { viewModel.previousMonth() }
        binding.btnNextMonth.setOnClickListener { viewModel.nextMonth() }

        binding.btnExportVat.setOnClickListener {
            val summary = viewModel.summary.value
            val company = CompanyPreferences(requireContext())
            val html = buildVatHtml(summary, company)
            printHtml(html, "USt-VA_${viewModel.yearMonth.value}")
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.summary.collectLatest { s ->
                binding.textVatPeriod.text = s.displayPeriod

                binding.textUstVereinnahmt.text  = "%.2f €".format(s.ustVereinnnahmt)
                binding.textVorsteuer.text        = "%.2f €".format(s.vorsteuern)
                binding.textZahllast.text         = "%.2f €".format(s.zahllast)

                val zahllastColor = if (s.zahllast >= 0) {
                    requireContext().getColor(R.color.expense_red)
                } else {
                    requireContext().getColor(R.color.income_green)
                }
                binding.textZahllast.setTextColor(zahllastColor)

                val rechnungStr = if (s.invoices.isEmpty()) {
                    "Keine bezahlten Rechnungen in diesem Monat."
                } else {
                    s.invoices.joinToString("\n") { inv ->
                        val ust = inv.grossAmount - inv.netAmount
                        "• ${inv.number} – ${inv.customer}: USt ${"%.2f".format(ust)} €"
                    }
                }
                binding.textInvoiceDetails.text = rechnungStr

                val vorsteuerStr = if (s.vorsteuerBuchungen.isEmpty()) {
                    "Keine Vorsteuer-Buchungen in diesem Monat."
                } else {
                    s.vorsteuerBuchungen.joinToString("\n") { t ->
                        "• ${t.date} – ${t.description ?: "Vorsteuer"}: ${"%.2f".format(t.vatAmount)} €"
                    }
                }
                binding.textVorsteuerDetails.text = vorsteuerStr

                binding.textHinweis.visibility = if (s.zahllast > 0) View.VISIBLE else View.GONE
            }
        }
    }

    private fun buildVatHtml(summary: VatSummary, company: CompanyPreferences): String {
        val companyName = company.name.ifEmpty { "Mein Unternehmen" }.escapeHtml()
        val taxId = company.taxId.escapeHtml()
        val heute = SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN).format(Date())
        val zahllastLabel = if (summary.zahllast >= 0) "Zahllast (an Finanzamt)" else "Erstattung (vom Finanzamt)"
        val zahllastColor = if (summary.zahllast >= 0) "#DC2626" else "#16A34A"

        val invoiceRows = if (summary.invoices.isEmpty()) {
            "<tr><td colspan=\"3\" style=\"color:#9ca3af;\">Keine bezahlten Rechnungen</td></tr>"
        } else {
            summary.invoices.joinToString("\n") { inv ->
                val ust = inv.grossAmount - inv.netAmount
                "<tr><td>${inv.number.escapeHtml()}</td><td>${inv.customer.escapeHtml()}</td><td class=\"right\">${"%.2f".format(ust)} €</td></tr>"
            }
        }

        val vorsteuerRows = if (summary.vorsteuerBuchungen.isEmpty()) {
            "<tr><td colspan=\"3\" style=\"color:#9ca3af;\">Keine Vorsteuer-Buchungen</td></tr>"
        } else {
            summary.vorsteuerBuchungen.joinToString("\n") { t ->
                "<tr><td>${t.date.escapeHtml()}</td><td>${(t.description ?: "Vorsteuer").escapeHtml()}</td><td class=\"right\">${"%.2f".format(t.vatAmount)} €</td></tr>"
            }
        }

        return """
        <!DOCTYPE html>
        <html>
        <head>
          <meta charset="UTF-8">
          <style>
            body { margin:0;padding:0;background:#e0e0e0;font-family:'Helvetica Neue',Arial,sans-serif;font-size:13px;color:#1a1a1a; }
            .page { width:794px;min-height:1123px;background:#fff;margin:24px auto;padding:60px 64px;box-sizing:border-box; }
            .header { display:flex;justify-content:space-between;margin-bottom:32px;border-bottom:2px solid #4C5BD4;padding-bottom:16px; }
            .company-name { font-size:20px;font-weight:bold;color:#4C5BD4; }
            h2 { font-size:15px;color:#4C5BD4;margin:24px 0 8px 0; }
            table { width:100%;border-collapse:collapse;margin-bottom:20px; }
            th { background:#4C5BD4;color:#fff;padding:8px 12px;text-align:left;font-size:12px; }
            th.right,td.right { text-align:right; }
            td { padding:8px 12px;border-bottom:1px solid #e5e7eb; }
            .summary-box { background:#f9fafb;border:1px solid #e5e7eb;border-radius:8px;padding:20px;margin-top:24px; }
            .row { display:flex;justify-content:space-between;padding:8px 0;border-bottom:1px solid #e5e7eb;font-size:14px; }
            .row.final { font-size:18px;font-weight:bold;color:$zahllastColor;border:none;margin-top:8px; }
            .disclaimer { font-size:10px;color:#9ca3af;margin-top:32px;font-style:italic; }
          </style>
        </head>
        <body>
          <div class="page">
            <div class="header">
              <div>
                <div class="company-name">$companyName</div>
                <div style="font-size:12px;color:#6b7280;margin-top:4px;">Umsatzsteuer-Voranmeldung</div>
                ${if (taxId.isNotEmpty()) """<div style="font-size:11px;color:#6b7280;">St-Nr.: $taxId</div>""" else ""}
              </div>
              <div style="text-align:right;font-size:12px;color:#6b7280;">
                <div style="font-size:14px;font-weight:bold;">${summary.displayPeriod.escapeHtml()}</div>
                <div>Erstellt: $heute</div>
              </div>
            </div>

            <h2>Vereinnahmte Umsatzsteuer (aus bezahlten Rechnungen)</h2>
            <table>
              <thead><tr><th>Rech.-Nr.</th><th>Kunde</th><th class="right">USt-Betrag</th></tr></thead>
              <tbody>$invoiceRows</tbody>
            </table>

            <h2>Abzugsfähige Vorsteuer (aus Buchungen)</h2>
            <table>
              <thead><tr><th>Datum</th><th>Beschreibung</th><th class="right">Betrag</th></tr></thead>
              <tbody>$vorsteuerRows</tbody>
            </table>

            <div class="summary-box">
              <div class="row"><span>Umsatzsteuer (vereinnahmt)</span><span style="color:#DC2626">${"%.2f".format(summary.ustVereinnnahmt)} €</span></div>
              <div class="row"><span>Vorsteuer (abziehbar)</span><span style="color:#16A34A">− ${"%.2f".format(summary.vorsteuern)} €</span></div>
              <div class="row final"><span>$zahllastLabel</span><span>${"%.2f".format(Math.abs(summary.zahllast))} €</span></div>
            </div>

            <div class="disclaimer">
              Diese Übersicht wurde mit Novus Ledger erstellt und dient als Vorbereitung der Umsatzsteuer-Voranmeldung.
              Bitte prüfen Sie alle Angaben und übertragen Sie die Werte in Ihr ELSTER-Formular oder reichen Sie diese mit Ihrem Steuerberater ein.
            </div>
          </div>
        </body>
        </html>
        """.trimIndent()
    }

    private fun printHtml(html: String, jobName: String) {
        val webView = WebView(requireContext())
        webView.settings.apply {
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val pm = requireActivity().getSystemService(android.content.Context.PRINT_SERVICE) as PrintManager
                pm.print(
                    jobName,
                    webView.createPrintDocumentAdapter(jobName),
                    PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build()
                )
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
