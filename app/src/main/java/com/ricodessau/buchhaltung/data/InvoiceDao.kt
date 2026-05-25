package com.ricodessau.buchhaltung.data

import androidx.room.*

@Dao
interface InvoiceDao {

    @Query("SELECT * FROM invoices ORDER BY date DESC")
    fun getAll(): kotlinx.coroutines.flow.Flow<List<Invoice>>

    @Insert
    suspend fun insert(invoice: Invoice)

    @Delete
    suspend fun delete(invoice: Invoice)
}
