package com.ricodessau.buchhaltung.data.invoice

import kotlinx.coroutines.flow.Flow

class InvoiceRepository(private val dao: InvoiceDao) {

    val invoices: Flow<List<Invoice>> = dao.getAll()

    suspend fun add(invoice: Invoice)    = dao.insert(invoice)
    suspend fun update(invoice: Invoice) = dao.update(invoice)
    suspend fun delete(invoice: Invoice) = dao.delete(invoice)
}
