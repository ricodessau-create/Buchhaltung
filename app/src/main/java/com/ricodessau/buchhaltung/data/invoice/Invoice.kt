package com.ricodessau.buchhaltung.data.invoice

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "invoices")
data class Invoice(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val number: String,
    val date: String,
    val customer: String,
    val netAmount: Double,
    val taxRate: Double,
    val grossAmount: Double,
    val status: String,
    val items: String = ""
)
