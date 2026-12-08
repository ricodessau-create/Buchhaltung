package com.ricodessau.buchhaltung.ui.vat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ricodessau.buchhaltung.data.invoice.Invoice
import com.ricodessau.buchhaltung.data.invoice.InvoiceDao
import com.ricodessau.buchhaltung.data.transaction.Transaction
import com.ricodessau.buchhaltung.data.transaction.TransactionDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.*

data class VatSummary(
    val displayPeriod: String,
    val ustVereinnnahmt: Double,
    val vorsteuern: Double,
    val zahllast: Double,
    val invoices: List<Invoice>,
    val vorsteuerBuchungen: List<Transaction>
)

class VatViewModel(
    private val invoiceDao: InvoiceDao,
    private val transactionDao: TransactionDao
) : ViewModel() {

    private val calendar = Calendar.getInstance()
    private val _yearMonth = MutableStateFlow(formatYearMonth(calendar))
    val yearMonth: StateFlow<String> = _yearMonth.asStateFlow()

    val displayMonth: StateFlow<String> = _yearMonth.map { ym ->
        val date = SimpleDateFormat("yyyy-MM", Locale.GERMAN).parse(ym) ?: return@map ym
        SimpleDateFormat("MMMM yyyy", Locale.GERMAN).format(date)
    }.stateIn(viewModelScope, SharingStarted.Lazily, "")

    @OptIn(ExperimentalCoroutinesApi::class)
    private val invoices: Flow<List<Invoice>> = _yearMonth
        .flatMapLatest { ym -> invoiceDao.getByPaymentMonth(ym) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val transactions: Flow<List<Transaction>> = _yearMonth
        .flatMapLatest { ym -> transactionDao.getByMonth(ym) }

    val summary: StateFlow<VatSummary> = combine(invoices, transactions, displayMonth) { invList, trxList, period ->
        val paidInvoices = invList.filter { it.status.equals("bezahlt", true) || it.status.equals("paid", true) }
        val outputVat = paidInvoices.sumOf { (it.grossAmount - it.netAmount).coerceAtLeast(0.0) }

        // Do not mistake the full gross expense for deductible input VAT.
        // Only the separately recorded VAT amount is included.
        val inputVatEntries = trxList.filter {
            it.type == "expense" && it.vatAmount > 0.0 &&
                (it.category == "Vorsteuer (gezahlt)" || it.vatAmount > 0.0)
        }
        val inputVat = inputVatEntries.sumOf { it.vatAmount }

        VatSummary(
            displayPeriod = period,
            ustVereinnnahmt = outputVat,
            vorsteuern = inputVat,
            zahllast = outputVat - inputVat,
            invoices = paidInvoices,
            vorsteuerBuchungen = inputVatEntries
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Lazily,
        VatSummary("", 0.0, 0.0, 0.0, emptyList(), emptyList())
    )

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