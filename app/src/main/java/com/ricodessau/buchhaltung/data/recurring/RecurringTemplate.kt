package com.ricodessau.buchhaltung.data.recurring

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Vorlage, aus der die App jeden Monat eine Buchung erzeugt. */
@Entity(tableName = "recurring_templates")
data class RecurringTemplate(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val type: String,
    val category: String,
    val description: String,
    val amount: Double,
    val vatAmount: Double,
    val isTaxPrepayment: Boolean,
    val dayOfMonth: Int,
    /** Letzter bereits gebuchter Monat (JJJJ-MM). */
    val lastMonth: String
)
