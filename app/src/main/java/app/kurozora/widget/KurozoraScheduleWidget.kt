package app.kurozora.widget

import app.kurozora.core.i18n.AndroidAppStrings
import app.kurozora.core.util.currentAppLocale
import app.kurozora.ui.R
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.kurozora.ui.MainActivity

/**
 * Jetpack Glance Home Screen widget displaying Today's Anime Schedule and (in expanded 4x3+ size)
 * Up Next Reminders, styled with the user's active Kurozora theme tokens.
 *
 * Reads strictly from local [WidgetSnapshotStore] inside [provideGlance] — zero network calls
 * and zero Koin runtime lookups so widget rendering can never crash on cold home-screen boot.
 */
class KurozoraScheduleWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT_SIZE, EXPANDED_SIZE)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshotStore(context).read()
        provideContent {
            KurozoraScheduleWidgetContent(
                context = context,
                snapshot = snapshot,
            )
        }
    }

    companion object {
        val COMPACT_SIZE = DpSize(250.dp, 110.dp)
        val EXPANDED_SIZE = DpSize(250.dp, 200.dp)

        fun createRouteIntent(context: Context, route: String): Intent =
            Intent(context, MainActivity::class.java).apply {
                // Unique action prevents PendingIntent extra collision across multiple RemoteViews rows
                action = "app.kurozora.widget.OPEN_ROUTE:$route"
                putExtra(MainActivity.EXTRA_DEEP_LINK_ROUTE, route)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
    }
}

class RefreshWidgetActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        WidgetSyncBridge.triggerImmediateWidgetRefresh(context)
        runCatching {
            KurozoraScheduleWidget().update(context, glanceId)
        }
    }
}

@Composable
private fun KurozoraScheduleWidgetContent(
    context: Context,
    snapshot: KurozoraWidgetSnapshot,
) {
    val size = LocalSize.current
    val isExpanded = size.height >= 180.dp
    val strings = AndroidAppStrings(context)

    val bgPrimary = Color(snapshot.bgPrimaryArgb)
    val bgSecondary = Color(snapshot.bgSecondaryArgb)
    val tint = Color(snapshot.tintArgb)
    val textPrimary = ColorProvider(Color(snapshot.textPrimaryArgb))
    val textSecondary = ColorProvider(Color(snapshot.textSecondaryArgb))
    val tintProvider = ColorProvider(tint)

    val scheduleLimit = if (isExpanded) WidgetSnapshotStore.MAX_TODAY_SCHEDULE_ITEMS else 3
    val todayItems = snapshot.todaySchedule.take(scheduleLimit)
    val reminderItems = if (isExpanded) {
        snapshot.upNextReminders.take(WidgetSnapshotStore.MAX_UP_NEXT_REMINDER_ITEMS)
    } else {
        emptyList()
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bgPrimary)
            .cornerRadius(16.dp)
            .padding(12.dp),
    ) {
        // Header row: Brand + Today label (opens /schedule) and Refresh action button
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(actionStartActivity(KurozoraScheduleWidget.createRouteIntent(context, "/schedule"))),
            ) {
                Text(
                    text = "KUROZORA",
                    style = TextStyle(
                        color = tintProvider,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = strings.get(R.string.widget_today_label, snapshot.dateLabel.ifBlank { strings.get(R.string.widget_schedule) }),
                    style = TextStyle(
                        color = textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }

            Box(
                modifier = GlanceModifier
                    .background(bgSecondary)
                    .cornerRadius(10.dp)
                    .clickable(actionRunCallback<RefreshWidgetActionCallback>())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "↻",
                    style = TextStyle(
                        color = tintProvider,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        if (todayItems.isEmpty() && reminderItems.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(bgSecondary)
                    .cornerRadius(12.dp)
                    .clickable(actionStartActivity(KurozoraScheduleWidget.createRouteIntent(context, "/schedule")))
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = strings.get(R.string.widget_empty_title),
                        style = TextStyle(
                            color = textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = strings.get(R.string.widget_empty_cta),
                        style = TextStyle(
                            color = tintProvider,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = GlanceModifier.fillMaxSize(),
            ) {
                if (todayItems.isNotEmpty()) {
                    items(todayItems) { item ->
                        Column(modifier = GlanceModifier.fillMaxWidth()) {
                            WidgetShowRow(
                                context = context,
                                item = item,
                                bgSecondary = bgSecondary,
                                textPrimary = textPrimary,
                                textSecondary = textSecondary,
                                tintProvider = tintProvider,
                            )
                            Spacer(modifier = GlanceModifier.height(6.dp))
                        }
                    }
                }

                if (reminderItems.isNotEmpty()) {
                    item {
                        Column(modifier = GlanceModifier.fillMaxWidth()) {
                            Spacer(modifier = GlanceModifier.height(4.dp))
                            Text(
                                text = strings.get(R.string.widget_up_next_reminders).uppercase(currentAppLocale()),
                                style = TextStyle(
                                    color = tintProvider,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                            )
                            Spacer(modifier = GlanceModifier.height(6.dp))
                        }
                    }
                    items(reminderItems) { item ->
                        Column(modifier = GlanceModifier.fillMaxWidth()) {
                            WidgetShowRow(
                                context = context,
                                item = item,
                                bgSecondary = bgSecondary,
                                textPrimary = textPrimary,
                                textSecondary = textSecondary,
                                tintProvider = tintProvider,
                            )
                            Spacer(modifier = GlanceModifier.height(6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetShowRow(
    context: Context,
    item: WidgetShowItem,
    bgSecondary: Color,
    textPrimary: ColorProvider,
    textSecondary: ColorProvider,
    tintProvider: ColorProvider,
) {
    val route = "/anime/${item.showId}"
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(bgSecondary)
            .cornerRadius(10.dp)
            .clickable(actionStartActivity(KurozoraScheduleWidget.createRouteIntent(context, route)))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = item.title,
                style = TextStyle(
                    color = textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = TextStyle(
                        color = textSecondary,
                        fontSize = 10.sp,
                    ),
                    maxLines = 1,
                )
            }
        }

        if (item.airTimeLabel.isNotBlank()) {
            Spacer(modifier = GlanceModifier.width(8.dp))
            Text(
                text = item.airTimeLabel,
                style = TextStyle(
                    color = tintProvider,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }
    }
}
