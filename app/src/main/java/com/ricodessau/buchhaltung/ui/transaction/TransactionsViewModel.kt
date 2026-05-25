package com.ricodessau.buchhaltung.ui.transaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ricodessau.buchhaltung.data.Transaction
import com.ricodessau.buchhaltung.data.TransactionRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TransactionsViewModel(private val repository: TransactionRepository) : ViewModel() {

    val transactions = repository.transactions.stateIn(
        viewModelScope,
        SharingStarted.Lazily,
        emptyList()
    )

    fun add(transaction: Transaction) {
        viewModelScope.launch {
            repository.add(transaction)
        }
    }

    fun delete(transaction: Transaction) {
        viewModelScope.launch {
            repository.delete(transaction)
        }
    }
}
