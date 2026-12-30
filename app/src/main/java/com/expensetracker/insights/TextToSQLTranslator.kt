package com.expensetracker.insights

import android.util.Log
import com.expensetracker.core.common.Formatters
import com.expensetracker.core.database.dao.TransactionDao
import com.expensetracker.core.database.dao.CategorySpend
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * FR-INSIGHT-04: On-Device Natural Language Spend Q&A (Text-to-SQL).
 * Translates user questions into parameterized SQL queries.
 * The SLM does NOT perform math — SQLite handles all arithmetic.
 */
class TextToSQLTranslator(
    private val transactionDao: TransactionDao,
    private val categoryDao: com.expensetracker.core.database.dao.CategoryDao,
) {

    /**
     * Translates a natural language question to an executable query plan.
     * Returns null if the question cannot be translated.
     */
    suspend fun translateToSQL(question: String): QueryPlan? {
        val normalized = question.lowercase().trim()
        return matchKnownPattern(normalized)
    }

    /**
     * Executes a QueryPlan and returns the formatted result.
     */
    suspend fun executePlan(plan: QueryPlan): QueryResult {
        return try {
            val result = plan.execute(transactionDao)
            QueryResult(
                answer = result,
                rawValue = plan.numericValue,
                rowCount = 1,
                queryDescription = plan.description,
            )
        } catch (e: Exception) {
            Log.e(TAG, "Query execution failed", e)
            QueryResult(
                answer = "Sorry, I couldn't process that query.",
                rawValue = 0.0,
                rowCount = 0,
                queryDescription = plan.description,
            )
        }
    }

    private fun matchKnownPattern(rawQuestion: String): QueryPlan? {
        val question = rawQuestion.trimEnd('?', '.', '!', ' ')
        // Without a period every question means this month, not "no answer".
        val period: DateWindow = QueryPeriod.entries.firstOrNull { question.contains(it.pattern) }
            ?: NamedMonth.find(question)
            ?: QueryPeriod.THIS_MONTH

        // "How much did I earn / receive this month?" - credits, not spend.
        if (question.contains(Regex("""\b(?:earn|earned|earning|earnings|receive|received|income|credited|got paid)\b"""))) {
            return QueryPlan.earned(period)
        }

        // "How much did I spend on {merchant|category} [period]?"
        val spendOn = Regex(
            """(?:how much|spend|spent|paid|pay)\b.*?\b(?:on|at|for)\s+(.+)$""",
        ).find(question)
        if (spendOn != null) {
            val target = stripPeriod(spendOn.groupValues[1])
            if (target.isNotEmpty() && target !in PERIOD_WORDS) {
                return QueryPlan.spendOn(target, period)
            }
        }

        // "How much did I spend this month?" / "total spending this week"
        if (question.contains(Regex("""(?:total|how much).*(?:spend|spent)"""))) {
            return QueryPlan.total(period)
        }

        // "How many transactions this month?"
        if (question.contains(Regex("""(?:how many|count).*(?:transaction|txn|order|payment)"""))) {
            return QueryPlan.count(period)
        }

        // "What category did I spend most on?"
        if (question.contains(Regex("""(?:which|what)\s+category.*(?:most|highest|biggest|top)""", RegexOption.IGNORE_CASE))) {
            return QueryPlan.topCategory(period)
        }

        // "What's my biggest expense?"
        if (question.contains(Regex("""(?:biggest|largest|highest).*(?:expense|spend|transaction|payment)""", RegexOption.IGNORE_CASE))) {
            return QueryPlan.largestTransaction(period)
        }

        // Plain search: "swiggy", "food last month", "show my uber spending".
        val words = stripPeriod(question).split(Regex("""\s+""")).filter { it.isNotEmpty() }
        if (words.any { it.replace("'s", "") in QUESTION_WORDS }) return null
        val target = words.filter { it !in FILLER_WORDS }.joinToString(" ")
        return if (target.isNotEmpty()) QueryPlan.spendOn(target, period) else QueryPlan.total(period)
    }

    private fun stripPeriod(text: String): String =
        text.replace(PERIOD_PHRASE, " ").replace(NamedMonth.PATTERN, " ").replace(Regex("""\s+"""), " ").trim()

    companion object {
        private const val TAG = "TextToSQLTranslator"

        /** Captures that are a period, not a merchant: "spend for the month". */
        private val PERIOD_WORDS = setOf("the month", "the week", "month", "week")

        /** Period phrase to strip from a search target: "food this week". */
        private val PERIOD_PHRASE =
            Regex("""\b(?:(?:in|for|during)\s+)?(?:(?:this|current|last|past)\s+(?:week|month|year)|today|yesterday)\b""")

        /** A question none of the patterns understood, so not a merchant name either. */
        private val QUESTION_WORDS =
            setOf("what", "who", "when", "where", "why", "how", "which", "is", "are", "can", "could", "should", "will", "do", "does")

        /** Words around a plain search that are not part of the name. */
        private val FILLER_WORDS = setOf(
            "show", "me", "my", "i", "total", "all", "spend", "spends", "spent", "spending", "expense", "expenses",
            "payment", "payments", "transaction", "transactions", "on", "at", "for", "to", "in", "the", "money",
        )
    }
}

/** Time window a question asks about; ranges are in the device's local zone. */
interface DateWindow {
    /** Reads naturally after an amount: "this month", "in October". */
    val label: String

    fun range(now: ZonedDateTime = ZonedDateTime.now()): Pair<Long, Long>
}

/** Inclusive millisecond bounds for [from, until). */
private fun millisBetween(from: LocalDate, until: LocalDate, zone: ZoneId): Pair<Long, Long> =
    from.atStartOfDay(zone).toInstant().toEpochMilli() to until.atStartOfDay(zone).toInstant().toEpochMilli() - 1L

/** "in October": the most recent October that has started. */
data class NamedMonth(val month: Month) : DateWindow {
    override val label = "in ${month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}"

    override fun range(now: ZonedDateTime): Pair<Long, Long> {
        val year = if (month > now.month) now.year - 1 else now.year
        val from = LocalDate.of(year, month, 1)
        return millisBetween(from, from.plusMonths(1), now.zone)
    }

    companion object {
        // Needs "in/for/during" so a name like "May" or "March" is not read as a date.
        val PATTERN = Regex(
            """\b(?:in|for|during)\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|""" +
                """aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\b""",
        )

        fun find(question: String): NamedMonth? {
            val prefix = PATTERN.find(question)?.groupValues?.get(1)?.take(3) ?: return null
            return NamedMonth(Month.entries.first { it.name.lowercase().startsWith(prefix) })
        }
    }
}

enum class QueryPeriod(override val label: String, val pattern: Regex) : DateWindow {
    TODAY("today", Regex("""\btoday\b""")),
    THIS_WEEK("this week", Regex("""\b(?:this|current)\s+week\b""")),
    LAST_WEEK("last week", Regex("""\b(?:last|past)\s+week\b""")),
    YESTERDAY("yesterday", Regex("""\byesterday\b""")),
    THIS_YEAR("this year", Regex("""\b(?:this|current)\s+year\b""")),
    LAST_YEAR("last year", Regex("""\b(?:last|past)\s+year\b""")),
    LAST_MONTH("last month", Regex("""\b(?:last|past)\s+month\b""")),
    THIS_MONTH("this month", Regex("""\b(?:this|current)\s+month\b"""));

    override fun range(now: ZonedDateTime): Pair<Long, Long> {
        val today = now.toLocalDate()
        val weekStart = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        val monthStart = today.withDayOfMonth(1)
        val (from, until) = when (this) {
            TODAY -> today to today.plusDays(1)
            YESTERDAY -> today.minusDays(1) to today
            THIS_YEAR -> today.withDayOfYear(1) to today.withDayOfYear(1).plusYears(1)
            LAST_YEAR -> today.withDayOfYear(1).minusYears(1) to today.withDayOfYear(1)
            THIS_WEEK -> weekStart to weekStart.plusWeeks(1)
            LAST_WEEK -> weekStart.minusWeeks(1) to weekStart
            THIS_MONTH -> monthStart to monthStart.plusMonths(1)
            LAST_MONTH -> monthStart.minusMonths(1) to monthStart
        }
        return millisBetween(from, until, now.zone)
    }
}

/**
 * A parameterized query plan with formatting.
 */
data class QueryPlan(
    val description: String,
    val numericValue: Double = 0.0,
    val execute: suspend (TransactionDao) -> String,
) {
    companion object {
        fun spendOn(target: String, period: DateWindow): QueryPlan {
            val (start, end) = period.range()
            val label = period.label
            return QueryPlan(
                description = "Total spent on $target $label",
                execute = { dao ->
                    // A category ("food" -> "Food & Dining") beats a merchant
                    // substring match, which would answer ₹0 for category questions.
                    // An exact name wins over a word prefix, so a custom "Health"
                    // is not answered with "Health & Medical".
                    val breakdown = dao.categoryBreakdown(start, end)
                    val category = breakdown.firstOrNull { it.categoryName.equals(target, ignoreCase = true) }
                        ?: breakdown.firstOrNull { categoryMatches(it.categoryName, target) }
                    if (category != null) {
                        "${Formatters.moneyWhole(category.totalAmount)} spent on ${category.categoryName} $label"
                    } else {
                        val value = dao.spendByMerchant(target, start, end)
                        if (value > 0) "${Formatters.moneyWhole(value)} spent on $target $label"
                        else "No payments found for \"$target\" $label"
                    }
                },
            )
        }

        /** Whole name, or any word of it ("food", "bills", "health") as a prefix. */
        internal fun categoryMatches(categoryName: String, target: String): Boolean {
            if (categoryName.equals(target, ignoreCase = true)) return true
            if (target.length < 3) return false
            return categoryName.split(Regex("""[^\p{L}]+"""))
                .any { word -> word.length >= 3 && word.startsWith(target, ignoreCase = true) }
        }

        fun earned(period: DateWindow): QueryPlan {
            val (start, end) = period.range()
            return QueryPlan(
                description = "Total received ${period.label}",
                execute = { dao ->
                    val value = dao.sumCreditsBetween(start, end)
                    "${Formatters.moneyWhole(value)} received ${period.label}"
                },
            )
        }

        fun total(period: DateWindow): QueryPlan {
            val (start, end) = period.range()
            return QueryPlan(
                description = "Total spend ${period.label}",
                execute = { dao ->
                    val value = dao.totalDebitsBetween(start, end)
                    "${Formatters.moneyWhole(value)} spent ${period.label}"
                },
            )
        }

        fun count(period: DateWindow): QueryPlan {
            val (start, end) = period.range()
            return QueryPlan(
                description = "Transaction count ${period.label}",
                execute = { dao ->
                    val count = dao.debitCountBetween(start, end)
                    "$count transactions ${period.label}"
                },
            )
        }

        fun topCategory(period: DateWindow): QueryPlan {
            val (start, end) = period.range()
            return QueryPlan(
                description = "Top category spend",
                execute = { dao ->
                    val breakdown = dao.categoryBreakdown(start, end)
                    val top = breakdown.maxByOrNull { it.totalAmount }
                    if (top == null) {
                        "No spending recorded ${period.label}"
                    } else {
                        "${top.categoryName} is your top category ${period.label} at ${Formatters.moneyWhole(top.totalAmount)}"
                    }
                },
            )
        }

        fun largestTransaction(period: DateWindow): QueryPlan {
            val (start, end) = period.range()
            return QueryPlan(
                description = "Largest single transaction",
                execute = { dao ->
                    val value = dao.maxDebitBetween(start, end)
                    "${Formatters.moneyWhole(value)} is your largest transaction ${period.label}"
                },
            )
        }
    }
}

data class QueryResult(
    val answer: String,
    val rawValue: Double,
    val rowCount: Int,
    val queryDescription: String,
)
