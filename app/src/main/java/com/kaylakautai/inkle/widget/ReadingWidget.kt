package com.kaylakautai.inkle.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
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
 * The widget has three layouts, picked by its height. One row high it's the logo, the streak and
 * the week's dots; from [LettersMinHeight] the dots get their weekday letters; from
 * [FooterMinHeight] there's also a line saying where the reader stands today.
 */
private val LettersMinHeight = 110.dp
private val FooterMinHeight = 140.dp
private val WidgetSizes = setOf(
    DpSize(250.dp, 70.dp),
    DpSize(250.dp, LettersMinHeight),
    DpSize(250.dp, FooterMinHeight)
)

/**
 * The reader's week at a glance: the logo, the streak, and a dot for each day of the week,
 * checked for the days they read. Tapping it opens the app on the Session tab. It draws from the
 * [WidgetSnapshot] the app keeps up to date ([ReadingWidgetUpdater]) and works out "today" each
 * time it's drawn, so a new day shows up on the next refresh even if the app isn't running.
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
    val height = LocalSize.current.height
    val showLetters = height >= LettersMinHeight
    val showFooter = height >= FooterMinHeight
    val card = GlanceModifier.fillMaxSize()
        .background(WidgetBackground)
        .cornerRadius(24.dp)
        .padding(if (showLetters) 16.dp else 12.dp)
        .clickable(actionStartActivity(sessionIntent(context)))

    if (!snapshot.signedIn) {
        Column(
            modifier = card,
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Logo(context)
            Text(
                text = context.getString(R.string.widget_signed_out),
                style = TextStyle(color = WidgetMuted, fontSize = 12.sp, textAlign = TextAlign.Center),
                modifier = GlanceModifier.padding(top = 6.dp)
            )
        }
        return
    }

    val streak = snapshot.streak(today)
    Column(modifier = card, verticalAlignment = Alignment.CenterVertically) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Logo(context)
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
        Row(
            modifier = GlanceModifier.fillMaxWidth().padding(top = if (showLetters) 10.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            snapshot.week(today, firstDayOfWeek).forEach { day -> DayColumn(context, day, showLetters) }
        }
        if (showFooter) {
            Text(
                text = context.getString(
                    when {
                        today in snapshot.readDays -> R.string.widget_read_today
                        streak > 0 -> R.string.widget_keep_streak
                        else -> R.string.widget_no_streak
                    }
                ),
                style = TextStyle(
                    color = WidgetMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                ),
                modifier = GlanceModifier.fillMaxWidth().padding(top = 10.dp)
            )
        }
    }
}

/** The app's logo, a wide mark kept at its own proportions. */
@Composable
private fun Logo(context: Context) {
    Image(
        provider = ImageProvider(R.drawable.inkle_logo_blot_dot),
        contentDescription = context.getString(R.string.app_name),
        contentScale = ContentScale.Fit,
        modifier = GlanceModifier.size(width = 58.dp, height = 20.dp)
    )
}

/** The day's full name, for the screen reader, and its one-letter label. */
private fun DayOfWeek.names(): Pair<String, String> {
    val locale = Locale.getDefault()
    return getDisplayName(DateTextStyle.FULL, locale) to getDisplayName(DateTextStyle.NARROW, locale)
}

@Composable
private fun RowScope.DayColumn(context: Context, day: WeeklyDayStatus, showLetter: Boolean) {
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
                    fontSize = 11.sp,
                    fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal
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
        val dotSize = if (showLetter) 28.dp else 24.dp
        Image(
            provider = ImageProvider(drawable),
            contentDescription = context.getString(
                if (day.hasRead) R.string.widget_day_read else R.string.widget_day_unread,
                name
            ),
            colorFilter = ColorFilter.tint(tint),
            modifier = GlanceModifier.size(dotSize).padding(top = if (showLetter) 4.dp else 0.dp)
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
