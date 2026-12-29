package com.ricodessau.buchhaltung.ui.bank

import androidx.lifecycle.ViewModel
import com.ricodessau.buchhaltung.automation.ImportProposal
import kotlinx.coroutines.flow.MutableStateFlow

/** Behält die Auswahl, wenn das Gerät gedreht wird. */
class BankImportViewModel : ViewModel() {

    val proposals = MutableStateFlow<List<ImportProposal>>(emptyList())
    val info = MutableStateFlow(
        "Lade im Online-Banking deine Umsätze als CSV oder CAMT herunter und wähle die Datei hier aus. Die Datei bleibt auf deinem Gerät."
    )

    fun replace(proposal: ImportProposal) {
        proposals.value = proposals.value.map { if (it.key == proposal.key) proposal else it }
    }
}
