package com.kaylakautai.inkle.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.kaylakautai.inkle.MainActivity
import com.kaylakautai.inkle.R
import com.kaylakautai.inkle.settings.AppSettings
import com.kaylakautai.inkle.ui.dashboard.DashboardTab
import com.kaylakautai.inkle.ui.dashboard.EXTRA_OPEN_TAB
import com.kaylakautai.inkle.ui.dashboard.linkKey
import com.kaylakautai.inkle.ui.session.WeeklyDayStatus
import com.kaylakautai.inkle.ui.theme.CoverBase
import com.kaylakautai.inkle.ui.theme.InkBase
import com.kaylakautai.inkle.ui.theme.MutedBase
import com.kaylakautai.inkle.ui.theme.NightBase
import com.kaylakautai.inkle.ui.theme.NightCover
import com.kaylakautai.inkle.ui.theme.NightMuted
import com.kaylakautai.inkle.ui.theme.PaperBase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

// The widget can't use the app theme (it isn't drawn by Compose in the app), so it uses the same
// base colours, each with a day and a night value that follow the phone's setting.
private val WidgetBackground = ColorProvider(day = PaperBase, night = NightBase)
private val WidgetInk = ColorProvider(day = InkBase, night = Color(0xFFF2EDE6))
private val WidgetMuted = ColorProvider(day = MutedBase, night = NightMuted)
private val WidgetFaint = ColorProvider(day = CoverBase, night = NightCover)

/**
 * Responsive breakpoints:
 * - Below [WideMinWidth]: compact streak tile (2x1 bar or 2x2 square with big serif count and
 *   today's status pill).
 * - From [WideMinWidth]: weekly dot strip (4x1 dots only, 4x2 medium with weekday letters, 4x2+
 *   tall with weekly progress footer; dots scale up from [LargeDotsMinWidth]).
 */
private val WideMinWidth = 240.dp
private val LargeDotsMinWidth = 290.dp
private val SquareMinHeight = 110.dp
private val LettersMinHeight = 110.dp
private val FooterMinHeight = 136.dp
private val WidgetSizes = setOf(
    DpSize(110.dp, 70.dp),
    DpSize(110.dp, SquareMinHeight),
    DpSize(WideMinWidth, 70.dp),
    DpSize(WideMinWidth, LettersMinHeight),
    DpSize(WideMinWidth, FooterMinHeight),
    DpSize(LargeDotsMinWidth, FooterMinHeight)
)

/**
 * The reader's week at a glance: the logo, the streak, and a dot for each day of the week,
 * checked for the days they read (or a compact streak tile when resized to 2x2). Tapping it opens
 * the app on the Session tab. It draws from the [WidgetSnapshot] the app keeps up to date
 * ([ReadingWidgetUpdater]) and works out "today" each time it's drawn, so a new day shows up on
 * the next refresh even if the app isn't running.
 */
class ReadingWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(WidgetSizes)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = ReadingWidgetStore(context)
        provideContent {
            // Read here, keyed on the revision, and not once above: after a draw Glance keeps its
            // session for about 45 seconds and doesn't run provideGlance again for a redraw in that
            // time, so data loaded outside would be stale (signing out left the old week showing).
            // A redraw changes the revision (see [refreshReadingWidgets]), which recomposes this.
            val revision = currentState<Preferences>()[RevisionKey]
            val snapshot = remember(revision) { store.load() }
            val weekStart = remember(revision) { AppSettings(context).weekStart.value.dayOfWeek }
            val today = remember(revision) { LocalDate.now() }
            ReadingWidgetContent(context, snapshot, today, weekStart)
        }
    }
}

/** Counts redraws. Changing it is what makes an open Glance session draw the widget again. */
private val RevisionKey = longPreferencesKey("revision")

/**
 * Redraws every placed copy of the widget from the latest [ReadingWidgetStore], including when
 * Glance still has a session open for it. Prefer this to `updateAll`, which then redraws with the
 * old data.
 */
suspend fun refreshReadingWidgets(context: Context) {
    val widget = ReadingWidget()
    GlanceAppWidgetManager(context).getGlanceIds(ReadingWidget::class.java).forEach { id ->
        updateAppWidgetState(context, id) { prefs -> prefs[RevisionKey] = (prefs[RevisionKey] ?: 0L) + 1 }
        widget.update(context, id)
    }
}

/** Opens the app on the Session tab, where the reader logs their reading. */
private fun sessionIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java).putExtra(EXTRA_OPEN_TAB, DashboardTab.Session.linkKey())

@Composable
private fun ReadingWidgetContent(
    context: Context,
    snapshot: WidgetSnapshot,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek
) {
    val size = LocalSize.current
    val isCompactWidth = size.width < WideMinWidth
    val cardPadding = if (size.height < LettersMinHeight) 12.dp else 16.dp
    val card = GlanceModifier.fillMaxSize()
        .background(WidgetBackground)
        .cornerRadius(24.dp)
        .padding(cardPadding)
        .clickable(actionStartActivity(sessionIntent(context)))

    if (!snapshot.signedIn) {
        SignedOutCard(context, isCompactWidth, card)
        return
    }

    val streak = snapshot.streak(today)
    val readToday = today in snapshot.readDays
    if (isCompactWidth) {
        if (size.height >= SquareMinHeight) {
            CompactSquareContent(context, streak, readToday, card)
        } else {
            CompactStripContent(context, streak, card)
        }
    } else {
        WideWeekContent(
            context = context,
            snapshot = snapshot,
            today = today,
            firstDayOfWeek = firstDayOfWeek,
            streak = streak,
            readToday = readToday,
            size = size,
            card = card
        )
    }
}

@Composable
private fun SignedOutCard(
    context: Context,
    isCompactWidth: Boolean,
    card: GlanceModifier
) {
    Column(
        modifier = card,
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Logo(context, compact = isCompactWidth)
        Text(
            text = context.getString(
                if (isCompactWidth) R.string.widget_signed_out_short else R.string.widget_signed_out
            ),
            style = TextStyle(color = WidgetMuted, fontSize = 12.sp, textAlign = TextAlign.Center),
            modifier = GlanceModifier.padding(top = 8.dp)
        )
    }
}

/** 2x2 square layout: wordmark at top, bold serif streak count in the middle, today pill below. */
@Composable
private fun CompactSquareContent(
    context: Context,
    streak: Int,
    readToday: Boolean,
    card: GlanceModifier
) {
    Column(modifier = card) {
        Logo(context, compact = true)
        Spacer(modifier = GlanceModifier.defaultWeight())
        Column(
            modifier = GlanceModifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = streak.toString(),
                style = TextStyle(
                    color = WidgetInk,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif
                )
            )
            Text(
                text = context.getString(R.string.widget_day_streak_label),
                style = TextStyle(
                    color = WidgetMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            )
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = context.getString(
                    if (readToday) R.string.widget_compact_read_today else R.string.widget_compact_log_reading
                ),
                style = TextStyle(
                    color = if (readToday) WidgetBackground else WidgetInk,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = GlanceModifier
                    .background(if (readToday) WidgetInk else WidgetFaint)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

/** 2x1 mini bar: Blot reading stamp on the left and the streak count on the right. */
@Composable
private fun CompactStripContent(
    context: Context,
    streak: Int,
    card: GlanceModifier
) {
    Row(
        modifier = card,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            provider = ImageProvider(R.drawable.blot_reading_stamp),
            contentDescription = context.getString(R.string.app_name),
            contentScale = ContentScale.Fit,
            colorFilter = ColorFilter.tint(WidgetInk),
            modifier = GlanceModifier.size(width = 42.dp, height = 38.dp)
        )
        Column(
            modifier = GlanceModifier.defaultWeight().padding(start = 8.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = streak.toString(),
                style = TextStyle(
                    color = WidgetInk,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Serif
                )
            )
            Text(
                text = context.getString(R.string.widget_day_streak_label),
                style = TextStyle(
                    color = WidgetMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            )
        }
    }
}

/** 4x1 and 4x2+ layouts: elements distributed top-to-bottom so the card fills its height cleanly. */
@Composable
private fun WideWeekContent(
    context: Context,
    snapshot: WidgetSnapshot,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek,
    streak: Int,
    readToday: Boolean,
    size: DpSize,
    card: GlanceModifier
) {
    val showLetters = size.height >= LettersMinHeight
    val showFooter = size.height >= FooterMinHeight
    val dotSize = when {
        !showLetters -> 26.dp
        size.width >= LargeDotsMinWidth -> 34.dp
        else -> 28.dp
    }
    val daysReadThisWeek = snapshot.daysReadThisWeek(today, firstDayOfWeek)

    Column(modifier = card) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Logo(context, compact = false)
            Spacer(modifier = GlanceModifier.defaultWeight())
            if (streak > 0) {
                // A filled pill for a streak worth showing off.
                Text(
                    text = context.resources.getQuantityString(R.plurals.widget_streak, streak, streak),
                    style = TextStyle(color = WidgetBackground, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    modifier = GlanceModifier
                        .background(WidgetInk)
                        .cornerRadius(12.dp)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            } else {
                Text(
                    text = context.getString(R.string.widget_this_week),
                    style = TextStyle(color = WidgetMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                )
            }
        }
        Spacer(modifier = GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            snapshot.week(today, firstDayOfWeek).forEach { day ->
                DayColumn(context, day, showLetters, dotSize)
            }
        }
        if (showFooter) {
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = footerText(context, readToday, streak, daysReadThisWeek),
                style = TextStyle(
                    color = WidgetMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                ),
                modifier = GlanceModifier.fillMaxWidth()
            )
        }
    }
}

private fun footerText(
    context: Context,
    readToday: Boolean,
    streak: Int,
    daysReadThisWeek: Int
): String = when {
    readToday -> context.getString(R.string.widget_read_today_week, daysReadThisWeek)
    streak > 0 && daysReadThisWeek > 0 -> context.getString(R.string.widget_keep_streak_week, daysReadThisWeek)
    streak > 0 -> context.getString(R.string.widget_keep_streak)
    daysReadThisWeek > 0 -> context.getString(R.string.widget_week_progress, daysReadThisWeek)
    else -> context.getString(R.string.widget_no_streak)
}

/** The app's logo, a wide mark kept at its own proportions. */
@Composable
private fun Logo(context: Context, compact: Boolean) {
    Image(
        provider = ImageProvider(R.drawable.inkle_logo_blot_dot),
        contentDescription = context.getString(R.string.app_name),
        contentScale = ContentScale.Fit,
        modifier = GlanceModifier.size(
            width = if (compact) 52.dp else 62.dp,
            height = if (compact) 18.dp else 22.dp
        )
    )
}

/** The day's full name, for the screen reader, and its one-letter label. */
private fun DayOfWeek.names(): Pair<String, String> {
    val locale = Locale.getDefault()
    return getDisplayName(DateTextStyle.FULL, locale) to getDisplayName(DateTextStyle.NARROW, locale)
}

@Composable
private fun RowScope.DayColumn(
    context: Context,
    day: WeeklyDayStatus,
    showLetter: Boolean,
    dotSize: Dp
) {
    val (name, letter) = day.dayOfWeek.names()
    Column(
        modifier = GlanceModifier.defaultWeight(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showLetter) {
            Text(
                text = letter,
                style = TextStyle(
                    color = if (day.isToday) WidgetInk else WidgetMuted,
                    fontSize = 12.sp,
                    fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium
                )
            )
        }
        // A filled circle with a check for a day read; a ring for a day not read, thicker for today.
        val drawable = when {
            day.hasRead -> R.drawable.widget_dot_read
            day.isToday -> R.drawable.widget_dot_today
            else -> R.drawable.widget_dot_ring
        }
        val tint = when {
            day.hasRead || day.isToday -> WidgetInk
            day.isFuture -> WidgetFaint
            else -> WidgetMuted
        }
        Image(
            provider = ImageProvider(drawable),
            contentDescription = context.getString(
                if (day.hasRead) R.string.widget_day_read else R.string.widget_day_unread,
                name
            ),
            colorFilter = ColorFilter.tint(tint),
            modifier = GlanceModifier.size(dotSize).padding(top = if (showLetter) 6.dp else 0.dp)
        )
    }
}

/**
 * Redraws the widget at midnight and when the phone's date or time zone changes, besides the
 * system's periodic refresh, so a new day doesn't show up late.
 */
class ReadingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ReadingWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_DATE_CHANGED || intent.action == Intent.ACTION_TIMEZONE_CHANGED) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.Default).launch {
                try {
                    refreshReadingWidgets(context)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
