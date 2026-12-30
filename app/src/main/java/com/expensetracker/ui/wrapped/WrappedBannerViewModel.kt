package com.expensetracker.ui.wrapped

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expensetracker.core.database.dao.TransactionDao
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Decides whether Home shows the Wrapped banner, the only way into the story. */
@HiltViewModel
class WrappedBannerViewModel @Inject constructor(
    private val transactionDao: TransactionDao,
) : ViewModel() {

    private val _year = MutableStateFlow<Int?>(null)

    /** Year to announce, or null when out of season or with too few payments. */
    val year: StateFlow<Int?> = _year.asStateFlow()

    init {
        viewModelScope.launch {
            // Room re-emits this on every write to transactions, so the banner appears as
            // soon as there are enough payments, without a restart.
            transactionDao.observeClarificationCount().collect {
                _year.value = wrappedSeasonYear()?.takeIf { year ->
                    val (start, end) = yearRange(year)
                    transactionDao.debitCountBetween(start, end) >= MIN_PAYMENTS
                }
            }
        }
    }

    private companion object {
        /** Fewer than this makes a thin story, and opening it costs the user an ad. */
        const val MIN_PAYMENTS = 20
    }
}
