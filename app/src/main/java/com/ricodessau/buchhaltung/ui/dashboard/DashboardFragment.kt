package com.ricodessau.buchhaltung.ui.dashboard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.ricodessau.buchhaltung.automation.IsoDate
import com.ricodessau.buchhaltung.automation.YearEndCheck
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.CompanyPreferences
import com.ricodessau.buchhaltung.databinding.FragmentDashboardBinding
import com.ricodessau.buchhaltung.ui.reports.YearEndDialog
import com.ricodessau.buchhaltung.ui.transaction.TransactionAdapter
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: DashboardViewModel
    private lateinit var adapter: TransactionAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val db = AppDatabase.get(requireContext())
        viewModel = DashboardViewModel(db.transactionDao())

        adapter = TransactionAdapter {}
        binding.recyclerRecent.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerRecent.adapter = adapter

        binding.btnPrevMonth.setOnClickListener { viewModel.previousMonth() }
        binding.btnNextMonth.setOnClickListener { viewModel.nextMonth() }

        showYearEndCard(db)

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.displayMonth.collectLatest { binding.textCurrentMonth.text = it }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.income.collectLatest {
                binding.textIncome.text = "%.2f €".format(it)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.expense.collectLatest {
                binding.textExpense.text = "%.2f €".format(it)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.balance.collectLatest {
                binding.textBalance.text = "%.2f €".format(it)
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.recentTransactions.collectLatest { transactions ->
                adapter.submitList(transactions)
                binding.textEmptyTransactions.visibility =
                    if (transactions.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    /** Von Januar bis Juli, solange das Vorjahr nicht als erledigt markiert ist. */
    private fun showYearEndCard(db: AppDatabase) {
        val year = IsoDate.today().take(4).toInt() - 1
        viewLifecycleOwner.lifecycleScope.launch {
            db.transactionDao().getByYear(year.toString()).collectLatest { entries ->
                val closedYear = CompanyPreferences(requireContext()).closedYear
                val due = YearEndCheck.reminderDue(IsoDate.today(), closedYear, lastReminder = "", hasEntries = entries.isNotEmpty()) != null
                binding.cardYearEnd.visibility = if (due) View.VISIBLE else View.GONE
            }
        }
        binding.textYearEnd.text = "Zeit für den Jahresabschluss $year: EÜR und Steuererklärung vorbereiten."
        binding.btnYearEnd.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                YearEndDialog.show(requireContext(), year) { _binding?.cardYearEnd?.visibility = View.GONE }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
