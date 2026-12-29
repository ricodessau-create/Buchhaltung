package com.ricodessau.buchhaltung.data.transaction

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    @Query("SELECT * FROM transactions ORDER BY date DESC")
    fun getAll(): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE date LIKE :yearMonth || '%' ORDER BY date DESC")
    fun getByMonth(yearMonth: String): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE date LIKE :year || '%' ORDER BY date DESC")
    fun getByYear(year: String): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE isRecurring = 1")
    fun getRecurring(): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions WHERE isTaxPrepayment = 1 AND date LIKE :year || '%'")
    fun getTaxPrepayments(year: String): Flow<List<Transaction>>

    @Query("SELECT COUNT(*) FROM transactions WHERE invoiceId = :invoiceId")
    suspend fun countByInvoice(invoiceId: Int): Int

    @Query("DELETE FROM transactions WHERE invoiceId = :invoiceId")
    suspend fun deleteByInvoice(invoiceId: Int)

    @Query("SELECT COUNT(*) FROM transactions WHERE importKey = :importKey")
    suspend fun countByImportKey(importKey: String): Int

    @Query("UPDATE transactions SET importKey = :importKey WHERE invoiceId = :invoiceId")
    suspend fun setImportKey(invoiceId: Int, importKey: String)

    @Insert
    suspend fun insertAll(transactions: List<Transaction>)

    @Insert
    suspend fun insert(transaction: Transaction)

    @Update
    suspend fun update(transaction: Transaction)

    @Delete
    suspend fun delete(transaction: Transaction)

    @Query("SELECT SUM(amount) FROM transactions WHERE type = 'income'")
    fun totalIncome(): Flow<Double?>

    @Query("SELECT SUM(amount) FROM transactions WHERE type = 'expense'")
    fun totalExpense(): Flow<Double?>
}
