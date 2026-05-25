package com.ricodessau.buchhaltung.data

class InvoiceRepository(private val dao: InvoiceDao) {

    val invoices = dao.getAll()

    suspend fun add(invoice: Invoice) = dao.insert(invoice)

    suspend fun delete(invoice: Invoice) = dao.delete(invoice)
}
