package com.ricodessau.buchhaltung.data.invoice

import androidx.room.withTransaction
import com.ricodessau.buchhaltung.data.AppDatabase
import kotlinx.coroutines.flow.Flow

/** Hält Rechnungen und ihre verknüpften Einnahme-Buchungen gemeinsam aktuell. */
class InvoiceRepository(private val db: AppDatabase) {

    private val invoiceDao = db.invoiceDao()
    private val transactionDao = db.transactionDao()

    val invoices: Flow<List<Invoice>> = invoiceDao.getAll()

    suspend fun isNumberTaken(number: String, excludeId: Int): Boolean =
        invoiceDao.countByNumber(number, excludeId) > 0

    suspend fun add(invoice: Invoice) = db.withTransaction {
        val id = invoiceDao.insert(invoice).toInt()
        syncBooking(previousStatus = null, invoice = invoice.copy(id = id))
    }

    suspend fun update(invoice: Invoice) = db.withTransaction {
        val previousStatus = invoiceDao.getById(invoice.id)?.status
        invoiceDao.update(invoice)
        syncBooking(previousStatus, invoice)
    }

    suspend fun delete(invoice: Invoice) = db.withTransaction {
        transactionDao.deleteByInvoice(invoice.id)
        invoiceDao.delete(invoice)
    }

    /** Übernimmt eine früher bezahlte Rechnung nachträglich. false = war bereits gebucht. */
    suspend fun bookPaid(invoice: Invoice): Boolean = db.withTransaction {
        if (transactionDao.countByInvoice(invoice.id) > 0) {
            false
        } else {
            transactionDao.insertAll(InvoiceBooking.entriesFor(invoice))
            true
        }
    }

    private suspend fun syncBooking(previousStatus: String?, invoice: Invoice) {
        val booked = transactionDao.countByInvoice(invoice.id) > 0
        when (InvoiceBooking.actionFor(previousStatus, invoice.status, booked)) {
            InvoiceBooking.Action.WRITE -> {
                transactionDao.deleteByInvoice(invoice.id)
                transactionDao.insertAll(InvoiceBooking.entriesFor(invoice))
            }
            InvoiceBooking.Action.REMOVE -> transactionDao.deleteByInvoice(invoice.id)
            InvoiceBooking.Action.KEEP -> Unit
        }
    }
}
