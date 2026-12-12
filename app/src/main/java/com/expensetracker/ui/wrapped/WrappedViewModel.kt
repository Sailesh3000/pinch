package com.expensetracker.ui.wrapped

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expensetracker.core.database.dao.CategorySpend
import com.expensetracker.core.database.dao.TransactionDao
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class WrappedMonth(val month: YearMonth, val total: Double)

data class WrappedUiState(
    val isLoading: Boolean = true,
    val year: Int = LocalDate.now().year,
    val availableYears: List<Int> = emptyList(),
    val totalSpent: Double = 0.0,
    val totalReceived: Double = 0.0,
    val debitCount: Int = 0,
    val topCategories: List<CategorySpend> = emptyList(),
    val topMerchants: List<TransactionDao.TopMerchantRow> = emptyList(),
    val months: List<WrappedMonth> = emptyList(),
    val biggestMonth: WrappedMonth? = null,
    val largestDebit: TransactionDao.LargestDebit? = null,
) {
    val isEmpty: Boolean get() = !isLoading && debitCount == 0
    val averagePerMonth: Double get() = if (months.isEmpty()) 0.0 else totalSpent / months.size
}

@HiltViewModel
class WrappedViewModel @Inject constructor(
    private val transactionDao: TransactionDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WrappedUiState())
    val uiState: StateFlow<WrappedUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val years = transactionDao.yearsWithData()
            val initial = years.firstOrNull() ?: LocalDate.now().year
            _uiState.value = _uiState.value.copy(availableYears = years)
            load(initial)
        }
    }

    fun selectYear(year: Int) {
        if (year != _uiState.value.year) viewModelScope.launch { load(year) }
    }

    private suspend fun load(year: Int) {
        _uiState.value = _uiState.value.copy(isLoading = true, year = year)
        val zone = ZoneId.systemDefault()
        val start = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli() - 1

        val months = transactionDao.monthlyTotalsBetween(start, end).mapNotNull { row ->
            runCatching { WrappedMonth(YearMonth.parse(row.monthLabel), row.totalAmount) }.getOrNull()
        }
        _uiState.value = _uiState.value.copy(
            isLoading = false,
            totalSpent = transactionDao.sumDebitsBetween(start, end),
            totalReceived = transactionDao.sumCreditsBetween(start, end),
            debitCount = transactionDao.debitCountBetween(start, end),
            topCategories = transactionDao.categoryBreakdown(start, end).take(3),
            topMerchants = transactionDao.topMerchants(start, end, 5),
            months = months,
            biggestMonth = months.maxByOrNull { it.total },
            largestDebit = transactionDao.largestDebitBetween(start, end),
        )
    }
}
