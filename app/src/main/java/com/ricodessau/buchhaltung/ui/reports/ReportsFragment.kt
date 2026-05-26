package com.ricodessau.buchhaltung.ui.reports

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.databinding.FragmentReportsBinding
import com.ricodessau.buchhaltung.ui.transaction.TransactionAdapter
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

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

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
