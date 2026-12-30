package com.expensetracker.ui.insights

import com.expensetracker.core.database.dao.CategorySpend
import com.expensetracker.insights.AnomalyItem
import com.expensetracker.insights.NarrativeResult
import com.expensetracker.insights.QueryResult

data class InsightsUiState(
    val isLoading: Boolean = true,
    val lastMonth: LastMonthData? = null,
    val categoryBreakdown: List<CategorySpend> = emptyList(),
    val topMerchants: List<TopMerchantData> = emptyList(),
    val subscriptions: List<SubscriptionDetector.Subscription> = emptyList(),
    // Phase 5 additions
    val spendingNarrative: NarrativeResult? = null,
    val movers: CategoryMovers = CategoryMovers(),
    val anomalies: List<AnomalyItem> = emptyList(),
    val queryResult: QueryResult? = null,
    val isQueryLoading: Boolean = false,
    val queryError: String? = null,
)

data class LastMonthData(
    val name: String,
    val total: Double,
    /** Last month's spend up to the same day of the month as today. */
    val byThisDay: Double,
    /** This month's spend so far. */
    val currentSoFar: Double,
)

data class TopMerchantData(
    val merchantName: String,
    val totalAmount: Double,
    val txnCount: Int,
)
