package com.expensetracker.ui.wrapped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expensetracker.core.common.Formatters
import com.expensetracker.ui.components.CategoryIcon
import com.expensetracker.ui.theme.Coral
import com.expensetracker.ui.theme.DarkTealSurface
import com.expensetracker.ui.theme.DeepTeal
import com.expensetracker.ui.theme.DisplayFont
import com.expensetracker.ui.theme.ElectricMint
import com.expensetracker.ui.theme.GradientTealEnd
import com.expensetracker.ui.theme.Ink
import com.expensetracker.ui.theme.InkSoft
import com.expensetracker.ui.theme.MistTeal
import com.expensetracker.ui.theme.MonoFont
import com.expensetracker.ui.theme.PinchTeal
import com.expensetracker.ui.theme.WarmGray
import com.expensetracker.ui.theme.WarmGrayBorder
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil

// ---------- palette: Pinch brand colours only ----------

/** Colours for one slide. Three looks alternate through the story, all from the app theme. */
internal data class SlideColors(
    val background: List<Color>,
    val text: Color,
    val soft: Color,
    val accent: Color,
    val panel: Color,
    val isLight: Boolean,
)

internal val TealSlide = SlideColors(
    background = listOf(PinchTeal, GradientTealEnd, DeepTeal),
    text = Color.White,
    soft = Color.White.copy(alpha = 0.85f),
    accent = ElectricMint,
    panel = Color.White.copy(alpha = 0.12f),
    isLight = false,
)

internal val DarkSlide = SlideColors(
    background = listOf(DarkTealSurface, Color(0xFF0B1F1A)),
    text = Color.White,
    soft = Color.White.copy(alpha = 0.78f),
    accent = ElectricMint,
    panel = Color.White.copy(alpha = 0.07f),
    isLight = false,
)

internal val LightSlide = SlideColors(
    background = listOf(MistTeal, WarmGray),
    text = Ink,
    soft = InkSoft,
    accent = PinchTeal,
    panel = Color.White,
    isLight = true,
)

internal val LocalSlideColors = compositionLocalOf { TealSlide }

// ---------- building blocks ----------

/** 0 -> 1 once the slide becomes active. Read it in draw/layer lambdas to avoid recomposition. */
@Composable
private fun rememberReveal(active: Boolean, delayMs: Int, durationMs: Int = 500): State<Float> {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(active) {
        anim.snapTo(0f)
        if (active) anim.animateTo(1f, tween(durationMs, delayMs, FastOutSlowInEasing))
    }
    return anim.asState()
}

/** Fades and slides content in without changing layout, so later lines never shift earlier ones. */
@Composable
private fun Reveal(active: Boolean, delayMs: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shown = rememberReveal(active, delayMs)
    Box(
        modifier.graphicsLayer {
            alpha = shown.value
            translationY = (1f - shown.value) * 24.dp.toPx()
        },
    ) { content() }
}

@Composable
private fun Kicker(text: String) {
    val c = LocalSlideColors.current
    Text(
        text.uppercase(),
        color = c.accent,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(c.accent.copy(alpha = 0.14f))
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun Headline(text: String, size: Int = 42, color: Color = LocalSlideColors.current.text) = Text(
    text,
    color = color,
    style = MaterialTheme.typography.displayLarge.copy(fontSize = size.sp, lineHeight = (size * 1.08).sp),
    maxLines = 3,
    overflow = TextOverflow.Ellipsis,
)

@Composable
private fun Body(text: String) = Text(
    text,
    color = LocalSlideColors.current.soft,
    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp),
)

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(24.dp))
        .background(LocalSlideColors.current.panel)
        .padding(18.dp),
    content = content,
)

@Composable
private fun RowScope.StatTile(label: String, value: String) {
    val c = LocalSlideColors.current
    Column(
        Modifier
            .weight(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(c.panel)
            .padding(horizontal = 12.dp, vertical = 14.dp),
    ) {
        Text(value, color = c.text, style = MaterialTheme.typography.titleMedium.copy(fontFamily = DisplayFont, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        Text(label, color = c.soft, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}

@Composable
private fun CountUpMoney(target: Double, active: Boolean, color: Color = LocalSlideColors.current.text) {
    val counted = rememberReveal(active, 200, 1_400)
    // Size from the final value so the text doesn't resize while counting.
    val size = when (money(target).length) {
        in 0..8 -> 58
        in 9..10 -> 48
        else -> 38
    }
    Headline(money(target * counted.value), size, color)
}

internal fun money(v: Double) = Formatters.moneyWhole(v)

internal fun monthName(m: MonthTotal): String = m.month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

internal fun dayName(d: DayOfWeek): String = d.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

// ---------- slides ----------

@Composable
internal fun IntroSlide(year: Int, years: List<Int>, active: Boolean, onSelectYear: (Int) -> Unit) {
    val c = LocalSlideColors.current
    val rings = rememberReveal(active, 100, 1_600)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            // One ring per season-ish arc, sweeping in at staggered lengths.
            Canvas(Modifier.size(250.dp)) {
                val stroke = 12.dp.toPx()
                listOf(1f to 0.92f, 0.78f to 0.74f, 0.56f to 0.55f).forEachIndexed { i, (scale, sweep) ->
                    val d = size.minDimension * scale - stroke
                    val topLeft = Offset((size.width - d) / 2, (size.height - d) / 2)
                    drawArc(c.text.copy(alpha = 0.1f), 0f, 360f, false, topLeft, Size(d, d), style = Stroke(stroke))
                    drawArc(
                        color = if (i == 1) c.text else c.accent.copy(alpha = if (i == 0) 1f else 0.6f),
                        startAngle = -90f + i * 40f,
                        sweepAngle = 360f * sweep * rings.value,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(d, d),
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
            Reveal(active, 500) { Text("₹", color = c.text, fontSize = 60.sp, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold) }
        }
        Spacer(Modifier.height(32.dp))
        Reveal(active, 700) { Headline("$year, wrapped", 42) }
        Spacer(Modifier.height(10.dp))
        Reveal(active, 1_000) { Body("Your year in money. Tap to begin.") }
        if (years.size > 1) {
            Spacer(Modifier.height(14.dp))
            YearPicker(year, years, onSelectYear)
        }
    }
}

@Composable
internal fun YearPicker(year: Int, years: List<Int>, onSelect: (Int) -> Unit) {
    val c = LocalSlideColors.current
    val idx = years.indexOf(year)
    Row(verticalAlignment = Alignment.CenterVertically) {
        // years are newest first: older = idx + 1
        IconButton(onClick = { onSelect(years[idx + 1]) }, enabled = idx >= 0 && idx < years.lastIndex) {
            Icon(Icons.Filled.ChevronLeft, contentDescription = "Previous year", tint = c.text)
        }
        Text(year.toString(), color = c.text, style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onSelect(years[idx - 1]) }, enabled = idx > 0) {
            Icon(Icons.Filled.ChevronRight, contentDescription = "Next year", tint = c.text)
        }
    }
}

@Composable
internal fun TotalSlide(s: WrappedStats, active: Boolean) {
    Column {
        Reveal(active, 0) { Kicker("This year you spent") }
        Spacer(Modifier.height(20.dp))
        CountUpMoney(s.totalSpent, active)
        Spacer(Modifier.height(10.dp))
        Reveal(active, 900) { Body("Every payment, caught and counted for you.") }
        Spacer(Modifier.height(32.dp))
        Reveal(active, 1_300) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("a day", money(s.perDay))
                StatTile("payments", s.paymentCount.toString())
                StatTile("on average", money(s.averagePayment))
            }
        }
    }
}

@Composable
internal fun PersonaSlide(s: WrappedStats, active: Boolean) {
    val c = LocalSlideColors.current
    val sweep = rememberReveal(active, 300, 1_300)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Reveal(active, 0) { Kicker("Your money personality") }
        Spacer(Modifier.height(30.dp))
        Box(Modifier.size(210.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(200.dp)) {
                val stroke = 14.dp.toPx()
                val inset = Offset(stroke / 2, stroke / 2)
                val arc = Size(size.width - stroke, size.height - stroke)
                drawCircle(c.panel, radius = size.minDimension / 2 - stroke * 1.6f)
                drawArc(c.accent.copy(alpha = 0.16f), 0f, 360f, false, inset, arc, style = Stroke(stroke))
                drawArc(c.accent, -90f, 3.6f * s.topCategoryShare * sweep.value, false, inset, arc, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Reveal(active, 300) { Text(s.persona.emoji, fontSize = 76.sp) }
        }
        Spacer(Modifier.height(26.dp))
        Reveal(active, 700) { Headline(s.persona.title, 38) }
        Spacer(Modifier.height(8.dp))
        Reveal(active, 900) { Body(s.persona.line) }
        s.topCategoryName?.let { category ->
            Spacer(Modifier.height(24.dp))
            Reveal(active, 1_300) {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryIcon(s.topCategoryIconKey, s.topCategoryColorHex)
                        Spacer(Modifier.width(12.dp))
                        Text(category, color = c.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text("${s.topCategoryShare}%", color = c.accent, fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    }
                }
            }
        }
    }
}

private const val STAMP_COLUMNS = 12
private const val MAX_STAMPS = 96

@Composable
internal fun LoyaltySlide(s: WrappedStats, active: Boolean) {
    val c = LocalSlideColors.current
    val filled = rememberReveal(active, 700, 1_800)
    val stamps = s.topMerchantVisits.coerceAtMost(MAX_STAMPS)
    val rows = ceil(stamps / STAMP_COLUMNS.toFloat()).toInt().coerceAtLeast(1)
    Column {
        Reveal(active, 0) { Kicker("Your #1 place") }
        Spacer(Modifier.height(18.dp))
        Reveal(active, 200) { Headline(s.topMerchant.orEmpty(), 46) }
        Spacer(Modifier.height(24.dp))
        Reveal(active, 500) {
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Loyalty card", color = c.soft, style = MaterialTheme.typography.labelLarge)
                    Text(
                        if (s.topMerchantVisits > MAX_STAMPS) "${s.topMerchantVisits} visits (card full!)" else "${s.topMerchantVisits} visits",
                        color = c.accent,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
                Spacer(Modifier.height(14.dp))
                // One stamp per payment, stamped in one after another.
                Canvas(Modifier.fillMaxWidth().height((rows * 22).dp)) {
                    val cell = size.width / STAMP_COLUMNS
                    val rowHeight = size.height / rows
                    val done = filled.value * stamps
                    repeat(rows * STAMP_COLUMNS) { i ->
                        val center = Offset(cell * (i % STAMP_COLUMNS + 0.5f), rowHeight * (i / STAMP_COLUMNS + 0.5f))
                        drawCircle(c.accent.copy(alpha = 0.16f), 7.dp.toPx(), center)
                        if (i < stamps) {
                            val grow = (done - i).coerceIn(0f, 1f)
                            if (grow > 0f) drawCircle(c.accent, 7.dp.toPx() * grow, center)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Reveal(active, 1_600) { Body("${money(s.topMerchantTotal)} in total. They should send you a thank-you card.") }
    }
}

@Composable
internal fun WhenSlide(s: WrappedStats, active: Boolean) {
    val c = LocalSlideColors.current
    val busiest = s.busiestDay ?: return
    val grow = rememberReveal(active, 500, 1_100)
    val max = s.dayTotals.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    Column {
        Reveal(active, 0) { Kicker("When you spend") }
        Spacer(Modifier.height(18.dp))
        Reveal(active, 200) { Headline("${dayName(busiest)}s hit hardest", 38) }
        Spacer(Modifier.height(22.dp))
        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DayOfWeek.entries.forEachIndexed { i, day ->
                    val isTop = day == busiest
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                            val h = (size.height * (s.dayTotals[i] / max).toFloat() * grow.value).coerceAtLeast(6.dp.toPx())
                            drawRoundRect(
                                color = if (isTop) Coral else c.accent.copy(alpha = 0.4f),
                                topLeft = Offset(0f, size.height - h),
                                size = Size(size.width, h),
                                cornerRadius = CornerRadius(8.dp.toPx()),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            day.getDisplayName(TextStyle.NARROW, Locale.ENGLISH),
                            color = if (isTop) c.text else c.soft,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (isTop) FontWeight.Bold else FontWeight.Medium),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Reveal(active, 1_300) {
            Panel {
                Text(s.timeHabit, color = c.text, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(4.dp))
                Text(s.timeHabitLine, color = c.soft, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.dayParts.forEach { part ->
                        Column(Modifier.weight(1f)) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (part.isTop) c.accent else c.accent.copy(alpha = 0.25f)),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text("${part.share}%", color = c.text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                            Text(part.label, color = c.soft, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SplurgeSlide(s: WrappedStats, active: Boolean) {
    val times = if (s.averagePayment > 0) Math.round(s.splurgeAmount / s.averagePayment) else 0L
    Column {
        Reveal(active, 0) { Kicker("Your biggest splurge") }
        Spacer(Modifier.height(24.dp))
        // A paper receipt, in the app's card white with coral for the debit.
        Reveal(active, 200) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { rotationZ = -1.5f }
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .padding(24.dp),
            ) {
                Text("RECEIPT", color = InkSoft, style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFont, letterSpacing = 3.sp))
                Spacer(Modifier.height(16.dp))
                ReceiptRow("Paid to", s.splurgeMerchant ?: "Unrecognised payee")
                ReceiptRow("Date", Formatters.fullDate(s.splurgeDate))
                Canvas(Modifier.fillMaxWidth().padding(vertical = 14.dp).height(2.dp)) {
                    drawLine(
                        WarmGrayBorder,
                        Offset(0f, size.height / 2),
                        Offset(size.width, size.height / 2),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())),
                    )
                }
                Text("TOTAL", color = InkSoft, style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFont))
                CountUpMoney(s.splurgeAmount, active, Coral)
            }
        }
        if (times >= 2) {
            Spacer(Modifier.height(28.dp))
            Reveal(active, 1_500) { Body("That's ${times}× your average payment of ${money(s.averagePayment)}.") }
        }
    }
}

@Composable
private fun ReceiptRow(label: String, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Text(label, color = InkSoft, style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.width(16.dp))
    Text(
        value,
        color = Ink,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
        textAlign = TextAlign.End,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
}

@Composable
internal fun MonthsSlide(s: WrappedStats, active: Boolean) {
    val c = LocalSlideColors.current
    val wild = s.wildestMonth ?: return
    val calm = s.calmestMonth
    Column {
        Reveal(active, 0) { Kicker(if (calm == null) "Your wildest month" else "Wildest vs calmest") }
        Spacer(Modifier.height(18.dp))
        Reveal(active, 200) { Headline("${monthName(wild)} went big", 40) }
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
            MonthColumn(wild, 1f, c.accent, DeepTeal, active, 500)
            if (calm != null) {
                val share = if (wild.total > 0) (calm.total / wild.total).toFloat() else 0f
                MonthColumn(calm, share, c.panel, c.text, active, 900)
            }
        }
        if (calm != null) {
            Spacer(Modifier.height(24.dp))
            Reveal(active, 1_600) {
                Body("${money(wild.total - calm.total)} between your busiest month and your most careful one.")
            }
        }
    }
}

private val MONTH_COLUMN_MAX: Dp = 230.dp
private val MONTH_COLUMN_MIN: Dp = 104.dp

@Composable
private fun RowScope.MonthColumn(m: MonthTotal, share: Float, fill: Color, onFill: Color, active: Boolean, delayMs: Int) {
    Reveal(active, delayMs, Modifier.weight(1f)) {
        Column(
            Modifier
                .fillMaxWidth()
                .height((MONTH_COLUMN_MAX * share).coerceAtLeast(MONTH_COLUMN_MIN))
                .clip(RoundedCornerShape(22.dp))
                .background(fill)
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(monthName(m), color = onFill, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
            Text(money(m.total), color = onFill, fontFamily = DisplayFont, fontWeight = FontWeight.Bold, fontSize = 23.sp, maxLines = 1)
        }
    }
}

private const val MAX_STREAK_TILES = 14

@Composable
internal fun ExplorerSlide(s: WrappedStats, active: Boolean) {
    val c = LocalSlideColors.current
    val lit = rememberReveal(active, 1_000, 1_200)
    val streak = s.longestNoSpendStreak
    Column {
        Reveal(active, 0) { Kicker("Out and about") }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Reveal(active, 200) { Headline(s.distinctPlaces.toString(), 88, c.accent) }
            Spacer(Modifier.width(16.dp))
            Reveal(active, 400) { Headline("different\nplaces paid", 26) }
        }
        if (streak > 0) {
            Spacer(Modifier.height(30.dp))
            Reveal(active, 800) {
                Panel {
                    Text("Longest no-spend streak", color = c.soft, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    Text("$streak day${if (streak == 1) "" else "s"}", color = c.text, style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.height(14.dp))
                    val tiles = streak.coerceAtMost(MAX_STREAK_TILES)
                    Canvas(Modifier.fillMaxWidth().height(20.dp)) {
                        val gap = 4.dp.toPx()
                        val w = (size.width - gap * (MAX_STREAK_TILES - 1)) / MAX_STREAK_TILES
                        repeat(MAX_STREAK_TILES) { i ->
                            val on = if (i < tiles) (lit.value * tiles - i).coerceIn(0f, 1f) else 0f
                            drawRoundRect(
                                color = c.accent.copy(alpha = 0.16f + 0.84f * on),
                                topLeft = Offset(i * (w + gap), 0f),
                                size = Size(w, size.height),
                                cornerRadius = CornerRadius(5.dp.toPx()),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Reveal(active, 1_700) { Body("Your wallet got a well-earned rest.") }
        }
    }
}

/** The shareable card on the last slide. */
@Composable
internal fun SummaryCard(year: Int, s: WrappedStats, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(PinchTeal, GradientTealEnd, DeepTeal)))
            .padding(22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("pinch", color = Color.White, fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, modifier = Modifier.weight(1f))
            Text("$year wrapped", color = ElectricMint, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        }
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(60.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Text(s.persona.emoji, fontSize = 30.sp)
            }
            Spacer(Modifier.width(14.dp))
            Text(s.persona.title, color = Color.White, style = MaterialTheme.typography.displaySmall, maxLines = 2)
        }
        Spacer(Modifier.height(18.dp))
        Text("Total spent", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
        Text(money(s.totalSpent), color = Color.White, style = MaterialTheme.typography.displayLarge, maxLines = 1)
        Spacer(Modifier.height(16.dp))
        val facts = listOfNotNull(
            s.topMerchant?.let { "#1 place" to it },
            s.busiestDay?.let { "Big day" to dayName(it) },
            "Habit" to s.timeHabit,
            s.wildestMonth?.let { "Wildest month" to monthName(it) },
        )
        facts.chunked(2).forEach { pair ->
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (label, value) -> StatTile(label, value) }
            }
        }
    }
}
