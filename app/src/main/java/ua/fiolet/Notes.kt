package ua.fiolet

import android.app.Notification
import android.graphics.drawable.Icon
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

// Только значки уведомлений, тексты не читаются и никуда не передаются
class Notes : NotificationListenerService() {
    companion object {
        @Volatile var icons: List<Icon> = emptyList()
    }

    private fun refresh() {
        icons = activeNotifications.distinctBy { it.packageName }.mapNotNull { it.notification.smallIcon }
    }

    override fun onListenerConnected() = refresh()
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refresh()
        // музыка, загрузки и прочие постоянные уведомления не считаются
        if (sbn != null && !sbn.isOngoing &&
            sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 &&
            prefs.on(S.kickNotes)
        ) Kick.send(1f)
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()
}
