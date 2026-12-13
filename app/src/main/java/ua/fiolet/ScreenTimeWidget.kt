package ua.fiolet

import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.Calendar

// Виджет: сколько времени сегодня был включён экран, часы:минуты
class ScreenTimeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ScreenTimeWidget::class.java))
            if (ids.isEmpty()) return
            // нажатие на виджет обновляет его
            val update = Intent(context, ScreenTimeWidget::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            val views = RemoteViews(context.packageName, R.layout.widget)
            views.setTextViewText(R.id.time, today(context))
            views.setOnClickPendingIntent(
                R.id.time,
                PendingIntent.getBroadcast(
                    context, 0, update,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            manager.updateAppWidget(ids, views)
        }

        private fun today(context: Context): String {
            val now = System.currentTimeMillis()
            val midnight = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val events = context.getSystemService(UsageStatsManager::class.java)
                .queryEvents(midnight, now) ?: return "--:--"
            val event = UsageEvents.Event()
            var total = 0L
            var since: Long? = null
            var first = true
            var any = false
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                any = true
                when (event.eventType) {
                    UsageEvents.Event.SCREEN_INTERACTIVE -> {
                        since = event.timeStamp
                        first = false
                    }
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                        // если экран горел ещё с полуночи
                        val start = since ?: if (first) midnight else null
                        if (start != null) total += event.timeStamp - start
                        since = null
                        first = false
                    }
                }
            }
            // нет доступа к статистике
            if (!any) return "--:--"
            since?.let { total += now - it }
            val minutes = total / 60000
            return "%d:%02d".format(minutes / 60, minutes % 60)
        }
    }
}
