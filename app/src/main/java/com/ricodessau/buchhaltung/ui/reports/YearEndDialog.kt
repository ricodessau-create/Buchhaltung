package com.ricodessau.buchhaltung.ui.reports

import android.content.Context
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ricodessau.buchhaltung.automation.IsoDate
import com.ricodessau.buchhaltung.automation.YearEndCheck
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.CompanyPreferences
import kotlinx.coroutines.flow.first

/** Checkliste für den Jahresabschluss; aufrufbar aus Dashboard und Auswertungen. */
object YearEndDialog {

    suspend fun show(context: Context, year: Int, onClosed: () -> Unit = {}) {
        val db = AppDatabase.get(context)
        val prefs = CompanyPreferences(context)
        val missing = listOfNotNull(
            "Name".takeIf { prefs.contactPerson.isBlank() },
            "Steuernummer".takeIf { prefs.taxId.isBlank() },
            "Art des Betriebs".takeIf { prefs.businessType.isBlank() }
        )
        val items = YearEndCheck.run(
            year, db.transactionDao().getByYear(year.toString()).first(), db.invoiceDao().getAll().first(),
            missing, smallBusiness = !prefs.showMwst, today = IsoDate.today()
        )
        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle("Jahresabschluss $year")
            .setMessage(items.sortedBy { it.done }.joinToString("\n\n") { (if (it.done) "✓ " else "○ ") + it.text })
            .setNegativeButton("Schließen", null)
        if (prefs.closedYear < year && IsoDate.today() > "$year-12-31") {
            dialog.setPositiveButton("Als erledigt markieren") { _, _ ->
                prefs.closedYear = year
                onClosed()
            }
        }
        dialog.show()
    }
}
