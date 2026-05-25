package com.ricodessau.buchhaltung.data.invoice

import androidx.room.*

@Dao
interface InvoiceDao {

    @Query("SELECT * FROM invoices ORDER BY date DESC")
    suspend fun getAll(): List<Invoice>

    @Insert
    suspend fun insert(invoice: Invoice)

    @Delete
    suspend fun delete(invoice: Invoice)
}
