package com.expensetracker.insights

import com.expensetracker.core.database.dao.CategoryDao
import com.expensetracker.core.database.dao.TransactionDao
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class TextToSQLTranslatorTest {

    private lateinit var translator: TextToSQLTranslator

    private val fakeDao = object : TransactionDao {
        private val debits = mutableListOf<TransactionDao.DebitTransaction>()
        fun addDebit(id: Long, amount: Double, merchant: String, timestamp: Long) {
            debits.add(TransactionDao.DebitTransaction(id, amount, merchant, merchant, 1L, timestamp))
        }

        override suspend fun debitsBetween(start: Long, end: Long) = debits.filter { it.timestamp in start..end }
        override suspend fun merchantFrequency(start: Long, end: Long) = emptyList<TransactionDao.MerchantFrequencyRow>()
        override suspend fun spendByMerchant(merchant: String, start: Long, end: Long) =
            debits.filter { it.merchantName.contains(merchant, true) && it.timestamp in start..end }.sumOf { it.amount }
        override suspend fun totalDebitsBetween(start: Long, end: Long) =
            debits.filter { it.timestamp in start..end }.sumOf { it.amount }
        override suspend fun debitCountBetween(start: Long, end: Long) =
            debits.count { it.timestamp in start..end }
        override suspend fun maxDebitBetween(start: Long, end: Long) =
            debits.filter { it.timestamp in start..end }.maxOfOrNull { it.amount } ?: 0.0

        override suspend fun yearsWithData() = emptyList<Int>()

        // Stubs for unused methods
        override suspend fun insert(entity: com.expensetracker.core.database.entity.TransactionEntity) = 0L
        override fun observeAll() = kotlinx.coroutines.flow.MutableStateFlow(emptyList<com.expensetracker.core.database.dao.TransactionWithCategory>())
        override fun observeFiltered(search: String?, categoryId: Long?) = kotlinx.coroutines.flow.MutableStateFlow(emptyList<com.expensetracker.core.database.dao.TransactionWithCategory>())
        override suspend fun getById(id: Long) = null
        override suspend fun update(entity: com.expensetracker.core.database.entity.TransactionEntity) {}
        override suspend fun deleteById(id: Long) {}
        override suspend fun sumDebitsBetween(start: Long, end: Long) = 0.0
        override suspend fun sumCreditsBetween(start: Long, end: Long) = 0.0
        override suspend fun countBetween(start: Long, end: Long) = 0
        override suspend fun categoryBreakdown(start: Long, end: Long) = emptyList<com.expensetracker.core.database.dao.CategorySpend>()
        override fun observeClarificationCount() = kotlinx.coroutines.flow.MutableStateFlow(0)
        override fun observeClarificationQueue() = kotlinx.coroutines.flow.MutableStateFlow(emptyList<com.expensetracker.core.database.dao.TransactionWithCategory>())
        override suspend fun updateClarificationState(id: Long, needs: Boolean) {}
        override suspend fun markMerged(dedupHash: String) {}
        override suspend fun topCategoriesForMerchant(merchant: String, limit: Int) = emptyList<com.expensetracker.core.database.entity.CategoryEntity>()
        override suspend fun topMerchants(start: Long, end: Long, limit: Int) = emptyList<TransactionDao.TopMerchantRow>()
        override suspend fun repeatMerchantPayments() = emptyList<com.expensetracker.core.database.dao.MerchantPayment>()
        override suspend fun autoResolveExpired(cutoffMillis: Long) = 0
        override suspend fun getAllOnce() = emptyList<com.expensetracker.core.database.dao.TransactionWithCategory>()
        override suspend fun deleteAll() {}
    }

    private val fakeCategoryDao = object : CategoryDao {
        override fun observeAll() = kotlinx.coroutines.flow.MutableStateFlow(emptyList<com.expensetracker.core.database.entity.CategoryEntity>())
        override suspend fun getAllOnce() = emptyList<com.expensetracker.core.database.entity.CategoryEntity>()
        override suspend fun getById(id: Long) = null
        override suspend fun getByName(name: String) = null
        override suspend fun insertAll(entities: List<com.expensetracker.core.database.entity.CategoryEntity>) {}
        override suspend fun incrementUsage(categoryId: Long) {}
        override suspend fun updateAppearance(categoryId: Long, iconKey: String, colorHex: String) {}
        override suspend fun insert(entity: com.expensetracker.core.database.entity.CategoryEntity) = 0L
        override suspend fun renameCustom(categoryId: Long, name: String) {}
        override suspend fun moveTransactions(fromId: Long, toId: Long) {}
        override suspend fun deleteTemplatesFor(categoryId: Long) {}
        override suspend fun deleteCustomRow(categoryId: Long) {}
        override suspend fun deleteAll() {}
    }

    @Before
    fun setup() {
        translator = TextToSQLTranslator(fakeDao, fakeCategoryDao)
    }

    @Test
    fun `translate - merchant spend this month`() = runTest {
        val plan = translator.translateToSQL("How much did I spend on Swiggy this month?")
        assertNotNull(plan)
        assertEquals("Total spent on swiggy this month", plan!!.description)
    }

    @Test
    fun `translate - merchant spend last month`() = runTest {
        val plan = translator.translateToSQL("How much did I spend at Zomato last month?")
        assertNotNull(plan)
        assertEquals("Total spent on zomato last month", plan!!.description)
    }

    @Test
    fun `translate - total spend this month`() = runTest {
        val plan = translator.translateToSQL("How much did I spend this month?")
        assertNotNull(plan)
        assertEquals("Total spend this month", plan!!.description)
    }

    @Test
    fun `translate - transaction count this month`() = runTest {
        val plan = translator.translateToSQL("How many transactions did I make this month?")
        assertNotNull(plan)
        assertEquals("Transaction count this month", plan!!.description)
    }

    @Test
    fun `translate - largest transaction`() = runTest {
        val plan = translator.translateToSQL("What's my biggest expense this month?")
        assertNotNull(plan)
        assertEquals("Largest single transaction", plan!!.description)
    }

    @Test
    fun `translate - unrecognized question returns null`() = runTest {
        val plan = translator.translateToSQL("What's the weather like?")
        assertNull(plan)
    }

    @Test
    fun `translate - merchant without period defaults to this month`() = runTest {
        val plan = translator.translateToSQL("How much on Swiggy?")
        assertNotNull(plan)
        assertEquals("Total spent on swiggy this month", plan!!.description)
        val withVerb = translator.translateToSQL("How much did I spend on Swiggy?")
        assertNotNull(withVerb)
        assertEquals("Total spent on swiggy this month", withVerb!!.description)
    }

    @Test
    fun `translate - pay for merchant`() = runTest {
        val plan = translator.translateToSQL("how much did I pay for netflix last month")
        assertNotNull(plan)
        assertEquals("Total spent on netflix last month", plan!!.description)
    }

    @Test
    fun `translate - earned this month`() = runTest {
        val plan = translator.translateToSQL("How much did I earn this month?")
        assertNotNull(plan)
        assertEquals("Total received this month", plan!!.description)
    }

    @Test
    fun `translate - total spend is not mistaken for a merchant`() = runTest {
        val plan = translator.translateToSQL("Total spending this month")
        assertNotNull(plan)
        assertEquals("Total spend this month", plan!!.description)
    }

    @Test
    fun `translate - placeholder example this week`() = runTest {
        // The ask bar's own hint text; it used to parse "food this week" as a merchant.
        val plan = translator.translateToSQL("How much on food this week?")
        assertNotNull(plan)
        assertEquals("Total spent on food this week", plan!!.description)
    }

    @Test
    fun `translate - total today`() = runTest {
        val plan = translator.translateToSQL("how much did I spend today")
        assertNotNull(plan)
        assertEquals("Total spend today", plan!!.description)
    }

    @Test
    fun `category match - word prefix of seeded names`() {
        assertEquals(true, QueryPlan.categoryMatches("Food & Dining", "food"))
        assertEquals(true, QueryPlan.categoryMatches("Bills & Utilities", "bills"))
        assertEquals(true, QueryPlan.categoryMatches("Shopping", "shopping"))
        assertEquals(false, QueryPlan.categoryMatches("Entertainment", "rent"))
        assertEquals(false, QueryPlan.categoryMatches("Food & Dining", "swiggy"))
    }

    @Test
    fun `period ranges - week starts monday, last week precedes it`() {
        val wed = java.time.ZonedDateTime.of(2026, 11, 11, 15, 0, 0, 0, java.time.ZoneId.of("Asia/Kolkata"))
        val (start, end) = QueryPeriod.THIS_WEEK.range(wed)
        val mon = java.time.ZonedDateTime.of(2026, 11, 9, 0, 0, 0, 0, wed.zone).toInstant().toEpochMilli()
        assertEquals(mon, start)
        assertEquals(mon + 7 * 86_400_000L - 1, end)
        assertEquals(mon - 1, QueryPeriod.LAST_WEEK.range(wed).second)
    }

    @Test
    fun `translate - case insensitive`() = runTest {
        val plan = translator.translateToSQL("HOW MUCH DID I SPEND ON SWIGGY THIS MONTH?")
        assertNotNull(plan)
        assertEquals("Total spent on swiggy this month", plan!!.description)
    }

    private suspend fun describe(q: String) = translator.translateToSQL(q)?.description

    @Test
    fun `plain search - merchant or category without a sentence`() = runTest {
        assertEquals("Total spent on swiggy this month", describe("Swiggy"))
        assertEquals("Total spent on food last month", describe("food last month"))
        assertEquals("Total spent on uber this year", describe("show my uber spending this year"))
        assertEquals("Total spent on house rent this month", describe("house rent"))
        assertEquals("Total spend yesterday", describe("yesterday"))
    }

    @Test
    fun `named month is not answered with this month`() = runTest {
        assertEquals("Total spend in October", describe("how much did I spend in october"))
        assertEquals("Total spent on swiggy in October", describe("how much on swiggy in oct?"))
        val zone = java.time.ZoneId.of("Asia/Kolkata")
        val now = java.time.ZonedDateTime.of(2027, 1, 5, 10, 0, 0, 0, zone)
        val start = NamedMonth(java.time.Month.OCTOBER).range(now).first
        assertEquals(java.time.LocalDate.of(2026, 10, 1).atStartOfDay(zone).toInstant().toEpochMilli(), start)
    }
}
