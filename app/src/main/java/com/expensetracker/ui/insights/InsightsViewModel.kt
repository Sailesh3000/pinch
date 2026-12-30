package com.expensetracker.ui.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expensetracker.core.common.Formatters
import com.expensetracker.core.database.dao.CategoryDao
import com.expensetracker.core.database.dao.CategorySpend
import com.expensetracker.core.database.dao.TransactionDao
import com.expensetracker.core.math.DeterministicMathEngine
import com.expensetracker.insights.AnomalyDetector
import com.expensetracker.insights.AnomalySeverity
import com.expensetracker.insights.CategoryChange
import com.expensetracker.insights.DeepLinkCoordinator
import com.expensetracker.insights.DeepLinkType
import com.expensetracker.insights.NarrativeGenerator
import com.expensetracker.insights.SpendingFacts
import com.expensetracker.insights.TextToSQLTranslator
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val subscriptionDetector: SubscriptionDetector,
    private val narrativeGenerator: NarrativeGenerator,
    private val textToSQLTranslator: TextToSQLTranslator,
    private val anomalyDetector: AnomalyDetector,
    private val deepLinkCoordinator: DeepLinkCoordinator,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InsightsUiState())
    val uiState: StateFlow<InsightsUiState> = _uiState.asStateFlow()

    private var firstLoad: Job? = null
    private var narratedFacts: SpendingFacts? = null

    init {
        firstLoad = viewModelScope.launch { load() }
    }

    /**
     * Reloads whenever payments or categories change. Runs only while the screen is
     * visible: the caller collects it with the screen's lifecycle.
     */
    suspend fun keepFresh() {
        // Room re-emits both of these on every write to their tables.
        merge(
            transactionDao.observeClarificationCount().map { },
            categoryDao.observeAll().map { },
        ).collectLatest {
            val initial = firstLoad
            firstLoad = null
            if (initial?.isActive == true) {
                initial.join()
            } else {
                delay(REFRESH_DEBOUNCE_MS)
                load()
            }
        }
    }

    private suspend fun load() {
        val today = LocalDate.now()
        val (curStart, curEnd) = DeterministicMathEngine.monthRange(System.currentTimeMillis())
        val monthTotal = transactionDao.totalDebitsBetween(curStart, curEnd)
        val lastMonth = loadLastMonth(today, curStart, monthTotal)

        // Category breakdown
        val categoryBreakdown = transactionDao.categoryBreakdown(curStart, curEnd)

        // Top merchants
        val topMerchantRows = transactionDao.topMerchants(curStart, curEnd, 5)
        val topMerchants = topMerchantRows.map { row ->
            TopMerchantData(
                merchantName = row.merchantName,
                totalAmount = row.totalAmount,
                txnCount = row.txnCount,
            )
        }

        // Recurring payments: walks full payment history, so off the main thread
        val repeatPayments = transactionDao.repeatMerchantPayments()
        val subscriptions = withContext(Dispatchers.Default) { subscriptionDetector.detect(repeatPayments) }

        // Copied, not replaced, so a refresh keeps the current search answer.
        _uiState.update {
            it.copy(
                isLoading = false,
                lastMonth = lastMonth,
                categoryBreakdown = categoryBreakdown,
                topMerchants = topMerchants,
                subscriptions = subscriptions,
            )
        }

        // Phase 5: Load narratives and anomalies in background
        loadNarrativeAndAnomalies(today, curStart, curEnd, monthTotal, lastMonth != null, categoryBreakdown, subscriptions)
    }

    /** Null when last month is missing or was only partly tracked, so there is no fair comparison. */
    private suspend fun loadLastMonth(today: LocalDate, curStart: Long, currentTotal: Double): LastMonthData? {
        val (start, end) = DeterministicMathEngine.monthRange(curStart - 1L)
        val total = transactionDao.totalDebitsBetween(start, end)
        if (total <= 0) return null
        if (transactionDao.totalDebitsBetween(0L, start - 1) <= 0) {
            val firstDay = transactionDao.debitsBetween(start, end).minOf { it.timestamp }
                .let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).dayOfMonth }
            if (firstDay > FULL_MONTH_START_DAY) return null
        }
        return LastMonthData(
            name = monthName(YearMonth.from(today).minusMonths(1)),
            total = total,
            byThisDay = transactionDao.totalDebitsBetween(start, sameDayLastMonthEnd(today)),
            currentSoFar = currentTotal,
        )
    }

    private fun monthName(month: YearMonth): String = month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    /** End of the day last month that matches [today], or of its last day if it was shorter. */
    private fun sameDayLastMonthEnd(today: LocalDate): Long =
        today.minusMonths(1).plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1

    private suspend fun loadNarrativeAndAnomalies(
        today: LocalDate,
        curStart: Long,
        curEnd: Long,
        monthTotal: Double,
        canCompare: Boolean,
        categoryBreakdown: List<CategorySpend>,
        subscriptions: List<SubscriptionDetector.Subscription>,
    ) {
        val fixedMerchants = subscriptions.mapTo(HashSet()) { it.merchantName }
        val thisMonth = transactionDao.debitsBetween(curStart, curEnd)
        val isFirstMonth = transactionDao.totalDebitsBetween(0L, curStart - 1) <= 0

        // Nothing spent yet this month means there is nothing to say.
        val topCategory = categoryBreakdown.firstOrNull()
        if (topCategory == null) {
            narratedFacts = null
            _uiState.update { it.copy(movers = CategoryMovers(), spendingNarrative = null) }
        } else {
            val (prevStart, _) = DeterministicMathEngine.monthRange(curStart - 1L)
            val movers = if (!canCompare) CategoryMovers() else findCategoryMovers(
                current = thisMonth,
                previous = transactionDao.debitsBetween(prevStart, sameDayLastMonthEnd(today)),
                categoryNames = categoryDao.getAllOnce().associate { it.id to it.name },
                fixedMerchants = fixedMerchants,
            )
            _uiState.update { it.copy(movers = movers) }
            // In the first month, average only over the days since tracking began.
            val firstDay = if (!isFirstMonth) 1 else thisMonth.minOfOrNull { it.timestamp }
                ?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).dayOfMonth } ?: 1
            val daysTracked = (today.dayOfMonth - firstDay + 1).coerceAtLeast(1)
            fun CategoryMove.toFact() = CategoryChange(categoryName, Formatters.moneyWhole(abs(change)))
            val facts = SpendingFacts(
                previousMonth = monthName(YearMonth.from(today).minusMonths(1)),
                rise = movers.rise?.toFact(),
                fall = movers.fall?.toFact(),
                topCategoryName = topCategory.categoryName,
                topCategoryAmount = Formatters.moneyWhole(topCategory.totalAmount),
                dailyAverage = Formatters.moneyWhole(monthTotal / daysTracked),
            )
            // The model is slow, so only ask again when the facts have changed.
            if (facts != narratedFacts) {
                try {
                    val narrative = narrativeGenerator.generateSpendingSummary(facts)
                    currentCoroutineContext().ensureActive()
                    narratedFacts = facts
                    _uiState.update { it.copy(spendingNarrative = narrative) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Narrative generation is optional; continue without it
                }
            }
        }

        // Detect anomalies
        try {
            // Rent and other known recurring payments are large every month, not unusual.
            val anomalies = anomalyDetector.detect().filter {
                // Every merchant is new in the first month, so those alerts would be noise.
                it.merchantName !in fixedMerchants && !(isFirstMonth && it.severity == AnomalySeverity.LOW)
            }
            _uiState.update { it.copy(anomalies = anomalies) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Anomaly detection is optional; continue without it
        }
    }

    fun submitQuery(question: String) {
        if (question.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isQueryLoading = true, queryError = null) }
            try {
                val plan = textToSQLTranslator.translateToSQL(question)
                if (plan == null) {
                    _uiState.update {
                        it.copy(
                            isQueryLoading = false,
                            queryError = "I didn't get that. Try a name or category, like \"swiggy\" or \"food last month\".",
                        )
                    }
                    return@launch
                }
                val result = textToSQLTranslator.executePlan(plan)
                _uiState.update {
                    it.copy(
                        isQueryLoading = false,
                        queryResult = result,
                        queryError = null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isQueryLoading = false,
                        queryError = "Query failed: ${e.message}",
                    )
                }
            }
        }
    }

    fun clearQueryResult() {
        _uiState.update { it.copy(queryResult = null, queryError = null) }
    }

    /**
     * Records the filter Home should apply. The caller navigates; Home reads
     * this on arrival. See [DeepLinkCoordinator] for why this cannot just be a
     * direct call into HomeViewModel.
     */
    fun requestDeepLink(type: DeepLinkType, value: String) {
        deepLinkCoordinator.request(type, value)
    }

    private companion object {
        const val REFRESH_DEBOUNCE_MS = 400L

        /** A first payment later than this means tracking began partway through the month. */
        const val FULL_MONTH_START_DAY = 3
    }
}
