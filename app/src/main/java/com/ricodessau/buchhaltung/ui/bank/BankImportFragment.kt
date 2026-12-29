package com.ricodessau.buchhaltung.ui.bank

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.ricodessau.buchhaltung.automation.BankFormatException
import com.ricodessau.buchhaltung.automation.BankStatementParser
import com.ricodessau.buchhaltung.automation.ImportProposal
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.BankImportRepository
import com.ricodessau.buchhaltung.data.CompanyPreferences
import com.ricodessau.buchhaltung.databinding.FragmentBankImportBinding
import com.ricodessau.buchhaltung.ui.reports.TaxCategories
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BankImportFragment : Fragment() {

    private var _binding: FragmentBankImportBinding? = null
    private val binding get() = _binding!!
    private val viewModel: BankImportViewModel by viewModels()

    private val chooseFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) load(uri)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBankImportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val adapter = BankLineAdapter(
            onToggle = { item ->
                if (!item.selected && !item.isReady) chooseCategory(item) else viewModel.replace(item.copy(selected = !item.selected))
            },
            onEdit = ::chooseCategory
        )
        binding.recyclerBankLines.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerBankLines.adapter = adapter
        // Banken melden CSV-Dateien mit sehr unterschiedlichen Dateitypen.
        binding.btnChooseFile.setOnClickListener { chooseFile.launch(arrayOf("*/*")) }
        binding.btnBook.setOnClickListener { book() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.info.collectLatest { binding.textImportInfo.text = it }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.proposals.collectLatest { proposals ->
                adapter.submitList(proposals)
                val count = proposals.count { it.selected }
                binding.btnBook.visibility = if (proposals.isEmpty()) View.GONE else View.VISIBLE
                binding.btnBook.isEnabled = count > 0
                binding.btnBook.text = if (count == 1) "1 Umsatz buchen" else "$count Umsätze buchen"
            }
        }
    }

    private fun load(uri: Uri) {
        val context = requireContext().applicationContext
        lifecycleScope.launch {
            try {
                val statement = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IOException("Datei nicht lesbar")
                    BankStatementParser.parse(bytes)
                }
                val owner = CompanyPreferences(context).contactPerson
                val proposals = BankImportRepository(AppDatabase.get(context)).propose(statement.lines, owner)
                viewModel.proposals.value = proposals
                viewModel.info.value = buildList {
                    add(if (proposals.isEmpty()) "Keine neuen Umsätze in dieser Datei." else "${proposals.size} neue Umsätze. Tippe auf einen Umsatz, um die Kategorie zu ändern.")
                    val known = statement.lines.size - proposals.size
                    if (known > 0) add("$known bereits importiert.")
                    if (statement.skipped > 0) add("${statement.skipped} vorgemerkt oder in fremder Währung, nicht übernommen.")
                    if (statement.unreadable > 0) add("Achtung: ${statement.unreadable} Zeile(n) nicht lesbar. Bitte mit dem Kontoauszug vergleichen.")
                }.joinToString(" ")
            } catch (e: BankFormatException) {
                viewModel.info.value = e.message.orEmpty()
            } catch (e: IOException) {
                viewModel.info.value = "Die Datei konnte nicht gelesen werden."
            } catch (e: SecurityException) {
                viewModel.info.value = "Die App darf diese Datei nicht öffnen. Bitte wähle sie erneut aus."
            }
        }
    }

    private fun chooseCategory(item: ImportProposal) {
        val categories = if (item.isIncome) TaxCategories.INCOME else TaxCategories.EXPENSE
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(item.line.name.ifEmpty { "Kategorie" })
            .setItems(categories.toTypedArray()) { _, which ->
                val changed = item.copy(invoice = null, category = categories[which], vatRate = 0, selected = true)
                val asksVat = !item.isIncome && categories[which] != TaxCategories.INPUT_VAT && CompanyPreferences(requireContext()).showMwst
                if (asksVat) chooseVat(changed) else viewModel.replace(changed)
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun chooseVat(item: ImportProposal) {
        val rates = listOf(0, 7, 19)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Enthaltene Vorsteuer?")
            .setItems(arrayOf("Keine", "7 %", "19 %")) { _, which -> viewModel.replace(item.copy(vatRate = rates[which])) }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun book() {
        binding.btnBook.isEnabled = false
        val context = requireContext().applicationContext
        val selected = viewModel.proposals.value.filter { it.selected }
        lifecycleScope.launch {
            val count = BankImportRepository(AppDatabase.get(context)).book(selected)
            val keys = selected.map { it.key }.toSet()
            viewModel.proposals.value = viewModel.proposals.value.filterNot { it.key in keys }
            viewModel.info.value = if (count == 1) "1 Umsatz gebucht." else "$count Umsätze gebucht."
            if (count < selected.size) {
                Toast.makeText(context, "${selected.size - count} waren schon gebucht.", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
