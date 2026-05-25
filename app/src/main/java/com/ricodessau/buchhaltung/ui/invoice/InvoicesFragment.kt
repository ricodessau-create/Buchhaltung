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

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInvoicesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val db = AppDatabase.get(requireContext())
        val repo = InvoiceRepository(db.invoiceDao())
        viewModel = InvoicesViewModel(repo)

        adapter = InvoiceAdapter { invoice ->
            viewModel.delete(invoice)
            Toast.makeText(requireContext(), "Rechnung gelöscht", Toast.LENGTH_SHORT).show()
        }

        binding.recyclerInvoices.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerInvoices.adapter = adapter

        binding.btnAddInvoice.setOnClickListener {
            addInvoice()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.invoices.collectLatest {
                adapter.submitList(it)
            }
        }
    }

    private fun addInvoice() {
        val number = binding.inputNumber.text.toString().trim()
        val date = binding.inputDate.text.toString().trim()
        val customer = binding.inputCustomer.text.toString().trim()
        val netText = binding.inputNet.text.toString().trim()
        val taxText = binding.inputTax.text.toString().trim()
        val status = binding.inputStatus.text.toString().trim()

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

        val gross = net * (1 + tax / 100.0)

        val invoice = Invoice(
            number = number,
            date = date,
            customer = customer,
            netAmount = net,
            taxRate = tax,
            grossAmount = gross,
            status = status
        )

        viewModel.add(invoice)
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
