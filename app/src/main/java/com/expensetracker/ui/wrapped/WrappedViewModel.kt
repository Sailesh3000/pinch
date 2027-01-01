package com.expensetracker.ui.wrapped

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expensetracker.core.database.dao.TransactionDao
import com.expensetracker.ingestion.UNKNOWN_MERCHANT
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A spending "persona" picked from the year's top category. */
data class Persona(val title: String, val emoji: String, val line: String)

/** Share of payments made in one part of the day. */
data class DayPart(val label: String, val share: Int, val isTop: Boolean)

data class MonthTotal(val month: YearMonth, val total: Double)

/**
 * Year-in-review facts for the Wrapped story. Deliberately only year-level
 * stats that the Insights tab does not already show (no category donut, no
 * monthly bar chart, no top-5 merchant list).
 */
/**
 * The year Wrapped covers right now, or null out of season. It runs in December
 * (this year) and January (the year that just ended).
 */
fun wrappedSeasonYear(today: LocalDate = LocalDate.now()): Int? = when (today.month) {
    Month.DECEMBER -> today.year
    Month.JANUARY -> today.year - 1
    else -> null
}

/** Inclusive millisecond bounds of [year]. */
internal fun yearRange(year: Int, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> =
    LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli() to
        LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli() - 1

data class WrappedStats(
    val totalSpent: Double,
    val paymentCount: Int,
    val perDay: Double,
    val topCategoryName: String?,
    val topCategoryShare: Int,
    val persona: Persona,
    val topMerchant: String?,
    val topMerchantVisits: Int,
    val topMerchantTotal: Double,
    val busiestDay: DayOfWeek?,
    val busiestDayShare: Int,
    val timeHabit: String,
    val timeHabitLine: String,
    val splurgeMerchant: String?,
    val splurgeAmount: Double,
    val splurgeDate: Long,
    val wildestMonth: MonthTotal?,
    val calmestMonth: MonthTotal?,
    val distinctPlaces: Int,
    val longestNoSpendStreak: Int,
    val averagePayment: Double,
    /** Spend per weekday, Monday first. */
    val dayTotals: List<Double>,
    val dayParts: List<DayPart>,
    val topCategoryIconKey: String? = null,
    val topCategoryColorHex: String? = null,
)

data class WrappedUiState(
    val isLoading: Boolean = true,
    val year: Int = LocalDate.now().year,
    val availableYears: List<Int> = emptyList(),
    val stats: WrappedStats? = null,
)

@HiltViewModel
class WrappedViewModel @Inject constructor(
    private val transactionDao: TransactionDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WrappedUiState())
    val uiState: StateFlow<WrappedUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // In January the new year has barely started, so begin at the one that ended.
            val latest = wrappedSeasonYear() ?: LocalDate.now().year
            val years = transactionDao.yearsWithData().filter { it <= latest }
            _uiState.value = _uiState.value.copy(availableYears = years)
            load(years.firstOrNull() ?: latest)
        }
    }

    fun selectYear(year: Int) {
        if (year != _uiState.value.year) viewModelScope.launch { load(year) }
    }

    private suspend fun load(year: Int) {
        _uiState.value = _uiState.value.copy(isLoading = true, year = year)
        val zone = ZoneId.systemDefault()
        val (start, end) = yearRange(year, zone)
        val debits = transactionDao.debitsBetween(start, end)
        val hasEarlierData = _uiState.value.availableYears.any { it < year }
        val topCategory = transactionDao.categoryBreakdown(start, end).firstOrNull()
        // A year of payments means thousands of date conversions: keep it off the main thread.
        val stats = if (debits.isEmpty()) null else withContext(Dispatchers.Default) {
            compute(year, debits, topCategory?.categoryName, topCategory?.totalAmount, zone, hasEarlierData)
                .copy(topCategoryIconKey = topCategory?.iconKey, topCategoryColorHex = topCategory?.colorHex)
        }
        _uiState.value = _uiState.value.copy(isLoading = false, stats = stats)
    }

    companion object {
        fun compute(
            year: Int,
            debits: List<TransactionDao.DebitTransaction>,
            topCategoryName: String?,
            topCategoryTotal: Double?,
            zone: ZoneId,
            hasEarlierData: Boolean,
            today: LocalDate = LocalDate.now(zone),
        ): WrappedStats {
            val total = debits.sumOf { it.amount }
            val times = debits.map { Instant.ofEpochMilli(it.timestamp).atZone(zone) }

            // Only count days Pinch was actually tracking: someone who installed in
            // October did not have a nine-month no-spend streak.
            val spendDays = times.mapTo(HashSet()) { it.toLocalDate() }
            val firstDay = if (hasEarlierData) LocalDate.of(year, 1, 1) else spendDays.min()
            val lastDay = if (today.year == year) today else LocalDate.of(year, 12, 31)
            val days = ChronoUnit.DAYS.between(firstDay, lastDay) + 1

            val name = { d: TransactionDao.DebitTransaction -> d.cleanPayee?.takeIf { it.isNotBlank() } ?: d.merchantName }
            val byMerchant = debits.groupBy(name).filterKeys { it != UNKNOWN_MERCHANT }
            val topByVisits = byMerchant.maxByOrNull { it.value.size }

            val byDay = times.zip(debits).groupBy({ it.first.dayOfWeek }, { it.second.amount })
                .mapValues { it.value.sum() }
            val busiest = byDay.maxByOrNull { it.value }

            val hours = times.map { it.hour }
            val night = hours.count { it >= 21 || it < 5 }
            val morning = hours.count { it in 5..11 }
            val afternoon = hours.count { it in 12..16 }
            val evening = hours.count { it in 17..20 }
            val (habit, habitCount) = listOf(
                "Night owl" to night,
                "Early bird" to morning,
                "Afternoon spender" to afternoon,
                "Evening spender" to evening,
            ).maxBy { it.second }
            val habitPct = pct(habitCount.toDouble(), hours.size.toDouble())
            val habitLine = when (habit) {
                "Night owl" -> "$habitPct% of your payments happened after 9 PM."
                "Early bird" -> "$habitPct% of your payments happened before noon."
                "Afternoon spender" -> "$habitPct% of your payments happened between 12 and 5 PM."
                else -> "$habitPct% of your payments happened between 5 and 9 PM."
            }

            val months = times.zip(debits).groupBy({ YearMonth.from(it.first) }, { it.second.amount })
                .map { MonthTotal(it.key, it.value.sum()) }

            val wildest = months.maxByOrNull { it.total }
            // "Calmest" only compares full months: not the one still running, nor a
            // first month that tracking started partway through. A full month without a
            // single payment counts, at zero.
            val totals = months.associate { it.month to it.total }
            val firstFull = YearMonth.from(firstDay).let { if (firstDay.dayOfMonth > 1) it.plusMonths(1) else it }
            val calmest = generateSequence(firstFull) { it.plusMonths(1) }
                .takeWhile { it <= YearMonth.from(lastDay) }
                .filter { it != YearMonth.from(today) }
                .map { MonthTotal(it, totals[it] ?: 0.0) }
                .minByOrNull { it.total }?.takeIf { it != wildest }

            val splurge = debits.maxBy { it.amount }

            var longest = 0
            var run = 0
            var d = firstDay
            while (!d.isAfter(lastDay)) {
                if (d in spendDays) run = 0 else { run++; if (run > longest) longest = run }
                d = d.plusDays(1)
            }

            return WrappedStats(
                totalSpent = total,
                paymentCount = debits.size,
                perDay = total / days.coerceAtLeast(1L),
                topCategoryName = topCategoryName,
                topCategoryShare = pct(topCategoryTotal ?: 0.0, total),
                persona = personaFor(topCategoryName),
                topMerchant = topByVisits?.key,
                topMerchantVisits = topByVisits?.value?.size ?: 0,
                topMerchantTotal = topByVisits?.value?.sumOf { it.amount } ?: 0.0,
                busiestDay = busiest?.key,
                busiestDayShare = pct(busiest?.value ?: 0.0, total),
                timeHabit = habit,
                timeHabitLine = habitLine,
                splurgeMerchant = name(splurge).takeIf { it != UNKNOWN_MERCHANT },
                splurgeAmount = splurge.amount,
                splurgeDate = splurge.timestamp,
                wildestMonth = wildest,
                calmestMonth = calmest,
                distinctPlaces = byMerchant.size,
                longestNoSpendStreak = longest,
                averagePayment = total / debits.size,
                dayTotals = DayOfWeek.entries.map { byDay[it] ?: 0.0 },
                dayParts = listOf(
                    Triple("Morning", "Early bird", morning),
                    Triple("Afternoon", "Afternoon spender", afternoon),
                    Triple("Evening", "Evening spender", evening),
                    Triple("Night", "Night owl", night),
                ).map { (label, habitName, count) ->
                    DayPart(label, pct(count.toDouble(), hours.size.toDouble()), habitName == habit)
                },
            )
        }

        private fun pct(part: Double, whole: Double): Int =
            if (whole <= 0) 0 else (part / whole * 100).toInt()

        fun personaFor(category: String?): Persona = when (category) {
            "Food & Dining" -> Persona("The Foodie", "🍜", "Good food is never a waste of money.")
            "Groceries" -> Persona("The Home Chef", "🥬", "A well-stocked kitchen, all year long.")
            "Transportation" -> Persona("The Explorer", "🛺", "Always on the move.")
            "Shopping" -> Persona("The Shopaholic", "🛍️", "Add to cart, checkout, repeat.")
            "Bills & Utilities" -> Persona("The Responsible One", "💡", "Bills paid, lights on.")
            "Rent" -> Persona("The Homebody", "🏠", "Home is where most of the money goes.")
            "Entertainment" -> Persona("The Fun Seeker", "🎬", "Life's for living.")
            "Health & Medical" -> Persona("The Wellness Warrior", "💪", "Health first, always.")
            "Investment" -> Persona("The Investor", "📈", "Future you says thanks.")
            "Friend/Transfer" -> Persona("The Generous One", "🤝", "Always there for your people.")
            else -> Persona("The All-Rounder", "✨", "A little bit of everything.")
        }
    }
}
