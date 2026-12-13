package com.example.service

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.sync.YouTubeSyncManager

class MediaNotificationListenerService : NotificationListenerService() {

    companion object {
        private const val TAG = "MediaNotifListener"
        private var activeInstance: MediaNotificationListenerService? = null

        fun refreshActiveSessions() {
            activeInstance?.queryActiveSessions()
        }
    }

    private var mediaSessionManager: MediaSessionManager? = null
    private var componentName: ComponentName? = null

    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        findAndAttachBestController(controllers)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(TAG, "NotificationListener connected")
        activeInstance = this
        YouTubeSyncManager.onServiceConnected(this)

        try {
            mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            componentName = ComponentName(this, MediaNotificationListenerService::class.java)

            mediaSessionManager?.let { mgr ->
                componentName?.let { comp ->
                    val controllers = mgr.getActiveSessions(comp)
                    findAndAttachBestController(controllers)
                    mgr.addOnActiveSessionsChangedListener(sessionListener, comp)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing MediaSessionManager listener", e)
        }
    }

    private fun queryActiveSessions() {
        try {
            val mgr = mediaSessionManager ?: (getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)
            val comp = componentName ?: ComponentName(this, MediaNotificationListenerService::class.java)
            if (mgr != null) {
                findAndAttachBestController(mgr.getActiveSessions(comp))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error refreshing active sessions", e)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.i(TAG, "NotificationListener disconnected")
        if (activeInstance == this) {
            activeInstance = null
        }
        YouTubeSyncManager.onServiceDisconnected()
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionListener)
        } catch (_: Exception) {}
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        sbn?.let {
            if (it.packageName == packageName) return
            YouTubeSyncManager.updateFromNotification(it, this)
            if (YouTubeSyncManager.isSupportedMediaPackage(it.packageName)) {
                queryActiveSessions()
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        sbn?.let {
            if (it.packageName == packageName) return
            YouTubeSyncManager.onNotificationRemoved(it)
        }
    }

    private fun findAndAttachBestController(controllers: List<MediaController>?) {
        val externalControllers = controllers?.filter { it.packageName != packageName }
        if (externalControllers.isNullOrEmpty()) return

        // 1. Prefer any supported app (Spotify, YouTube, YT Music) that is actively playing right now
        val playingSupported = externalControllers.firstOrNull {
            YouTubeSyncManager.isSupportedMediaPackage(it.packageName) && isControllerPlaying(it)
        }
        if (playingSupported != null) {
            YouTubeSyncManager.setActiveController(playingSupported)
            return
        }

        // 2. Otherwise prefer any other actively playing media session
        val playingOther = externalControllers.firstOrNull { isControllerPlaying(it) }
        if (playingOther != null) {
            YouTubeSyncManager.setActiveController(playingOther)
            return
        }

        // 3. If nothing is currently playing (e.g., user paused Spotify or YouTube from card),
        //    keep the currently attached session if it is still present so unpause keeps working.
        val currentPkg = YouTubeSyncManager.getActiveControllerPackage()
        if (currentPkg != null) {
            val currentStillPresent = externalControllers.firstOrNull { it.packageName == currentPkg }
            if (currentStillPresent != null) {
                YouTubeSyncManager.setActiveController(currentStillPresent)
                return
            }
        }

        // 4. Fallback to any available supported controller (Spotify / YouTube / YT Music)
        val anySupported = externalControllers.firstOrNull {
            YouTubeSyncManager.isSupportedMediaPackage(it.packageName)
        }
        if (anySupported != null) {
            YouTubeSyncManager.setActiveController(anySupported)
            return
        }

        // 5. General media session fallback
        externalControllers.firstOrNull()?.let {
            YouTubeSyncManager.setActiveController(it)
        }
    }

    private fun isControllerPlaying(controller: MediaController): Boolean {
        val state = controller.playbackState?.state ?: return false
        return state == PlaybackState.STATE_PLAYING ||
            state == PlaybackState.STATE_BUFFERING ||
            state == PlaybackState.STATE_FAST_FORWARDING ||
            state == PlaybackState.STATE_REWINDING
    }

    override fun onDestroy() {
        super.onDestroy()
        if (activeInstance == this) {
            activeInstance = null
        }
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionListener)
        } catch (_: Exception) {}
    }
}
