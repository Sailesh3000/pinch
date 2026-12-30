package com.expensetracker.ui.wrapped

import android.content.Intent
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expensetracker.ui.rewards.findActivity
import com.expensetracker.ui.theme.DarkTealSurface
import com.expensetracker.ui.theme.DisplayFont
import com.expensetracker.ui.theme.ElectricMint
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SLIDE_MS = 6_000

@Composable
fun WrappedScreen(
    onBack: () -> Unit,
    viewModel: WrappedViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val stats = state.stats

    Box(Modifier.fillMaxSize().background(DarkTealSurface)) {
        when {
            state.isLoading -> CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center))
            stats == null -> EmptyYear(state, onBack, viewModel::selectYear)
            else -> Story(state.year, state.availableYears, stats, onBack, viewModel::selectYear)
        }
    }
}

@Composable
private fun EmptyYear(state: WrappedUiState, onBack: () -> Unit, onSelectYear: (Int) -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        YearPicker(state.year, state.availableYears, onSelectYear)
        Spacer(Modifier.height(16.dp))
        Text("No spending recorded in ${state.year} yet.", color = Color.White, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onBack) { Text("Close", color = Color.White) }
    }
}

@Composable
private fun Story(
    year: Int,
    years: List<Int>,
    s: WrappedStats,
    onBack: () -> Unit,
    onSelectYear: (Int) -> Unit,
) {
    val slides: List<Slide> = remember(s, year, years) {
        buildList {
            add(Slide(TealSlide) { IntroSlide(year, years, it, onSelectYear) })
            add(Slide(DarkSlide) { TotalSlide(s, it) })
            add(Slide(LightSlide) { PersonaSlide(s, it) })
            if (s.topMerchant != null) add(Slide(TealSlide) { LoyaltySlide(s, it) })
            if (s.busiestDay != null) add(Slide(LightSlide) { WhenSlide(s, it) })
            add(Slide(DarkSlide) { SplurgeSlide(s, it) })
            if (s.wildestMonth != null) add(Slide(TealSlide) { MonthsSlide(s, it) })
            add(Slide(LightSlide) { ExplorerSlide(s, it) })
            add(Slide(DarkSlide) { SummarySlide(year, s, onBack) })
        }
    }
    val pager = rememberPagerState { slides.size }
    val scope = rememberCoroutineScope()
    val progress = remember(year) { Animatable(0f) }

    // Auto-advance like a story; the final summary slide stays put.
    // Paused while any scroll or drag is in progress; restarts once the pager settles,
    // even when a half-drag falls back onto the same slide.
    LaunchedEffect(pager.settledPage, pager.isScrollInProgress, year) {
        if (pager.isScrollInProgress) return@LaunchedEffect
        progress.snapTo(0f)
        if (pager.settledPage < slides.lastIndex) {
            progress.animateTo(1f, tween(SLIDE_MS, easing = LinearEasing))
            // Launched outside this effect: starting the scroll restarts the effect,
            // which would otherwise cancel its own scroll.
            val next = pager.settledPage + 1
            scope.launch { pager.animateScrollToPage(next) }
        } else {
            progress.snapTo(1f)
        }
    }

    val chrome = slides[pager.currentPage.coerceAtMost(slides.lastIndex)].colors
    StatusBarIcons(darkIcons = chrome.isLight)

    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            val slide = slides[page]
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(slide.colors.background))
                    .drawBehind { drawBackdrop(slide.colors) }
                    .pointerInput(page, slides.size) {
                        // Tap left third = back, elsewhere = forward (not on the summary slide,
                        // whose buttons need the taps).
                        if (page == slides.lastIndex) return@pointerInput
                        detectTapGestures { offset ->
                            val target = if (offset.x < size.width / 3f) page - 1 else page + 1
                            scope.launch { pager.animateScrollToPage(target.coerceIn(0, slides.lastIndex)) }
                        }
                    }
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(start = 24.dp, end = 24.dp, top = 72.dp, bottom = 24.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                // Scrolls only when it must: landscape, or very large font sizes.
                Box(Modifier.verticalScroll(rememberScrollState())) {
                    CompositionLocalProvider(LocalSlideColors provides slide.colors) {
                        slide.content(page == pager.currentPage)
                    }
                }
            }
        }

        // Story progress bars + close.
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                slides.indices.forEach { i ->
                    LinearProgressIndicator(
                        // Read inside the lambda so each frame only redraws the bar
                        // instead of recomposing the whole story.
                        progress = {
                            when {
                                i < pager.settledPage -> 1f
                                i == pager.settledPage -> progress.value
                                else -> 0f
                            }
                        },
                        modifier = Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)),
                        color = chrome.accent,
                        trackColor = chrome.text.copy(alpha = 0.18f),
                        strokeCap = StrokeCap.Round,
                        drawStopIndicator = {},
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("pinch wrapped", color = chrome.text, style = MaterialTheme.typography.titleSmall.copy(fontFamily = DisplayFont, fontWeight = FontWeight.Bold))
                IconButton(onClick = onBack) { Icon(Icons.Filled.Close, contentDescription = "Close", tint = chrome.text) }
            }
        }
    }
}

private class Slide(val colors: SlideColors, val content: @Composable (active: Boolean) -> Unit)

/** Soft brand-coloured glows behind each slide, echoing the hero card on Home. */
private fun DrawScope.drawBackdrop(c: SlideColors) {
    val top = Offset(size.width * 0.95f, size.height * 0.12f)
    val bottom = Offset(size.width * 0.02f, size.height * 0.95f)
    val r = size.width * 0.75f
    val glow = c.accent.copy(alpha = if (c.isLight) 0.14f else 0.28f)
    drawCircle(Brush.radialGradient(listOf(glow, Color.Transparent), top, r), r, top)
    drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = glow.alpha * 0.7f), Color.Transparent), bottom, r), r, bottom)
}

/** Keeps the clock and battery readable on dark slides; restores the app's setting on exit. */
@Composable
private fun StatusBarIcons(darkIcons: Boolean) {
    val view = LocalView.current
    val window = view.context.findActivity()?.window ?: return
    val controller = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    val original = remember(controller) { controller.isAppearanceLightStatusBars }
    SideEffect { controller.isAppearanceLightStatusBars = darkIcons }
    DisposableEffect(controller) { onDispose { controller.isAppearanceLightStatusBars = original } }
}

@Composable
private fun SummarySlide(year: Int, s: WrappedStats, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // The card itself is what gets shared as an image.
        SummaryCard(
            year,
            s,
            Modifier.drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            },
        )

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                scope.launch {
                    try {
                        val bitmap = layer.toImageBitmap().asAndroidBitmap()
                        val uri = withContext(Dispatchers.IO) {
                            val dir = File(context.cacheDir, "share").apply { mkdirs() }
                            val file = File(dir, "pinch_wrapped_$year.png")
                            file.outputStream().use {
                                check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) { "PNG write failed" }
                            }
                            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        }
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "My $year money wrapped, tracked with Pinch: https://play.google.com/store/apps/details?id=com.sailesh.pinch",
                            )
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(send, "Share your Wrapped"))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("WrappedScreen", "Sharing the Wrapped card failed", e)
                        Toast.makeText(context, "Couldn't share right now. Check your free storage.", Toast.LENGTH_LONG).show()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricMint, contentColor = DarkTealSurface),
        ) {
            Icon(Icons.Filled.IosShare, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Share my Wrapped", fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = onDone) { Text("Done", color = Color.White) }
    }
}
