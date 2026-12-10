package com.ricodessau.buchhaltung.data.invoice

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface InvoiceDao {

    @Query("SELECT * FROM invoices ORDER BY date DESC")
    fun getAll(): Flow<List<Invoice>>

    @Query("SELECT * FROM invoices WHERE date LIKE :yearMonth || '%' ORDER BY date DESC")
    fun getByMonth(yearMonth: String): Flow<List<Invoice>>

    @Query("""
        SELECT * FROM invoices
        WHERE paymentDate LIKE :yearMonth || '%'
           OR (paymentDate = '' AND date LIKE :yearMonth || '%'
               AND lower(status) IN ('bezahlt', 'paid'))
        ORDER BY CASE WHEN paymentDate = '' THEN date ELSE paymentDate END DESC
    """)
    fun getByPaymentMonth(yearMonth: String): Flow<List<Invoice>>

    @Query("SELECT * FROM invoices WHERE date LIKE :year || '%' ORDER BY date DESC")
    fun getByYear(year: String): Flow<List<Invoice>>

    @Query("SELECT * FROM invoices WHERE status NOT IN ('bezahlt','paid','storniert','cancelled') AND dueDate != '' AND dueDate < :today ORDER BY dueDate ASC")
    fun getOverdue(today: String): Flow<List<Invoice>>

    @Insert
    suspend fun insert(invoice: Invoice)

    @Update
    suspend fun update(invoice: Invoice)

    @Delete
    suspend fun delete(invoice: Invoice)
}