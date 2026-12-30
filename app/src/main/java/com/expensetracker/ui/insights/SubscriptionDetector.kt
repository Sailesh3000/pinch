package com.expensetracker.ui.insights

import com.expensetracker.core.database.dao.MerchantPayment
import com.expensetracker.ingestion.UNKNOWN_MERCHANT
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Finds payments that really repeat: rent, subscriptions, SIPs, EMIs.
 *
 * A merchant counts only if its recent payments are a similar amount, arrive on
 * a regular monthly-to-yearly rhythm, and have not stopped. Places visited often
 * (food delivery, cabs) fail the amount or rhythm check.
 */
@Singleton
class SubscriptionDetector @Inject constructor() {

    /** [days] is the range of gaps, wide enough for weekends and short months. */
    enum class Cadence(val label: String, val months: Int, internal val days: IntRange) {
        MONTHLY("Monthly", 1, 24..37),
        TWO_MONTHLY("Every 2 months", 2, 54..67),
        QUARTERLY("Quarterly", 3, 82..99),
        HALF_YEARLY("Every 6 months", 6, 172..194),
        YEARLY("Yearly", 12, 350..380),
    }

    data class Subscription(
        val merchantName: String,
        /** Latest payment, so a price rise shows straight away. */
        val amount: Double,
        val cadence: Cadence,
        val nextDue: Long,
    ) {
        val monthlyCost: Double get() = amount / cadence.months
    }

    /** Active recurring payments, soonest due first. */
    fun detect(payments: List<MerchantPayment>, now: Long = System.currentTimeMillis()): List<Subscription> =
        payments
            .filter { it.merchantName != UNKNOWN_MERCHANT }
            .groupBy { it.merchantName }
            .mapNotNull { (merchant, list) -> detectOne(merchant, list, now) }
            .sortedBy { it.nextDue }

    private fun detectOne(merchant: String, payments: List<MerchantPayment>, now: Long): Subscription? {
        if (payments.size < MIN_PAYMENTS) return null
        val recent = payments.sortedBy { it.timestamp }.takeLast(RECENT_PAYMENTS)

        val typical = recent.map { it.amount }.median()
        if (recent.any { abs(it.amount - typical) > typical * AMOUNT_TOLERANCE }) return null

        val gaps = recent.zipWithNext { a, b -> (b.timestamp - a.timestamp) / DAY_MS.toDouble() }
        val typicalGap = gaps.median()
        val cadence = Cadence.entries.firstOrNull { typicalGap.toInt() in it.days } ?: return null
        // Allow the odd skipped or extra payment, but most gaps must fit the rhythm.
        val regular = gaps.count { it.toInt() in cadence.days }
        if (regular < ceil(gaps.size * REGULAR_SHARE)) return null

        val last = recent.last()
        val nextDue = last.timestamp + (typicalGap * DAY_MS).toLong()
        val graceDays = (typicalGap / 2).coerceAtMost(MAX_GRACE_DAYS)
        if (now > nextDue + (graceDays * DAY_MS).toLong()) return null // stopped or cancelled

        return Subscription(merchant, last.amount, cadence, nextDue)
    }

    private fun List<Double>.median(): Double {
        val sorted = sorted()
        val mid = size / 2
        return if (size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    private companion object {
        val DAY_MS = TimeUnit.DAYS.toMillis(1)
        const val MIN_PAYMENTS = 3
        const val RECENT_PAYMENTS = 6
        const val AMOUNT_TOLERANCE = 0.2
        const val REGULAR_SHARE = 2.0 / 3.0
        const val MAX_GRACE_DAYS = 30.0
    }
}
