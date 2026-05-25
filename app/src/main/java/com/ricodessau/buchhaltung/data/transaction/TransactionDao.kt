package com.ricodessau.buchhaltung.data.transaction

import androidx.room.*

@Dao
interface TransactionDao {

    @Query("SELECT * FROM transactions ORDER BY date DESC")
    suspend fun getAll(): List<Transaction>

    @Insert
    suspend fun insert(transaction: Transaction)

    @Delete
    suspend fun delete(transaction: Transaction)

    @Query("SELECT SUM(amount) FROM transactions WHERE type = 'income'")
    suspend fun totalIncome(): Double?

    @Query("SELECT SUM(amount) FROM transactions WHERE type = 'expense'")
    suspend fun totalExpense(): Double?
}
