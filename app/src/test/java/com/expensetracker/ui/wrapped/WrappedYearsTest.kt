package com.expensetracker.ui.wrapped

import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.expensetracker.core.database.AppDatabase
import com.expensetracker.core.database.SeedData
import com.expensetracker.core.database.entity.TransactionEntity
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Runs the year picker's query against a real Room database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class WrappedYearsTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `years with only credits are not offered`() = runBlocking {
        db.categoryDao().insertAll(SeedData.defaultCategories())
        insert(2024, "CREDIT")
        insert(2025, "DEBIT")
        insert(2026, "CREDIT")
        insert(2026, "DEBIT")
        assertEquals(listOf(2026, 2025), db.transactionDao().yearsWithData())
    }

    private suspend fun insert(year: Int, type: String) {
        db.transactionDao().insert(
            TransactionEntity(
                amount = 100.0,
                txnType = type,
                merchantName = "Swiggy",
                cleanPayee = null,
                categoryId = db.categoryDao().getByName("Food & Dining")!!.id,
                timestamp = LocalDate.of(year, 6, 15).atTime(12, 0)
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                sourcePackage = "test",
                sourceType = "APP_NOTIFICATION",
                rawNotificationText = "test",
                confidenceScore = 0.9f,
                confidenceTier = "TIER_1_LOCAL_SLM",
                dedupHash = null,
                accountReference = null,
            )
        )
    }
}
