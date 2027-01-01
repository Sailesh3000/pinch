package com.expensetracker.ui.wrapped

import com.expensetracker.core.database.dao.TransactionDao.DebitTransaction
import com.expensetracker.ingestion.UNKNOWN_MERCHANT
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WrappedStatsTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    private fun debit(date: LocalDate, amount: Double = 100.0, merchant: String = "Swiggy") = DebitTransaction(
        id = 0,
        amount = amount,
        merchantName = merchant,
        cleanPayee = null,
        categoryId = 1,
        timestamp = date.atTime(13, 0).atZone(zone).toInstant().toEpochMilli(),
    )

    private fun stats(debits: List<DebitTransaction>, today: LocalDate, hasEarlierData: Boolean = false) =
        WrappedViewModel.compute(2026, debits, "Food & Dining", 1.0, zone, hasEarlierData, today)

    @Test
    fun `mid-year install does not count untracked months`() {
        val first = LocalDate.of(2026, 10, 1)
        val s = stats((0L..9L).map { debit(first.plusDays(it)) }, today = LocalDate.of(2026, 10, 10))
        assertEquals(0, s.longestNoSpendStreak)
        assertEquals(100.0, s.perDay, 0.001)
    }

    @Test
    fun `year with earlier data counts from january`() {
        val s = stats(listOf(debit(LocalDate.of(2026, 1, 11))), LocalDate.of(2026, 1, 11), hasEarlierData = true)
        assertEquals(10, s.longestNoSpendStreak)
    }

    @Test
    fun `calmest month skips the running month and a partial first month`() {
        val s = stats(
            listOf(
                debit(LocalDate.of(2026, 7, 20), 50.0),
                debit(LocalDate.of(2026, 8, 5), 30_000.0),
                debit(LocalDate.of(2026, 9, 5), 20_000.0),
                debit(LocalDate.of(2026, 10, 1), 150.0),
            ),
            today = LocalDate.of(2026, 10, 2),
        )
        assertEquals(Month.SEPTEMBER, s.calmestMonth?.month?.month)
        assertEquals(Month.AUGUST, s.wildestMonth?.month?.month)
    }

    @Test
    fun `a full month without payments is the calmest`() {
        val s = stats(
            listOf(
                debit(LocalDate.of(2026, 7, 20), 50.0),
                debit(LocalDate.of(2026, 8, 5), 30_000.0),
                debit(LocalDate.of(2026, 10, 5), 20_000.0),
            ),
            today = LocalDate.of(2026, 11, 2),
        )
        assertEquals(Month.SEPTEMBER, s.calmestMonth?.month?.month)
        assertEquals(0.0, s.calmestMonth!!.total, 0.0)
    }

    @Test
    fun `calmest month ignores untracked months and the running one`() {
        val s = stats(
            listOf(debit(LocalDate.of(2026, 9, 20)), debit(LocalDate.of(2026, 10, 5), 900.0)),
            today = LocalDate.of(2026, 11, 2),
        )
        assertNull(s.calmestMonth)
    }

    @Test
    fun `unknown merchant is never the top place`() {
        val day = LocalDate.of(2026, 5, 1)
        val s = stats(List(5) { debit(day, 900.0, UNKNOWN_MERCHANT) } + debit(day), today = day)
        assertEquals("Swiggy", s.topMerchant)
        assertEquals(1, s.distinctPlaces)
        assertNull(s.splurgeMerchant)
    }

    @Test
    fun `wrapped runs in december and january only`() {
        assertEquals(2026, wrappedSeasonYear(LocalDate.of(2026, 12, 1)))
        assertEquals(2026, wrappedSeasonYear(LocalDate.of(2027, 1, 31)))
        assertNull(wrappedSeasonYear(LocalDate.of(2026, 11, 30)))
        assertNull(wrappedSeasonYear(LocalDate.of(2027, 2, 1)))
    }
}
