package com.ricodessau.buchhaltung.ui.transaction

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.room.Room
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.transaction.Transaction
import com.ricodessau.buchhaltung.data.transaction.TransactionRepository
import com.ricodessau.buchhaltung.databinding.ActivityTransactionBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TransactionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTransactionBinding
    private lateinit var repository: TransactionRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTransactionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val db = Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "buchhaltung.db"
        ).build()

        repository = TransactionRepository(db.transactionDao())

        binding.btnSaveTransaction.setOnClickListener {
            saveTransaction()
        }

        loadTransactions()
    }

    private fun saveTransaction() {
        val date = binding.inputDate.text.toString().trim()
        val type = binding.inputType.text.toString().trim().lowercase()
        val category = binding.inputCategory.text.toString().trim()
        val description = binding.inputDescription.text.toString().trim()
        val amountText = binding.inputAmount.text.toString().trim()

        if (date.isEmpty() || type.isEmpty() || category.isEmpty() || amountText.isEmpty()) {
            Toast.makeText(this, "Bitte Pflichtfelder ausfüllen", Toast.LENGTH_SHORT).show()
            return
        }

        if (type != "income" && type != "expense") {
            Toast.makeText(this, "Typ muss income oder expense sein", Toast.LENGTH_SHORT).show()
            return
        }

        val amount = amountText.toDoubleOrNull()
        if (amount == null) {
            Toast.makeText(this, "Betrag muss eine Zahl sein", Toast.LENGTH_SHORT).show()
            return
        }

        val trx = Transaction(
            date = date,
            type = type,
            category = category,
            description = if (description.isEmpty()) null else description,
            amount = amount
        )

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                repository.addTransaction(trx)
            }
            clearInputs()
            loadTransactions()
            Toast.makeText(this@TransactionActivity, "Buchung gespeichert", Toast.LENGTH_SHORT).show()
        }
    }

    private fun clearInputs() {
        binding.inputDate.text?.clear()
        binding.inputType.text?.clear()
        binding.inputCategory.text?.clear()
        binding.inputDescription.text?.clear()
        binding.inputAmount.text?.clear()
    }

    private fun loadTransactions() {
        lifecycleScope.launch {
            val transactions = withContext(Dispatchers.IO) {
                repository.getTransactions()
            }

            val items = transactions.map {
                val typeLabel = if (it.type == "income") "Einnahme" else "Ausgabe"
                "${it.date} | $typeLabel | ${it.category} | %.2f €".format(it.amount)
            }

            val adapter = ArrayAdapter(
                this@TransactionActivity,
                android.R.layout.simple_list_item_1,
                items
            )
            binding.listTransactions.adapter = adapter

            // Optional: langes Drücken zum Löschen
            binding.listTransactions.setOnItemLongClickListener { _, _, position, _ ->
                val trx = transactions[position]
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        repository.deleteTransaction(trx)
                    }
                    loadTransactions()
                    Toast.makeText(
                        this@TransactionActivity,
                        "Buchung gelöscht",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                true
            }
        }
    }
}
