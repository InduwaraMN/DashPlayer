package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.audio.VolumeState
import com.example.sync.DEFAULT_DRIVING_MIXES
import com.example.sync.SyncPlaybackMode
import com.example.sync.YouTubeSyncManager
import com.example.sync.YouTubeSyncState

@Composable
fun MediaPlayerCard(
    onOpenSearchDialog: () -> Unit,
    modifier: Modifier = Modifier,
    youtubeSyncState: YouTubeSyncState = YouTubeSyncState(),
    onOpenSyncDialog: (() -> Unit)? = null,
    onSyncPlayPause: (() -> Unit)? = null,
    onSyncNext: (() -> Unit)? = null,
    onSyncPrev: (() -> Unit)? = null,
    onSyncSeek: ((Long) -> Unit)? = null,
    onTakeOverInApp: (() -> Unit)? = null,
    onToggleShowInAppVideo: (() -> Unit)? = null,
    onHandBackToYouTubeApp: (() -> Unit)? = null,
    onOpenInYouTubeApp: ((String?) -> Unit)? = null,
    onOpenInYouTubeMusic: (() -> Unit)? = null,
    onOpenSpotify: (() -> Unit)? = null,
    volumeState: VolumeState? = null,
    onOpenVolumeDialog: (() -> Unit)? = null,
    onSystemVolumeChange: ((Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val hasActiveTrack = youtubeSyncState.title.isNotBlank()
    val isPlayingNow = youtubeSyncState.isEffectivelyPlaying
    val isSpotifySource = youtubeSyncState.isSpotify
    val isMusicSource = !isSpotifySource && (
        youtubeSyncState.sourceAppName.contains("Music", ignoreCase = true) ||
            youtubeSyncState.playbackMode == SyncPlaybackMode.YOUTUBE_MUSIC
    )
    val isInAppActive = !isSpotifySource && youtubeSyncState.isTakenOverInApp && youtubeSyncState.inAppVideoId != null

    val brandPrimary by animateColorAsState(
        targetValue = if (isSpotifySource) Color(0xFF1DB954) else Color(0xFFFF0000),
        animationSpec = tween(durationMillis = 300),
        label = "brandPrimary"
    )
    val brandAccent by animateColorAsState(
        targetValue = if (isSpotifySource) Color(0xFF1ED760) else Color(0xFFFF4D4D),
        animationSpec = tween(durationMillis = 300),
        label = "brandAccent"
    )

    Card(
        modifier = modifier.testTag("media_player_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isPlayingNow) {
                brandPrimary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Header Row: Active Media App Branding, Playback Status & Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isPlayingNow || youtubeSyncState.isSimulated) {
                        PulsingDot(color = brandPrimary)
                    } else {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(brandPrimary.copy(alpha = 0.75f))
                        )
                    }

                    Text(
                        text = when {
                            isSpotifySource -> "SPOTIFY"
                            isMusicSource -> "YOUTUBE MUSIC"
                            hasActiveTrack -> "YOUTUBE"
                            else -> "MEDIA PLAYER"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = brandAccent,
                        letterSpacing = 0.8.sp
                    )

                    Surface(
                        color = brandPrimary.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, brandPrimary.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = when {
                                isSpotifySource && isPlayingNow -> "SPOTIFY LIVE"
                                isSpotifySource && hasActiveTrack -> "SPOTIFY"
                                isInAppActive && isPlayingNow -> "IN-APP LIVE"
                                isInAppActive -> "IN-APP"
                                youtubeSyncState.isResolvingVideo -> "LOADING..."
                                youtubeSyncState.isAppPlaying -> "LIVE SYNC"
                                hasActiveTrack -> "SYNCED"
                                youtubeSyncState.hasNotificationPermission -> "READY"
                                else -> "APP"
                            },
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = brandAccent,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }

                // Action buttons: Video toggle (if in-app), Sync Settings & Search
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isInAppActive) {
                        FilledTonalIconButton(
                            onClick = { onToggleShowInAppVideo?.invoke() ?: YouTubeSyncManager.toggleShowInAppVideo() },
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("toggle_in_app_video_btn"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (youtubeSyncState.showInAppVideo) {
                                    Color(0xFFFF0000).copy(alpha = 0.22f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = if (youtubeSyncState.showInAppVideo) {
                                    Color(0xFFFF4D4D)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        ) {
                            Icon(
                                imageVector = if (youtubeSyncState.showInAppVideo) Icons.Default.Tv else Icons.Default.MusicNote,
                                contentDescription = if (youtubeSyncState.showInAppVideo) "Audio Only Mode" else "Show Video",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    FilledTonalButton(
                        onClick = { onOpenSyncDialog?.invoke() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(32.dp)
                            .testTag("youtube_sync_mode_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (youtubeSyncState.isSyncedWithApp) {
                                brandPrimary.copy(alpha = 0.2f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (youtubeSyncState.isSyncedWithApp) {
                                brandAccent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    ) {
                        Icon(
                            imageVector = if (youtubeSyncState.hasNotificationPermission) Icons.Default.SyncLock else Icons.Default.Sync,
                            contentDescription = "Media Sync Settings",
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (youtubeSyncState.hasNotificationPermission) "Sync" else "Setup Sync",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    IconButton(
                        onClick = onOpenSearchDialog,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .testTag("search_youtube_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = if (isSpotifySource) "Search Spotify" else "Search YouTube",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (isInAppActive) {
                // ==========================================
                // IN-APP VIDEO / MUSIC PLAYER (REPLACES PIP)
                // ==========================================
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (youtubeSyncState.showInAppVideo) {
                                Modifier
                                    .height(176.dp)
                                    .padding(bottom = 10.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black)
                                    .border(1.dp, Color(0xFFFF0000).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            } else {
                                Modifier
                                    .size(1.dp)
                                    .alpha(0.01f)
                            }
                        )
                        .testTag("in_app_youtube_video_container")
                ) {
                    AndroidView(
                        factory = { ctx ->
                            val player = YouTubeSyncManager.getOrCreateInAppPlayer(ctx)
                            player.getOrCreateWebView(ctx).apply {
                                (parent as? ViewGroup)?.removeView(this)
                            }
                        },
                        update = { view ->
                            view.onResume()
                            view.resumeTimers()
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (youtubeSyncState.inAppError != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFB71C1C).copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = youtubeSyncState.inAppError,
                                fontSize = 11.sp,
                                color = Color(0xFFFF8A80),
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    onHandBackToYouTubeApp?.invoke() ?: YouTubeSyncManager.handBackToYouTubeApp(context)
                                }
                            ) {
                                Text("Open YT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }

            if (hasActiveTrack) {
                // ==========================================
                // TRACK METADATA + LIVE SCRUBBER
                // ==========================================
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!isInAppActive || !youtubeSyncState.showInAppVideo) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = if (isSpotifySource) {
                                            listOf(Color(0xFF0A2E17), Color(0xFF04140A))
                                        } else {
                                            listOf(Color(0xFF330000), Color(0xFF140000))
                                        }
                                    )
                                )
                                .border(1.dp, brandPrimary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .clickable {
                                    if (isSpotifySource) {
                                        onOpenSpotify?.invoke() ?: YouTubeSyncManager.openSpotifyApp(context)
                                    } else if (!isInAppActive) {
                                        onTakeOverInApp?.invoke() ?: YouTubeSyncManager.takeOverPlaybackInApp(context)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (youtubeSyncState.artworkBitmap != null) {
                                Image(
                                    bitmap = youtubeSyncState.artworkBitmap.asImageBitmap(),
                                    contentDescription = if (isSpotifySource) "Spotify Artwork" else "YouTube Artwork",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = when {
                                        isSpotifySource -> Icons.Default.GraphicEq
                                        isMusicSource -> Icons.Default.LibraryMusic
                                        else -> Icons.Default.SmartDisplay
                                    },
                                    contentDescription = if (isSpotifySource) "Spotify Track" else "YouTube Track",
                                    tint = brandAccent,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = youtubeSyncState.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = youtubeSyncState.artistOrChannel.ifBlank { youtubeSyncState.sourceAppName },
                            fontSize = 12.sp,
                            color = brandAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (youtubeSyncState.albumOrCategory.isNotBlank()) {
                            Text(
                                text = youtubeSyncState.albumOrCategory,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (youtubeSyncState.isResolvingVideo) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = brandAccent
                        )
                    } else if (isSpotifySource) {
                        if (isPlayingNow) {
                            EqualizerVisualizer(color = brandAccent)
                        } else {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = brandPrimary.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, brandPrimary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onOpenSpotify?.invoke() ?: YouTubeSyncManager.openSpotifyApp(context)
                                    }
                            ) {
                                Text(
                                    text = "Spotify",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = brandAccent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    } else if (!isInAppActive) {
                        FilledTonalButton(
                            onClick = {
                                onTakeOverInApp?.invoke() ?: YouTubeSyncManager.takeOverPlaybackInApp(context)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("take_over_in_app_btn"),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = brandPrimary.copy(alpha = 0.2f),
                                contentColor = brandAccent
                            )
                        ) {
                            Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Play Here", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    } else if (isPlayingNow) {
                        EqualizerVisualizer(color = brandAccent)
                    }
                }

                // Live Scrubbing Seekbar
                if (youtubeSyncState.durationMs > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    var isUserSeeking by remember { mutableStateOf(false) }
                    var userSeekPosition by remember { mutableFloatStateOf(0f) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = youtubeSyncState.formattedCurrentTime,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )

                        Slider(
                            value = if (isUserSeeking) userSeekPosition else youtubeSyncState.currentPositionMs.toFloat(),
                            onValueChange = {
                                isUserSeeking = true
                                userSeekPosition = it
                            },
                            onValueChangeFinished = {
                                isUserSeeking = false
                                onSyncSeek?.invoke(userSeekPosition.toLong())
                                    ?: YouTubeSyncManager.seekTo(userSeekPosition.toLong())
                            },
                            valueRange = 0f..youtubeSyncState.durationMs.toFloat(),
                            modifier = Modifier
                                .weight(1f)
                                .height(22.dp)
                                .testTag("youtube_sync_seekbar"),
                            colors = SliderDefaults.colors(
                                thumbColor = brandAccent,
                                activeTrackColor = brandAccent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.1f)
                            )
                        )

                        Text(
                            text = youtubeSyncState.formattedDuration,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                // ==========================================
                // READY TO LAUNCH / SYNC YOUTUBE OR SPOTIFY HERO
                // ==========================================
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    brandPrimary.copy(alpha = 0.16f),
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                )
                            )
                        )
                        .border(1.dp, brandPrimary.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                        .clickable {
                            when {
                                isSpotifySource -> onOpenSpotify?.invoke() ?: YouTubeSyncManager.openSpotifyApp(context)
                                isMusicSource -> onOpenInYouTubeMusic?.invoke() ?: launchYouTubeMusicApp(context)
                                else -> onOpenInYouTubeApp?.invoke(null) ?: launchYouTubeApp(context)
                            }
                        }
                        .padding(12.dp)
                        .testTag("youtube_app_hero_card"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(brandPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isSpotifySource -> Icons.Default.GraphicEq
                                isMusicSource -> Icons.Default.LibraryMusic
                                else -> Icons.Default.PlayArrow
                            },
                            contentDescription = "Launch Media App",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                isSpotifySource -> "Open Spotify"
                                isMusicSource -> "Open YouTube Music"
                                else -> "Open YouTube or Spotify"
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (youtubeSyncState.hasNotificationPermission) {
                                "Play in YouTube or Spotify — card switches automatically to the active app"
                            } else {
                                "Grant Media Access so YouTube & Spotify sync automatically inside DashPlayer"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 14.sp
                        )
                    }

                    Icon(
                        imageVector = Icons.Default.OpenInNew,
                        contentDescription = "Open App",
                        tint = brandAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Quick App Launch Row: YouTube, Spotify, and Grant Media Access
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onOpenInYouTubeApp?.invoke(null) ?: launchYouTubeApp(context)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("launch_yt_app_from_card"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFF0000),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Default.SmartDisplay, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("YouTube", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }

                    FilledTonalButton(
                        onClick = {
                            onOpenSpotify?.invoke() ?: YouTubeSyncManager.openSpotifyApp(context)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("launch_spotify_from_card"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFF1DB954).copy(alpha = 0.18f),
                            contentColor = Color(0xFF1ED760)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Spotify", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }

                    if (!youtubeSyncState.hasNotificationPermission) {
                        Button(
                            onClick = { YouTubeSyncManager.openNotificationSettings(context) },
                            modifier = Modifier
                                .height(42.dp)
                                .testTag("enable_sync_inline_btn"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Grant Access", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Driving-Safe Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = {
                        onSyncPrev?.invoke() ?: YouTubeSyncManager.skipPrevious()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("media_sync_prev_button"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.08f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous Track",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Oversized Play/Pause Button
                FilledIconButton(
                    onClick = {
                        if (hasActiveTrack || youtubeSyncState.isSimulated || isInAppActive) {
                            onSyncPlayPause?.invoke() ?: YouTubeSyncManager.togglePlayPause()
                        } else if (isSpotifySource) {
                            onOpenSpotify?.invoke() ?: YouTubeSyncManager.openSpotifyApp(context)
                        } else if (isMusicSource) {
                            onOpenInYouTubeMusic?.invoke() ?: launchYouTubeMusicApp(context)
                        } else {
                            onOpenInYouTubeApp?.invoke(null) ?: launchYouTubeApp(context)
                        }
                    },
                    modifier = Modifier
                        .size(58.dp)
                        .testTag("media_sync_play_pause_button"),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = brandPrimary,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = if (isPlayingNow) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlayingNow) "Pause" else "Play",
                        modifier = Modifier.size(32.dp)
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        onSyncNext?.invoke() ?: YouTubeSyncManager.skipNext()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("media_sync_next_button"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.08f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next Track",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }

                if (hasActiveTrack) {
                    FilledTonalIconButton(
                        onClick = {
                            when {
                                isSpotifySource -> onOpenSpotify?.invoke() ?: YouTubeSyncManager.openSpotifyApp(context)
                                isInAppActive -> onHandBackToYouTubeApp?.invoke() ?: YouTubeSyncManager.handBackToYouTubeApp(context)
                                isMusicSource -> onOpenInYouTubeMusic?.invoke() ?: launchYouTubeMusicApp(context)
                                else -> onOpenInYouTubeApp?.invoke(null) ?: launchYouTubeApp(context)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("launch_yt_app_from_active_card"),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = brandPrimary.copy(alpha = 0.15f),
                            contentColor = brandAccent
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInNew,
                            contentDescription = if (isSpotifySource) "Open in Spotify" else "Open in YouTube App",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Driving Mix Shortcuts (opens in Spotify or YouTube based on active source)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(DEFAULT_DRIVING_MIXES) { mix ->
                    AssistChip(
                        onClick = {
                            if (isSpotifySource) {
                                YouTubeSyncManager.searchInSpotifyApp(context, mix.query)
                            } else {
                                YouTubeSyncManager.searchInYouTubeApp(context, mix.query)
                            }
                        },
                        label = {
                            Text(
                                text = mix.title,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isSpotifySource) Icons.Default.GraphicEq else Icons.Default.SmartDisplay,
                                contentDescription = null,
                                tint = brandAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = Color.White.copy(alpha = 0.05f),
                            labelColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = AssistChipDefaults.assistChipBorder(
                            enabled = true,
                            borderColor = brandPrimary.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier.testTag("yt_mix_chip_${mix.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // System Media Volume Control Slider
            val currentVol = volumeState?.volumePercent ?: 50
            val isMuted = volumeState?.isMuted == true || currentVol == 0

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { onOpenVolumeDialog?.invoke() },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeMute else Icons.AutoMirrored.Filled.VolumeDown,
                        contentDescription = "Volume Down",
                        tint = if (isMuted) Color(0xFFFF5252) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Slider(
                    value = currentVol.toFloat(),
                    onValueChange = { newVal ->
                        onSystemVolumeChange?.invoke(newVal.toInt())
                    },
                    valueRange = 0f..100f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("media_volume_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.1f)
                    )
                )

                IconButton(
                    onClick = { onOpenVolumeDialog?.invoke() },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Volume Up",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (onOpenVolumeDialog != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onOpenVolumeDialog() }
                    ) {
                        Text(
                            text = if (isMuted) "MUTED" else "$currentVol%",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isMuted) Color(0xFFFF5252) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PulsingDot(
    color: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Box(
        modifier = modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}

@Composable
fun EqualizerVisualizer(
    color: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "eq")
    val h1 by infiniteTransition.animateFloat(
        initialValue = 4f, targetValue = 18f,
        animationSpec = infiniteRepeatable(tween(350, easing = LinearEasing), RepeatMode.Reverse),
        label = "h1"
    )
    val h2 by infiniteTransition.animateFloat(
        initialValue = 16f, targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "h2"
    )
    val h3 by infiniteTransition.animateFloat(
        initialValue = 8f, targetValue = 20f,
        animationSpec = infiniteRepeatable(tween(300, easing = LinearEasing), RepeatMode.Reverse),
        label = "h3"
    )

    Row(
        modifier = modifier.height(20.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Box(modifier = Modifier.width(3.dp).height(h1.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Box(modifier = Modifier.width(3.dp).height(h2.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Box(modifier = Modifier.width(3.dp).height(h3.dp).clip(RoundedCornerShape(2.dp)).background(color))
    }
}

fun launchYouTubeApp(context: Context) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")).apply {
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(browserIntent)
    }
}

fun launchYouTubeMusicApp(context: Context) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com")).apply {
            setPackage("com.google.android.apps.youtube.music")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(browserIntent)
    }
}
