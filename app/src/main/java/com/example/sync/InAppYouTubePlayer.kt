package com.example.sync

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.VisibleForTesting

/**
 * Manages an embedded YouTube IFrame WebView player inside DashPlayer so currently
 * playing YouTube / YouTube Music videos or songs play directly in-app instead of PiP.
 *
 * Uses the app's HTTPS package origin for IFrame Referer/origin compliance (avoiding Error 152/153),
 * and automatically falls back to playing the mobile YouTube watch page inside the WebView
 * if an uploader disables third-party IFrame embedding (Errors 101 / 150 / 152 / 153).
 */
class InAppYouTubePlayer(
    private val context: Context,
    private val onReady: () -> Unit,
    private val onPlayingChanged: (Boolean) -> Unit,
    private val onProgress: (positionMs: Long, durationMs: Long) -> Unit,
    private val onEnded: () -> Unit,
    private val onError: (Int) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null

    var webView: WebView? = null
        private set

    private var isPlayerReady = false
    private var isWatchPageFallback = false
    private var usedWatchPageFallback = false
    private var isCurrentlyPlaying = false
    private var currentVideoId: String? = null
    private var pendingVideoId: String? = null
    private var pendingStartSeconds: Int = 0
    private var pendingPlayOnReady: Boolean = true
    private var pausedByAudioFocusLoss: Boolean = false
    private var startupFocusRetryCount: Int = 0

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        handleAudioFocusChange(change)
    }

    private val startupFocusRetryRunnable = Runnable {
        if (pausedByAudioFocusLoss && pendingPlayOnReady) {
            pausedByAudioFocusLoss = false
            play()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreateWebView(viewContext: Context): WebView {
        webView?.let { existing ->
            existing.onResume()
            existing.resumeTimers()
            return existing
        }

        val view = WebView(viewContext).apply {
            try {
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
            } catch (_: Exception) {}

            try {
                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)
                cookieManager.setAcceptThirdPartyCookies(this, true)
            } catch (_: Exception) {}

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                cacheMode = WebSettings.LOAD_DEFAULT
                useWideViewPort = true
                loadWithOverviewMode = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = false
                }
                userAgentString =
                    "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
            }

            webChromeClient = object : WebChromeClient() {
                override fun getDefaultVideoPoster(): Bitmap {
                    return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase() ?: return true
                    // Block intent:// or vnd.youtube:// redirects so playback stays inside DashPlayer
                    return scheme != "http" && scheme != "https"
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (view != null && isWatchPageFallback && url != null &&
                        (url.contains("youtube.com/watch") ||
                            url.contains("youtube.com/shorts") ||
                            url.contains("youtu.be/"))
                    ) {
                        injectWatchPageBridge(view)
                    }
                }
            }
            addJavascriptInterface(PlayerJsBridge(), "DashBridge")
            onResume()
            resumeTimers()
        }

        webView = view
        loadHtmlShell(view, pendingVideoId ?: currentVideoId ?: "", pendingStartSeconds)
        return view
    }

    private fun loadHtmlShell(view: WebView, initialVideoId: String, startSeconds: Int) {
        val safeStart = startSeconds.coerceAtLeast(0)
        val appOrigin = buildAppOrigin(context.packageName)
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                <meta name="referrer" content="strict-origin-when-cross-origin">
                <style>
                    * { margin: 0; padding: 0; box-sizing: border-box; background-color: #000; }
                    html, body, #player { width: 100%; height: 100%; overflow: hidden; }
                </style>
            </head>
            <body>
                <div id="player"></div>
                <script>
                    var player = null;
                    var progressTimer = null;
                    var retryTimer = null;
                    var retryCount = 0;
                    var userPaused = false;
                    var autoMutedForStart = false;
                    var initialId = '$initialVideoId';
                    var initialStart = $safeStart;

                    function onYouTubeIframeAPIReady() {
                        player = new YT.Player('player', {
                            height: '100%',
                            width: '100%',
                            videoId: initialId || undefined,
                            playerVars: {
                                'playsinline': 1,
                                'autoplay': 1,
                                'controls': 1,
                                'rel': 0,
                                'modestbranding': 1,
                                'enablejsapi': 1,
                                'origin': '$appOrigin',
                                'widget_referrer': '$appOrigin',
                                'start': initialStart
                            },
                            events: {
                                'onReady': handleReady,
                                'onStateChange': handleStateChange,
                                'onError': handleError
                            }
                        });
                    }

                    function scheduleAutoplayRetry() {
                        if (retryTimer) clearTimeout(retryTimer);
                        retryTimer = setTimeout(function() {
                            if (userPaused || !player || typeof player.getPlayerState !== 'function') return;
                            var st = player.getPlayerState();
                            if (st === -1 || st === 5) {
                                retryCount++;
                                try {
                                    if (retryCount >= 2 && typeof player.mute === 'function') {
                                        autoMutedForStart = true;
                                        player.mute();
                                    }
                                    player.playVideo();
                                } catch(e) {}
                                if (retryCount < 3) {
                                    scheduleAutoplayRetry();
                                }
                            }
                        }, 800);
                    }

                    function handleReady(event) {
                        if (window.DashBridge) window.DashBridge.onReady();
                        if (initialId && !userPaused) {
                            retryCount = 0;
                            try { event.target.playVideo(); } catch(e) {}
                            scheduleAutoplayRetry();
                        }
                        startProgressPolling();
                    }

                    function handleStateChange(event) {
                        if (event.data === 1 && autoMutedForStart) {
                            autoMutedForStart = false;
                            try { if (player && typeof player.unMute === 'function') player.unMute(); } catch(e) {}
                        }
                        if (window.DashBridge) {
                            window.DashBridge.onStateChange(event.data);
                        }
                    }

                    function handleError(event) {
                        if (window.DashBridge) {
                            window.DashBridge.onError(event.data || -1);
                        }
                    }

                    function startProgressPolling() {
                        if (progressTimer) clearInterval(progressTimer);
                        progressTimer = setInterval(function() {
                            try {
                                if (player && typeof player.getCurrentTime === 'function' && typeof player.getDuration === 'function') {
                                    var cur = player.getCurrentTime() || 0;
                                    var dur = player.getDuration() || 0;
                                    if (dur > 0 && window.DashBridge) {
                                        window.DashBridge.onProgress(cur, dur);
                                    }
                                }
                            } catch(e) {}
                        }, 900);
                    }

                    function dashLoadVideo(id, startSec) {
                        initialId = id;
                        initialStart = startSec || 0;
                        userPaused = false;
                        retryCount = 0;
                        try {
                            if (player && typeof player.loadVideoById === 'function') {
                                player.loadVideoById({ videoId: id, startSeconds: startSec || 0 });
                                player.playVideo();
                                scheduleAutoplayRetry();
                            }
                        } catch(e) {}
                    }

                    function dashPlay() {
                        userPaused = false;
                        retryCount = 0;
                        try {
                            if (player && typeof player.playVideo === 'function') {
                                if (typeof player.isMuted === 'function' && player.isMuted() && !autoMutedForStart) {
                                    player.unMute();
                                }
                                player.playVideo();
                                scheduleAutoplayRetry();
                            }
                        } catch(e) {}
                    }
                    function dashPause() {
                        userPaused = true;
                        if (retryTimer) clearTimeout(retryTimer);
                        try {
                            if (player && typeof player.pauseVideo === 'function') {
                                player.pauseVideo();
                            }
                        } catch(e) {}
                    }
                    function dashSeekTo(sec) { try { if (player && player.seekTo) player.seekTo(sec, true); } catch(e) {} }
                </script>
                <script src="https://www.youtube.com/iframe_api"></script>
            </body>
            </html>
        """.trimIndent()

        isPlayerReady = false
        isWatchPageFallback = false
        view.onResume()
        view.resumeTimers()
        view.loadDataWithBaseURL("$appOrigin/", html, "text/html", "UTF-8", null)
    }

    private fun loadWatchPageFallback(videoId: String, startSeconds: Int) {
        val view = webView ?: return
        isPlayerReady = false
        isWatchPageFallback = true
        usedWatchPageFallback = true
        pendingPlayOnReady = true
        requestAudioFocus()
        view.onResume()
        view.resumeTimers()
        view.loadUrl(buildWatchUrl(videoId, startSeconds))
    }

    private fun injectWatchPageBridge(view: WebView) {
        val js = """
            (function() {
                if (window.__dashWatchHooked) return;
                window.__dashWatchHooked = true;
                window.__dashUserPaused = false;

                try {
                    var style = document.createElement('style');
                    style.textContent = [
                        'ytm-mobile-topbar-renderer, .mobile-topbar-header, #header-bar,',
                        'ytm-promoted-sparkles-web-renderer, ytm-companion-slot-renderer,',
                        'ytm-comments-entry-point-header-renderer, ytm-item-section-renderer,',
                        '.related-chips-slot-renderer, ytm-pivot-bar-renderer, .ytm-autonav-bar,',
                        'ytm-mealbar-promo-renderer, .watch-below-the-player { display: none !important; }',
                        'html, body { background: #000 !important; margin: 0 !important; padding: 0 !important; overflow: hidden !important; }',
                        '#player-container-id, ytm-player, #movie_player { position: fixed !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; z-index: 9999 !important; background: #000 !important; }',
                        '#player-container-id video, ytm-player video, #movie_player video { width: 100% !important; height: 100% !important; object-fit: contain !important; }'
                    ].join(' ');
                    document.head.appendChild(style);
                } catch(e) {}

                var hookedVideo = null;

                function tryPlayVideo(v) {
                    if (!v || window.__dashUserPaused) return;
                    try {
                        v.muted = false;
                        var p = v.play();
                        if (p && typeof p.catch === 'function') {
                            p.catch(function() {
                                var btn = document.querySelector('button[aria-label*="Play" i], .ytp-large-play-button, .ytm-custom-control-button, .player-controls-middle button, .player-controls-content button');
                                if (btn) {
                                    try { btn.click(); } catch(e) {}
                                }
                                setTimeout(function() {
                                    if (!window.__dashUserPaused && v.paused) {
                                        try {
                                            v.muted = true;
                                            var mp = v.play();
                                            if (mp && typeof mp.then === 'function') {
                                                mp.then(function() {
                                                    setTimeout(function() {
                                                        try { v.muted = false; } catch(e) {}
                                                    }, 300);
                                                }).catch(function() {});
                                            }
                                        } catch(e) {}
                                    }
                                }, 180);
                            });
                        }
                    } catch(e) {}
                }

                function attachToVideo(v) {
                    if (!v || hookedVideo === v) return;
                    hookedVideo = v;

                    v.addEventListener('play', function() {
                        if (window.DashBridge) window.DashBridge.onStateChange(1);
                    });
                    v.addEventListener('playing', function() {
                        if (v.muted && !window.__dashUserPaused) {
                            try { v.muted = false; } catch(e) {}
                        }
                        if (window.DashBridge) window.DashBridge.onStateChange(1);
                    });
                    v.addEventListener('pause', function() {
                        if (!v.ended && window.DashBridge) window.DashBridge.onStateChange(2);
                    });
                    v.addEventListener('ended', function() {
                        if (window.DashBridge) window.DashBridge.onStateChange(0);
                    });
                    v.addEventListener('timeupdate', function() {
                        if (window.DashBridge && v.duration && isFinite(v.duration)) {
                            window.DashBridge.onProgress(v.currentTime || 0, v.duration || 0);
                        }
                    });

                    tryPlayVideo(v);

                    if (window.DashBridge) {
                        window.DashBridge.onReady();
                        if (!v.paused) {
                            window.DashBridge.onStateChange(1);
                        }
                    }
                }

                window.dashPlay = function() {
                    window.__dashUserPaused = false;
                    var v = hookedVideo || document.querySelector('video');
                    if (v) {
                        tryPlayVideo(v);
                    }
                };

                window.dashPause = function() {
                    window.__dashUserPaused = true;
                    var v = hookedVideo || document.querySelector('video');
                    if (v) {
                        try { v.pause(); } catch(e) {}
                    }
                };

                window.dashSeekTo = function(sec) {
                    var v = hookedVideo || document.querySelector('video');
                    if (v && isFinite(sec)) {
                        try { v.currentTime = sec; } catch(e) {}
                    }
                };

                var attempts = 0;
                var poll = setInterval(function() {
                    attempts++;
                    var v = document.querySelector('video');
                    if (v) {
                        attachToVideo(v);
                        if (!window.__dashUserPaused && v.paused && attempts <= 10) {
                            tryPlayVideo(v);
                        }
                        try {
                            var unmuteBtn = document.querySelector('.ytp-unmute, button[aria-label*="Unmute" i], button[aria-label*="Tap to unmute" i]');
                            if (unmuteBtn) unmuteBtn.click();
                        } catch(e) {}
                    }
                    if ((hookedVideo && !hookedVideo.paused && attempts > 10) || attempts > 60) {
                        clearInterval(poll);
                    }
                }, 350);
            })();
        """.trimIndent()
        view.evaluateJavascript(js, null)
    }

    fun loadVideo(videoId: String, startSeconds: Int = 0) {
        mainHandler.removeCallbacks(startupFocusRetryRunnable)
        currentVideoId = videoId
        pendingVideoId = videoId
        pendingStartSeconds = startSeconds.coerceAtLeast(0)
        pendingPlayOnReady = true
        pausedByAudioFocusLoss = false
        usedWatchPageFallback = false
        startupFocusRetryCount = 0
        requestAudioFocus()

        mainHandler.post {
            val view = webView ?: getOrCreateWebView(context)
            view.onResume()
            view.resumeTimers()
            if (isPlayerReady && !isWatchPageFallback) {
                view.evaluateJavascript("dashLoadVideo('$videoId', $pendingStartSeconds);", null)
            } else {
                isWatchPageFallback = false
                loadHtmlShell(view, videoId, pendingStartSeconds)
            }
        }
    }

    fun play() {
        mainHandler.removeCallbacks(startupFocusRetryRunnable)
        pendingPlayOnReady = true
        pausedByAudioFocusLoss = false
        requestAudioFocus()
        mainHandler.post {
            val view = webView ?: if (!pendingVideoId.isNullOrEmpty()) getOrCreateWebView(context) else null
            if (view != null && isPlayerReady) {
                view.onResume()
                view.resumeTimers()
                view.evaluateJavascript("dashPlay();", null)
            } else if (view != null && !pendingVideoId.isNullOrEmpty()) {
                view.onResume()
                view.resumeTimers()
                if (isWatchPageFallback) {
                    loadWatchPageFallback(pendingVideoId!!, pendingStartSeconds)
                } else {
                    loadHtmlShell(view, pendingVideoId!!, pendingStartSeconds)
                }
            }
        }
    }

    fun pause() {
        mainHandler.removeCallbacks(startupFocusRetryRunnable)
        pendingPlayOnReady = false
        pausedByAudioFocusLoss = false
        pauseWebViewOnly()
    }

    private fun pauseWebViewOnly() {
        mainHandler.post {
            webView?.evaluateJavascript("dashPause();", null)
        }
    }

    fun seekTo(positionMs: Long) {
        val sec = (positionMs / 1000.0).coerceAtLeast(0.0)
        mainHandler.post {
            webView?.evaluateJavascript("dashSeekTo($sec);", null)
        }
    }

    fun release() {
        mainHandler.removeCallbacks(startupFocusRetryRunnable)
        mainHandler.post {
            try {
                webView?.evaluateJavascript("dashPause();", null)
                webView?.destroy()
            } catch (_: Exception) {}
            webView = null
            isPlayerReady = false
            isWatchPageFallback = false
            usedWatchPageFallback = false
            isCurrentlyPlaying = false
            currentVideoId = null
            pendingVideoId = null
        }
    }

    private fun handleAudioFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (pendingPlayOnReady || isCurrentlyPlaying) {
                    pausedByAudioFocusLoss = true
                }
                pauseWebViewOnly()
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                if (!isPlayerReady && pendingPlayOnReady && startupFocusRetryCount < 2) {
                    // YouTube PiP briefly contended for focus while handing off; retry once settled
                    startupFocusRetryCount++
                    pausedByAudioFocusLoss = true
                    pauseWebViewOnly()
                    mainHandler.removeCallbacks(startupFocusRetryRunnable)
                    mainHandler.postDelayed(startupFocusRetryRunnable, 450L)
                } else {
                    pause()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                mainHandler.removeCallbacks(startupFocusRetryRunnable)
                if (pausedByAudioFocusLoss) {
                    pausedByAudioFocusLoss = false
                    play()
                }
            }
        }
    }

    @VisibleForTesting
    internal fun simulateAudioFocusChangeForTesting(change: Int) {
        handleAudioFocusChange(change)
    }

    @VisibleForTesting
    internal fun isPendingPlayOnReadyForTesting(): Boolean = pendingPlayOnReady

    @VisibleForTesting
    internal fun isPausedByAudioFocusLossForTesting(): Boolean = pausedByAudioFocusLoss

    private fun requestAudioFocus() {
        try {
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (audioFocusRequest == null) {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                    audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(attrs)
                        .setAcceptsDelayedFocusGain(true)
                        .setOnAudioFocusChangeListener(focusChangeListener)
                        .build()
                }
                audioFocusRequest?.let { audioManager?.requestAudioFocus(it) }
            } else {
                @Suppress("DEPRECATION")
                audioManager?.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
            if (result == AudioManager.AUDIOFOCUS_REQUEST_DELAYED) {
                pausedByAudioFocusLoss = true
            }
        } catch (_: Exception) {}
    }

    inner class PlayerJsBridge {
        @JavascriptInterface
        fun onReady() {
            mainHandler.post {
                isPlayerReady = true
                onReady.invoke()
                val pending = pendingVideoId
                if (!isWatchPageFallback && !pending.isNullOrEmpty() && pending != currentVideoId) {
                    currentVideoId = pending
                    webView?.evaluateJavascript("dashLoadVideo('$pending', $pendingStartSeconds);", null)
                } else if (pendingPlayOnReady) {
                    webView?.evaluateJavascript("dashPlay();", null)
                }
            }
        }

        @JavascriptInterface
        fun onStateChange(state: Int) {
            mainHandler.post {
                when (state) {
                    1 -> {
                        isCurrentlyPlaying = true
                        pausedByAudioFocusLoss = false
                        requestAudioFocus()
                        onPlayingChanged.invoke(true)
                    }
                    2 -> {
                        isCurrentlyPlaying = false
                        onPlayingChanged.invoke(false)
                    }
                    0 -> {
                        isCurrentlyPlaying = false
                        onPlayingChanged.invoke(false)
                        onEnded.invoke()
                    }
                }
            }
        }

        @JavascriptInterface
        fun onProgress(currentSec: Double, durationSec: Double) {
            if (currentSec > 0) {
                pendingStartSeconds = currentSec.toInt()
            }
            mainHandler.post {
                onProgress.invoke((currentSec * 1000).toLong(), (durationSec * 1000).toLong())
            }
        }

        @JavascriptInterface
        fun onError(code: Int) {
            mainHandler.post {
                val videoId = pendingVideoId ?: currentVideoId
                if (!isWatchPageFallback && !usedWatchPageFallback && !videoId.isNullOrBlank() &&
                    isEmbedRestrictionError(code)
                ) {
                    loadWatchPageFallback(videoId, pendingStartSeconds)
                } else {
                    onError.invoke(code)
                }
            }
        }
    }

    companion object {
        internal fun isEmbedRestrictionError(code: Int): Boolean {
            return code == 101 || code == 150 || code == 152 || code == 153 || code == 5
        }

        internal fun buildAppOrigin(packageName: String): String {
            val sanitized = packageName.trim().lowercase().replace(Regex("[^a-z0-9._-]"), "")
            val host = if (sanitized.isNotBlank()) sanitized else "com.example"
            return "https://$host"
        }

        internal fun buildWatchUrl(videoId: String, startSeconds: Int): String {
            val safeId = Uri.encode(videoId.trim())
            val safeStart = startSeconds.coerceAtLeast(0)
            return if (safeStart > 0) {
                "https://m.youtube.com/watch?v=$safeId&t=${safeStart}s"
            } else {
                "https://m.youtube.com/watch?v=$safeId"
            }
        }
    }
}
