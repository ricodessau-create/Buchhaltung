package com.ricodessau.buchhaltung.data.transaction

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class TransactionRepository(private val dao: TransactionDao) {

    val transactions: Flow<List<Transaction>> = dao.getAll()
    val income: Flow<Double>  = dao.totalIncome().map  { it ?: 0.0 }
    val expense: Flow<Double> = dao.totalExpense().map { it ?: 0.0 }
    val balance: Flow<Double> = income.combine(expense) { inc, exp -> inc - exp }

    fun getByMonth(yearMonth: String): Flow<List<Transaction>> = dao.getByMonth(yearMonth)
    fun getByYear(year: String): Flow<List<Transaction>>       = dao.getByYear(year)
    fun getRecurring(): Flow<List<Transaction>>                = dao.getRecurring()
    fun getTaxPrepayments(year: String): Flow<List<Transaction>> = dao.getTaxPrepayments(year)

    suspend fun add(transaction: Transaction)    = dao.insert(transaction)
    suspend fun update(transaction: Transaction) = dao.update(transaction)
    suspend fun delete(transaction: Transaction) = dao.delete(transaction)
}
