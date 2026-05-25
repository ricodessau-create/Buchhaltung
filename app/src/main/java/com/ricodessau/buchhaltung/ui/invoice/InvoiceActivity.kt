package com.ricodessau.buchhaltung.ui.invoice

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.room.Room
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.invoice.Invoice
import com.ricodessau.buchhaltung.data.invoice.InvoiceRepository
import com.ricodessau.buchhaltung.databinding.ActivityInvoiceBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class InvoiceActivity : AppCompatActivity() {

    private lateinit var binding: ActivityInvoiceBinding
    private lateinit var repository: InvoiceRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityInvoiceBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val db = Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "buchhaltung.db"
        ).build()

        repository = InvoiceRepository(db.invoiceDao())

        binding.btnSaveInvoice.setOnClickListener {
            saveInvoice()
        }

        loadInvoices()
    }

    private fun saveInvoice() {
        val number = binding.inputNumber.text.toString().trim()
        val date = binding.inputDate.text.toString().trim()
        val customer = binding.inputCustomer.text.toString().trim()
        val netText = binding.inputNet.text.toString().trim()
        val taxText = binding.inputTax.text.toString().trim()
        val status = binding.inputStatus.text.toString().trim()

        if (number.isEmpty() || date.isEmpty() || customer.isEmpty() ||
            netText.isEmpty() || taxText.isEmpty() || status.isEmpty()
        ) {
            Toast.makeText(this, "Bitte alle Felder ausfüllen", Toast.LENGTH_SHORT).show()
            return
        }

        val net = netText.toDoubleOrNull()
        val tax = taxText.toDoubleOrNull()

        if (net == null || tax == null) {
            Toast.makeText(this, "Netto und MwSt müssen Zahlen sein", Toast.LENGTH_SHORT).show()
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

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                repository.addInvoice(invoice)
            }
            clearInputs()
            loadInvoices()
            Toast.makeText(this@InvoiceActivity, "Rechnung gespeichert", Toast.LENGTH_SHORT).show()
        }
    }

    private fun clearInputs() {
        binding.inputNumber.text?.clear()
        binding.inputDate.text?.clear()
        binding.inputCustomer.text?.clear()
        binding.inputNet.text?.clear()
        binding.inputTax.setText("19")
        binding.inputStatus.text?.clear()
    }

    private fun loadInvoices() {
        lifecycleScope.launch {
            val invoices = withContext(Dispatchers.IO) {
                repository.getInvoices()
            }

            val items = invoices.map {
                "${it.date} | ${it.number} | ${it.customer} | %.2f €".format(it.grossAmount)
            }

            val adapter = ArrayAdapter(
                this@InvoiceActivity,
                android.R.layout.simple_list_item_1,
                items
            )
            binding.listInvoices.adapter = adapter

            // Optional: langes Drücken zum Löschen
            binding.listInvoices.setOnItemLongClickListener { _, _, position, _ ->
                val invoice = invoices[position]
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        repository.deleteInvoice(invoice)
                    }
                    loadInvoices()
                    Toast.makeText(
                        this@InvoiceActivity,
                        "Rechnung gelöscht",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                true
            }
        }
    }
}
