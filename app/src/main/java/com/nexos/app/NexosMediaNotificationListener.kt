package com.nexos.app

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

internal class NexosMediaNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) = Unit
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = Unit
}
