package com.ricodessau.buchhaltung.data.customer

import kotlinx.coroutines.flow.Flow

class CustomerRepository(private val dao: CustomerDao) {
    val customers: Flow<List<Customer>> = dao.getAll()
    fun search(query: String)           = dao.search(query)
    suspend fun add(customer: Customer)    = dao.insert(customer)
    suspend fun update(customer: Customer) = dao.update(customer)
    suspend fun delete(customer: Customer) = dao.delete(customer)
}
