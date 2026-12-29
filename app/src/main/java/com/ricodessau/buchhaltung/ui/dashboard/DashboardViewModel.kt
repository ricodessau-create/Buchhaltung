package com.ricodessau.buchhaltung.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ricodessau.buchhaltung.data.transaction.TransactionDao
import com.ricodessau.buchhaltung.ui.reports.EuerCalculator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.*

class DashboardViewModel(private val dao: TransactionDao) : ViewModel() {

    private val calendar = Calendar.getInstance()

    private val _yearMonth = MutableStateFlow(formatYearMonth(calendar))
    val yearMonth: StateFlow<String> = _yearMonth.asStateFlow()

    val displayMonth: StateFlow<String> = _yearMonth.map { ym ->
        val date = SimpleDateFormat("yyyy-MM", Locale.GERMAN).parse(ym) ?: return@map ym
        SimpleDateFormat("MMMM yyyy", Locale.GERMAN).format(date)
    }.stateIn(viewModelScope, SharingStarted.Lazily, "")

    @OptIn(ExperimentalCoroutinesApi::class)
    private val monthTransactions = _yearMonth
        .flatMapLatest { ym -> dao.getByMonth(ym) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val summary = monthTransactions.map(EuerCalculator::summarize)

    val income: StateFlow<Double> = summary
        .map { it.income }
        .stateIn(viewModelScope, SharingStarted.Lazily, 0.0)

    val expense: StateFlow<Double> = summary
        .map { it.expense }
        .stateIn(viewModelScope, SharingStarted.Lazily, 0.0)

    val balance: StateFlow<Double> = combine(income, expense) { inc, exp -> inc - exp }
        .stateIn(viewModelScope, SharingStarted.Lazily, 0.0)

    val recentTransactions = monthTransactions
        .map { it.take(5) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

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
