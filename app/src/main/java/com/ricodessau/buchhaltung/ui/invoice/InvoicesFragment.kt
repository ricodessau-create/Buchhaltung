package com.ricodessau.buchhaltung.ui.invoice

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
import com.ricodessau.buchhaltung.data.Invoice
import com.ricodessau.buchhaltung.data.InvoiceRepository
import com.ricodessau.buchhaltung.databinding.FragmentInvoicesBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class InvoicesFragment : Fragment() {

    private var _binding: FragmentInvoicesBinding? = null
    private val binding get() = _binding!!

    private lateinit var viewModel: InvoicesViewModel
    private lateinit var adapter: InvoiceAdapter

    private val statusOptionen = listOf("Offen", "Bezahlt", "Storniert")

    /** Wird gesetzt, wenn der Nutzer eine Rechnung bearbeitet. */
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
        val repo = InvoiceRepository(db.invoiceDao())
        viewModel = InvoicesViewModel(repo)

        // Status-Dropdown befüllen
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

        adapter = InvoiceAdapter(
            onEdit   = { invoice -> startEditing(invoice) },
            onDelete = { invoice -> viewModel.delete(invoice) }
        )

        binding.recyclerInvoices.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerInvoices.adapter       = adapter

        binding.btnAddInvoice.setOnClickListener  { saveInvoice() }
        binding.btnCancelEdit.setOnClickListener  { cancelEditing() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.invoices.collectLatest { adapter.submitList(it) }
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Edit-Modus starten
    // ─────────────────────────────────────────────────────────────────────

    private fun startEditing(invoice: Invoice) {
        editingInvoice = invoice
        binding.inputNumber.setText(invoice.number)
        binding.inputDate.setText(invoice.date)
        binding.inputCustomer.setText(invoice.customer)
        binding.inputNet.setText("%.2f".format(invoice.netAmount))
        binding.inputTax.setText("%.0f".format(invoice.taxRate))

        // Dropdown auf gespeicherten Status setzen (case-insensitive)
        val gespeicherterStatus = statusOptionen.firstOrNull {
            it.equals(invoice.status, ignoreCase = true)
        } ?: statusOptionen[0]
        (binding.inputStatus as AutoCompleteTextView).setText(gespeicherterStatus, false)

        binding.btnAddInvoice.text       = "Aktualisieren"
        binding.btnCancelEdit.visibility = View.VISIBLE
    }

    // ─────────────────────────────────────────────────────────────────────
    // Edit-Modus abbrechen
    // ─────────────────────────────────────────────────────────────────────

    private fun cancelEditing() {
        editingInvoice = null
        clearForm()
        binding.btnAddInvoice.text       = "Rechnung hinzufügen"
        binding.btnCancelEdit.visibility = View.GONE
    }

    // ─────────────────────────────────────────────────────────────────────
    // Speichern (neu anlegen ODER aktualisieren)
    // ─────────────────────────────────────────────────────────────────────

    private fun saveInvoice() {
        val number   = binding.inputNumber.text.toString().trim()
        val date     = binding.inputDate.text.toString().trim()
        val customer = binding.inputCustomer.text.toString().trim()
        val netText  = binding.inputNet.text.toString().trim()
        val taxText  = binding.inputTax.text.toString().trim()
        val status   = (binding.inputStatus as AutoCompleteTextView).text.toString().trim()

        if (number.isEmpty() || date.isEmpty() || customer.isEmpty() ||
            netText.isEmpty() || taxText.isEmpty()
        ) {
            Toast.makeText(requireContext(), "Bitte alle Pflichtfelder ausfüllen", Toast.LENGTH_SHORT).show()
            return
        }

        val net = netText.replace(",", ".").toDoubleOrNull()
        val tax = taxText.replace(",", ".").toDoubleOrNull()

        if (net == null || tax == null) {
            Toast.makeText(requireContext(), "Ungültige Zahlenwerte", Toast.LENGTH_SHORT).show()
            return
        }

        val gross = net * (1 + tax / 100.0)

        if (editingInvoice != null) {
            viewModel.update(
                editingInvoice!!.copy(
                    number      = number,
                    date        = date,
                    customer    = customer,
                    netAmount   = net,
                    taxRate     = tax,
                    grossAmount = gross,
                    status      = status.lowercase()
                )
            )
            cancelEditing()
        } else {
            viewModel.add(
                Invoice(
                    number      = number,
                    date        = date,
                    customer    = customer,
                    netAmount   = net,
                    taxRate     = tax,
                    grossAmount = gross,
                    status      = status.lowercase()
                )
            )
            clearForm()
        }
    }

    private fun clearForm() {
        binding.inputNumber.text?.clear()
        binding.inputDate.text?.clear()
        binding.inputCustomer.text?.clear()
        binding.inputNet.text?.clear()
        binding.inputTax.setText("19")
        (binding.inputStatus as AutoCompleteTextView).setText(statusOptionen[0], false)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
