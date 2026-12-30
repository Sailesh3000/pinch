package com.expensetracker.ingestion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.expensetracker.core.database.dao.CategoryDao
import com.expensetracker.core.database.dao.TransactionDao
import com.expensetracker.core.database.entity.TransactionEntity
import com.expensetracker.data.repository.TransactionRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Debug-only broadcast receiver to test the FULL pipeline (extraction → DB write) from adb:
 *   adb shell am broadcast -n com.expensetracker/.ingestion.DebugPipelineReceiver \
 *     --es title "HDFC Bank" \
 *     --es body "INR 1,250.00 debited from A/c XX4567 at Swiggy on 17-Aug-26. Avl bal: INR 12,345.67"
 *
 * To wipe all test transactions (keeps the downloaded model) send the clear action:
 *   adb shell am broadcast -n com.expensetracker/.ingestion.DebugPipelineReceiver --es action clear
 *
 * To fill the app with ~a year of made-up demo spending (screenshots, promo video,
 * Money Wrapped), send the seed action:
 *   adb shell am broadcast -n com.sailesh.pinch/com.expensetracker.ingestion.DebugPipelineReceiver --es action seed
 */
@AndroidEntryPoint
class DebugPipelineReceiver : BroadcastReceiver() {

    @Inject lateinit var processor: NotificationProcessor
    @Inject lateinit var transactionRepository: TransactionRepository
    @Inject lateinit var transactionDao: TransactionDao
    @Inject lateinit var categoryDao: CategoryDao

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getStringExtra("action") == "clear") {
            val pendingResult = goAsync()
            scope.launch {
                try {
                    transactionRepository.deleteAll()
                    Log.i(TAG, "=== DEBUG CLEAR — all test transactions deleted ===")
                } catch (e: Exception) {
                    Log.e(TAG, "Debug clear failed", e)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }

        if (intent.getStringExtra("action") == "seed") {
            val pendingResult = goAsync()
            scope.launch {
                try {
                    val n = seedDemoData()
                    Log.i(TAG, "=== DEBUG SEED — inserted $n demo transactions ===")
                } catch (e: Exception) {
                    Log.e(TAG, "Debug seed failed", e)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }

        val packageName = intent.getStringExtra("package") ?: "com.android.shell"
        val title = intent.getStringExtra("title") ?: "HDFC Bank"
        val body = intent.getStringExtra("body")
            ?: "INR 1,250.00 debited from A/c XX4567 at Swiggy on 17-Aug-26. Avl bal: INR 12,345.67"

        Log.i(TAG, "=== DEBUG PIPELINE TEST ===")
        Log.i(TAG, "Package: $packageName | Title: $title | Body: $body")

        val pendingResult = goAsync()
        scope.launch {
            try {
                val event = NotificationEvent(
                    packageName = packageName,
                    title = title,
                    body = body,
                    timestamp = System.currentTimeMillis(),
                    notificationKey = "debug_${System.currentTimeMillis()}",
                )
                processor.process(event)
                Log.i(TAG, "=== PIPELINE COMPLETE — transaction saved to DB ===")
            } catch (e: Exception) {
                Log.e(TAG, "Pipeline test failed", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    /** Inserts deterministic fake spending covering the last ~12 months. Fictional data only. */
    private suspend fun seedDemoData(): Int {
        val categoryIds = categoryDao.getAllOnce().associate { it.name to it.id }
        fun cat(name: String) = categoryIds[name] ?: categoryIds.getValue("Uncategorized")

        // merchant, category, min amount, max amount, times per month
        val debits = listOf(
            Triple("Swiggy", "Food & Dining", 180.0 to 650.0) to 8,
            Triple("Zomato", "Food & Dining", 200.0 to 700.0) to 5,
            Triple("Blinkit", "Groceries", 150.0 to 1200.0) to 6,
            Triple("BigBasket", "Groceries", 600.0 to 2400.0) to 2,
            Triple("Uber", "Transportation", 120.0 to 480.0) to 6,
            Triple("Indian Oil", "Transportation", 800.0 to 2000.0) to 2,
            Triple("Amazon", "Shopping", 300.0 to 3500.0) to 3,
            Triple("Myntra", "Shopping", 700.0 to 2800.0) to 1,
            Triple("Airtel", "Bills & Utilities", 599.0 to 599.0) to 1,
            Triple("BESCOM", "Bills & Utilities", 900.0 to 1900.0) to 1,
            Triple("House Rent", "Rent", 18000.0 to 18000.0) to 1,
            Triple("Netflix", "Entertainment", 649.0 to 649.0) to 1,
            Triple("BookMyShow", "Entertainment", 400.0 to 1200.0) to 1,
            Triple("Apollo Pharmacy", "Health & Medical", 150.0 to 900.0) to 1,
            Triple("Zerodha", "Investment", 5000.0 to 5000.0) to 1,
        )
        val rnd = java.util.Random(42)
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.LocalDate.now()
        var count = 0
        for (monthsAgo in 0..11) {
            val month = java.time.YearMonth.from(today).minusMonths(monthsAgo.toLong())
            val lastDay = if (monthsAgo == 0) today.dayOfMonth else month.lengthOfMonth()
            // Festive season (Oct/Nov) spends more - gives Wrapped a clear "biggest month".
            val boost = if (month.monthValue in 10..11) 1.6 else 1.0
            fun ts(day: Int) = month.atDay(day.coerceIn(1, lastDay))
                .atTime(9 + rnd.nextInt(12), rnd.nextInt(60)).atZone(zone).toInstant().toEpochMilli()

            for ((spec, perMonth) in debits) {
                val (merchant, category, range) = spec
                repeat(perMonth) {
                    val raw = range.first + rnd.nextDouble() * (range.second - range.first)
                    val amount = Math.round(raw * (if (range.first == range.second) 1.0 else boost)).toDouble()
                    // Fixed-price items (rent, subscriptions) land on the same day each month.
                    val day = if (range.first == range.second) 2 + Math.floorMod(merchant.hashCode(), 25) else 1 + rnd.nextInt(lastDay)
                    insert(amount, "DEBIT", merchant, cat(category), ts(day))
                    count++
                }
            }
            insert(85000.0, "CREDIT", "Acme Corp Salary", cat("Salary/Income"), ts(1))
            count++
        }
        return count
    }

    private suspend fun insert(amount: Double, type: String, merchant: String, categoryId: Long, timestamp: Long) {
        transactionDao.insert(
            TransactionEntity(
                amount = amount,
                txnType = type,
                merchantName = merchant,
                cleanPayee = merchant,
                categoryId = categoryId,
                timestamp = timestamp,
                sourcePackage = "debug.seed",
                sourceType = "SMS_NOTIFICATION",
                rawNotificationText = "[demo] $type ₹$amount $merchant",
                confidenceScore = 0.95f,
                confidenceTier = "TIER_1_LOCAL_SLM",
                dedupHash = null,
                accountReference = null,
            ),
        )
    }

    companion object {
        private const val TAG = "DebugPipeline"
    }
}
