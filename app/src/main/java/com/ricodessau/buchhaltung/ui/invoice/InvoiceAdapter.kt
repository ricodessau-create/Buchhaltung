package com.ricodessau.buchhaltung.ui.invoice

import android.content.Intent
import android.view.LayoutInflater
import android.view.ViewGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ricodessau.buchhaltung.data.Invoice
import com.ricodessau.buchhaltung.databinding.ItemInvoiceBinding
import java.text.SimpleDateFormat
import java.util.*

class InvoiceAdapter(
    private val onEdit:           (Invoice) -> Unit,
    private val onDelete:         (Invoice) -> Unit,
    private val onMarkPaid:       (Invoice, String) -> Unit,
    private val onBookPaid:       (Invoice) -> Unit,
    private val onUpdateReminder: (Invoice, Int) -> Unit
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

            val today = SimpleDateFormat("yyyy-MM-dd", Locale.GERMAN).format(Date())
            val isOverdue = item.dueDate.isNotEmpty() &&
                item.dueDate < today &&
                item.status.lowercase() !in listOf("bezahlt", "paid", "storniert", "cancelled")

            val displayStatus = when {
                isOverdue               -> "Überfällig"
                item.reminderLevel == 1 -> "1. Mahnung"
                item.reminderLevel == 2 -> "2. Mahnung"
                else                    -> item.status.replaceFirstChar { it.uppercase() }
            }
            binding.textStatus.text = displayStatus

            val statusColor = when {
                isOverdue || item.reminderLevel > 0 ->
                    binding.root.context.getColor(com.ricodessau.buchhaltung.R.color.expense_red)
                item.status.lowercase() in listOf("bezahlt", "paid") ->
                    binding.root.context.getColor(com.ricodessau.buchhaltung.R.color.income_green)
                item.status.lowercase() in listOf("storniert", "cancelled") ->
                    binding.root.context.getColor(com.ricodessau.buchhaltung.R.color.expense_red)
                else ->
                    binding.root.context.getColor(com.ricodessau.buchhaltung.R.color.blue)
            }
            binding.textStatus.setTextColor(statusColor)

            binding.root.setOnClickListener {
                val context = binding.root.context
                val intent = Intent(context, InvoicePreviewActivity::class.java).apply {
                    putExtra("invoice_number",           item.number)
                    putExtra("invoice_date",             item.date)
                    putExtra("invoice_delivery_date",    item.deliveryDate)
                    putExtra("invoice_show_vat",         item.showVat)
                    putExtra("invoice_due_date",         item.dueDate)
                    putExtra("invoice_payment_date",     item.paymentDate)
                    putExtra("invoice_customer",         item.customer)
                    putExtra("invoice_customer_address", item.customerAddress)
                    putExtra("invoice_customer_postal_code", item.customerPostalCode)
                    putExtra("invoice_customer_city", item.customerCity)
                    putExtra("invoice_customer_country", item.customerCountry)
                    putExtra("invoice_buyer_reference", item.buyerReference)
                    putExtra("invoice_customer_email",   item.customerEmail)
                    putExtra("invoice_net",              item.netAmount)
                    putExtra("invoice_gross",            item.grossAmount)
                    putExtra("invoice_status",           item.status)
                    putExtra("invoice_items",            item.items)
                    putExtra("invoice_reminder_level",   item.reminderLevel)
                }
                context.startActivity(intent)
            }

            binding.root.setOnLongClickListener {
                val normalizedStatus = item.status.lowercase()
                val isPaid = normalizedStatus in listOf("bezahlt", "paid")
                val isCancelled = normalizedStatus in listOf("storniert", "cancelled")
                val actions = mutableListOf("✏️  Bearbeiten", "🗑️  Löschen")
                if (!isPaid && !isCancelled) {
                    actions.add("💶  Als bezahlt markieren")
                    if (item.reminderLevel == 0) actions.add("📬  Als 1. Mahnung markieren")
                    if (item.reminderLevel >= 1) actions.add("📬  Als 2. Mahnung markieren")
                }
                if (isPaid) actions.add("📒  Als Einnahme buchen")
                MaterialAlertDialogBuilder(binding.root.context)
                    .setTitle("Rechnung ${item.number}")
                    .setItems(actions.toTypedArray()) { _, which ->
                        when (actions[which]) {
                            "✏️  Bearbeiten"              -> onEdit(item)
                            "🗑️  Löschen"                 ->
                                MaterialAlertDialogBuilder(binding.root.context)
                                    .setTitle("Rechnung löschen?")
                                    .setMessage("Rechnung ${item.number} wirklich löschen?")
                                    .setPositiveButton("Löschen") { _, _ -> onDelete(item) }
                                    .setNegativeButton("Abbrechen", null)
                                    .show()
                            "💶  Als bezahlt markieren" ->
                                MaterialAlertDialogBuilder(binding.root.context)
                                    .setTitle("Rechnung als bezahlt markieren?")
                                    .setMessage("Rechnung ${item.number} wird mit dem heutigen Datum als bezahlt gespeichert und automatisch als Einnahme gebucht.")
                                    .setPositiveButton("Als bezahlt markieren") { _, _ ->
                                        val paymentDate = SimpleDateFormat("yyyy-MM-dd", Locale.GERMAN).format(Date())
                                        onMarkPaid(item, paymentDate)
                                    }
                                    .setNegativeButton("Abbrechen", null)
                                    .show()
                            "📒  Als Einnahme buchen" ->
                                MaterialAlertDialogBuilder(binding.root.context)
                                    .setTitle("Rechnung als Einnahme buchen?")
                                    .setMessage("Nur nötig, wenn du die Zahlung von Rechnung ${item.number} nicht schon selbst als Einnahme erfasst hast. Sonst zählt sie doppelt.")
                                    .setPositiveButton("Buchen") { _, _ -> onBookPaid(item) }
                                    .setNegativeButton("Abbrechen", null)
                                    .show()
                            "📬  Als 1. Mahnung markieren" -> onUpdateReminder(item, 1)
                            "📬  Als 2. Mahnung markieren" -> onUpdateReminder(item, 2)
                        }
                    }
                    .show()
                true
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): InvoiceViewHolder {
        val binding = ItemInvoiceBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return InvoiceViewHolder(binding)
    }

    override fun onBindViewHolder(holder: InvoiceViewHolder, position: Int) {
        holder.bind(getItem(position))
    }
}
