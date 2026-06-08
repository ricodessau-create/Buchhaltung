package com.ricodessau.buchhaltung.ui.transaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ricodessau.buchhaltung.data.Transaction
import com.ricodessau.buchhaltung.data.TransactionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class TransactionsViewModel(private val repository: TransactionRepository) : ViewModel() {

    private val calendar = Calendar.getInstance()

    private val _yearMonth = MutableStateFlow(formatYearMonth(calendar))
    val yearMonth: StateFlow<String> = _yearMonth.asStateFlow()

    val displayMonth: StateFlow<String> = _yearMonth.map { ym ->
        val date = SimpleDateFormat("yyyy-MM", Locale.GERMAN).parse(ym) ?: return@map ym
        SimpleDateFormat("MMMM yyyy", Locale.GERMAN).format(date)
    }.stateIn(viewModelScope, SharingStarted.Lazily, "")

    @OptIn(ExperimentalCoroutinesApi::class)
    val transactions: StateFlow<List<Transaction>> = _yearMonth
        .flatMapLatest { ym -> repository.getByMonth(ym) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    fun add(transaction: Transaction) {
        viewModelScope.launch { repository.add(transaction) }
    }

    fun delete(transaction: Transaction) {
        viewModelScope.launch { repository.delete(transaction) }
    }

    fun previousMonth() {
        calendar.add(Calendar.MONTH, -1)
        _yearMonth.value = formatYearMonth(calendar)
    }

    fun nextMonth() {
        calendar.add(Calendar.MONTH, 1)
        _yearMonth.value = formatYearMonth(calendar)
    }

    private fun formatYearMonth(cal: Calendar): String =
        SimpleDateFormat("yyyy-MM", Locale.GERMAN).format(cal.time)
}
