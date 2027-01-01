package com.expensetracker.ui.home

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expensetracker.core.database.entity.TransactionEntity
import com.expensetracker.core.math.DeterministicMathEngine
import com.expensetracker.core.model.Category
import com.expensetracker.core.model.ConfidenceTier
import com.expensetracker.core.model.SourceType
import com.expensetracker.core.model.Transaction
import com.expensetracker.core.model.TransactionType
import com.expensetracker.data.repository.CategoryRepository
import com.expensetracker.data.repository.TransactionRepository
import com.expensetracker.insights.DeepLinkCoordinator
import com.expensetracker.insights.DeepLinkType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val transactions: List<Transaction> = emptyList(),
    val monthSummary: DeterministicMathEngine.MonthSpendSummary? = null,
    val categories: List<Category> = emptyList(),
    val searchQuery: String = "",
    val selectedCategoryId: Long? = null,
    val isLoading: Boolean = true,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val deepLinkCoordinator: DeepLinkCoordinator,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val searchTextState = mutableStateOf("")
    private val selectedCategoryId = MutableStateFlow<Long?>(null)

    init {
        // Insights cannot set these directly - it lives on a different back
        // stack entry with its own ViewModel - so it leaves the request here
        // and Home applies it on arrival.
        viewModelScope.launch {
            deepLinkCoordinator.pending.collect { request ->
                if (request == null) return@collect
                applyDeepLink(request)
                deepLinkCoordinator.consume()
            }
        }
        // A custom category can be deleted while Home is filtered by it; fall
        // back to "All" instead of showing an empty feed.
        viewModelScope.launch {
            categoryRepository.observeAll().collect { categories ->
                val selected = selectedCategoryId.value
                if (selected != null && categories.none { it.id == selected }) {
                    selectedCategoryId.value = null
                }
            }
        }
    }

    private suspend fun applyDeepLink(request: DeepLinkCoordinator.Request) {
        when (request.type) {
            DeepLinkType.MERCHANT -> {
                selectedCategoryId.value = null
                setSearchQuery(request.value)
            }
            DeepLinkType.CATEGORY -> {
                setSearchQuery("")
                selectedCategoryId.value = categoryRepository.getByName(request.value)?.id
            }
            // Home filters by merchant text and category only; there is no
            // date-range filter to target, so this would be a silent no-op.
            // Nothing currently emits a DATE_RANGE claim.
            DeepLinkType.DATE_RANGE -> Unit
        }
    }

    /**
     * Raw text of the search field. The TextField binds to this directly:
     * routing keystrokes through the combined [uiState] (which waits on a DB
     * query) lags the field behind the IME, dropping characters mid-typing.
     * Compose state rather than a flow, because even collecting a flow is late
     * enough for fast typing to land out of order.
     */
    val searchText: State<String> get() = searchTextState

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<HomeUiState> = combine(
        combine(
            searchQuery
                .map { it.trim() }
                .distinctUntilChanged()
                .debounce { if (it.isEmpty()) 0L else SEARCH_DEBOUNCE_MS },
            selectedCategoryId,
        ) { query, categoryId -> query to categoryId }
            .flatMapLatest { (query, categoryId) ->
                transactionRepository.observeFiltered(
                    search = query.takeIf { it.isNotBlank() },
                    categoryId = categoryId,
                )
            },
        transactionRepository.observeMonthSummary(),
        categoryRepository.observeAll(),
        searchQuery,
        selectedCategoryId,
    ) { transactions, summary, categories, query, categoryId ->
        HomeUiState(
            transactions = transactions,
            monthSummary = summary,
            categories = categories,
            searchQuery = query,
            selectedCategoryId = categoryId,
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun setSearchQuery(query: String) {
        searchTextState.value = query
        searchQuery.value = query
    }

    fun setCategoryFilter(categoryId: Long?) {
        selectedCategoryId.value = categoryId
    }

    fun updateCategory(transactionId: Long, categoryId: Long) {
        viewModelScope.launch {
            transactionRepository.updateCategory(transactionId, categoryId)
            categoryRepository.incrementUsage(categoryId)
        }
    }

    fun updateAmount(transactionId: Long, amount: Double) {
        if (amount <= 0.0) return
        viewModelScope.launch {
            transactionRepository.updateAmount(transactionId, amount)
        }
    }

    fun deleteTransaction(transactionId: Long) {
        viewModelScope.launch {
            transactionRepository.deleteById(transactionId)
        }
    }

    fun addManualTransaction(
        amount: Double,
        merchant: String,
        categoryId: Long,
        txnType: TransactionType,
        timestamp: Long,
    ) {
        viewModelScope.launch {
            transactionRepository.insertFromExtraction(
                TransactionEntity(
                    amount = amount,
                    currency = "INR",
                    txnType = txnType.dbValue,
                    merchantName = merchant,
                    cleanPayee = merchant,
                    categoryId = categoryId,
                    timestamp = timestamp,
                    sourcePackage = "MANUAL",
                    sourceType = SourceType.MANUAL_ENTRY.dbValue,
                    rawNotificationText = "",
                    confidenceScore = 1.0f,
                    confidenceTier = ConfidenceTier.MANUAL.dbValue,
                    needsClarification = false,
                    isClarified = true,
                    dedupHash = null,
                    mergedFromDualSource = false,
                    accountReference = null,
                    createdAt = timestamp,
                )
            )
            categoryRepository.incrementUsage(categoryId)
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 250L
    }
}
