package com.shimul.edgeglass

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.app.Notification

class MediaNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn:StatusBarNotification?) {
        val n=sbn?.notification ?: return
        if(n.category!=Notification.CATEGORY_TRANSPORT) return
        val title=n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val artist=n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        sendBroadcast(android.content.Intent("com.shimul.edgeglass.MEDIA").setPackage(packageName).putExtra("title",if(artist.isBlank()) title else "$title • $artist"))
    }
}