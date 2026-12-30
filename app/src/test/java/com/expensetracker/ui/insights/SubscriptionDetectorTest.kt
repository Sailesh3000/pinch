package com.expensetracker.ui.insights

import com.expensetracker.core.database.dao.MerchantPayment
import com.expensetracker.ingestion.UNKNOWN_MERCHANT
import com.expensetracker.ui.insights.SubscriptionDetector.Cadence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionDetectorTest {

    private val detector = SubscriptionDetector()
    private val dayMs = 86_400_000L
    private val start = 1_700_000_000_000L

    private fun at(day: Int) = start + day * dayMs

    /** One payment per (day, amount). */
    private fun paid(merchant: String, vararg payments: Pair<Int, Double>) =
        payments.map { (day, amount) -> MerchantPayment(merchant, amount, at(day)) }

    @Test
    fun `detects a monthly subscription`() {
        val sub = detector.detect(paid("Netflix", 0 to 649.0, 31 to 649.0, 61 to 649.0), at(70)).single()
        assertEquals(Cadence.MONTHLY, sub.cadence)
        assertEquals(649.0, sub.monthlyCost, 0.001)
        assertTrue(sub.nextDue in at(91)..at(92))
    }

    @Test
    fun `quarterly and yearly costs are spread per month`() {
        val quarterly = detector.detect(paid("Jio", 0 to 900.0, 90 to 900.0, 181 to 900.0), at(190)).single()
        assertEquals(Cadence.QUARTERLY, quarterly.cadence)
        assertEquals(300.0, quarterly.monthlyCost, 0.001)
        val yearly = detector.detect(paid("Prime", 0 to 1200.0, 365 to 1200.0, 730 to 1200.0), at(740)).single()
        assertEquals(Cadence.YEARLY, yearly.cadence)
        assertEquals(100.0, yearly.monthlyCost, 0.001)
    }

    @Test
    fun `two payments are not enough`() {
        assertTrue(detector.detect(paid("Gym", 0 to 999.0, 30 to 999.0), at(35)).isEmpty())
    }

    @Test
    fun `frequent spending is not recurring`() {
        val swiggy = (0..20).map { MerchantPayment("Swiggy", 300.0, at(it * 4)) }
        assertTrue(detector.detect(swiggy, at(82)).isEmpty())
    }

    @Test
    fun `monthly rhythm with very different amounts is not recurring`() {
        assertTrue(detector.detect(paid("Amazon", 0 to 200.0, 30 to 2500.0, 60 to 640.0), at(62)).isEmpty())
    }

    @Test
    fun `irregular dates that only average to a month are not recurring`() {
        assertTrue(detector.detect(paid("Shop", 0 to 500.0, 1 to 500.0, 60 to 500.0), at(62)).isEmpty())
    }

    @Test
    fun `one skipped month and a small price rise still count`() {
        val sub = detector.detect(
            paid("Rent", 0 to 18_000.0, 30 to 18_000.0, 61 to 18_000.0, 122 to 19_000.0, 152 to 19_000.0),
            at(155),
        ).single()
        assertEquals(19_000.0, sub.amount, 0.001)
    }

    @Test
    fun `stopped subscriptions are hidden, slightly late ones are not`() {
        val payments = paid("Hotstar", 0 to 299.0, 30 to 299.0, 60 to 299.0)
        assertEquals(1, detector.detect(payments, at(97)).size)
        assertTrue(detector.detect(payments, at(120)).isEmpty())
    }

    @Test
    fun `sorted by next due date and unknown payees ignored`() {
        val payments = paid("Later", 5 to 100.0, 35 to 100.0, 65 to 100.0) +
            paid("Sooner", 0 to 100.0, 30 to 100.0, 60 to 100.0) +
            paid(UNKNOWN_MERCHANT, 0 to 100.0, 30 to 100.0, 60 to 100.0)
        assertEquals(listOf("Sooner", "Later"), detector.detect(payments, at(70)).map { it.merchantName })
    }
}
