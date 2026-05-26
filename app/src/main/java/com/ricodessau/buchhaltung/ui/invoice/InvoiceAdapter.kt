package com.ricodessau.buchhaltung.ui.invoice

import android.content.Intent
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ricodessau.buchhaltung.data.Invoice
import com.ricodessau.buchhaltung.databinding.ItemInvoiceBinding

class InvoiceAdapter(
    private val onDelete: (Invoice) -> Unit
) : ListAdapter<Invoice, InvoiceAdapter.InvoiceViewHolder>(Diff) {

    object Diff : DiffUtil.ItemCallback<Invoice>() {
        override fun areItemsTheSame(oldItem: Invoice, newItem: Invoice) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Invoice, newItem: Invoice) = oldItem == newItem
    }

    inner class InvoiceViewHolder(private val binding: ItemInvoiceBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: Invoice) {
            binding.textTitle.text = "Nr. ${item.number} – ${item.customer}"
            binding.textSubtitle.text = item.date
            binding.textAmount.text = "${"%.2f".format(item.grossAmount)} €"
            binding.textStatus.text = item.status.replaceFirstChar { it.uppercase() }

            val statusColor = when (item.status.lowercase()) {
                "bezahlt", "paid" -> binding.root.context.getColor(com.ricodessau.buchhaltung.R.color.income_green)
                "storniert", "cancelled" -> binding.root.context.getColor(com.ricodessau.buchhaltung.R.color.expense_red)
                else -> binding.root.context.getColor(com.ricodessau.buchhaltung.R.color.md_theme_primary)
            }
            binding.textStatus.setTextColor(statusColor)

            binding.root.setOnClickListener {
                val text = buildString {
                    appendLine("Rechnung ${item.number}")
                    appendLine("Datum: ${item.date}")
                    appendLine("Kunde: ${item.customer}")
                    appendLine("Netto: ${"%.2f".format(item.netAmount)} €")
                    appendLine("MwSt (${item.taxRate}%): ${"%.2f".format(item.grossAmount - item.netAmount)} €")
                    appendLine("Brutto: ${"%.2f".format(item.grossAmount)} €")
                    appendLine("Status: ${item.status}")
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Rechnung ${item.number}")
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                binding.root.context.startActivity(Intent.createChooser(intent, "Rechnung teilen"))
            }

            binding.root.setOnLongClickListener {
                AlertDialog.Builder(binding.root.context)
                    .setTitle("Rechnung löschen?")
                    .setMessage("Rechnung ${item.number} wirklich löschen?")
                    .setPositiveButton("Löschen") { _, _ -> onDelete(item) }
                    .setNegativeButton("Abbrechen", null)
                    .show()
                true
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): InvoiceViewHolder {
        val binding = ItemInvoiceBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return InvoiceViewHolder(binding)
    }

    override fun onBindViewHolder(holder: InvoiceViewHolder, position: Int) {
        holder.bind(getItem(position))
    }
}
