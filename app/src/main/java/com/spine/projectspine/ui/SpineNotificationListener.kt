package com.spine.projectspine.ui

import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.service.notification.NotificationListenerService
import android.content.ComponentName

class SpineNotificationListener : NotificationListenerService(), MediaSessionManager.OnActiveSessionsChangedListener {
    companion object {
        @Volatile var spotifyController: MediaController? = null
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        runCatching {
            val mgr = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            mgr.addOnActiveSessionsChangedListener(this, ComponentName(this, SpineNotificationListener::class.java))
            refresh(mgr.getActiveSessions(ComponentName(this, SpineNotificationListener::class.java)))
        }
    }

    override fun onListenerDisconnected() {
        runCatching {
            val mgr = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            mgr.removeOnActiveSessionsChangedListener(this)
        }
        super.onListenerDisconnected()
    }

    override fun onActiveSessionsChanged(controllers: MutableList<MediaController>?) {
        refresh(controllers)
    }

    private fun refresh(controllers: List<MediaController>?) {
        val list = controllers ?: emptyList()
        spotifyController = list.firstOrNull { it.packageName == "com.spotify.music" } ?: list.firstOrNull()
    }
}
