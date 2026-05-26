package com.ricodessau.buchhaltung.ui.invoice

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
        binding.inputStatus.setText(invoice.status)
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
        val status   = binding.inputStatus.text.toString().trim()

        if (number.isEmpty() || date.isEmpty() || customer.isEmpty() ||
            netText.isEmpty() || taxText.isEmpty() || status.isEmpty()
        ) {
            Toast.makeText(requireContext(), "Bitte alle Felder ausfüllen", Toast.LENGTH_SHORT).show()
            return
        }

        val net = netText.toDoubleOrNull()
        val tax = taxText.toDoubleOrNull()
        if (net == null || tax == null) {
            Toast.makeText(requireContext(), "Netto/MwSt müssen Zahlen sein", Toast.LENGTH_SHORT).show()
            return
        }

        val gross   = net * (1 + tax / 100.0)
        val editing = editingInvoice

        if (editing != null) {
            // Vorhandene Rechnung aktualisieren (ID beibehalten)
            viewModel.update(
                editing.copy(
                    number      = number,
                    date        = date,
                    customer    = customer,
                    netAmount   = net,
                    taxRate     = tax,
                    grossAmount = gross,
                    status      = status
                )
            )
            Toast.makeText(requireContext(), "Rechnung aktualisiert", Toast.LENGTH_SHORT).show()
            cancelEditing()
        } else {
            // Neue Rechnung anlegen
            viewModel.add(
                Invoice(
                    number      = number,
                    date        = date,
                    customer    = customer,
                    netAmount   = net,
                    taxRate     = tax,
                    grossAmount = gross,
                    status      = status
                )
            )
            clearForm()
        }
    }

    // ─────────────────────────────────────────────────────────────────────
    // Formular leeren
    // ─────────────────────────────────────────────────────────────────────

    private fun clearForm() {
        binding.inputNumber.text?.clear()
        binding.inputDate.text?.clear()
        binding.inputCustomer.text?.clear()
        binding.inputNet.text?.clear()
        binding.inputTax.setText("19")
        binding.inputStatus.text?.clear()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
