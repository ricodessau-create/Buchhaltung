package com.ricodessau.buchhaltung.ui.reports

import android.content.Intent
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.ricodessau.buchhaltung.automation.ReceiptStore
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.CompanyPreferences
import com.ricodessau.buchhaltung.data.transaction.Transaction
import com.ricodessau.buchhaltung.databinding.FragmentReportsBinding
import com.ricodessau.buchhaltung.ui.transaction.TransactionAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Calendar

class ReportsFragment : Fragment() {

    private var _binding: FragmentReportsBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: ReportsViewModel
    private lateinit var adapter: TransactionAdapter

    /** Hält die Seite bis zum Druck fest; sonst kann sie vorher aufgeräumt werden. */
    private var printWebView: WebView? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentReportsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val db = AppDatabase.get(requireContext())
        viewModel = ReportsViewModel(db.transactionDao())

        adapter = TransactionAdapter {}
        binding.recyclerReportTransactions.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerReportTransactions.adapter = adapter

        binding.btnPrevMonth.setOnClickListener { viewModel.previousMonth() }
        binding.btnNextMonth.setOnClickListener { viewModel.nextMonth() }

        binding.btnExportEuer.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                val transactions = viewModel.loadMonth()
                val month = viewModel.displayMonth.first()
                val company = CompanyPreferences(requireContext())
                val html = EuerExporter.generateMonthHtml(transactions, month, company)
                exportAndShareEuer(html, "EUER_Monat_${viewModel.yearMonth.first()}")
            }
        }

        binding.btnExportEuerYear.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                val transactions = viewModel.loadYear()
                val year = viewModel.currentYear
                val company = CompanyPreferences(requireContext())
                val html = EuerExporter.generateYearHtml(transactions, year, company)
                exportAndShareEuer(html, "EUER_Jahr_$year")
            }
        }

        binding.btnTaxDocuments.setOnClickListener { chooseTaxDocument() }

        viewLifecycleOwner.lifecycleScope.launch {
            db.invoiceDao().countPaidWithoutBooking().collectLatest { count ->
                binding.textUnbookedInvoices.visibility = if (count > 0) View.VISIBLE else View.GONE
                binding.textUnbookedInvoices.text =
                    "$count bezahlte Rechnung(en) aus einer älteren Version sind nicht automatisch gebucht. " +
                    "Falls sie hier fehlen: Rechnung lange drücken und „Als Einnahme buchen“ wählen."
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.displayMonth.collectLatest { binding.textPeriod.text = it }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.income.collectLatest {
                binding.textReportIncome.text = "%.2f €".format(it)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.expense.collectLatest {
                binding.textReportExpense.text = "%.2f €".format(it)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.balance.collectLatest {
                binding.textReportBalance.text = "%.2f €".format(it)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.transactions.collectLatest { adapter.submitList(it) }
        }
    }

    private fun chooseTaxDocument() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Jahresabschluss")
            .setItems(arrayOf("Prüfen, was noch fehlt", "Anlage EÜR drucken", "Steuererklärung drucken", "Belegfotos als ZIP teilen")) { _, which ->
                chooseTaxYear { year ->
                    when (which) {
                        0 -> viewLifecycleOwner.lifecycleScope.launch { YearEndDialog.show(requireContext(), year) }
                        1 -> printTaxDocument(year, taxReturn = false)
                        2 -> printTaxDocument(year, taxReturn = true)
                        else -> shareReceipts(year)
                    }
                }
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun chooseTaxYear(action: (Int) -> Unit) {
        val thisYear = Calendar.getInstance().get(Calendar.YEAR)
        val years = (thisYear downTo thisYear - 3).map { it.toString() }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Für welches Jahr?")
            .setItems(years) { _, which -> action(years[which].toInt()) }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun shareReceipts(year: Int) {
        viewLifecycleOwner.lifecycleScope.launch {
            val transactions = viewModel.loadYear(year.toString())
            val store = ReceiptStore(requireContext().applicationContext)
            val zip = withContext(Dispatchers.IO) {
                try { store.zip(transactions, "Belege_$year.zip") } catch (e: IOException) { null }
            }
            if (zip == null) {
                Toast.makeText(requireContext(), "Für $year gibt es keine Belegfotos zum Teilen.", Toast.LENGTH_LONG).show()
                return@launch
            }
            val uri = FileProvider.getUriForFile(requireContext(), "${requireContext().packageName}.fileprovider", zip)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Belege $year teilen"))
        }
    }

    private fun printTaxDocument(year: Int, taxReturn: Boolean) {
        viewLifecycleOwner.lifecycleScope.launch {
            val transactions = viewModel.loadYear(year.toString())
            if (transactions.isEmpty()) {
                Toast.makeText(requireContext(), "Für $year gibt es keine Buchungen.", Toast.LENGTH_LONG).show()
                return@launch
            }
            val company = CompanyPreferences(requireContext())
            val taxpayer = Taxpayer(
                companyName = company.name,
                ownerName = company.contactPerson,
                address = listOf(company.street, "${company.postalCode} ${company.city}".trim())
                    .filter { it.isNotBlank() }.joinToString(", "),
                taxNumber = company.taxId,
                businessType = company.businessType,
                freelancer = company.isFreelancer
            )
            val unbooked = AppDatabase.get(requireContext()).invoiceDao().countPaidWithoutBooking().first()
            val form = EuerForm.create(year, transactions, smallBusiness = !company.showMwst)
            if (taxReturn) {
                exportAndShareEuer(TaxDocuments.taxReturn(form, taxpayer, unbooked), "Steuererklaerung_$year")
            } else {
                exportAndShareEuer(TaxDocuments.euer(form, taxpayer, transactions, unbooked), "Anlage_EUER_$year")
            }
        }
    }

    private fun exportAndShareEuer(html: String, fileName: String) {
        val webView = WebView(requireContext())
        printWebView = webView
        webView.settings.apply {
            builtInZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = requireActivity().getSystemService(android.content.Context.PRINT_SERVICE) as PrintManager
                val jobName = fileName
                val printAdapter = webView.createPrintDocumentAdapter(jobName)
                printManager.print(
                    jobName,
                    printAdapter,
                    PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .build()
                )
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        printWebView = null
        _binding = null
    }
}
