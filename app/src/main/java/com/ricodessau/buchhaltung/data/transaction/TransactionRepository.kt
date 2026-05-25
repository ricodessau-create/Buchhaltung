package com.ricodessau.buchhaltung.data.transaction

class TransactionRepository(private val dao: TransactionDao) {

    suspend fun getTransactions() = dao.getAll()

    suspend fun addTransaction(transaction: Transaction) = dao.insert(transaction)

    suspend fun deleteTransaction(transaction: Transaction) = dao.delete(transaction)

    suspend fun getIncome() = dao.totalIncome() ?: 0.0

    suspend fun getExpense() = dao.totalExpense() ?: 0.0
}
