package app.kurozora.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class KurozoraScheduleWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = KurozoraScheduleWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetSyncBridge.schedulePeriodicWidgetRefresh(context)
    }
}
