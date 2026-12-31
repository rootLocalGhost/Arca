package com.arca.expressive.ui.viewers

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arca.expressive.storage.StorageNode
import com.arca.expressive.ui.util.formatBytes
import kotlinx.coroutines.delay
import java.io.File

private val SPEED_OPTIONS = listOf(1.0f, 1.25f, 1.5f, 2.0f)

@Composable
fun AudioPlayerScreen(
    node: StorageNode,
    onOpenWith: (StorageNode) -> Unit,
    onShare: (StorageNode) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var isPrepared by remember(node.path) { mutableStateOf(false) }
    var isPlaying by remember(node.path) { mutableStateOf(false) }
    var isLooping by remember(node.path) { mutableStateOf(false) }
    var speed by remember(node.path) { mutableFloatStateOf(1.0f) }
    var positionMs by remember(node.path) { mutableIntStateOf(0) }
    var durationMs by remember(node.path) { mutableIntStateOf(0) }
    var errorMsg by remember(node.path) { mutableStateOf<String?>(null) }

    val mediaPlayer = remember(node.path) {
        MediaPlayer().apply {
            setOnPreparedListener { mp ->
                isPrepared = true
                durationMs = mp.duration.coerceAtLeast(0)
                runCatching { mp.start(); isPlaying = true }
            }
            setOnCompletionListener {
                if (!it.isLooping) {
                    isPlaying = false
                    positionMs = durationMs
                }
            }
            setOnErrorListener { _, _, _ ->
                errorMsg = "Unable to play audio file"
                isPlaying = false
                isPrepared = false
                true
            }
            runCatching {
                setDataSource(context, node.safUri ?: Uri.fromFile(File(node.path)))
                prepareAsync()
            }.onFailure {
                errorMsg = it.message ?: "Unable to open audio file"
            }
        }
    }

    LaunchedEffect(isPlaying, isPrepared) {
        while (isPlaying && isPrepared) {
            runCatching { positionMs = mediaPlayer.currentPosition }
            delay(200L)
        }
    }

    DisposableEffect(mediaPlayer) {
        onDispose {
            runCatching { mediaPlayer.stop() }
            runCatching { mediaPlayer.release() }
        }
    }

    fun formatMs(ms: Int): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val m = totalSec / 60
        val s = totalSec % 60
        return "%d:%02d".format(m, s)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Audio Player", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(formatBytes(node.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { onOpenWith(node) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open with")
                    }
                    IconButton(onClick = { onShare(node) }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = MaterialShapes.Cookie7Sided.toShape(),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(168.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (!isPrepared && errorMsg == null) {
                        ContainedLoadingIndicator(modifier = Modifier.size(44.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(72.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(26.dp))

            Text(
                text = node.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            errorMsg?.let { err ->
                Spacer(Modifier.height(10.dp))
                Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Spacer(Modifier.height(26.dp))

            Slider(
                value = if (durationMs > 0) positionMs.toFloat() / durationMs.toFloat() else 0f,
                onValueChange = { frac ->
                    if (isPrepared && durationMs > 0) {
                        val target = (frac * durationMs).toInt().coerceIn(0, durationMs)
                        positionMs = target
                        runCatching { mediaPlayer.seekTo(target) }
                    }
                },
                enabled = isPrepared && durationMs > 0,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatMs(positionMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("-${formatMs((durationMs - positionMs).coerceAtLeast(0))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Spacer(Modifier.height(22.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                IconButton(
                    onClick = {
                        isLooping = !isLooping
                        runCatching { mediaPlayer.isLooping = isLooping }
                    },
                    enabled = isPrepared
                ) {
                    Icon(
                        Icons.Rounded.Repeat,
                        contentDescription = "Loop",
                        tint = if (isLooping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        val target = (positionMs - 10_000).coerceAtLeast(0)
                        positionMs = target
                        runCatching { mediaPlayer.seekTo(target) }
                    },
                    enabled = isPrepared,
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(Icons.Rounded.Replay10, contentDescription = "Back 10 seconds")
                }

                FilledIconButton(
                    onClick = {
                        if (!isPrepared) return@FilledIconButton
                        runCatching {
                            if (isPlaying) {
                                mediaPlayer.pause()
                                isPlaying = false
                            } else {
                                mediaPlayer.start()
                                isPlaying = true
                            }
                        }
                    },
                    enabled = isPrepared && errorMsg == null,
                    shape = CircleShape,
                    modifier = Modifier.size(72.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(36.dp)
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        val target = (positionMs + 10_000).coerceAtMost(durationMs)
                        positionMs = target
                        runCatching { mediaPlayer.seekTo(target) }
                    },
                    enabled = isPrepared,
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(Icons.Rounded.Forward10, contentDescription = "Forward 10 seconds")
                }

                Surface(
                    onClick = {
                        if (!isPrepared) return@Surface
                        val idx = SPEED_OPTIONS.indexOf(speed)
                        val next = SPEED_OPTIONS[(idx + 1) % SPEED_OPTIONS.size]
                        speed = next
                        runCatching {
                            mediaPlayer.playbackParams = mediaPlayer.playbackParams.setSpeed(next)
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
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
