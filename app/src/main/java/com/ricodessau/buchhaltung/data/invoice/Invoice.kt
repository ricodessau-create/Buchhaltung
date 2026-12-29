package com.ricodessau.buchhaltung.data.invoice

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "invoices")
data class Invoice(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val number: String,
    val date: String,
    val paymentDate: String = "",
    val customer: String,
    val customerAddress: String = "",
    val customerEmail: String = "",
    val netAmount: Double,
    val taxRate: Double,
    val grossAmount: Double,
    val status: String,
    val items: String = "",
    val dueDate: String = "",
    val reminderLevel: Int = 0,
    val customerPostalCode: String = "",
    val customerCity: String = "",
    val customerCountry: String = "DE",
    val buyerReference: String = "",
    /** Liefer- bzw. Leistungsdatum (JJJJ-MM-TT); leer bei Rechnungen aus älteren Versionen. */
    val deliveryDate: String = "",
    /** Steuermodus beim Erstellen: true = mit MwSt., false = Kleinunternehmer (§ 19 UStG). */
    val showVat: Boolean = true
)
