package com.expensetracker.ui.insights

import com.expensetracker.core.database.dao.TransactionDao.DebitTransaction
import kotlin.math.abs

/** Change in one category's spend against the same days of last month; negative means less. */
data class CategoryMove(val categoryName: String, val change: Double)

data class CategoryMovers(val rise: CategoryMove? = null, val fall: CategoryMove? = null)

private const val MIN_CHANGE = 100.0

/**
 * The categories that rose and fell most. [fixedMerchants] (rent, subscriptions) are
 * left out: they cost the same, and paying one a day later would look like a big change.
 */
fun findCategoryMovers(
    current: List<DebitTransaction>,
    previous: List<DebitTransaction>,
    categoryNames: Map<Long, String>,
    fixedMerchants: Set<String>,
): CategoryMovers {
    // With nothing to compare against, everything would count as a rise.
    if (previous.isEmpty()) return CategoryMovers()

    fun totals(debits: List<DebitTransaction>) = debits
        .filter { it.merchantName !in fixedMerchants }
        .groupBy { it.categoryId }
        .mapValues { (_, list) -> list.sumOf { it.amount } }

    val now = totals(current)
    val before = totals(previous)
    val moves = (now.keys + before.keys).mapNotNull { id ->
        categoryNames[id]?.let { CategoryMove(it, (now[id] ?: 0.0) - (before[id] ?: 0.0)) }
    }.filter { abs(it.change) >= MIN_CHANGE }
    return CategoryMovers(
        rise = moves.filter { it.change > 0 }.maxByOrNull { it.change },
        fall = moves.filter { it.change < 0 }.minByOrNull { it.change },
    )
}
