package com.example.sync

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import android.view.KeyEvent
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationManagerCompat
import com.example.service.MediaNotificationListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object YouTubeSyncManager {
    private const val TAG = "YouTubeSyncManager"

    const val PACKAGE_YOUTUBE = "com.google.android.youtube"
    const val PACKAGE_YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"
    const val PACKAGE_SPOTIFY = "com.spotify.music"

    fun isSupportedMediaPackage(pkg: String?): Boolean {
        return pkg == PACKAGE_YOUTUBE || pkg == PACKAGE_YOUTUBE_MUSIC || pkg == PACKAGE_SPOTIFY
    }

    fun getActiveControllerPackage(): String? = activeMediaController?.packageName

    private fun resolveAppDisplayName(packageName: String): String {
        return when (packageName) {
            PACKAGE_SPOTIFY -> "Spotify"
            PACKAGE_YOUTUBE_MUSIC -> "YouTube Music"
            PACKAGE_YOUTUBE -> "YouTube"
            else -> "Media Player"
        }
    }

    private fun isPlaybackStatePlaying(state: PlaybackState?): Boolean {
        val code = state?.state ?: return false
        return code == PlaybackState.STATE_PLAYING ||
            code == PlaybackState.STATE_BUFFERING ||
            code == PlaybackState.STATE_FAST_FORWARDING ||
            code == PlaybackState.STATE_REWINDING
    }

    private val _syncState = MutableStateFlow(YouTubeSyncState())
    val syncState: StateFlow<YouTubeSyncState> = _syncState.asStateFlow()

    private var activeMediaController: MediaController? = null
    private var appContext: Context? = null
    private var inAppPlayer: InAppYouTubePlayer? = null

    private var simulationJob: Job? = null
    private var resolveJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main)

    private var isDashboardForeground: Boolean = false
    private var lastExternalPlayingTimestampMs: Long = 0L
    private var lastPauseFromTakeoverMs: Long = 0L
    private var lastTakenOverTrackKey: String = ""
    private var failedInAppTrackKey: String = ""
    private var handedBackTrackKey: String = ""
    private var userPausedInApp: Boolean = false
    private var candidateVideoIds: List<String> = emptyList()
    private var candidateIndex: Int = 0

    private fun buildTrackKey(state: YouTubeSyncState = _syncState.value): String {
        return "${state.title}|${state.artistOrChannel}|${state.sourceVideoId}"
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            updatePlaybackState(state)
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            updateMetadata(metadata)
        }

        override fun onSessionDestroyed() {
            Log.d(TAG, "MediaSession destroyed")
            activeMediaController = null
            if (!_syncState.value.isSimulated && !_syncState.value.isTakenOverInApp) {
                _syncState.value = _syncState.value.copy(
                    isAppPlaying = false
                )
            }
        }
    }

    fun init(context: Context) {
        val appCtx = context.applicationContext
        if (appContext == null) {
            appContext = appCtx
        }
    }

    fun getOrCreateInAppPlayer(context: Context): InAppYouTubePlayer {
        val ctx = context.applicationContext
        appContext = ctx
        inAppPlayer?.let { return it }

        return InAppYouTubePlayer(
            context = ctx,
            onReady = {
                Log.d(TAG, "InAppYouTubePlayer ready")
            },
            onPlayingChanged = { playing ->
                if (_syncState.value.isTakenOverInApp) {
                    _syncState.value = _syncState.value.copy(
                        isInAppPlaying = playing,
                        inAppError = null
                    )
                }
            },
            onProgress = { posMs, durMs ->
                if (_syncState.value.isTakenOverInApp) {
                    _syncState.value = _syncState.value.copy(
                        currentPositionMs = posMs,
                        durationMs = if (durMs > 0) durMs else _syncState.value.durationMs,
                        lastUpdateTimeMs = System.currentTimeMillis()
                    )
                }
            },
            onEnded = {
                if (_syncState.value.isTakenOverInApp) {
                    skipNext()
                }
            },
            onError = { code ->
                Log.w(TAG, "InAppYouTubePlayer embed error code=$code")
                handleInAppEmbedError(code)
            }
        ).also {
            inAppPlayer = it
        }
    }

    private fun handleInAppEmbedError(code: Int) {
        // Error 101 / 150 means video owner disabled embedding; try next search candidate
        if (candidateIndex + 1 < candidateVideoIds.size) {
            candidateIndex++
            val nextId = candidateVideoIds[candidateIndex]
            _syncState.value = _syncState.value.copy(
                inAppVideoId = nextId,
                inAppError = null
            )
            val startSec = (_syncState.value.currentPositionMs / 1000L).toInt().coerceAtLeast(0)
            inAppPlayer?.loadVideo(nextId, startSec)
        } else {
            failedInAppTrackKey = lastTakenOverTrackKey
            _syncState.value = _syncState.value.copy(
                isInAppPlaying = false,
                inAppError = "Playback restricted by uploader (Error $code). Tap Open YT App to watch."
            )
        }
    }

    fun setDashboardForeground(context: Context, inForeground: Boolean) {
        appContext = context.applicationContext
        isDashboardForeground = inForeground
        if (inForeground) {
            MediaNotificationListenerService.refreshActiveSessions()
            maybeAutoTakeOverInApp()
        }
    }

    fun setInAppPlaybackEnabled(enabled: Boolean) {
        _syncState.value = _syncState.value.copy(inAppPlaybackEnabled = enabled)
        if (!enabled && _syncState.value.isTakenOverInApp) {
            stopInAppPlayback(resetTakenOver = true)
        } else if (enabled && isDashboardForeground) {
            maybeAutoTakeOverInApp()
        }
    }

    fun toggleShowInAppVideo() {
        _syncState.value = _syncState.value.copy(
            showInAppVideo = !_syncState.value.showInAppVideo
        )
    }

    fun onServiceConnected(service: MediaNotificationListenerService) {
        appContext = service.applicationContext
        _syncState.value = _syncState.value.copy(
            isConnectedToService = true,
            hasNotificationPermission = true
        )
    }

    fun onServiceDisconnected() {
        _syncState.value = _syncState.value.copy(
            isConnectedToService = false
        )
    }

    fun checkNotificationAccess(context: Context): Boolean {
        appContext = context.applicationContext
        val hasAccess = hasNotificationAccess(context)
        val isYtInstalled = isPackageInstalled(context, PACKAGE_YOUTUBE)
        val isYtMusicInstalled = isPackageInstalled(context, PACKAGE_YOUTUBE_MUSIC)

        _syncState.value = _syncState.value.copy(
            hasNotificationPermission = hasAccess,
            isYouTubeInstalled = isYtInstalled,
            isYouTubeMusicInstalled = isYtMusicInstalled
        )

        if (hasAccess && !_syncState.value.isConnectedToService) {
            try {
                val component = ComponentName(context, MediaNotificationListenerService::class.java)
                NotificationListenerService.requestRebind(component)
            } catch (e: Exception) {
                Log.w(TAG, "Could not requestRebind for MediaNotificationListenerService", e)
            }
        }
        return hasAccess
    }

    fun hasNotificationAccess(context: Context): Boolean {
        val myComponent = ComponentName(context, MediaNotificationListenerService::class.java)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            try {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (nm != null && nm.isNotificationListenerAccessGranted(myComponent)) {
                    return true
                }
            } catch (_: Exception) {}
        }

        try {
            if (NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)) {
                return true
            }
        } catch (_: Exception) {}

        val enabledListeners = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false

        val flat = myComponent.flattenToString()
        val shortFlat = myComponent.flattenToShortString()
        return enabledListeners.split(':').any { it == flat || it == shortFlat }
    }

    fun openNotificationSettings(context: Context) {
        val myComponent = ComponentName(context, MediaNotificationListenerService::class.java)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val detailIntent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).apply {
                    putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, myComponent.flattenToString())
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (detailIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(detailIntent)
                    return
                }
            } catch (_: Exception) {}
        }

        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }

    fun setPlaybackMode(mode: SyncPlaybackMode) {
        _syncState.value = _syncState.value.copy(playbackMode = mode)
    }

    fun setActiveController(controller: MediaController?) {
        if (controller != null && controller.packageName == appContext?.packageName) return
        if (activeMediaController == controller) return

        try {
            activeMediaController?.unregisterCallback(controllerCallback)
        } catch (_: Exception) {}

        activeMediaController = controller

        if (controller != null) {
            val pkg = controller.packageName ?: ""
            val appName = resolveAppDisplayName(pkg)
            val isSwitchingSource = _syncState.value.sourcePackage != pkg

            // If user switched to Spotify (or another non-YouTube player), stop in-app YouTube takeover
            if (pkg != PACKAGE_YOUTUBE && pkg != PACKAGE_YOUTUBE_MUSIC && _syncState.value.isTakenOverInApp) {
                stopInAppPlayback(resetTakenOver = true)
            }

            if (isSwitchingSource) {
                userPausedInApp = false
                failedInAppTrackKey = ""
                lastTakenOverTrackKey = ""
                handedBackTrackKey = ""
            }

            _syncState.value = _syncState.value.copy(
                sourcePackage = pkg,
                sourceAppName = appName,
                sourceVideoId = if (pkg == PACKAGE_SPOTIFY) null else _syncState.value.sourceVideoId,
                isSimulated = false,
                inAppError = if (isSwitchingSource) null else _syncState.value.inAppError
            )

            try {
                controller.registerCallback(controllerCallback)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to register controller callback", e)
            }

            updatePlaybackState(controller.playbackState)
            updateMetadata(controller.metadata)
        }
    }

    fun updateFromNotification(sbn: StatusBarNotification, context: Context) {
        appContext = context.applicationContext
        val pkg = sbn.packageName ?: return
        if (pkg == context.packageName) return
        if (!isSupportedMediaPackage(pkg)) return

        val extras = sbn.notification.extras ?: return
        val token = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION) as? MediaSession.Token
        }

        // Ignore non-media notifications (e.g., Spotify/YouTube promos or downloads)
        if (token == null && sbn.notification.category != Notification.CATEGORY_TRANSPORT) {
            return
        }

        if (token != null) {
            try {
                val controller = MediaController(context, token)
                val currentActive = activeMediaController
                val incomingPlaying = isPlaybackStatePlaying(controller.playbackState)
                val currentPlaying = isPlaybackStatePlaying(currentActive?.playbackState)

                // Switch immediately if incoming is playing, or current active isn't playing, or same package
                if (incomingPlaying || !currentPlaying || currentActive?.packageName == pkg) {
                    setActiveController(controller)
                }
                return
            } catch (e: Exception) {
                Log.w(TAG, "Could not create MediaController from token", e)
            }
        }

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""

        val artist = if (text.isNotBlank()) text else subText
        val appName = resolveAppDisplayName(pkg)

        if (title.isNotBlank()) {
            if (pkg == PACKAGE_SPOTIFY && _syncState.value.isTakenOverInApp) {
                stopInAppPlayback(resetTakenOver = true)
            }

            val prevTitle = _syncState.value.title
            if (title != prevTitle || _syncState.value.sourcePackage != pkg) {
                userPausedInApp = false
                failedInAppTrackKey = ""
                handedBackTrackKey = ""
            }
            lastExternalPlayingTimestampMs = System.currentTimeMillis()
            _syncState.value = _syncState.value.copy(
                sourcePackage = pkg,
                sourceAppName = appName,
                sourceVideoId = if (pkg == PACKAGE_SPOTIFY) null else _syncState.value.sourceVideoId,
                title = title,
                artistOrChannel = artist,
                isAppPlaying = true,
                isSimulated = false,
                lastUpdateTimeMs = System.currentTimeMillis()
            )
            if (pkg == PACKAGE_YOUTUBE || pkg == PACKAGE_YOUTUBE_MUSIC) {
                maybeAutoTakeOverInApp()
            }
        }
    }

    fun onNotificationRemoved(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (isSupportedMediaPackage(pkg)) {
            if (_syncState.value.sourcePackage == pkg &&
                !_syncState.value.isSimulated &&
                !_syncState.value.isTakenOverInApp
            ) {
                _syncState.value = _syncState.value.copy(
                    isAppPlaying = false
                )
            }
        }
    }

    private fun updatePlaybackState(state: PlaybackState?) {
        if (state == null) return
        val isPlaying = state.state == PlaybackState.STATE_PLAYING ||
                state.state == PlaybackState.STATE_BUFFERING ||
                state.state == PlaybackState.STATE_FAST_FORWARDING ||
                state.state == PlaybackState.STATE_REWINDING

        val now = System.currentTimeMillis()
        if (isPlaying) {
            lastExternalPlayingTimestampMs = now
            // If user explicitly pressed play in the external YouTube app while DashPlayer is in background,
            // clear paused flag so returning to DashPlayer resumes taking over playback in-app
            if (!isDashboardForeground) {
                userPausedInApp = false
            }

            // If user manually hit Play on YouTube PiP / notification after in-app takeover settled,
            // yield gracefully to external YouTube PiP instead of fighting over audio focus.
            val currentState = _syncState.value
            val takeoverSettled = (now - lastPauseFromTakeoverMs) > 2500L
            if (state.state == PlaybackState.STATE_PLAYING &&
                currentState.isTakenOverInApp &&
                takeoverSettled &&
                (currentState.sourcePackage == PACKAGE_YOUTUBE ||
                    currentState.sourcePackage == PACKAGE_YOUTUBE_MUSIC ||
                    currentState.sourcePackage == null)
            ) {
                handedBackTrackKey = buildTrackKey(currentState)
                stopInAppPlayback(resetTakenOver = true)
                _syncState.value = _syncState.value.copy(
                    isAppPlaying = true,
                    currentPositionMs = state.position,
                    lastUpdateTimeMs = now
                )
                return
            }
        }

        // Don't overwrite in-app scrubber position if DashPlayer currently owns playback
        val pos = if (_syncState.value.isTakenOverInApp) {
            _syncState.value.currentPositionMs
        } else {
            state.position
        }

        _syncState.value = _syncState.value.copy(
            isAppPlaying = isPlaying,
            currentPositionMs = pos,
            lastUpdateTimeMs = now
        )

        if (isPlaying && isDashboardForeground) {
            maybeAutoTakeOverInApp()
        }
    }

    private fun updateMetadata(metadata: MediaMetadata?) {
        if (metadata == null) return
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata.description.title?.toString()
            ?: ""
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_AUTHOR)
            ?: metadata.description.subtitle?.toString()
            ?: ""
        val album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?: metadata.description.description?.toString()
            ?: ""
        val duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION)

        val artBitmap: Bitmap? = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.description.iconBitmap

        val directVideoId = listOfNotNull(
            metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID),
            metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_URI),
            metadata.description.mediaId,
            metadata.description.mediaUri?.toString()
        ).firstNotNullOfOrNull { extractVideoId(it) }

        if (title.isNotEmpty()) {
            val newTrackKey = "$title|$artist|$directVideoId"
            val isNewTrack = newTrackKey != lastTakenOverTrackKey && newTrackKey != handedBackTrackKey
            if (isNewTrack) {
                userPausedInApp = false
                failedInAppTrackKey = ""
                handedBackTrackKey = ""
            }

            _syncState.value = _syncState.value.copy(
                sourceVideoId = directVideoId,
                title = title,
                artistOrChannel = artist,
                albumOrCategory = album,
                durationMs = if (duration > 0) duration else _syncState.value.durationMs,
                artworkBitmap = artBitmap,
                lastUpdateTimeMs = System.currentTimeMillis()
            )

            if (isDashboardForeground && (isNewTrack || _syncState.value.isAppPlaying)) {
                maybeAutoTakeOverInApp()
            }
        }
    }

    private fun maybeAutoTakeOverInApp() {
        val state = _syncState.value
        val ctx = appContext ?: return
        if (!isDashboardForeground || !state.inAppPlaybackEnabled || state.isSimulated) return
        if (state.isSpotify) return
        if (state.sourcePackage != null &&
            state.sourcePackage != PACKAGE_YOUTUBE &&
            state.sourcePackage != PACKAGE_YOUTUBE_MUSIC
        ) return
        if (state.title.isBlank()) return
        if (userPausedInApp) return

        val currentKey = buildTrackKey(state)
        if (currentKey == failedInAppTrackKey || currentKey == handedBackTrackKey) return

        val recentlyPlayingExternally = state.isAppPlaying ||
            (System.currentTimeMillis() - lastExternalPlayingTimestampMs) <= 6000L

        if (!recentlyPlayingExternally) return
        if (state.isTakenOverInApp && currentKey == lastTakenOverTrackKey && state.inAppVideoId != null) {
            return
        }

        takeOverPlaybackInApp(ctx)
    }

    fun takeOverPlaybackInApp(
        context: Context? = appContext,
        onFailureFallback: (() -> Unit)? = null
    ) {
        val ctx = context?.applicationContext ?: appContext
        if (ctx == null) {
            onFailureFallback?.invoke()
            return
        }
        appContext = ctx
        val state = _syncState.value
        if (state.isSpotify) {
            onFailureFallback?.invoke()
            return
        }
        if (state.title.isBlank() && state.sourceVideoId == null) {
            onFailureFallback?.invoke()
            return
        }

        userPausedInApp = false
        val trackKey = buildTrackKey(state)
        lastTakenOverTrackKey = trackKey
        if (onFailureFallback == null) {
            // Explicit user takeover request retries even if previously failed or handed back
            failedInAppTrackKey = ""
            handedBackTrackKey = ""
        }

        resolveJob?.cancel()
        resolveJob = scope.launch {
            _syncState.value = _syncState.value.copy(
                isResolvingVideo = true,
                inAppError = null
            )

            val directId = state.sourceVideoId
            val resolvedIds = if (directId != null) {
                listOf(directId)
            } else {
                YouTubeVideoResolver.resolveVideoIds(state.title, state.artistOrChannel)
            }

            // Bail out cleanly if user switched to Spotify or handed back while resolving
            if (_syncState.value.isSpotify || trackKey == handedBackTrackKey) {
                _syncState.value = _syncState.value.copy(isResolvingVideo = false)
                return@launch
            }

            if (resolvedIds.isEmpty()) {
                failedInAppTrackKey = trackKey
                if (onFailureFallback != null) {
                    _syncState.value = _syncState.value.copy(
                        isResolvingVideo = false
                    )
                    onFailureFallback.invoke()
                } else {
                    _syncState.value = _syncState.value.copy(
                        isResolvingVideo = false,
                        inAppError = "Could not load video in-app. Tap Open YT App."
                    )
                }
                return@launch
            }

            candidateVideoIds = resolvedIds
            candidateIndex = 0
            val videoId = resolvedIds.first()
            val startSec = (_syncState.value.currentPositionMs / 1000L).toInt().coerceAtLeast(0)

            // Pause external YouTube / YT Music app so PiP stops competing for audio/focus,
            // then wait briefly so Android processes PiP audio-focus release before WebView starts.
            pauseExternalControllerForTakeover()
            delay(180)

            if (_syncState.value.isSpotify || trackKey == handedBackTrackKey) {
                _syncState.value = _syncState.value.copy(isResolvingVideo = false)
                return@launch
            }

            val showVideo = _syncState.value.sourcePackage != PACKAGE_YOUTUBE_MUSIC
            _syncState.value = _syncState.value.copy(
                isTakenOverInApp = true,
                isInAppPlaying = true,
                inAppVideoId = videoId,
                isResolvingVideo = false,
                showInAppVideo = showVideo,
                inAppError = null
            )

            val player = getOrCreateInAppPlayer(ctx)
            player.loadVideo(videoId, startSec)
        }
    }

    fun playCustomVideoInApp(context: Context, videoId: String, title: String = "YouTube Video", artist: String = "YouTube") {
        appContext = context.applicationContext
        userPausedInApp = false
        failedInAppTrackKey = ""
        handedBackTrackKey = ""
        candidateVideoIds = listOf(videoId)
        candidateIndex = 0
        lastTakenOverTrackKey = "$title|$artist|$videoId"

        pauseExternalControllerForTakeover()

        _syncState.value = _syncState.value.copy(
            sourcePackage = PACKAGE_YOUTUBE,
            sourceAppName = "YouTube",
            sourceVideoId = videoId,
            title = title,
            artistOrChannel = artist,
            albumOrCategory = "In-App Player",
            isSimulated = false,
            isTakenOverInApp = true,
            isInAppPlaying = true,
            inAppVideoId = videoId,
            isResolvingVideo = false,
            showInAppVideo = true,
            currentPositionMs = 0L,
            inAppError = null
        )

        getOrCreateInAppPlayer(context).loadVideo(videoId, 0)
    }

    private fun pauseExternalControllerForTakeover() {
        lastPauseFromTakeoverMs = System.currentTimeMillis()
        if (activeMediaController == null) {
            MediaNotificationListenerService.refreshActiveSessions()
        }
        val controller = activeMediaController
        if (controller != null) {
            try {
                controller.transportControls?.pause()
                return
            } catch (e: Exception) {
                Log.w(TAG, "Could not pause external MediaController during takeover", e)
            }
        }
        dispatchMediaKeyEvent(KeyEvent.KEYCODE_MEDIA_PAUSE)
    }

    fun stopInAppPlayback(resetTakenOver: Boolean = true) {
        resolveJob?.cancel()
        inAppPlayer?.pause()
        if (resetTakenOver) {
            _syncState.value = _syncState.value.copy(
                isTakenOverInApp = false,
                isInAppPlaying = false,
                inAppVideoId = null,
                isResolvingVideo = false,
                inAppError = null
            )
        } else {
            _syncState.value = _syncState.value.copy(
                isInAppPlaying = false
            )
        }
    }

    fun handBackToYouTubeApp(context: Context) {
        val state = _syncState.value
        val videoId = state.inAppVideoId ?: state.sourceVideoId
        val startSec = (state.currentPositionMs / 1000L).toInt().coerceAtLeast(0)
        if (state.title.isNotBlank() || state.sourceVideoId != null) {
            handedBackTrackKey = buildTrackKey(state)
        }
        stopInAppPlayback(resetTakenOver = true)
        if (state.sourcePackage == PACKAGE_YOUTUBE_MUSIC && videoId == null) {
            openInYouTubeMusic(context)
        } else {
            openInYouTubeApp(context, videoId, startSec)
        }
    }

    fun releaseInAppPlayer() {
        resolveJob?.cancel()
        inAppPlayer?.release()
        inAppPlayer = null
    }

    // Transport Controls
    fun play() {
        val state = _syncState.value
        if (state.isSimulated) {
            _syncState.value = state.copy(isAppPlaying = true)
            startSimulationProgress()
            return
        }

        userPausedInApp = false

        // 1. Resume in-app WebView player when taken over without errors (YouTube only)
        if (!state.isSpotify && state.isTakenOverInApp && state.inAppVideoId != null && state.inAppError == null) {
            val player = inAppPlayer
            if (player != null) {
                player.play()
            } else {
                val ctx = appContext
                if (ctx != null) {
                    val startSec = (state.currentPositionMs / 1000L).toInt().coerceAtLeast(0)
                    getOrCreateInAppPlayer(ctx).loadVideo(state.inAppVideoId, startSec)
                }
            }
            _syncState.value = state.copy(isInAppPlaying = true)
            return
        }

        // 2. If in-app embed failed for this track, hand playback back to external YouTube controller
        if (!state.isSpotify && state.isTakenOverInApp && state.inAppError != null) {
            failedInAppTrackKey = "${state.title}|${state.artistOrChannel}|${state.sourceVideoId}"
            stopInAppPlayback(resetTakenOver = true)
            resumeExternalController()
            return
        }

        // 3. Try taking over in-app playback for YouTube if enabled and not previously failed;
        //    if resolution fails, immediately fall back to unpausing external controller.
        val currentKey = buildTrackKey(state)
        if (!state.isSpotify &&
            state.inAppPlaybackEnabled &&
            (state.title.isNotBlank() || state.sourceVideoId != null) &&
            state.inAppError == null &&
            currentKey != failedInAppTrackKey &&
            currentKey != handedBackTrackKey
        ) {
            takeOverPlaybackInApp(onFailureFallback = { resumeExternalController() })
            return
        }

        // 4. Otherwise unpause external MediaController directly (Spotify, or external YouTube)
        resumeExternalController()
    }

    private fun resumeExternalController() {
        userPausedInApp = false
        if (activeMediaController == null) {
            MediaNotificationListenerService.refreshActiveSessions()
        }

        val controller = activeMediaController
        if (controller != null) {
            try {
                controller.transportControls?.play()
                _syncState.value = _syncState.value.copy(
                    isAppPlaying = true,
                    isTakenOverInApp = false,
                    isInAppPlaying = false,
                    inAppError = null
                )
                return
            } catch (e: Exception) {
                Log.e(TAG, "Failed to play via MediaController", e)
            }
        }

        // Fallback: dispatch hardware media play key if MediaController detached while paused
        dispatchMediaKeyEvent(KeyEvent.KEYCODE_MEDIA_PLAY)
        if (_syncState.value.title.isNotBlank()) {
            _syncState.value = _syncState.value.copy(
                isAppPlaying = true,
                isTakenOverInApp = false,
                isInAppPlaying = false,
                inAppError = null
            )
        }
    }

    private fun pauseExternalController() {
        if (activeMediaController == null) {
            MediaNotificationListenerService.refreshActiveSessions()
        }
        val controller = activeMediaController
        if (controller != null) {
            try {
                controller.transportControls?.pause()
                return
            } catch (e: Exception) {
                Log.e(TAG, "Failed to pause via MediaController", e)
            }
        }
        dispatchMediaKeyEvent(KeyEvent.KEYCODE_MEDIA_PAUSE)
    }

    private fun dispatchMediaKeyEvent(keyCode: Int) {
        val ctx = appContext ?: return
        try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        } catch (e: Exception) {
            Log.w(TAG, "Failed to dispatch media key $keyCode", e)
        }
    }

    fun pause() {
        val state = _syncState.value
        if (state.isSimulated) {
            _syncState.value = state.copy(isAppPlaying = false)
            return
        }
        if (state.isTakenOverInApp) {
            userPausedInApp = true
            inAppPlayer?.pause()
            _syncState.value = state.copy(isInAppPlaying = false)
            return
        }
        userPausedInApp = true
        pauseExternalController()
        _syncState.value = state.copy(isAppPlaying = false)
    }

    fun togglePlayPause() {
        if (_syncState.value.isEffectivelyPlaying) {
            pause()
        } else {
            play()
        }
    }

    @VisibleForTesting
    internal fun updateStateForTesting(state: YouTubeSyncState) {
        _syncState.value = state
    }

    @VisibleForTesting
    internal fun simulatePlaybackStateForTesting(
        playbackStateCode: Int,
        positionMs: Long = 0L,
        lastTakeoverElapsedMs: Long? = null
    ) {
        if (lastTakeoverElapsedMs != null) {
            lastPauseFromTakeoverMs = System.currentTimeMillis() - lastTakeoverElapsedMs
        }
        val state = PlaybackState.Builder()
            .setState(playbackStateCode, positionMs, 1f)
            .build()
        updatePlaybackState(state)
    }

    @VisibleForTesting
    internal fun setDashboardForegroundForTesting(inForeground: Boolean) {
        isDashboardForeground = inForeground
    }

    @VisibleForTesting
    internal fun isTrackHandedBackForTesting(): Boolean {
        val currentKey = buildTrackKey(_syncState.value)
        return handedBackTrackKey.isNotEmpty() && handedBackTrackKey == currentKey
    }

    fun skipNext() {
        if (_syncState.value.isSimulated) {
            cycleDemoTrack(forward = true)
            return
        }
        userPausedInApp = false
        handedBackTrackKey = ""
        try {
            activeMediaController?.transportControls?.skipToNext()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to skipNext via MediaController", e)
        }
    }

    fun skipPrevious() {
        if (_syncState.value.isSimulated) {
            cycleDemoTrack(forward = false)
            return
        }
        userPausedInApp = false
        handedBackTrackKey = ""
        try {
            activeMediaController?.transportControls?.skipToPrevious()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to skipPrevious via MediaController", e)
        }
    }

    fun seekTo(positionMs: Long) {
        val state = _syncState.value
        if (state.isSimulated) {
            _syncState.value = state.copy(currentPositionMs = positionMs)
            return
        }
        if (state.isTakenOverInApp) {
            inAppPlayer?.seekTo(positionMs)
            _syncState.value = state.copy(currentPositionMs = positionMs)
            return
        }
        try {
            activeMediaController?.transportControls?.seekTo(positionMs)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to seek via MediaController", e)
        }
    }

    // App Launchers & Handoff
    fun openInYouTubeApp(context: Context, videoId: String? = null, timeSeconds: Int = 0) {
        val url = if (videoId != null) {
            if (timeSeconds > 0) "https://www.youtube.com/watch?v=$videoId&t=${timeSeconds}s"
            else "https://www.youtube.com/watch?v=$videoId"
        } else {
            "https://www.youtube.com"
        }

        launchPackageUrl(context, PACKAGE_YOUTUBE, url)
    }

    fun openInYouTubeMusic(context: Context) {
        launchPackageUrl(context, PACKAGE_YOUTUBE_MUSIC, "https://music.youtube.com")
    }

    fun openSpotifyApp(context: Context) {
        try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(PACKAGE_SPOTIFY)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return
            }
        } catch (_: Exception) {}
        launchPackageUrl(context, PACKAGE_SPOTIFY, "https://open.spotify.com")
    }

    fun openActiveSourceApp(context: Context) {
        val state = _syncState.value
        when {
            state.isSpotify -> openSpotifyApp(context)
            state.isTakenOverInApp -> handBackToYouTubeApp(context)
            state.sourcePackage == PACKAGE_YOUTUBE_MUSIC -> openInYouTubeMusic(context)
            else -> openInYouTubeApp(context)
        }
    }

    fun searchInSpotifyApp(context: Context, query: String) {
        val encoded = Uri.encode(query.trim())
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:$encoded")).apply {
                setPackage(PACKAGE_SPOTIFY)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            launchPackageUrl(context, PACKAGE_SPOTIFY, "https://open.spotify.com/search/$encoded")
        }
    }

    fun searchInYouTubeApp(context: Context, query: String) {
        val encoded = Uri.encode(query.trim())
        val targetPkg = if (_syncState.value.playbackMode == SyncPlaybackMode.YOUTUBE_MUSIC) {
            PACKAGE_YOUTUBE_MUSIC
        } else {
            PACKAGE_YOUTUBE
        }
        val baseUrl = if (targetPkg == PACKAGE_YOUTUBE_MUSIC) {
            "https://music.youtube.com/search?q=$encoded"
        } else {
            "https://www.youtube.com/results?search_query=$encoded"
        }
        launchPackageUrl(context, targetPkg, baseUrl)
    }

    fun openSearchOrUrlInYouTubeApp(context: Context, input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            openInYouTubeApp(context)
            return
        }
        val videoId = extractVideoId(trimmed)
        if (videoId != null) {
            if (_syncState.value.inAppPlaybackEnabled) {
                playCustomVideoInApp(context, videoId, "Shared YouTube Video", "YouTube")
            } else {
                openInYouTubeApp(context, videoId)
            }
        } else if (trimmed.startsWith("https://music.youtube.com", ignoreCase = true) ||
            trimmed.startsWith("http://music.youtube.com", ignoreCase = true)
        ) {
            launchPackageUrl(context, PACKAGE_YOUTUBE_MUSIC, trimmed)
        } else if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            launchPackageUrl(context, PACKAGE_YOUTUBE, trimmed)
        } else {
            searchInYouTubeApp(context, trimmed)
        }
    }

    fun extractVideoId(url: String): String? {
        val patterns = listOf(
            java.util.regex.Pattern.compile("(?<=youtu.be/|watch\\?v=|/videos/|embed/|shorts/)[^#&?/]*"),
            java.util.regex.Pattern.compile("^[a-zA-Z0-9_-]{11}$")
        )
        for (pattern in patterns) {
            val matcher = pattern.matcher(url)
            if (matcher.find()) {
                val candidate = matcher.group()
                if (candidate.length == 11) return candidate
            }
        }
        return null
    }

    private fun launchPackageUrl(context: Context, packageName: String, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to open $packageName with url $url", e)
            }
        }
    }

    // Demo / Simulation Mode for testing & instant feedback
    private val demoTracks = listOf(
        Triple("Starboy (Official Video)", "The Weeknd ft. Daft Punk", 230000L),
        Triple("Blinding Lights (Live Driving Mix)", "The Weeknd", 202000L),
        Triple("Midnight City (Roadtrip Anthem)", "M83", 244000L),
        Triple("Nightcall (Drive Soundtrack)", "Kavinsky", 259000L),
        Triple("Resonance (Chillwave 4K)", "HOME", 212000L)
    )
    private var demoTrackIndex = 0

    fun toggleDemoSync(enable: Boolean? = null) {
        val shouldEnable = enable ?: !_syncState.value.isSimulated
        if (shouldEnable) {
            val track = demoTracks[demoTrackIndex]
            _syncState.value = _syncState.value.copy(
                isSimulated = true,
                isAppPlaying = true,
                sourcePackage = PACKAGE_YOUTUBE,
                sourceAppName = "YouTube App (Demo Sync)",
                title = track.first,
                artistOrChannel = track.second,
                albumOrCategory = "YouTube Live Audio",
                durationMs = track.third,
                currentPositionMs = 45000L,
                playbackMode = SyncPlaybackMode.YOUTUBE_APP
            )
            startSimulationProgress()
        } else {
            simulationJob?.cancel()
            simulationJob = null
            _syncState.value = _syncState.value.copy(
                isSimulated = false,
                isAppPlaying = false,
                title = "",
                artistOrChannel = "",
                playbackMode = SyncPlaybackMode.AUTO
            )
        }
    }

    private fun cycleDemoTrack(forward: Boolean) {
        demoTrackIndex = if (forward) {
            (demoTrackIndex + 1) % demoTracks.size
        } else {
            if (demoTrackIndex - 1 < 0) demoTracks.size - 1 else demoTrackIndex - 1
        }
        val track = demoTracks[demoTrackIndex]
        _syncState.value = _syncState.value.copy(
            title = track.first,
            artistOrChannel = track.second,
            durationMs = track.third,
            currentPositionMs = 0L,
            isAppPlaying = true
        )
    }

    private fun startSimulationProgress() {
        simulationJob?.cancel()
        simulationJob = scope.launch {
            while (_syncState.value.isSimulated) {
                delay(1000)
                if (_syncState.value.isAppPlaying) {
                    val next = _syncState.value.currentPositionMs + 1000
                    if (next >= _syncState.value.durationMs && _syncState.value.durationMs > 0) {
                        cycleDemoTrack(forward = true)
                    } else {
                        _syncState.value = _syncState.value.copy(currentPositionMs = next)
                    }
                }
            }
        }
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}
