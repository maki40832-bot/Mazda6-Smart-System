package com.naseem.mazda6smart.media

import android.service.notification.NotificationListenerService

/**
 * Only exists so Android lets the app see the active media session (title / artist / cover)
 * of whatever player is running. The user enables it once in system settings. No notifications are read or stored.
 */
class MediaListenerService : NotificationListenerService()
