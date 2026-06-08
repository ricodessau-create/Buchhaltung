package com.ricodessau.buchhaltung.ui.transaction

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.ricodessau.buchhaltung.R
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.Transaction
import com.ricodessau.buchhaltung.data.TransactionRepository
import com.ricodessau.buchhaltung.databinding.FragmentTransactionsBinding
import com.ricodessau.buchhaltung.ui.reports.EuerExporter
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class TransactionsFragment : Fragment() {

    private var _binding: FragmentTransactionsBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: TransactionsViewModel
    private lateinit var adapter: TransactionAdapter

    private var currentType = "expense"

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTransactionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val db = AppDatabase.get(requireContext())
        val repo = TransactionRepository(db.transactionDao())
        viewModel = TransactionsViewModel(repo)

        setupCategoryDropdown("expense")

        binding.chipGroupType.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                currentType = if (checkedIds[0] == R.id.chipIncome) "income" else "expense"
                setupCategoryDropdown(currentType)
            }
        }

        adapter = TransactionAdapter { trx ->
            AlertDialog.Builder(requireContext())
                .setTitle("Buchung löschen?")
                .setMessage("${trx.category} (${trx.date}) wirklich löschen?")
                .setPositiveButton("Löschen") { _, _ ->
                    viewModel.delete(trx)
                    Toast.makeText(requireContext(), "Buchung gelöscht", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Abbrechen", null)
                .show()
        }

        binding.recyclerTransactions.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerTransactions.adapter = adapter

        binding.btnAddTransaction.setOnClickListener { addTransaction() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.transactions.collectLatest { adapter.submitList(it) }
        }
    }

    private fun setupCategoryDropdown(type: String) {
        val kategorien = if (type == "income") {
            EuerExporter.EINNAHMEN_KATEGORIEN
        } else {
            EuerExporter.AUSGABEN_KATEGORIEN
        }
        val catAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            kategorien
        )
        (binding.inputCategory as AutoCompleteTextView).apply {
            setAdapter(catAdapter)
            text?.clear()
            setOnClickListener { showDropDown() }
        }
    }

    private fun addTransaction() {
        val date = binding.inputDate.text.toString().trim()
        val category = (binding.inputCategory as AutoCompleteTextView).text.toString().trim()
        val description = binding.inputDescription.text.toString().trim()
        val amountText = binding.inputAmount.text.toString().trim()

        val type = when (binding.chipGroupType.checkedChipId) {
            R.id.chipIncome -> "income"
            R.id.chipExpense -> "expense"
            else -> {
                Toast.makeText(requireContext(), "Bitte Typ wählen", Toast.LENGTH_SHORT).show()
                return
            }
        }

        if (date.isEmpty() || category.isEmpty() || amountText.isEmpty()) {
            Toast.makeText(requireContext(), "Bitte Pflichtfelder ausfüllen", Toast.LENGTH_SHORT).show()
            return
        }

        val amount = amountText.replace(",", ".").toDoubleOrNull() ?: run {
            Toast.makeText(requireContext(), "Betrag muss eine Zahl sein", Toast.LENGTH_SHORT).show()
            return
        }

        viewModel.add(Transaction(
            date = date,
            type = type,
            category = category,
            description = if (description.isEmpty()) null else description,
            amount = amount
        ))

        binding.inputDate.text?.clear()
        (binding.inputCategory as AutoCompleteTextView).text?.clear()
        binding.inputDescription.text?.clear()
        binding.inputAmount.text?.clear()
        binding.chipGroupType.check(R.id.chipExpense)
        currentType = "expense"
        setupCategoryDropdown("expense")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
