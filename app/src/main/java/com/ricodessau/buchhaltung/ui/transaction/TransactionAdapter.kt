package com.ricodessau.buchhaltung.ui.transaction

import android.content.ActivityNotFoundException
import android.content.Intent
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ricodessau.buchhaltung.R
import com.ricodessau.buchhaltung.automation.ReceiptStore
import com.ricodessau.buchhaltung.data.Transaction
import com.ricodessau.buchhaltung.databinding.ItemTransactionBinding

class TransactionAdapter(
    private val onLongClick: (Transaction) -> Unit
) : ListAdapter<Transaction, TransactionAdapter.TransactionViewHolder>(Diff) {

    object Diff : DiffUtil.ItemCallback<Transaction>() {
        override fun areItemsTheSame(oldItem: Transaction, newItem: Transaction) =
            oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Transaction, newItem: Transaction) =
            oldItem == newItem
    }

    inner class TransactionViewHolder(private val binding: ItemTransactionBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: Transaction) {
            val typeLabel = if (item.type == "income") "Einnahme" else "Ausgabe"
            binding.textTitle.text = "$typeLabel – ${item.category}"
            binding.textSubtitle.text = "${item.date}${if (!item.description.isNullOrEmpty()) " • ${item.description}" else ""}${if (item.receiptPath.isNotEmpty()) " • Beleg" else ""}"
            binding.root.setOnClickListener { if (item.receiptPath.isNotEmpty()) openReceipt(item.receiptPath) }
            binding.root.isClickable = item.receiptPath.isNotEmpty()

            val sign = if (item.type == "income") "+" else "-"
            binding.textAmount.text = "$sign ${"%.2f".format(item.amount)} €"

            val color = if (item.type == "income")
                binding.root.context.getColor(R.color.income_green)
            else
                binding.root.context.getColor(R.color.expense_red)
            binding.textAmount.setTextColor(color)

            binding.root.setOnLongClickListener {
                if (item.invoiceId != 0) {
                    MaterialAlertDialogBuilder(binding.root.context)
                        .setTitle("Automatische Buchung")
                        .setMessage("Diese Buchung gehört zur Rechnung ${item.receiptNumber}. Bitte ändere oder lösche sie dort.")
                        .setPositiveButton("OK", null)
                        .show()
                    return@setOnLongClickListener true
                }
                MaterialAlertDialogBuilder(binding.root.context)
                    .setTitle("Buchung löschen?")
                    .setMessage("Soll die Buchung vom ${item.date} über ${"%.2f".format(item.amount)} € wirklich gelöscht werden?${if (item.receiptPath.isNotEmpty()) " Das Belegfoto wird mit gelöscht." else ""}")
                    .setNegativeButton("Abbrechen", null)
                    .setPositiveButton("Löschen") { _, _ -> onLongClick(item) }
                    .show()
                true
            }
        }
    }

    private fun RecyclerView.ViewHolder.openReceipt(name: String) {
        val context = itemView.context
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(ReceiptStore(context).uri(name), "image/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(view)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Keine App zum Anzeigen von Bildern gefunden.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TransactionViewHolder {
        val binding = ItemTransactionBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return TransactionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TransactionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }
}
