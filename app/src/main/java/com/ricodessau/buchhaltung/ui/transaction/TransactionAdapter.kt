package com.ricodessau.buchhaltung.ui.transaction

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ricodessau.buchhaltung.R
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
            binding.textSubtitle.text = "${item.date}${if (!item.description.isNullOrEmpty()) " • ${item.description}" else ""}"

            val sign = if (item.type == "income") "+" else "-"
            binding.textAmount.text = "$sign ${"%.2f".format(item.amount)} €"

            val color = if (item.type == "income")
                binding.root.context.getColor(R.color.income_green)
            else
                binding.root.context.getColor(R.color.expense_red)
            binding.textAmount.setTextColor(color)

            binding.root.setOnLongClickListener {
                if (item.invoiceId != 0) {
                    AlertDialog.Builder(binding.root.context)
                        .setTitle("Automatische Buchung")
                        .setMessage("Diese Buchung gehört zur Rechnung ${item.receiptNumber}. Bitte ändere oder lösche sie dort.")
                        .setPositiveButton("OK", null)
                        .show()
                    return@setOnLongClickListener true
                }
                AlertDialog.Builder(binding.root.context)
                    .setTitle("Buchung löschen?")
                    .setMessage("Soll die Buchung vom ${item.date} über ${"%.2f".format(item.amount)} € wirklich gelöscht werden?")
                    .setNegativeButton("Abbrechen", null)
                    .setPositiveButton("Löschen") { _, _ -> onLongClick(item) }
                    .show()
                true
            }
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
