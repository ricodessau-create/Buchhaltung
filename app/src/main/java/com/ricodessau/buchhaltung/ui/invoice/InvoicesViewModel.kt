package com.ricodessau.buchhaltung.ui.invoice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ricodessau.buchhaltung.data.Invoice
import com.ricodessau.buchhaltung.data.InvoiceRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class InvoicesViewModel(private val repository: InvoiceRepository) : ViewModel() {

    val invoices = repository.invoices.stateIn(
        viewModelScope,
        SharingStarted.Lazily,
        emptyList()
    )

    suspend fun isNumberTaken(number: String, excludeId: Int): Boolean =
        repository.isNumberTaken(number, excludeId)

    suspend fun save(invoice: Invoice) {
        if (invoice.id == 0) repository.add(invoice) else repository.update(invoice)
    }

    suspend fun bookPaid(invoice: Invoice): Boolean = repository.bookPaid(invoice)

    fun update(invoice: Invoice) {
        viewModelScope.launch { repository.update(invoice) }
    }

    fun delete(invoice: Invoice) {
        viewModelScope.launch { repository.delete(invoice) }
    }

    fun updateReminderLevel(invoice: Invoice, level: Int) {
        viewModelScope.launch { repository.update(invoice.copy(reminderLevel = level)) }
    }
}
