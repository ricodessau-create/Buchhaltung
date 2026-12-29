package com.ricodessau.buchhaltung.ui.transaction

import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AutoCompleteTextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.ricodessau.buchhaltung.R
import com.ricodessau.buchhaltung.automation.IsoDate
import com.ricodessau.buchhaltung.automation.ReceiptScanner
import com.ricodessau.buchhaltung.automation.ReceiptStore
import com.ricodessau.buchhaltung.automation.RecurringPlanner
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.CompanyPreferences
import com.ricodessau.buchhaltung.data.Transaction
import com.ricodessau.buchhaltung.data.TransactionRepository
import com.ricodessau.buchhaltung.data.recurring.RecurringRepository
import com.ricodessau.buchhaltung.data.recurring.RecurringTemplate
import com.ricodessau.buchhaltung.databinding.FragmentTransactionsBinding
import com.ricodessau.buchhaltung.ui.FixedListAdapter
import com.ricodessau.buchhaltung.ui.reports.TaxCategories
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.*

class TransactionsFragment : Fragment() {

    private var _binding: FragmentTransactionsBinding? = null
    private val binding get() = _binding!!
    private lateinit var viewModel: TransactionsViewModel
    private lateinit var adapter: TransactionAdapter

    /** Foto zur Buchung, die gerade erfasst wird. */
    private var receiptName = ""
    /** Ziel der laufenden Aufnahme; übersteht das Beenden der App durch die Kamera. */
    private var pendingPhoto = ""

    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val name = pendingPhoto
        pendingPhoto = ""
        if (saved) useReceipt(name) else ReceiptStore(requireContext()).delete(name)
    }

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val store = ReceiptStore(requireContext().applicationContext)
            val name = store.newName()
            lifecycleScope.launch {
                if (withContext(Dispatchers.IO) { store.copyFrom(uri, name) }) useReceipt(name)
                else context?.let { Toast.makeText(it, "Das Bild konnte nicht gelesen werden.", Toast.LENGTH_LONG).show() }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        receiptName = savedInstanceState?.getString("receiptName").orEmpty()
        pendingPhoto = savedInstanceState?.getString("pendingPhoto").orEmpty()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("receiptName", receiptName)
        outState.putString("pendingPhoto", pendingPhoto)
    }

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

        (binding.inputType as AutoCompleteTextView).apply {
            setAdapter(FixedListAdapter(requireContext(), listOf("Einnahme", "Ausgabe")))
            setText("Ausgabe", false)
            setOnClickListener { showDropDown() }
            setOnItemClickListener { _, _, _, _ -> updateCategoryDropdown() }
        }
        updateCategoryDropdown()

        adapter = TransactionAdapter { transaction ->
            viewModel.delete(transaction)
            ReceiptStore(requireContext()).delete(transaction.receiptPath)
        }
        binding.recyclerTransactions.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerTransactions.adapter = adapter

        binding.btnAddTransaction.setOnClickListener { saveTransaction() }
        binding.btnBankImport.setOnClickListener { findNavController().navigate(R.id.bankImportFragment) }
        binding.btnScanReceipt.setOnClickListener { chooseReceiptSource() }
        binding.btnManageRecurring.setOnClickListener { showRecurring() }
        if (receiptName.isNotEmpty()) showReceiptStatus("Belegfoto ist angehängt.")
        binding.btnPrevMonth.setOnClickListener { viewModel.previousMonth() }
        binding.btnNextMonth.setOnClickListener { viewModel.nextMonth() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.displayMonth.collectLatest { binding.textCurrentMonth.text = it }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.transactions.collectLatest { adapter.submitList(it) }
        }
    }

    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        // Android hat Typ und Kategorie eben zurückgeholt; die Kategorienliste muss dazu passen.
        updateCategoryDropdown(binding.inputCategory.text.toString())
    }

    private fun updateCategoryDropdown(selected: String = "") {
        val isIncome = (binding.inputType as AutoCompleteTextView).text.toString() == "Einnahme"
        val categories = if (isIncome) TaxCategories.INCOME else TaxCategories.EXPENSE
        (binding.inputCategory as AutoCompleteTextView).apply {
            setAdapter(FixedListAdapter(requireContext(), categories))
            setText(selected.takeIf { it in categories } ?: categories.first(), false)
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
            type == "expense" && category == TaxCategories.INPUT_VAT -> amount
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
                vatAmount = deductibleVat,
                receiptPath = receiptName
            )
        )
        receiptName = ""
        binding.textReceiptStatus.visibility = View.GONE
        if (recurring) {
            addRecurring(
                RecurringTemplate(
                    type = type, category = category, description = description, amount = amount, vatAmount = deductibleVat,
                    isTaxPrepayment = taxPrepayment, dayOfMonth = recurringDay, lastMonth = date.take(7)
                )
            )
        }

        binding.inputDate.text?.clear()
        binding.inputDescription.text?.clear()
        binding.inputAmount.text?.clear()
        binding.inputVatAmount.setText("0")
        binding.inputReceiptNumber.text?.clear()
        binding.checkboxRecurring.isChecked = false
        binding.checkboxTaxPrepayment.isChecked = false
        Toast.makeText(requireContext(), "Buchung gespeichert.", Toast.LENGTH_SHORT).show()
    }

    // ---------- Belegfoto

    private fun chooseReceiptSource() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Beleg hinzufügen")
            .setItems(arrayOf("Foto aufnehmen", "Bild auswählen")) { _, which ->
                if (which == 0) startCamera() else pickPhoto.launch("image/*")
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun startCamera() {
        val store = ReceiptStore(requireContext())
        pendingPhoto = store.newName()
        try {
            takePhoto.launch(store.uri(pendingPhoto))
        } catch (e: ActivityNotFoundException) {
            pendingPhoto = ""
            Toast.makeText(requireContext(), "Auf diesem Gerät wurde keine Kamera-App gefunden.", Toast.LENGTH_LONG).show()
        }
    }

    private fun useReceipt(name: String) {
        val appContext = requireContext().applicationContext
        val store = ReceiptStore(appContext)
        store.delete(receiptName)
        receiptName = name
        lifecycleScope.launch {
            showReceiptStatus("Beleg wird gelesen …")
            val data = ReceiptScanner.scan(appContext, store.uri(name))
            if (_binding == null || receiptName != name) return@launch
            (binding.inputType as AutoCompleteTextView).let {
                if (it.text.toString() != "Ausgabe") {
                    it.setText("Ausgabe", false)
                    updateCategoryDropdown()
                }
            }
            data?.date?.let { binding.inputDate.setText(it) }
            data?.amount?.let { binding.inputAmount.setText(it.toPlainString()) }
            if (!data?.merchant.isNullOrEmpty()) binding.inputDescription.setText(data?.merchant)
            val missing = listOfNotNull("Datum".takeIf { data?.date == null }, "Betrag".takeIf { data?.amount == null })
            showReceiptStatus(
                if (missing.isEmpty()) "Beleg angehängt. Bitte Datum, Betrag und Kategorie prüfen."
                else "Beleg angehängt. Nicht erkannt: ${missing.joinToString(" und ")}. Bitte selbst eintragen."
            )
        }
    }

    private fun showReceiptStatus(text: String) {
        val view = _binding?.textReceiptStatus ?: return
        view.text = text
        view.visibility = View.VISIBLE
    }

    // ---------- Wiederkehrende Buchungen

    private fun addRecurring(template: RecurringTemplate) {
        val missed = RecurringPlanner.dueDates(template, IsoDate.today())
        if (missed.isEmpty()) {
            saveRecurring(template)
            return
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Vergangene Monate nachbuchen?")
            .setMessage("Seit ${template.lastMonth} wären ${missed.size} weitere Buchung(en) fällig gewesen. Wähle „Nein“, wenn du sie schon erfasst hast.")
            .setPositiveButton("Ja, nachbuchen") { _, _ -> saveRecurring(template) }
            .setNegativeButton("Nein") { _, _ -> saveRecurring(template.copy(lastMonth = missed.last().take(7))) }
            .setCancelable(false)
            .show()
    }

    private fun saveRecurring(template: RecurringTemplate) {
        val repository = RecurringRepository(AppDatabase.get(requireContext()))
        lifecycleScope.launch {
            repository.add(template)
            repository.bookDue(IsoDate.today())
        }
    }

    private fun showRecurring() {
        val repository = RecurringRepository(AppDatabase.get(requireContext()))
        viewLifecycleOwner.lifecycleScope.launch {
            val templates = repository.getAll()
            val dialog = MaterialAlertDialogBuilder(requireContext()).setTitle("Wiederkehrende Buchungen").setNegativeButton("Schließen", null)
            if (templates.isEmpty()) {
                dialog.setMessage("Noch keine. Setze beim Erfassen einer Buchung den Haken „Jeden Monat automatisch buchen“.")
            } else {
                val labels = templates.map {
                    "${it.dayOfMonth}. des Monats: ${"%.2f".format(it.amount)} €, ${it.description.ifEmpty { it.category }}"
                }
                dialog.setItems(labels.toTypedArray()) { _, which -> confirmStop(repository, templates[which]) }
            }
            dialog.show()
        }
    }

    private fun confirmStop(repository: RecurringRepository, template: RecurringTemplate) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Nicht mehr automatisch buchen?")
            .setMessage("Vorhandene Buchungen bleiben erhalten.")
            .setPositiveButton("Beenden") { _, _ -> lifecycleScope.launch { repository.stop(template) } }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
