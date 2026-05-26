package com.ricodessau.buchhaltung.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ricodessau.buchhaltung.data.TransactionRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class DashboardViewModel(repository: TransactionRepository) : ViewModel() {

    val income = repository.income.stateIn(
        viewModelScope, SharingStarted.Lazily, 0.0
    )

    val expense = repository.expense.stateIn(
        viewModelScope, SharingStarted.Lazily, 0.0
    )

    val balance = repository.balance.stateIn(
        viewModelScope, SharingStarted.Lazily, 0.0
    )

    val recentTransactions = repository.transactions
        .map { it.take(5) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
}
