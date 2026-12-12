package com.expensetracker.ui.wrapped

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expensetracker.core.common.Formatters
import com.expensetracker.ui.components.CategoryIcon
import com.expensetracker.ui.theme.ElectricMint
import com.expensetracker.ui.theme.GradientTealEnd
import com.expensetracker.ui.theme.GradientTealStart
import com.expensetracker.ui.theme.PinchTeal
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun WrappedScreen(
    onBack: () -> Unit,
    viewModel: WrappedViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "money wrapped",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
                modifier = Modifier.weight(1f),
            )
            if (!state.isLoading && !state.isEmpty) {
                IconButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText(state))
                    }
                    context.startActivity(Intent.createChooser(send, "Share your Money Wrapped"))
                }) {
                    Icon(Icons.Filled.IosShare, contentDescription = "Share")
                }
            }
        }

        YearSelector(state, onSelect = viewModel::selectYear)

        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PinchTeal)
            }
            state.isEmpty -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No spending recorded in ${state.year} yet.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> WrappedContent(state)
        }
    }
}

@Composable
private fun YearSelector(state: WrappedUiState, onSelect: (Int) -> Unit) {
    val years = state.availableYears
    val idx = years.indexOf(state.year)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // availableYears is newest first: "older" is the next index.
        IconButton(onClick = { onSelect(years[idx + 1]) }, enabled = idx >= 0 && idx < years.lastIndex) {
            Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous year")
        }
        Text(state.year.toString(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
        IconButton(onClick = { onSelect(years[idx - 1]) }, enabled = idx > 0) {
            Icon(Icons.Filled.ChevronRight, contentDescription = "Next year")
        }
    }
}

@Composable
private fun WrappedContent(state: WrappedUiState) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { HeroCard(state) }

        state.biggestMonth?.let { month ->
            item {
                StatCard(
                    label = "BIGGEST MONTH",
                    value = monthName(month),
                    detail = "${Formatters.money(month.total)} spent · avg ${Formatters.money(state.averagePerMonth)}/month",
                )
            }
        }

        state.largestDebit?.let { debit ->
            item {
                StatCard(
                    label = "BIGGEST SINGLE SPEND",
                    value = Formatters.money(debit.amount),
                    detail = "${debit.merchantName} · ${Formatters.fullDate(debit.timestamp)}",
                )
            }
        }

        if (state.topCategories.isNotEmpty()) {
            item { SectionCard("TOP CATEGORIES") {
                state.topCategories.forEach { cat ->
                    val pct = if (state.totalSpent > 0) (cat.totalAmount / state.totalSpent * 100).toInt() else 0
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryIcon(cat.iconKey, cat.colorHex)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(cat.categoryName, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                            Text("$pct% of spending · ${cat.transactionCount} payments", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(Formatters.money(cat.totalAmount), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            } }
        }

        if (state.topMerchants.isNotEmpty()) {
            item { SectionCard("TOP MERCHANTS") {
                state.topMerchants.forEachIndexed { i, m ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${i + 1}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = PinchTeal, modifier = Modifier.width(28.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.merchantName, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${m.txnCount} payments", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(Formatters.money(m.totalAmount), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            } }
        }

        if (state.months.size > 1) {
            item { SectionCard("MONTH BY MONTH") { MonthBars(state.months) } }
        }
    }
}

@Composable
private fun HeroCard(state: WrappedUiState) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(ElectricMint, GradientTealStart, GradientTealEnd)))
            .padding(22.dp),
    ) {
        Column {
            Text("IN ${state.year} YOU SPENT", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp), color = Color.White.copy(alpha = 0.85f))
            Spacer(Modifier.height(6.dp))
            Text(Formatters.money(state.totalSpent), style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
            Spacer(Modifier.height(10.dp))
            Text(
                "across ${state.debitCount} payments" +
                    if (state.totalReceived > 0) " · received ${Formatters.money(state.totalReceived)}" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.9f),
            )
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, detail: String) {
    SectionCard(label) {
        Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(4.dp))
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun MonthBars(months: List<WrappedMonth>) {
    val max = months.maxOf { it.total }.takeIf { it > 0 } ?: 1.0
    Row(
        modifier = Modifier.fillMaxWidth().height(120.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        months.forEach { m ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((96 * (m.total / max)).coerceAtLeast(2.0).dp)
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(PinchTeal.copy(alpha = if (m.total == max) 1f else 0.45f)),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    m.month.month.getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun monthName(m: WrappedMonth): String =
    m.month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

private fun shareText(s: WrappedUiState): String = buildString {
    append("My ${s.year} Money Wrapped 💸\n")
    append("Spent ${Formatters.money(s.totalSpent)} across ${s.debitCount} payments\n")
    s.topCategories.firstOrNull()?.let { append("Top category: ${it.categoryName}\n") }
    s.biggestMonth?.let { append("Biggest month: ${monthName(it)}\n") }
    append("\nTracked automatically with Pinch: https://play.google.com/store/apps/details?id=com.sailesh.pinch")
}
