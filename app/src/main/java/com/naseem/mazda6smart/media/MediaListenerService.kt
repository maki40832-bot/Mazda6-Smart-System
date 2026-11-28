package com.naseem.mazda6smart.media

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.naseem.mazda6smart.info.Note
import com.naseem.mazda6smart.info.NotesHub
import com.naseem.mazda6smart.util.Prefs3

/**
 * Enabled once by the user ("notification access"). Used for two things only:
 *  1. seeing the active media session (title / cover) of the running player;
 *  2. showing notifications posted by Infocar (driving warnings, trip info…) on the dashboard.
 * Notifications of every other app are ignored and nothing is sent anywhere.
 */
class MediaListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val key = Prefs3.notesApp(this)
        if (key.isBlank() || !sbn.packageName.contains(key, ignoreCase = true)) return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        val appName = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (e: Exception) { sbn.packageName }
        NotesHub.add(this, Note(System.currentTimeMillis(), appName, title, text))
    }
}
