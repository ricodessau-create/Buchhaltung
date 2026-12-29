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
import com.ricodessau.buchhaltung.data.CompanyPreferences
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
        val db = AppDatabase.get(requireContext())
        viewModel = TransactionsViewModel(TransactionRepository(db.transactionDao()))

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
            requireContext(), android.R.layout.simple_dropdown_item_1line, listOf("Einnahme", "Ausgabe")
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
        binding.recyclerTransactions.adapter = adapter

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
        val isIncome = (binding.inputType as AutoCompleteTextView).text.toString() == "Einnahme"
        val categories = if (isIncome) EuerExporter.EINNAHMEN_KATEGORIEN else EuerExporter.AUSGABEN_KATEGORIEN
        val categoryAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, categories)
        (binding.inputCategory as AutoCompleteTextView).apply {
            setAdapter(categoryAdapter)
            setText(categories.first(), false)
        }
        // Kleinunternehmer dürfen keine Vorsteuer abziehen (§ 19 UStG).
        val canDeductVat = !isIncome && CompanyPreferences(requireContext()).showMwst
        binding.inputVatAmount.isEnabled = canDeductVat
        if (!canDeductVat) binding.inputVatAmount.setText("0")
        binding.checkboxTaxPrepayment.isEnabled = !isIncome
        if (isIncome) {
            binding.checkboxTaxPrepayment.isChecked = false
        }
    }

    private fun saveTransaction() {
        val date = binding.inputDate.text.toString().trim()
        val typeText = (binding.inputType as AutoCompleteTextView).text.toString()
        val type = if (typeText == "Einnahme") "income" else "expense"
        val category = (binding.inputCategory as AutoCompleteTextView).text.toString().trim()
        val description = binding.inputDescription.text.toString().trim()
        val amountText = binding.inputAmount.text.toString().replace(",", ".").trim()
        val vatText = binding.inputVatAmount.text.toString().replace(",", ".").trim().ifEmpty { "0" }
        val receipt = binding.inputReceiptNumber.text.toString().trim()
        val recurring = binding.checkboxRecurring.isChecked
        val recurringDay = date.substringAfterLast("-").toIntOrNull() ?: 1
        val taxPrepayment = binding.checkboxTaxPrepayment.isChecked

        if (date.isEmpty() || category.isEmpty() || amountText.isEmpty()) {
            Toast.makeText(requireContext(), "Bitte Datum, Kategorie und Betrag ausfüllen.", Toast.LENGTH_SHORT).show()
            return
        }

        val amount = amountText.toDoubleOrNull()
        val vatAmount = vatText.toDoubleOrNull()
        if (amount == null || !amount.isFinite() || amount <= 0.0) {
            Toast.makeText(requireContext(), "Bitte einen gültigen Betrag größer 0 eingeben.", Toast.LENGTH_SHORT).show()
            return
        }
        if (vatAmount == null || !vatAmount.isFinite() || vatAmount < 0.0 || vatAmount > amount) {
            Toast.makeText(requireContext(), "Die Vorsteuer muss zwischen 0 € und dem Gesamtbetrag liegen.", Toast.LENGTH_SHORT).show()
            return
        }
        if (type == "income" && vatAmount > 0.0) {
            Toast.makeText(requireContext(), "Vorsteuer kann nur bei Ausgaben erfasst werden.", Toast.LENGTH_SHORT).show()
            return
        }

        // In dieser Kategorie ist der ganze Betrag Vorsteuer.
        val deductibleVat = when {
            !CompanyPreferences(requireContext()).showMwst -> 0.0
            type == "expense" && category == "Vorsteuer (gezahlt)" -> amount
            else -> vatAmount
        }

        viewModel.add(
            Transaction(
                date = date,
                type = type,
                category = category,
                description = description.ifEmpty { null },
                amount = amount,
                receiptNumber = receipt,
                isRecurring = recurring,
                recurringDay = if (recurring) recurringDay else 0,
                isTaxPrepayment = taxPrepayment,
                vatAmount = deductibleVat
            )
        )

        binding.inputDate.text?.clear()
        binding.inputDescription.text?.clear()
        binding.inputAmount.text?.clear()
        binding.inputVatAmount.setText("0")
        binding.inputReceiptNumber.text?.clear()
        binding.checkboxRecurring.isChecked = false
        binding.checkboxTaxPrepayment.isChecked = false
        Toast.makeText(requireContext(), "Buchung gespeichert.", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
