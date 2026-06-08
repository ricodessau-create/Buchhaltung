package com.ricodessau.buchhaltung.data.customer

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "customers")
data class Customer(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val address: String = "",
    val city: String = "",
    val email: String = "",
    val phone: String = "",
    val taxId: String = ""
)
