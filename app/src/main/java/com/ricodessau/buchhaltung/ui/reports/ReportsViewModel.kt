package com.ricodessau.buchhaltung.ui.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ricodessau.buchhaltung.data.transaction.Transaction
import com.ricodessau.buchhaltung.data.transaction.TransactionDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.*

class ReportsViewModel(private val dao: TransactionDao) : ViewModel() {

    private val calendar = Calendar.getInstance()

    private val _yearMonth = MutableStateFlow(formatYearMonth(calendar))
    val yearMonth: StateFlow<String> = _yearMonth.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val transactions: StateFlow<List<Transaction>> = _yearMonth
        .flatMapLatest { ym -> dao.getByMonth(ym) }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val summary: Flow<EuerSummary> = transactions.map(EuerCalculator::summarize)

    /** Liest direkt aus der Datenbank, damit ein Export nie mit einem leeren Startwert läuft. */
    suspend fun loadMonth(): List<Transaction> = dao.getByMonth(_yearMonth.value).first()

    suspend fun loadYear(year: String = currentYear): List<Transaction> = dao.getByYear(year).first()

    val currentYear: String get() = _yearMonth.value.substring(0, 4)

    val income: StateFlow<Double> = summary
        .map { it.income }
        .stateIn(viewModelScope, SharingStarted.Lazily, 0.0)

    val expense: StateFlow<Double> = summary
        .map { it.expense }
        .stateIn(viewModelScope, SharingStarted.Lazily, 0.0)

    val balance: StateFlow<Double> = combine(income, expense) { inc, exp -> inc - exp }
        .stateIn(viewModelScope, SharingStarted.Lazily, 0.0)

    val displayMonth: StateFlow<String> = _yearMonth.map { ym ->
        val date = SimpleDateFormat("yyyy-MM", Locale.GERMAN).parse(ym) ?: return@map ym
        SimpleDateFormat("MMMM yyyy", Locale.GERMAN).format(date)
    }.stateIn(viewModelScope, SharingStarted.Lazily, "")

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
