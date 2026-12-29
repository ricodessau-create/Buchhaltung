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
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.CompanyPreferences
import com.ricodessau.buchhaltung.data.transaction.Transaction
import com.ricodessau.buchhaltung.databinding.FragmentReportsBinding
import com.ricodessau.buchhaltung.ui.transaction.TransactionAdapter
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

class ReportsFragment : Fragment() {

    private var _binding: FragmentReportsBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: ReportsViewModel
    private lateinit var adapter: TransactionAdapter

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

    private fun exportAndShareEuer(html: String, fileName: String) {
        val webView = WebView(requireContext())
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
        _binding = null
    }
}
