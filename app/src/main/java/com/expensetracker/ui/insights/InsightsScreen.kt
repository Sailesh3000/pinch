package com.expensetracker.ui.insights

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.expensetracker.core.common.Formatters
import com.expensetracker.core.database.dao.CategorySpend
import com.expensetracker.insights.DeepLinkType
import com.expensetracker.ui.theme.Coral
import com.expensetracker.ui.theme.MonoFont
import com.expensetracker.ui.theme.PinchTeal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(
    viewModel: InsightsViewModel = hiltViewModel(),
    /**
     * Navigates to Home once the filter has been recorded. Required, not
     * defaulted: a default no-op is exactly how every claim chip and anomaly
     * card on this screen silently did nothing.
     */
    onNavigateToHome: () -> Unit,
) {
    val onDeepLink: (DeepLinkType, String) -> Unit = { type, value ->
        viewModel.requestDeepLink(type, value)
        onNavigateToHome()
    }
    val openCategory: (String) -> Unit = { onDeepLink(DeepLinkType.CATEGORY, it) }
    val openMerchant: (String) -> Unit = { onDeepLink(DeepLinkType.MERCHANT, it) }
    val state by viewModel.uiState.collectAsState()

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.keepFresh() }
    }

    if (state.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = PinchTeal)
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Branded Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "insights",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "breakdown & trends.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(36.dp),
        ) {
            item { SearchSection(state, onSubmit = viewModel::submitQuery, onClear = viewModel::clearQueryResult) }

            if (state.lastMonth != null || state.spendingNarrative != null) {
                item {
                    MonthSection(
                        lastMonth = state.lastMonth,
                        narrative = state.spendingNarrative,
                        movers = state.movers,
                        onCategoryClick = openCategory,
                    )
                }
            }

            // Ahead of the long lists: alerts are only useful while they are fresh.
            if (state.anomalies.isNotEmpty()) {
                item {
                    Section("Worth a look") {
                        state.anomalies.take(MAX_ALERTS).forEach { anomaly ->
                            AlertRow(anomaly, onClick = { openMerchant(anomaly.merchantName) })
                        }
                    }
                }
            }

            if (state.categoryBreakdown.isNotEmpty()) {
                item { CategorySection(state.categoryBreakdown, onClick = openCategory) }
            }

            if (state.topMerchants.isNotEmpty()) {
                item { MerchantSection(state.topMerchants, onClick = openMerchant) }
            }

            if (state.subscriptions.isNotEmpty()) {
                item { RecurringSection(state.subscriptions, onClick = openMerchant) }
            }

            if (state.categoryBreakdown.isEmpty()) {
                item {
                    Text(
                        text = "Nothing spent yet this month. Your breakdown shows up here after the first payment.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = PageMargin),
                    )
                }
            }
        }
    }
}

private const val MAX_ALERTS = 3
private const val CATEGORY_PREVIEW = 5
private const val RECURRING_PREVIEW = 3

/** Page margin shared by everything on this screen; sections sit directly on the background. */
private val PageMargin = 20.dp

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = PageMargin)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(14.dp))
        content()
    }
}

/** The search field and whatever it last produced, kept together so the answer is always in view. */
@Composable
private fun SearchSection(state: InsightsUiState, onSubmit: (String) -> Unit, onClear: () -> Unit) {
    Column {
        SpendQueryBar(onQuerySubmit = onSubmit, onClear = onClear)
        when {
            state.isQueryLoading -> CircularProgressIndicator(
                modifier = Modifier.padding(top = 14.dp).size(20.dp).align(Alignment.CenterHorizontally),
                strokeWidth = 2.dp,
                color = PinchTeal,
            )
            state.queryError != null -> Text(
                text = state.queryError,
                style = MaterialTheme.typography.bodyMedium,
                color = Coral,
                modifier = Modifier.padding(start = PageMargin, end = PageMargin, top = 12.dp),
            )
            state.queryResult != null -> Text(
                text = highlightAmounts(state.queryResult.answer),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = PageMargin, end = PageMargin, top = 14.dp),
            )
        }
    }
}

@Composable
private fun CategorySection(categories: List<CategorySpend>, onClick: (String) -> Unit) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val visible = if (showAll) categories else categories.take(CATEGORY_PREVIEW)
    Section("Where it went") {
        val total = categories.sumOf { it.totalAmount }.coerceAtLeast(1.0)
        Row(
            Modifier.fillMaxWidth().height(20.dp).clip(RoundedCornerShape(6.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            categories.filter { it.totalAmount > 0 }.forEach {
                Box(Modifier.weight(it.totalAmount.toFloat()).fillMaxHeight().background(parseColor(it.colorHex)))
            }
        }
        Spacer(Modifier.height(12.dp))
        visible.forEach { category ->
            Row(
                Modifier.fillMaxWidth().clickable { onClick(category.categoryName) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(parseColor(category.colorHex)))
                Spacer(Modifier.width(12.dp))
                Text(category.categoryName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    text = "${(category.totalAmount / total * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(14.dp))
                Amount(category.totalAmount)
            }
        }
        if (categories.size > CATEGORY_PREVIEW) {
            ShowAllToggle(showAll, categories.size) { showAll = !showAll }
        }
    }
}

/** Bars are relative to the biggest payee, so the ranking reads at a glance. */
@Composable
private fun MerchantSection(merchants: List<TopMerchantData>, onClick: (String) -> Unit) {
    val max = merchants.maxOf { it.totalAmount }.coerceAtLeast(1.0)
    Section("Who you paid most") {
        merchants.forEach { merchant ->
            Column(Modifier.clickable { onClick(merchant.merchantName) }.padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = merchant.merchantName,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = "  ×${merchant.txnCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Amount(merchant.totalAmount)
                }
                Spacer(Modifier.height(7.dp))
                ShareBar((merchant.totalAmount / max).toFloat(), PinchTeal, height = 6.dp)
            }
        }
    }
}

/** The one filled block on the page: a total, the next few due, and the rest on request. */
@Composable
private fun RecurringSection(subs: List<SubscriptionDetector.Subscription>, onClick: (String) -> Unit) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val visible = if (showAll) subs else subs.take(RECURRING_PREVIEW)
    Column(
        Modifier
            .fillMaxWidth()
            .background(PinchTeal.copy(alpha = 0.09f))
            .padding(horizontal = PageMargin, vertical = 24.dp)
            .animateContentSize(),
    ) {
        Text("Recurring payments", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "About ${Formatters.moneyWhole(subs.sumOf { it.monthlyCost })} a month across ${subs.size}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        visible.forEach { sub -> RecurringRow(sub, onClick = { onClick(sub.merchantName) }) }
        if (subs.size > RECURRING_PREVIEW) {
            ShowAllToggle(showAll, subs.size) { showAll = !showAll }
        }
    }
}

/** Leads with the due date, since "what's next" is the question here. */
@Composable
private fun RecurringRow(sub: SubscriptionDetector.Subscription, onClick: () -> Unit) {
    val due = Instant.ofEpochMilli(sub.nextDue).atZone(ZoneId.systemDefault()).toLocalDate()
    val late = due.isBefore(LocalDate.now())
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(52.dp)) {
            Text(due.dayOfMonth.toString(), style = MaterialTheme.typography.headlineMedium, color = PinchTeal)
            Text(
                due.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = sub.merchantName,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = sub.cadence.label + if (late) " · was expected" else " · expected",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Amount(sub.amount)
    }
}

@Composable
private fun Amount(value: Double) = Text(
    text = Formatters.moneyWhole(value),
    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFont, fontWeight = FontWeight.Bold),
)

@Composable
private fun ShareBar(share: Float, color: Color, height: Dp) {
    Box(Modifier.fillMaxWidth().height(height).clip(CircleShape).background(color.copy(alpha = 0.14f))) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0.02f, 1f)).height(height).clip(CircleShape).background(color))
    }
}

@Composable
private fun ShowAllToggle(expanded: Boolean, count: Int, onClick: () -> Unit) = Text(
    text = if (expanded) "Show less" else "See all $count",
    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
    color = PinchTeal,
    modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(vertical = 12.dp),
)

private fun parseColor(hex: String?): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (_: Exception) {
    PinchTeal
}
