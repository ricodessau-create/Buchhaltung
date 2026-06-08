package com.ricodessau.buchhaltung.data.invoice

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface InvoiceDao {

    @Query("SELECT * FROM invoices ORDER BY date DESC")
    fun getAll(): Flow<List<Invoice>>

    @Query("SELECT * FROM invoices WHERE date LIKE :yearMonth || '%' ORDER BY date DESC")
    fun getByMonth(yearMonth: String): Flow<List<Invoice>>

    @Query("SELECT * FROM invoices WHERE date LIKE :year || '%' ORDER BY date DESC")
    fun getByYear(year: String): Flow<List<Invoice>>

    @Insert
    suspend fun insert(invoice: Invoice)

    @Update
    suspend fun update(invoice: Invoice)

    @Delete
    suspend fun delete(invoice: Invoice)
}
