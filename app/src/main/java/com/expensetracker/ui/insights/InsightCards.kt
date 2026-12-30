package com.expensetracker.ui.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.core.common.Formatters
import com.expensetracker.insights.AnomalyItem
import com.expensetracker.insights.AnomalySeverity
import com.expensetracker.insights.NarrativeResult
import com.expensetracker.ui.theme.Amber
import com.expensetracker.ui.theme.Coral
import com.expensetracker.ui.theme.PinchTeal
import kotlin.math.abs

private val AMOUNT = Regex("""₹[\d,]+(?:\.\d+)?""")

/** Colours rupee amounts, plus any [phrases], so the figures stand out in running text. */
internal fun highlightAmounts(text: String, phrases: List<String> = emptyList()): AnnotatedString = buildAnnotatedString {
    append(text)
    val style = SpanStyle(color = PinchTeal, fontWeight = FontWeight.Bold)
    AMOUNT.findAll(text).forEach { addStyle(style, it.range.first, it.range.last + 1) }
    phrases.filter { it.isNotBlank() }.forEach { phrase ->
        val start = text.indexOf(phrase, ignoreCase = true)
        if (start >= 0) addStyle(style, start, start + phrase.length)
    }
}

/** Opening section: how the month compares, a sentence on why, and the categories behind it. */
@Composable
fun MonthSection(
    lastMonth: LastMonthData?,
    narrative: NarrativeResult?,
    movers: CategoryMovers,
    onCategoryClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = PinchTeal, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (lastMonth != null) "Compared with ${lastMonth.name}" else "This month",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = PinchTeal,
            )
        }
        if (lastMonth != null) {
            val difference = lastMonth.currentSoFar - lastMonth.byThisDay
            Spacer(Modifier.height(8.dp))
            Text(
                text = when {
                    abs(difference) < 1 -> "Right on par"
                    difference > 0 -> "${Formatters.moneyWhole(difference)} more"
                    else -> "${Formatters.moneyWhole(-difference)} less"
                },
                style = MaterialTheme.typography.displayLarge,
                color = if (difference >= 1) Coral else PinchTeal,
            )
            Text(
                text = "${if (abs(difference) < 1) "with" else "than by"} this day last month. ${lastMonth.name} ended at ${Formatters.moneyWhole(lastMonth.total)}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (narrative != null) {
            Spacer(Modifier.height(if (lastMonth != null) 16.dp else 8.dp))
            Text(
                text = highlightAmounts(narrative.narrative, narrative.claims.map { it.text }),
                style = MaterialTheme.typography.titleLarge.copy(lineHeight = 27.sp),
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        if (movers.rise != null || movers.fall != null) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                movers.rise?.let { MoveStat(it, Modifier.weight(1f), onCategoryClick) }
                movers.fall?.let { MoveStat(it, Modifier.weight(1f), onCategoryClick) }
            }
        }
    }
}

@Composable
private fun MoveStat(move: CategoryMove, modifier: Modifier, onClick: (String) -> Unit) {
    val up = move.change > 0
    val color = if (up) Coral else PinchTeal
    Column(modifier.clip(RoundedCornerShape(8.dp)).clickable { onClick(move.categoryName) }.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (up) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                contentDescription = if (up) "Up" else "Down",
                tint = color,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                Formatters.moneyWhole(abs(move.change)),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = color,
                maxLines = 1,
            )
        }
        Text(
            move.categoryName,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun AlertRow(anomaly: AnomalyItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val (icon, color) = when (anomaly.severity) {
        AnomalySeverity.HIGH -> Icons.Default.Error to Coral
        AnomalySeverity.MEDIUM -> Icons.Default.Warning to Amber
        AnomalySeverity.LOW -> Icons.Default.Search to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(anomaly.shortDescription, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun SpendQueryBar(
    onQuerySubmit: (String) -> Unit,
    modifier: Modifier = Modifier,
    onClear: () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    // The question the answer below belongs to; while it matches, the button clears.
    var answered by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    fun submit() {
        val q = query.trim()
        if (q.isNotEmpty()) {
            onQuerySubmit(q)
            answered = query
            // The answer shows under this field, so get the keyboard out of its way.
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }

    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(50),
        placeholder = {
            Text(
                text = "Try \"swiggy\" or \"food last month\"",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = PinchTeal,
                modifier = Modifier.size(20.dp),
            )
        },
        trailingIcon = {
            if (query.isNotBlank() && query == answered) {
                IconButton(onClick = {
                    query = ""
                    answered = ""
                    onClear()
                }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else if (query.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(PinchTeal)
                        .clickable { submit() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Send,
                        contentDescription = "Ask",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedBorderColor = PinchTeal,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
    )
}
