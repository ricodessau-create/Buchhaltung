package com.ricodessau.buchhaltung.ui.transaction

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.Transaction
import com.ricodessau.buchhaltung.data.TransactionRepository
import com.ricodessau.buchhaltung.databinding.FragmentTransactionsBinding
import com.ricodessau.buchhaltung.ui.reports.EuerExporter
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.*

class TransactionsFragment : Fragment() {

    private var _binding: FragmentTransactionsBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: TransactionsViewModel
    private lateinit var adapter: TransactionAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTransactionsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val db   = AppDatabase.get(requireContext())
        val repo = TransactionRepository(db.transactionDao())
        viewModel = TransactionsViewModel(repo)

        binding.inputDate.apply {
            isFocusable = false
            isClickable = true
            setOnClickListener {
                val cal = Calendar.getInstance()
                DatePickerDialog(requireContext(), { _, y, m, d ->
                    setText("%04d-%02d-%02d".format(y, m + 1, d))
                }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
            }
        }

        val typeAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            listOf("Einnahme", "Ausgabe")
        )
        (binding.inputType as AutoCompleteTextView).apply {
            setAdapter(typeAdapter)
            setText("Ausgabe", false)
            setOnClickListener { showDropDown() }
            setOnItemClickListener { _, _, _, _ -> updateCategoryDropdown() }
        }

        updateCategoryDropdown()

        adapter = TransactionAdapter { transaction -> viewModel.delete(transaction) }
        binding.recyclerTransactions.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerTransactions.adapter       = adapter

        binding.btnAddTransaction.setOnClickListener { saveTransaction() }
        binding.btnPrevMonth.setOnClickListener { viewModel.previousMonth() }
        binding.btnNextMonth.setOnClickListener { viewModel.nextMonth() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.displayMonth.collectLatest { binding.textCurrentMonth.text = it }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.transactions.collectLatest { adapter.submitList(it) }
        }
    }

    private fun updateCategoryDropdown() {
        val typeText = (binding.inputType as AutoCompleteTextView).text.toString()
        val cats = if (typeText == "Einnahme") EuerExporter.EINNAHMEN_KATEGORIEN
                   else EuerExporter.AUSGABEN_KATEGORIEN
        val catAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, cats)
        (binding.inputCategory as AutoCompleteTextView).apply {
            setAdapter(catAdapter)
            setText(cats.first(), false)
        }
    }

    private fun saveTransaction() {
        val date            = binding.inputDate.text.toString().trim()
        val typeText        = (binding.inputType as AutoCompleteTextView).text.toString()
        val type            = if (typeText == "Einnahme") "income" else "expense"
        val category        = (binding.inputCategory as AutoCompleteTextView).text.toString().trim()
        val desc            = binding.inputDescription.text.toString().trim()
        val amtText         = binding.inputAmount.text.toString().replace(",", ".").trim()
        val receipt         = binding.inputReceiptNumber.text.toString().trim()
        val isRecurring     = binding.checkboxRecurring.isChecked
        val recurringDay    = date.substringAfterLast("-").toIntOrNull() ?: 1
        val isTaxPrepayment = binding.checkboxTaxPrepayment.isChecked

        if (date.isEmpty() || category.isEmpty() || amtText.isEmpty()) {
            Toast.makeText(requireContext(), "Bitte alle Pflichtfelder ausfüllen", Toast.LENGTH_SHORT).show()
            return
        }
        val amount = amtText.toDoubleOrNull() ?: run {
            Toast.makeText(requireContext(), "Ungültiger Betrag", Toast.LENGTH_SHORT).show()
            return
        }

        viewModel.add(Transaction(
            date            = date,
            type            = type,
            category        = category,
            description     = desc.ifEmpty { null },
            amount          = amount,
            receiptNumber   = receipt,
            isRecurring     = isRecurring,
            recurringDay    = if (isRecurring) recurringDay else 0,
            isTaxPrepayment = isTaxPrepayment
        ))

        binding.inputDate.text?.clear()
        binding.inputDescription.text?.clear()
        binding.inputAmount.text?.clear()
        binding.inputReceiptNumber.text?.clear()
        binding.checkboxRecurring.isChecked = false
        binding.checkboxTaxPrepayment.isChecked = false
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
