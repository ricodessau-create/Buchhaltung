package com.ricodessau.buchhaltung.data.invoice

class InvoiceRepository(private val dao: InvoiceDao) {

    suspend fun getInvoices() = dao.getAll()

    suspend fun addInvoice(invoice: Invoice) = dao.insert(invoice)

    suspend fun deleteInvoice(invoice: Invoice) = dao.delete(invoice)
}
