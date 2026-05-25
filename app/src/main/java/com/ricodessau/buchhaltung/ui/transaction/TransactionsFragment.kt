package com.ricodessau.buchhaltung.ui.transaction

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.Transaction
import com.ricodessau.buchhaltung.data.TransactionRepository
import com.ricodessau.buchhaltung.databinding.FragmentTransactionsBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class TransactionsFragment : Fragment() {

    private var _binding: FragmentTransactionsBinding? = null
    private val binding get() = _binding!!

    private lateinit var viewModel: TransactionsViewModel
    private lateinit var adapter: TransactionAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTransactionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val db = AppDatabase.get(requireContext())
        val repo = TransactionRepository(db.transactionDao())
        viewModel = TransactionsViewModel(repo)

        adapter = TransactionAdapter { trx ->
            viewModel.delete(trx)
            Toast.makeText(requireContext(), "Buchung gelöscht", Toast.LENGTH_SHORT).show()
        }

        binding.recyclerTransactions.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerTransactions.adapter = adapter

        binding.btnAddTransaction.setOnClickListener {
            addTransaction()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.transactions.collectLatest {
                adapter.submitList(it)
            }
        }
    }

    private fun addTransaction() {
        val date = binding.inputDate.text.toString().trim()
        val type = binding.inputType.text.toString().trim().lowercase()
        val category = binding.inputCategory.text.toString().trim()
        val description = binding.inputDescription.text.toString().trim()
        val amountText = binding.inputAmount.text.toString().trim()

        if (date.isEmpty() || type.isEmpty() || category.isEmpty() || amountText.isEmpty()) {
            Toast.makeText(requireContext(), "Bitte Pflichtfelder ausfüllen", Toast.LENGTH_SHORT).show()
            return
        }

        if (type != "income" && type != "expense") {
            Toast.makeText(requireContext(), "Typ muss income oder expense sein", Toast.LENGTH_SHORT).show()
            return
        }

        val amount = amountText.toDoubleOrNull()
        if (amount == null) {
            Toast.makeText(requireContext(), "Betrag muss Zahl sein", Toast.LENGTH_SHORT).show()
            return
        }

        val trx = Transaction(
            date = date,
            type = type,
            category = category,
            description = if (description.isEmpty()) null else description,
            amount = amount
        )

        viewModel.add(trx)
        binding.inputDate.text?.clear()
        binding.inputType.text?.clear()
        binding.inputCategory.text?.clear()
        binding.inputDescription.text?.clear()
        binding.inputAmount.text?.clear()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
