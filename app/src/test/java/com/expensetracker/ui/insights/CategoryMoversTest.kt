package com.expensetracker.ui.insights

import com.expensetracker.core.database.dao.TransactionDao.DebitTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryMoversTest {

    private val names = mapOf(1L to "Food", 2L to "Shopping", 3L to "Rent")

    private fun debit(category: Long, amount: Double, merchant: String = "Shop") =
        DebitTransaction(0, amount, merchant, null, category, 0L)

    @Test
    fun `finds the biggest rise and fall`() {
        val movers = findCategoryMovers(
            current = listOf(debit(1, 500.0), debit(2, 3000.0)),
            previous = listOf(debit(1, 1500.0), debit(2, 1000.0)),
            categoryNames = names,
            fixedMerchants = emptySet(),
        )
        assertEquals(CategoryMove("Shopping", 2000.0), movers.rise)
        assertEquals(CategoryMove("Food", -1000.0), movers.fall)
    }

    @Test
    fun `rent paid a few days later is not a fall`() {
        val movers = findCategoryMovers(
            current = listOf(debit(1, 520.0)),
            previous = listOf(debit(1, 500.0), debit(3, 18_000.0, "Landlord")),
            categoryNames = names,
            fixedMerchants = setOf("Landlord"),
        )
        assertNull(movers.fall)
        assertNull("small changes are noise", movers.rise)
    }

    @Test
    fun `no last month means no movers`() {
        assertEquals(CategoryMovers(), findCategoryMovers(listOf(debit(1, 900.0)), emptyList(), names, emptySet()))
    }
}
