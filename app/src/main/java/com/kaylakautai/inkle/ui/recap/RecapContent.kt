package com.kaylakautai.inkle.ui.recap

import android.content.res.Resources
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.ui.theme.CardBackground
import com.kaylakautai.inkle.ui.theme.Ink
import com.kaylakautai.inkle.ui.theme.Muted
import com.kaylakautai.inkle.ui.theme.OnInk
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

/** The date printed on the receipt, day first: 19/12/26. */
private val PrintedDateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yy")

/** How long the paper takes to feed out: a little per line, within bounds so long years aren't slow. */
private const val FeedMillisPerRow = 80

/** Share of each line's time spent moving; the rest is the pause before the next one. */
private const val MoveShare = 0.5f

/** About one line in this many catches for longer, [HitchFactor] times the usual pause. */
private const val HitchOneIn = 6
private const val HitchFactor = 2.5f
private const val MinFeedMillis = 900
private const val MaxFeedMillis = 2800

/** The Month/Year switch, the period arrows, and the receipt printed for that period. */
@Composable
fun RecapContent(
    state: RecapUiState,
    onKindChange: (wholeYear: Boolean) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    /** Records the slip as it's drawn, so the screen can turn it into a picture to share. */
    receiptLayer: GraphicsLayer,
    modifier: Modifier = Modifier
) {
    val resources = LocalContext.current.resources
    Column(modifier = modifier.fillMaxSize()) {
        // The switch and arrows stay put; only the receipt below them scrolls.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PeriodToggle(wholeYear = state.period.isYear, onKindChange = onKindChange)
            PeriodArrows(
                label = state.period.title(),
                canGoPrevious = state.canGoPrevious,
                canGoNext = state.canGoNext,
                onPrevious = onPrevious,
                onNext = onNext
            )
        }
        if (state.loaded) {
            // A new period is a new slip, printed from the top, so it gets its own scroll too.
            key(state.period) {
                val rows = remember(state.stats, state.today, resources) {
                    receiptRows(resources, state.stats, state.today)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PrintedReceipt(
                        rows = rows,
                        animate = state.animate,
                        layer = receiptLayer,
                        modifier = Modifier.widthIn(max = 380.dp)
                    )
                }
            }
        }
    }
}

/**
 * The slip, fed out of a printer slot: it's laid out whole and slides down from behind the slot
 * at a steady speed, so the first line printed travels the furthest, as on a real receipt. The
 * layout doesn't change while it prints. Tapping the slip finishes the feed.
 */
@Composable
private fun PrintedReceipt(
    rows: List<ReceiptRow>,
    animate: Boolean,
    layer: GraphicsLayer,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val systemAnimates = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    // 0 = still inside the printer, 1 = fully printed.
    val fed = remember { Animatable(if (systemAnimates && animate) 0f else 1f) }

    // Turning the animation off mid-print finishes the feed.
    LaunchedEffect(animate) {
        if (!animate) fed.snapTo(1f)
    }

    // Fed a line at a time: the paper moves, stops for a moment, moves again, with the odd
    // longer hitch, like a thermal printer. A tick is felt as each line comes out.
    LaunchedEffect(Unit) {
        if (fed.value >= 1f) return@LaunchedEffect
        val steps = rows.size.coerceAtLeast(1)
        val perStep = (steps * FeedMillisPerRow).coerceIn(MinFeedMillis, MaxFeedMillis) / steps
        val random = Random(steps)
        for (step in 1..steps) {
            // Tapping the slip finishes the feed; never wind it back.
            if (fed.value >= 1f) break
            fed.animateTo(step / steps.toFloat(), tween((perStep * MoveShare).toInt(), easing = LinearEasing))
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val hitch = if (random.nextInt(HitchOneIn) == 0) HitchFactor else 1f
            val pause = perStep * (1f - MoveShare) * (0.5f + random.nextFloat()) * hitch
            delay(pause.toLong())
        }
    }

    Column(modifier = modifier.padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { scope.launch { fed.snapTo(1f) } }
        ) {
            ReceiptPaper(
                // Recorded inside the slide, so the picture is the whole slip however far it has fed.
                modifier = Modifier
                    .graphicsLayer { translationY = -size.height * (1f - fed.value) }
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    }
            ) {
                rows.forEach { row -> ReceiptRowView(row) }
            }
        }
    }
}

@Composable
private fun PeriodToggle(wholeYear: Boolean, onKindChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(CardBackground)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ToggleOption(text = stringResource(R.string.recap_month), selected = !wholeYear) { onKindChange(false) }
        ToggleOption(text = stringResource(R.string.recap_year), selected = wholeYear) { onKindChange(true) }
    }
}

@Composable
private fun ToggleOption(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        color = if (selected) OnInk else Ink,
        style = MaterialTheme.typography.labelLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Ink else CardBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 8.dp)
    )
}

@Composable
private fun PeriodArrows(
    label: String,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onPrevious, enabled = canGoPrevious) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.recap_previous),
                tint = if (canGoPrevious) Ink else Muted.copy(alpha = 0.4f)
            )
        }
        Text(text = label, color = Ink, style = MaterialTheme.typography.titleLarge)
        IconButton(onClick = onNext, enabled = canGoNext) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = stringResource(R.string.recap_next),
                tint = if (canGoNext) Ink else Muted.copy(alpha = 0.4f)
            )
        }
    }
}

/** "December 2026", or "2026" for a whole year. */
private fun RecapPeriod.title(): String {
    val month = month ?: return year.toString()
    return "${Month.of(month).getDisplayName(TextStyle.FULL, Locale.getDefault())} $year"
}

/** Everything printed on the slip for [stats], top to bottom. */
internal fun receiptRows(resources: Resources, stats: RecapStats, today: LocalDate): List<ReceiptRow> {
    val numbers = NumberFormat.getIntegerInstance()
    val period = stats.period
    val month = period.month
    val periodLabel = if (month == null) {
        period.year.toString()
    } else {
        "${Month.of(month).getDisplayName(TextStyle.FULL, Locale.getDefault()).uppercase()} ${period.year}"
    }
    val order = if (month == null) period.year.toString() else "%d-%02d".format(period.year, month)

    return buildList {
        add(ReceiptRow.Heading(resources.getString(R.string.receipt_store), big = true))
        add(ReceiptRow.Heading("— $periodLabel —"))
        add(ReceiptRow.Heading(resources.getString(R.string.receipt_order, order), faded = true))
        add(
            ReceiptRow.Heading(
                resources.getString(
                    R.string.receipt_printed,
                    today.format(PrintedDateFormat)
                ),
                faded = true
            )
        )
        add(ReceiptRow.Dash)
        add(
            ReceiptRow.Line(
                label = "${resources.getString(R.string.receipt_col_qty)}  ${resources.getString(R.string.receipt_col_item)}",
                value = resources.getString(R.string.receipt_col_pages),
                leader = false
            )
        )
        add(ReceiptRow.Dash)

        if (stats.items.isEmpty()) {
            add(
                ReceiptRow.Heading(
                    resources.getString(
                        if (month == null) R.string.receipt_empty_year else R.string.receipt_empty_month
                    )
                )
            )
        }
        stats.items.forEach { item ->
            add(
                ReceiptRow.Item(
                    title = item.title ?: resources.getString(R.string.receipt_untitled),
                    byline = item.authors?.let { resources.getString(R.string.receipt_by, it) },
                    stars = item.rating?.let(::stars),
                    pages = item.pages?.let { numbers.format(it) }.orEmpty()
                )
            )
        }
        if (stats.moreItems > 0) {
            add(
                ReceiptRow.Heading(
                    resources.getQuantityString(R.plurals.receipt_more_items, stats.moreItems, stats.moreItems)
                )
            )
        }

        add(ReceiptRow.Dash)
        add(ReceiptRow.Line(resources.getString(R.string.receipt_books_finished), numbers.format(stats.booksFinished)))
        if (stats.pagesFinished > 0) {
            add(ReceiptRow.Line(resources.getString(R.string.receipt_book_pages), numbers.format(stats.pagesFinished)))
        }
        if (stats.pagesLogged > 0) {
            add(ReceiptRow.Line(resources.getString(R.string.receipt_pages_logged), numbers.format(stats.pagesLogged)))
        }
        if (stats.daysRead > 0) {
            add(ReceiptRow.Line(resources.getString(R.string.receipt_days_read), "${stats.daysRead}/${period.length}"))
            add(
                ReceiptRow.Line(
                    resources.getString(R.string.receipt_longest_streak),
                    resources.getQuantityString(R.plurals.receipt_streak_days, stats.longestStreak, stats.longestStreak)
                )
            )
        }
        stats.averageRating?.let {
            add(ReceiptRow.Line(resources.getString(R.string.receipt_avg_rating), "%.1f".format(Locale.getDefault(), it)))
        }
        add(ReceiptRow.Dash)
        add(
            ReceiptRow.Line(
                label = resources.getString(R.string.receipt_total),
                value = resources.getQuantityString(R.plurals.receipt_total_books, stats.booksFinished, stats.booksFinished),
                bold = true
            )
        )
        add(ReceiptRow.Gap)
        add(ReceiptRow.Heading(resources.getString(R.string.receipt_thanks)))
        add(ReceiptRow.Gap)
        add(ReceiptRow.Barcode(seed = period.hashCode()))
    }
}

/** "★★★★☆" for a rating out of five. */
internal fun stars(rating: Double): String {
    val filled = rating.roundToInt().coerceIn(0, 5)
    return "★".repeat(filled) + "☆".repeat(5 - filled)
}
