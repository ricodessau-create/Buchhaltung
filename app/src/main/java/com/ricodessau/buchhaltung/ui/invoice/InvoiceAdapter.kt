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
    private val onEdit:   (Invoice) -> Unit,
    private val onDelete: (Invoice) -> Unit
) : ListAdapter<Invoice, InvoiceAdapter.InvoiceViewHolder>(Diff) {

    object Diff : DiffUtil.ItemCallback<Invoice>() {
        override fun areItemsTheSame(oldItem: Invoice, newItem: Invoice) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Invoice, newItem: Invoice) = oldItem == newItem
    }

    inner class InvoiceViewHolder(private val binding: ItemInvoiceBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: Invoice) {
            binding.textTitle.text    = "Nr. ${item.number} – ${item.customer}"
            binding.textSubtitle.text = item.date
            binding.textAmount.text   = "${"%.2f".format(item.grossAmount)} €"
            binding.textStatus.text   = item.status.replaceFirstChar { it.uppercase() }

            val statusColor = when (item.status.lowercase()) {
                "bezahlt", "paid"        -> binding.root.context.getColor(com.ricodessau.buchhaltung.R.color.income_green)
                "storniert", "cancelled" -> binding.root.context.getColor(com.ricodessau.buchhaltung.R.color.expense_red)
                else                     -> binding.root.context.getColor(com.ricodessau.buchhaltung.R.color.md_theme_primary)
            }
            binding.textStatus.setTextColor(statusColor)

            // Normaler Klick → Vorschau
            binding.root.setOnClickListener {
                val context = binding.root.context
                val intent = Intent(context, InvoicePreviewActivity::class.java).apply {
                    putExtra("invoice_number",   item.number)
                    putExtra("invoice_date",     item.date)
                    putExtra("invoice_customer", item.customer)
                    putExtra("invoice_net",      item.netAmount)
                    putExtra("invoice_tax",      item.taxRate)
                    putExtra("invoice_gross",    item.grossAmount)
                    putExtra("invoice_status",   item.status)
                }
                context.startActivity(intent)
            }

            // Langer Klick → Bearbeiten oder Löschen
            binding.root.setOnLongClickListener {
                AlertDialog.Builder(binding.root.context)
                    .setTitle("Rechnung ${item.number}")
                    .setItems(arrayOf("✏️  Bearbeiten", "🗑️  Löschen")) { _, which ->
                        when (which) {
                            0 -> onEdit(item)
                            1 -> AlertDialog.Builder(binding.root.context)
                                    .setTitle("Rechnung löschen?")
                                    .setMessage("Rechnung ${item.number} wirklich löschen?")
                                    .setPositiveButton("Löschen") { _, _ -> onDelete(item) }
                                    .setNegativeButton("Abbrechen", null)
                                    .show()
                        }
                    }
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
