package ua.fiolet

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import java.util.Calendar

// Сколько сегодня был включён экран, часы:минуты
object ScreenTime {
        fun today(context: Context): String {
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
