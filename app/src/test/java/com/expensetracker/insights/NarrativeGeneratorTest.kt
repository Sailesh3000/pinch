package com.expensetracker.insights

import com.expensetracker.extraction.DeterministicRegexExtractor
import com.expensetracker.extraction.ExtractorChain
import com.expensetracker.extraction.GeminiNanoExtractor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NarrativeGeneratorTest {

    private lateinit var generator: NarrativeGenerator

    @Before
    fun setup() {
        generator = NarrativeGenerator(
            ExtractorChain(
                nanoExtractor = GeminiNanoExtractor(),
                regexExtractor = DeterministicRegexExtractor(),
            )
        )
    }

    @Test
    fun `generateSpendingSummary - fallback returns valid narrative`() = runTest {
        val facts = SpendingFacts(
            previousMonth = "November",
            rise = CategoryChange("Shopping", "₹3,900.00"),
            fall = CategoryChange("Groceries", "₹1,100.00"),
            topCategoryName = "Food & Dining",
            topCategoryAmount = "₹5,300.00",
            dailyAverage = "₹458.06",
        )

        val result = generator.generateSpendingSummary(facts)
        assertNotNull(result.narrative)
        assertTrue(result.narrative.contains("Shopping"))
    }

    @Test
    fun `generateAnomalyNarrative - empty list returns clean message`() = runTest {
        val result = generator.generateAnomalyNarrative(emptyList())
        assertEquals("No unusual spending patterns detected this month.", result.narrative)
    }

    @Test
    fun `generateAnomalyNarrative - single anomaly returns alert`() = runTest {
        val anomalies = listOf(
            AnomalyItem(
                merchantName = "Louis Vuitton",
                description = "₹50,000 spent at Louis Vuitton (2x your daily average)",
                shortDescription = "Unusually large: ₹50,000 at Louis Vuitton",
                severity = AnomalySeverity.HIGH,
                timestamp = System.currentTimeMillis(),
                amount = 50000.0,
            )
        )

        val result = generator.generateAnomalyNarrative(anomalies)
        assertNotNull(result.narrative)
        assertTrue(result.claims.isNotEmpty())
        assertEquals("Louis Vuitton", result.claims.first().filterValue)
    }
}
