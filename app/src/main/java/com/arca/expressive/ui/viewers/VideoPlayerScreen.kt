package com.arca.expressive.ui.viewers

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledIconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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

    // Brightness / Volume gesture HUD
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var gestureHudIsBrightness by remember { mutableStateOf(false) }
    var gestureHudFraction by remember { mutableFloatStateOf(0f) }

    // Double-tap seek HUD
    var seekHudText by remember { mutableStateOf<String?>(null) }

    val currentNode = videos[pagerState.currentPage]

    // Auto-hide chrome while playing
    LaunchedEffect(showChrome, isPlayingGlobal, chromeNonce, pagerState.currentPage) {
        if (showChrome && isPlayingGlobal) {
            delay(3500L)
            showChrome = false
        }
    }

    // Auto-hide seek HUD
    LaunchedEffect(seekHudText) {
        if (seekHudText != null) {
            delay(750L)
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
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val node = videos[page]
            val isActivePage = pagerState.currentPage == page

            VideoPlayerPage(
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

        // Floating Brightness / Volume Gesture Pill
        AnimatedVisibility(
            visible = gestureHudLabel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Black.copy(alpha = 0.78f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = gestureHudLabel.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        // Floating Double-Tap Seek Feedback Pill
        AnimatedVisibility(
            visible = seekHudText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.78f)
            ) {
                Text(
                    text = seekHudText.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun VideoPlayerPage(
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

    var isPrepared by remember(node.path) { mutableStateOf(false) }
    var isPlaying by remember(node.path) { mutableStateOf(false) }
    var isMuted by remember(node.path) { mutableStateOf(false) }
    var isLooping by remember(node.path) { mutableStateOf(false) }
    var speed by remember(node.path) { mutableFloatStateOf(1.0f) }
    var positionMs by remember(node.path) { mutableIntStateOf(0) }
    var durationMs by remember(node.path) { mutableIntStateOf(0) }
    var videoAspect by remember(node.path) { mutableFloatStateOf(16f / 9f) }
    var errorMsg by remember(node.path) { mutableStateOf<String?>(null) }

    var playerRef by remember(node.path) { mutableStateOf<MediaPlayer?>(null) }
    var surfaceReady by remember(node.path) { mutableStateOf(false) }

    // Poll playback position
    LaunchedEffect(isPlaying, isPrepared, isActivePage) {
        while (isPlaying && isPrepared && isActivePage) {
            playerRef?.let { mp ->
                runCatching { positionMs = mp.currentPosition }
            }
            delay(250L)
        }
    }

    // Pause automatically when user swipes to another video
    LaunchedEffect(isActivePage) {
        val mp = playerRef ?: return@LaunchedEffect
        if (!isActivePage && isPlaying) {
            runCatching { mp.pause() }
            isPlaying = false
            onPlayingChanged(false)
        } else if (isActivePage && isPrepared && !isPlaying) {
            runCatching { mp.start() }
            isPlaying = true
            onPlayingChanged(true)
        }
    }

    DisposableEffect(node.path) {
        onDispose {
            playerRef?.let { mp ->
                runCatching { mp.stop() }
                runCatching { mp.release() }
            }
            playerRef = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
            .pointerInput(node.id, isPrepared, durationMs) {
                detectTapGestures(
                    onTap = { onToggleChrome() },
                    onDoubleTap = { offset ->
                        val mp = playerRef
                        if (isPrepared && mp != null && durationMs > 0) {
                            val isRight = offset.x > containerSize.width / 2f
                            val delta = if (isRight) 10_000 else -10_000
                            val target = (positionMs + delta).coerceIn(0, durationMs)
                            positionMs = target
                            runCatching { mp.seekTo(target) }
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
        // Hardware-accelerated SurfaceView video output
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(sh: SurfaceHolder) {
                            surfaceReady = true
                            val existing = playerRef
                            if (existing != null) {
                                runCatching { existing.setDisplay(sh) }
                                return
                            }
                            val mp = MediaPlayer().apply {
                                setDisplay(sh)
                                setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT)
                                setOnVideoSizeChangedListener { _, w, h ->
                                    if (w > 0 && h > 0) {
                                        videoAspect = (w.toFloat() / h.toFloat()).coerceIn(0.4f, 3.0f)
                                    }
                                }
                                setOnPreparedListener { prepared ->
                                    isPrepared = true
                                    durationMs = prepared.duration.coerceAtLeast(0)
                                    if (isActivePage) {
                                        runCatching { prepared.start() }
                                        isPlaying = true
                                        onPlayingChanged(true)
                                    }
                                }
                                setOnCompletionListener {
                                    if (!it.isLooping) {
                                        isPlaying = false
                                        onPlayingChanged(false)
                                        positionMs = durationMs
                                    }
                                }
                                setOnErrorListener { _, _, _ ->
                                    errorMsg = "Unable to play this video format. Try Open With."
                                    isPlaying = false
                                    isPrepared = false
                                    onPlayingChanged(false)
                                    true
                                }
                                runCatching {
                                    setDataSource(context, node.safUri ?: Uri.fromFile(File(node.path)))
                                    prepareAsync()
                                }.onFailure {
                                    errorMsg = it.message ?: "Unable to open video"
                                }
                            }
                            playerRef = mp
                        }

                        override fun surfaceChanged(sh: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

                        override fun surfaceDestroyed(sh: SurfaceHolder) {
                            surfaceReady = false
                            playerRef?.let { runCatching { it.setDisplay(null) } }
                        }
                    })
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(videoAspect)
        )

        if (!isPrepared && errorMsg == null) {
            ContainedLoadingIndicator(modifier = Modifier.size(44.dp))
        }

        errorMsg?.let { err ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
        }

        // Floating M3 Expressive Top Pill Bar
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${pageIndex + 1} / $totalCount • ${formatBytes(node.size)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onOpenWith) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open with")
                    }
                    IconButton(onClick = onShare) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share")
                    }
                }
            }
        }

        // Floating M3 Expressive Bottom Playback Controls
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Scrubber & time
                    Slider(
                        value = if (durationMs > 0) positionMs.toFloat() / durationMs.toFloat() else 0f,
                        onValueChange = { frac ->
                            onUserInteraction()
                            if (isPrepared && durationMs > 0) {
                                val target = (frac * durationMs).toInt().coerceIn(0, durationMs)
                                positionMs = target
                                runCatching { playerRef?.seekTo(target) }
                            }
                        },
                        enabled = isPrepared && durationMs > 0,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatVideoMs(positionMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("-${formatVideoMs((durationMs - positionMs).coerceAtLeast(0))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    // Main transport controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onUserInteraction(); onPrevVideo() },
                            enabled = hasPrev
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous video")
                        }
                        IconButton(
                            onClick = {
                                onUserInteraction()
                                val target = (positionMs - 10_000).coerceAtLeast(0)
                                positionMs = target
                                runCatching { playerRef?.seekTo(target) }
                                onSeekFeedback("-10s")
                            },
                            enabled = isPrepared
                        ) {
                            Icon(Icons.Rounded.Replay10, contentDescription = "Back 10s")
                        }
                        FilledIconButton(
                            onClick = {
                                onUserInteraction()
                                val mp = playerRef ?: return@FilledIconButton
                                if (!isPrepared) return@FilledIconButton
                                runCatching {
                                    if (isPlaying) {
                                        mp.pause()
                                        isPlaying = false
                                    } else {
                                        mp.start()
                                        isPlaying = true
                                    }
                                    onPlayingChanged(isPlaying)
                                }
                            },
                            shape = CircleShape,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                onUserInteraction()
                                val target = (positionMs + 10_000).coerceAtMost(durationMs)
                                positionMs = target
                                runCatching { playerRef?.seekTo(target) }
                                onSeekFeedback("+10s")
                            },
                            enabled = isPrepared
                        ) {
                            Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10s")
                        }
                        IconButton(
                            onClick = { onUserInteraction(); onNextVideo() },
                            enabled = hasNext
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next video")
                        }
                    }

                    // Secondary utility row: Mute, Loop, Speed
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                onUserInteraction()
                                isMuted = !isMuted
                                val vol = if (isMuted) 0f else 1f
                                runCatching { playerRef?.setVolume(vol, vol) }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Mute",
                                tint = if (isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                onUserInteraction()
                                isLooping = !isLooping
                                runCatching { playerRef?.isLooping = isLooping }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = "Loop",
                                tint = if (isLooping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Surface(
                            onClick = {
                                onUserInteraction()
                                if (!isPrepared) return@Surface
                                val idx = VIDEO_SPEEDS.indexOf(speed)
                                val next = VIDEO_SPEEDS[(idx + 1) % VIDEO_SPEEDS.size]
                                speed = next
                                runCatching {
                                    playerRef?.let { it.playbackParams = it.playbackParams.setSpeed(next) }
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = if (speed == 1.0f) "1x" else "${speed}x",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatVideoMs(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
