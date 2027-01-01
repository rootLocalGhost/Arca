package com.arca.expressive.ui.viewers

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.net.Uri
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.ui.util.formatBytes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private val VIDEO_SPEEDS = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)

@Composable
fun VideoPlayerScreen(
    videos: List<StorageNode>,
    initialIndex: Int,
    onOpenWith: (StorageNode) -> Unit,
    onShare: (StorageNode) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    if (videos.isEmpty()) {
        onBack()
        return
    }

    val safeStart = initialIndex.coerceIn(0, videos.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { videos.size })
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    var showChrome by remember { mutableStateOf(true) }
    var chromeNonce by remember { mutableIntStateOf(0) }
    var isPlayingGlobal by remember { mutableStateOf(true) }

    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var gestureHudIsBrightness by remember { mutableStateOf(false) }
    var gestureHudFraction by remember { mutableFloatStateOf(0f) }
    var seekHudText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(showChrome, isPlayingGlobal, chromeNonce, pagerState.currentPage) {
        if (showChrome && isPlayingGlobal) {
            delay(3000L)
            showChrome = false
        }
    }

    LaunchedEffect(seekHudText) {
        if (seekHudText != null) {
            delay(650L)
            seekHudText = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 0,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val node = videos[page]
            val isActivePage = pagerState.currentPage == page

            ExoVideoPage(
                node = node,
                isActivePage = isActivePage,
                hasPrev = page > 0,
                hasNext = page < videos.lastIndex,
                pageIndex = page,
                totalCount = videos.size,
                showChrome = showChrome && isActivePage,
                onToggleChrome = {
                    showChrome = !showChrome
                    chromeNonce++
                },
                onUserInteraction = { chromeNonce++ },
                onPlayingChanged = { playing ->
                    if (isActivePage) isPlayingGlobal = playing
                },
                onPrevVideo = {
                    if (page > 0) scope.launch { pagerState.animateScrollToPage(page - 1) }
                },
                onNextVideo = {
                    if (page < videos.lastIndex) scope.launch { pagerState.animateScrollToPage(page + 1) }
                },
                onSeekFeedback = { text -> seekHudText = text },
                onAdjustBrightness = { delta ->
                    activity?.window?.let { win ->
                        val lp = win.attributes
                        val cur = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                        val next = (cur + delta).coerceIn(0.05f, 1.0f)
                        lp.screenBrightness = next
                        win.attributes = lp
                        gestureHudIsBrightness = true
                        gestureHudFraction = next
                        gestureHudLabel = "${(next * 100).toInt()}%"
                    }
                },
                onAdjustVolume = { delta ->
                    audioManager?.let { am ->
                        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max.toFloat()
                        val next = (cur + delta).coerceIn(0f, 1f)
                        am.setStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            (next * max).toInt().coerceIn(0, max),
                            0
                        )
                        gestureHudIsBrightness = false
                        gestureHudFraction = next
                        gestureHudLabel = "${(next * 100).toInt()}%"
                    }
                },
                onGestureEnd = { gestureHudLabel = null },
                onOpenWith = { onOpenWith(node) },
                onShare = { onShare(node) },
                onBack = onBack
            )
        }

        // Minimal Brightness / Volume HUD
        AnimatedVisibility(
            visible = gestureHudLabel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = if (gestureHudIsBrightness) {
                        Icons.Rounded.BrightnessHigh
                    } else if (gestureHudFraction <= 0.01f) {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = gestureHudLabel.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        // Minimal Double-Tap Seek HUD
        AnimatedVisibility(
            visible = seekHudText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Text(
                text = seekHudText.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun ExoVideoPage(
    node: StorageNode,
    isActivePage: Boolean,
    hasPrev: Boolean,
    hasNext: Boolean,
    pageIndex: Int,
    totalCount: Int,
    showChrome: Boolean,
    onToggleChrome: () -> Unit,
    onUserInteraction: () -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    onPrevVideo: () -> Unit,
    onNextVideo: () -> Unit,
    onSeekFeedback: (String) -> Unit,
    onAdjustBrightness: (Float) -> Unit,
    onAdjustVolume: (Float) -> Unit,
    onGestureEnd: () -> Unit,
    onOpenWith: () -> Unit,
    onShare: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    var isBuffering by remember(node.path) { mutableStateOf(true) }
    var isPlaying by remember(node.path) { mutableStateOf(false) }
    var isMuted by remember(node.path) { mutableStateOf(false) }
    var isLooping by remember(node.path) { mutableStateOf(false) }
    var speed by remember(node.path) { mutableFloatStateOf(1.0f) }
    var positionMs by remember(node.path) { mutableLongStateOf(0L) }
    var durationMs by remember(node.path) { mutableLongStateOf(0L) }
    var videoAspect by remember(node.path) { mutableFloatStateOf(16f / 9f) }
    var errorMsg by remember(node.path) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(node.path) {
        val uri = node.safUri ?: Uri.fromFile(File(node.path))
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            playWhenReady = isActivePage
            prepare()
        }
    }

    // Listen to ExoPlayer events cleanly
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
                if (playbackState == Player.STATE_ENDED && !isLooping) {
                    isPlaying = false
                    onPlayingChanged(false)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                onPlayingChanged(playing)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                        videoSize.height.toFloat()
                    videoAspect = ratio.coerceIn(0.4f, 3.0f)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                errorMsg = error.localizedMessage ?: "Unsupported video format"
                isBuffering = false
                isPlaying = false
                onPlayingChanged(false)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.clearVideoSurface()
            exoPlayer.release()
        }
    }

    // Sync active page playback
    LaunchedEffect(isActivePage) {
        exoPlayer.playWhenReady = isActivePage
    }

    // Poll playback position smoothly
    LaunchedEffect(isPlaying, isActivePage) {
        while (isPlaying && isActivePage) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(200L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
            .pointerInput(node.id, durationMs) {
                detectTapGestures(
                    onTap = { onToggleChrome() },
                    onDoubleTap = { offset ->
                        if (durationMs > 0L) {
                            val isRight = offset.x > containerSize.width / 2f
                            val delta = if (isRight) 10_000L else -10_000L
                            val target = (exoPlayer.currentPosition + delta).coerceIn(0L, durationMs)
                            positionMs = target
                            exoPlayer.seekTo(target)
                            onSeekFeedback(if (isRight) "+10s" else "-10s")
                        }
                    }
                )
            }
            .pointerInput(node.id) {
                detectVerticalDragGestures(
                    onDragEnd = { onGestureEnd() },
                    onDragCancel = { onGestureEnd() },
                    onVerticalDrag = { change, dragAmount ->
                        val height = containerSize.height.coerceAtLeast(1).toFloat()
                        val delta = -dragAmount / height
                        val isLeftSide = change.position.x < containerSize.width / 2f
                        if (isLeftSide) onAdjustBrightness(delta) else onAdjustVolume(delta)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Pure TextureView bound directly to ExoPlayer (instant, zero hole-punching in HorizontalPager!)
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    exoPlayer.setVideoTextureView(tv)
                }
            },
            update = { tv ->
                exoPlayer.setVideoTextureView(tv)
            },
            onRelease = { tv ->
                exoPlayer.clearVideoTextureView(tv)
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(videoAspect)
        )

        if (isBuffering && errorMsg == null) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(40.dp)
            )
        }

        errorMsg?.let { err ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Text(err, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                Surface(
                    onClick = onOpenWith,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = "Open With",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Ultra-minimal Top Gradient Scrim + Controls
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${pageIndex + 1} / $totalCount • ${formatBytes(node.size)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                    IconButton(onClick = onOpenWith) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open with", tint = Color.White)
                    }
                    IconButton(onClick = onShare) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share", tint = Color.White)
                    }
                }
            }
        }

        // Ultra-minimal Bottom Gradient Scrim + Slim Controls
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatVideoMs(positionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                    Slider(
                        value = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                        onValueChange = { frac ->
                            onUserInteraction()
                            if (durationMs > 0L) {
                                val target = (frac * durationMs).toLong().coerceIn(0L, durationMs)
                                positionMs = target
                                exoPlayer.seekTo(target)
                            }
                        },
                        enabled = durationMs > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatVideoMs(durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            onUserInteraction()
                            isMuted = !isMuted
                            exoPlayer.volume = if (isMuted) 0f else 1f
                        },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Mute",
                            tint = if (isMuted) MaterialTheme.colorScheme.error else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = { onUserInteraction(); onPrevVideo() },
                            enabled = hasPrev,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous",
                                tint = if (hasPrev) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                        }
                        IconButton(
                            onClick = {
                                onUserInteraction()
                                if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                } else {
                                    if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                        exoPlayer.seekTo(0L)
                                    }
                                    exoPlayer.play()
                                }
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        IconButton(
                            onClick = { onUserInteraction(); onNextVideo() },
                            enabled = hasNext,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = "Next",
                                tint = if (hasNext) Color.White else Color.White.copy(alpha = 0.35f)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                onUserInteraction()
                                isLooping = !isLooping
                                exoPlayer.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = "Loop",
                                tint = if (isLooping) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.width(2.dp))
                        Surface(
                            onClick = {
                                onUserInteraction()
                                val idx = VIDEO_SPEEDS.indexOf(speed)
                                val next = VIDEO_SPEEDS[(idx + 1) % VIDEO_SPEEDS.size]
                                speed = next
                                exoPlayer.setPlaybackSpeed(next)
                            },
                            color = Color.Transparent
                        ) {
                            Text(
                                text = if (speed == 1.0f) "1x" else "${speed}x",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (speed != 1.0f) MaterialTheme.colorScheme.primary else Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatVideoMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
