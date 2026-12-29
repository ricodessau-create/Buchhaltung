package com.ricodessau.buchhaltung.ui.bank

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ricodessau.buchhaltung.R
import com.ricodessau.buchhaltung.automation.ImportProposal
import com.ricodessau.buchhaltung.databinding.ItemBankLineBinding

class BankLineAdapter(
    private val onToggle: (ImportProposal) -> Unit,
    private val onEdit: (ImportProposal) -> Unit
) : ListAdapter<ImportProposal, BankLineAdapter.Holder>(Diff) {

    object Diff : DiffUtil.ItemCallback<ImportProposal>() {
        override fun areItemsTheSame(oldItem: ImportProposal, newItem: ImportProposal) = oldItem.key == newItem.key
        override fun areContentsTheSame(oldItem: ImportProposal, newItem: ImportProposal) = oldItem == newItem
    }

    inner class Holder(private val binding: ItemBankLineBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ImportProposal) {
            binding.checkSelected.isChecked = item.selected
            binding.checkSelected.contentDescription = "${item.line.name} buchen"
            binding.checkSelected.setOnClickListener {
                // Die Anzeige folgt den Daten; ohne Kategorie öffnet sich erst die Auswahl.
                binding.checkSelected.isChecked = item.selected
                onToggle(item)
            }
            binding.textName.text = item.line.name.ifEmpty { "Ohne Namen" }
            binding.textPurpose.text = listOf(item.line.date, item.line.purpose).filter { it.isNotEmpty() }.joinToString(" • ")
            binding.textCategory.text = when {
                item.invoice != null -> "Bezahlt Rechnung ${item.invoice.number}"
                item.category == null -> "Kategorie wählen"
                item.vatRate > 0 -> "${item.category}, ${item.vatRate} % Vorsteuer"
                else -> item.category
            }
            binding.textNote.text = item.note
            binding.textNote.visibility = if (item.note.isEmpty()) View.GONE else View.VISIBLE
            binding.textAmount.text = "%.2f €".format(item.line.amount)
            binding.textAmount.setTextColor(binding.root.context.getColor(if (item.isIncome) R.color.income_green else R.color.expense_red))
            binding.root.setOnClickListener { onEdit(item) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemBankLineBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))
}
