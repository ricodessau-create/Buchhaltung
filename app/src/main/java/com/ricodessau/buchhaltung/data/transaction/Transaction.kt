package com.ricodessau.buchhaltung.data.transaction

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transactions")
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val date: String,
    val type: String,
    val category: String,
    val description: String?,
    val amount: Double,
    val receiptNumber: String = "",
    val invoiceId: Int = 0,
    val isRecurring: Boolean = false,
    val recurringDay: Int = 0,
    val isTaxPrepayment: Boolean = false,
    val vatAmount: Double = 0.0,
    /** Kennung des Kontoumsatzes, damit ein zweiter Import nichts doppelt bucht. */
    val importKey: String = "",
    /** Dateiname des Belegfotos im privaten Ordner der App. */
    val receiptPath: String = ""
)
