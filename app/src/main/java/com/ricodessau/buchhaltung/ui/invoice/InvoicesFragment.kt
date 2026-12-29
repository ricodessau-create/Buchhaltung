package com.ricodessau.buchhaltung.ui.invoice

import android.app.DatePickerDialog
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.ricodessau.buchhaltung.R
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.CompanyPreferences
import com.ricodessau.buchhaltung.data.Customer
import com.ricodessau.buchhaltung.data.CustomerRepository
import com.ricodessau.buchhaltung.data.Invoice
import com.ricodessau.buchhaltung.data.InvoiceRepository
import com.ricodessau.buchhaltung.databinding.FragmentInvoicesBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.*

class InvoicesFragment : Fragment() {

    private var _binding: FragmentInvoicesBinding? = null
    private val binding get() = _binding!!

    private lateinit var viewModel: InvoicesViewModel
    private lateinit var adapter: InvoiceAdapter
    private lateinit var prefs: CompanyPreferences
    private lateinit var customerRepository: CustomerRepository

    /** Vorschlagseintrag, der seinen Kunden mitführt; die Position ändert sich beim Filtern. */
    private class CustomerSuggestion(val customer: Customer) {
        override fun toString(): String = customer.name
    }

    private val statusOptionen = listOf("Offen", "Bezahlt", "Storniert")
    private var editingInvoice: Invoice? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInvoicesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val db   = AppDatabase.get(requireContext())
        val repo = InvoiceRepository(db)
        viewModel = InvoicesViewModel(repo)
        prefs = CompanyPreferences(requireContext())
        customerRepository = CustomerRepository(db.customerDao())

        applyMwstVisibility()

        val statusAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            statusOptionen
        )
        (binding.inputStatus as AutoCompleteTextView).apply {
            setAdapter(statusAdapter)
            setText(statusOptionen[0], false)
            setOnClickListener { showDropDown() }
        }

        binding.inputDate.apply {
            isFocusable = false
            isClickable = true
            setOnClickListener {
                showDatePicker { date ->
                    setText(date)
                    if (binding.inputDeliveryDate.text.isNullOrBlank()) binding.inputDeliveryDate.setText(date)
                }
            }
        }

        binding.inputDeliveryDate.apply {
            isFocusable = false
            isClickable = true
            setOnClickListener { showDatePicker { setText(it) } }
        }

        binding.inputDueDate.apply {
            isFocusable = false
            isClickable = true
            setOnClickListener { showDatePicker { setText(it) } }
        }

        binding.inputPaymentDate.apply {
            isFocusable = false
            isClickable = true
            setOnClickListener { showDatePicker { setText(it) } }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            customerRepository.customers.collectLatest { customers ->
                val custAdapter = ArrayAdapter(
                    requireContext(),
                    android.R.layout.simple_dropdown_item_1line,
                    customers.map(::CustomerSuggestion)
                )
                (binding.inputCustomer as AutoCompleteTextView).setAdapter(custAdapter)
            }
        }

        (binding.inputCustomer as AutoCompleteTextView).setOnItemClickListener { parent, _, position, _ ->
            val selected = (parent.getItemAtPosition(position) as? CustomerSuggestion)?.customer
                ?: return@setOnItemClickListener
            binding.inputCustomerAddress.setText(selected.address)
            val oldCity = selected.city.trim()
            val cityMatch = Regex("^([0-9]{4,10})\\s+(.+)$").matchEntire(oldCity)
            binding.inputCustomerPostalCode.setText(cityMatch?.groupValues?.get(1).orEmpty())
            binding.inputCustomerCity.setText(cityMatch?.groupValues?.get(2) ?: oldCity)
            binding.inputCustomerEmail.setText(selected.email)
        }

        adapter = InvoiceAdapter(
            onEdit           = { invoice -> startEditing(invoice) },
            onDelete         = { invoice -> viewModel.delete(invoice) },
            onMarkPaid       = { invoice, paymentDate ->
                viewModel.update(invoice.copy(
                    status = "bezahlt",
                    paymentDate = paymentDate,
                    reminderLevel = 0
                ))
            },
            onBookPaid       = { invoice ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val message = if (viewModel.bookPaid(invoice)) "Einnahme gebucht."
                                  else "Diese Rechnung ist bereits gebucht."
                    Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                }
            },
            onUpdateReminder = { invoice, level -> viewModel.updateReminderLevel(invoice, level) }
        )

        binding.recyclerInvoices.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerInvoices.adapter       = adapter

        binding.btnAddItem.setOnClickListener    { addItemRow() }
        binding.btnAddInvoice.setOnClickListener { saveInvoice() }
        binding.btnCancelEdit.setOnClickListener { cancelEditing() }

        autoFillInvoiceNumber()
        addItemRow()

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.invoices.collectLatest { adapter.submitList(it) }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.GERMAN).format(Date())
            db.invoiceDao().getOverdue(today).collectLatest { overdue ->
                if (overdue.isNotEmpty()) {
                    binding.textOverdueBanner.visibility = View.VISIBLE
                    binding.textOverdueBanner.text = "⚠️ ${overdue.size} überfällige Rechnung(en)"
                } else {
                    binding.textOverdueBanner.visibility = View.GONE
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyMwstVisibility()
    }

    private fun showDatePicker(onDateSelected: (String) -> Unit) {
        val cal = Calendar.getInstance()
        DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                onDateSelected("%04d-%02d-%02d".format(year, month + 1, day))
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    /** Bestehende Rechnungen behalten ihren Steuermodus, auch wenn die Einstellung wechselt. */
    private fun currentShowVat(): Boolean = editingInvoice?.showVat ?: prefs.showMwst

    private fun applyMwstVisibility() {
        val show = currentShowVat()
        binding.layoutTax.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) binding.inputTax.setText("0")
    }

    private fun autoFillInvoiceNumber() {
        if (editingInvoice != null) return
        val year = SimpleDateFormat("yyyy", Locale.GERMAN).format(Date())
        val next = prefs.lastInvoiceNumber + 1
        binding.inputNumber.setText("$year-${next.toString().padStart(3, '0')}")
    }

    private fun addItemRow(
        description: String = "",
        unitPrice: String = "",
        quantity: String = "1",
        taxRate: String = "19"
    ) {
        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 4.dpToPx() }
        }

        val descEdit = EditText(requireContext()).apply {
            hint = "Beschreibung"
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f)
            setText(description)
        }

        val qtyEdit = EditText(requireContext()).apply {
            hint = "Menge"
            maxLines = 1
            gravity = Gravity.END
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            layoutParams = LinearLayout.LayoutParams(60.dpToPx(), LinearLayout.LayoutParams.WRAP_CONTENT)
            setText(quantity)
            addTextChangedListener { updateNetSummary() }
        }

        val priceEdit = EditText(requireContext()).apply {
            hint = "€/Stk"
            maxLines = 1
            gravity = Gravity.END
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            layoutParams = LinearLayout.LayoutParams(80.dpToPx(), LinearLayout.LayoutParams.WRAP_CONTENT)
            setText(unitPrice)
            addTextChangedListener { updateNetSummary() }
        }

        val taxEdit = EditText(requireContext()).apply {
            hint = "%"
            maxLines = 1
            gravity = Gravity.END
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            layoutParams = LinearLayout.LayoutParams(50.dpToPx(), LinearLayout.LayoutParams.WRAP_CONTENT)
            setText(taxRate)
            visibility = if (currentShowVat()) View.VISIBLE else View.GONE
            addTextChangedListener { updateNetSummary() }
        }

        val deleteBtn = ImageButton(requireContext()).apply {
            setImageResource(R.drawable.ic_delete)
            contentDescription = "Position löschen"
            setBackgroundColor(Color.TRANSPARENT)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                binding.containerItems.removeView(row)
                updateNetSummary()
            }
        }

        row.addView(descEdit)
        row.addView(qtyEdit)
        row.addView(priceEdit)
        row.addView(taxEdit)
        row.addView(deleteBtn)
        binding.containerItems.addView(row)
        updateNetSummary()
    }

    private fun collectItems(): List<InvoiceLineItem> {
        val result = mutableListOf<InvoiceLineItem>()
        for (i in 0 until binding.containerItems.childCount) {
            val row   = binding.containerItems.getChildAt(i) as? LinearLayout ?: continue
            val desc  = (row.getChildAt(0) as? EditText)?.text?.toString()?.trim() ?: ""
            val qty   = (row.getChildAt(1) as? EditText)?.text?.toString()?.replace(",", ".")?.toDoubleOrNull() ?: 1.0
            val price = (row.getChildAt(2) as? EditText)?.text?.toString()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0
            val tax   = (row.getChildAt(3) as? EditText)?.text?.toString()?.replace(",", ".")?.toDoubleOrNull() ?: 19.0
            result += InvoiceLineItem(desc, qty, price, tax)
        }
        return result
    }

    private fun updateNetSummary() {
        val showVat = currentShowVat()
        val totals  = InvoiceTotals.calculate(collectItems(), showVat)
        binding.textNetTotal.text = if (showVat)
            "Netto: ${"%.2f".format(totals.net)} € | Brutto: ${"%.2f".format(totals.gross)} €"
        else
            "Gesamt: ${"%.2f".format(totals.net)} €"
    }

    private fun serializeItems(items: List<InvoiceLineItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("d", item.description)
                put("q", item.qty)
                put("p", item.unitPrice)
                put("t", item.taxRate)
            })
        }
        return arr.toString()
    }

    private fun deserializeItems(json: String): List<InvoiceLineItem> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                if (obj.has("p")) {
                    InvoiceLineItem(
                        description = obj.getString("d"),
                        qty         = obj.optDouble("q", 1.0),
                        unitPrice   = obj.getDouble("p"),
                        taxRate     = obj.optDouble("t", 19.0)
                    )
                } else {
                    InvoiceLineItem(
                        description = obj.getString("d"),
                        qty         = 1.0,
                        unitPrice   = obj.getDouble("a"),
                        taxRate     = 19.0
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun startEditing(invoice: Invoice) {
        editingInvoice = invoice
        applyMwstVisibility()
        binding.inputNumber.setText(invoice.number)
        binding.inputDate.setText(invoice.date)
        binding.inputDeliveryDate.setText(invoice.deliveryDate)
        binding.inputDueDate.setText(invoice.dueDate)
        binding.inputPaymentDate.setText(invoice.paymentDate)
        binding.inputCustomer.setText(invoice.customer)
        binding.inputCustomerAddress.setText(invoice.customerAddress)
        binding.inputCustomerPostalCode.setText(invoice.customerPostalCode)
        binding.inputCustomerCity.setText(invoice.customerCity)
        binding.inputCustomerCountry.setText(invoice.customerCountry)
        binding.inputBuyerReference.setText(invoice.buyerReference)
        binding.inputCustomerEmail.setText(invoice.customerEmail)
        binding.inputTax.setText("%.0f".format(invoice.taxRate))

        val savedStatus = statusOptionen.firstOrNull {
            it.equals(invoice.status, ignoreCase = true)
        } ?: statusOptionen[0]
        (binding.inputStatus as AutoCompleteTextView).setText(savedStatus, false)

        binding.containerItems.removeAllViews()
        val items = deserializeItems(invoice.items)
        if (items.isEmpty()) addItemRow()
        else items.forEach { item ->
            addItemRow(
                item.description,
                plainNumber(item.unitPrice),
                plainNumber(item.qty),
                plainNumber(item.taxRate)
            )
        }

        binding.btnAddInvoice.text       = "Aktualisieren"
        binding.btnCancelEdit.visibility = View.VISIBLE
    }

    /** Ohne Rundung, damit Bearbeiten weder Mengen noch Preise oder Steuersätze verändert. */
    private fun plainNumber(value: Double): String =
        BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

    private fun cancelEditing() {
        editingInvoice = null
        applyMwstVisibility()
        clearForm()
        binding.btnAddInvoice.text       = "Rechnung hinzufügen"
        binding.btnCancelEdit.visibility = View.GONE
    }

    private fun saveInvoice() {
        val number          = binding.inputNumber.text.toString().trim()
        val date            = binding.inputDate.text.toString().trim()
        val dueDate         = binding.inputDueDate.text.toString().trim()
        val paymentDate     = binding.inputPaymentDate.text.toString().trim()
        val customer        = binding.inputCustomer.text.toString().trim()
        val customerAddress = binding.inputCustomerAddress.text.toString().trim()
        val customerPostalCode = binding.inputCustomerPostalCode.text.toString().trim()
        val customerCity = binding.inputCustomerCity.text.toString().trim()
        val customerCountry = binding.inputCustomerCountry.text.toString().trim().uppercase()
        val buyerReference = binding.inputBuyerReference.text.toString().trim()
        val customerEmail   = binding.inputCustomerEmail.text.toString().trim()
        val status          = (binding.inputStatus as AutoCompleteTextView).text.toString().trim()
        val deliveryDate    = binding.inputDeliveryDate.text.toString().trim()
        val items           = collectItems().filterNot { it.description.isEmpty() && it.unitPrice == 0.0 }
        val showVat         = currentShowVat()

        if (number.isEmpty() || date.isEmpty() || customer.isEmpty()) {
            Toast.makeText(requireContext(), "Bitte alle Pflichtfelder ausfüllen", Toast.LENGTH_SHORT).show()
            return
        }
        if (items.isEmpty()) {
            Toast.makeText(requireContext(), "Bitte mindestens eine Position hinzufügen", Toast.LENGTH_SHORT).show()
            return
        }

        if (deliveryDate.isEmpty()) {
            Toast.makeText(requireContext(), "Bitte das Liefer-/Leistungsdatum angeben.", Toast.LENGTH_SHORT).show()
            return
        }
        if (status.equals("Bezahlt", ignoreCase = true) && paymentDate.isBlank()) {
            Toast.makeText(requireContext(), "Bitte das Zahlungsdatum für bezahlte Rechnungen angeben.", Toast.LENGTH_SHORT).show()
            return
        }
        if (items.any { !it.qty.isFinite() || it.qty <= 0.0 || !it.unitPrice.isFinite() || it.unitPrice < 0.0 || !it.taxRate.isFinite() || it.taxRate < 0.0 || it.taxRate > 100.0 }) {
            Toast.makeText(requireContext(), "Bitte Menge, Preis und Steuersatz jeder Position prüfen.", Toast.LENGTH_SHORT).show()
            return
        }

        val totals = InvoiceTotals.calculate(items, showVat)
        val net    = totals.net.toDouble()
        val gross  = totals.gross.toDouble()
        if (gross <= 0.0) {
            Toast.makeText(requireContext(), "Der Rechnungsbetrag muss größer 0 sein.", Toast.LENGTH_SHORT).show()
            return
        }

        val existing = editingInvoice
        val base = existing ?: Invoice(
            number = number, date = date, customer = customer,
            netAmount = net, taxRate = 0.0, grossAmount = gross, status = status.lowercase()
        )
        val invoice = base.copy(
            number             = number,
            date               = date,
            deliveryDate       = deliveryDate,
            dueDate            = dueDate,
            paymentDate        = paymentDate,
            customer           = customer,
            customerAddress    = customerAddress,
            customerPostalCode = customerPostalCode,
            customerCity       = customerCity,
            customerCountry    = customerCountry,
            buyerReference     = buyerReference,
            customerEmail      = customerEmail,
            netAmount          = net,
            taxRate            = if (showVat) (gross - net) / net * 100.0 else 0.0,
            grossAmount        = gross,
            status             = status.lowercase(),
            items              = serializeItems(items),
            showVat            = showVat
        )

        binding.btnAddInvoice.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val numberChanged = existing?.number != number
                if (numberChanged && viewModel.isNumberTaken(number, invoice.id)) {
                    Toast.makeText(requireContext(), "Die Rechnungsnummer $number ist schon vergeben.", Toast.LENGTH_LONG).show()
                    return@launch
                }
                viewModel.save(invoice)
                if (existing == null) {
                    prefs.lastInvoiceNumber = maxOf(
                        prefs.lastInvoiceNumber,
                        number.substringAfterLast("-").toIntOrNull() ?: 0
                    )
                    clearForm()
                } else {
                    cancelEditing()
                }
                rememberCustomer(invoice)
            } finally {
                _binding?.btnAddInvoice?.isEnabled = true
            }
        }
    }

    private suspend fun rememberCustomer(invoice: Invoice) {
        val known = customerRepository.customers.first()
            .any { it.name.equals(invoice.customer, ignoreCase = true) }
        if (known) return
        customerRepository.add(Customer(
            name    = invoice.customer,
            address = invoice.customerAddress,
            city    = listOf(invoice.customerPostalCode, invoice.customerCity)
                .filter { it.isNotBlank() }.joinToString(" "),
            email   = invoice.customerEmail
        ))
    }

    private fun clearForm() {
        binding.inputDate.text?.clear()
        binding.inputDeliveryDate.text?.clear()
        binding.inputDueDate.text?.clear()
        binding.inputPaymentDate.text?.clear()
        binding.inputCustomer.text?.clear()
        binding.inputCustomerAddress.text?.clear()
        binding.inputCustomerPostalCode.text?.clear()
        binding.inputCustomerCity.text?.clear()
        binding.inputCustomerCountry.setText("DE")
        binding.inputBuyerReference.text?.clear()
        binding.inputCustomerEmail.text?.clear()
        binding.inputTax.setText("19")
        (binding.inputStatus as AutoCompleteTextView).setText(statusOptionen[0], false)
        binding.containerItems.removeAllViews()
        addItemRow()
        autoFillInvoiceNumber()
    }

    private fun Int.dpToPx(): Int =
        (this * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        super.onDestroyView()
        editingInvoice = null
        _binding = null
    }
}
