package com.ricodessau.buchhaltung.ui.dashboard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.databinding.FragmentDashboardBinding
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

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
