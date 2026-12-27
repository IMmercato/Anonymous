package com.example.anonymous.ui.components

import android.net.Uri
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.example.anonymous.i2p.I2pdDaemon
import com.example.anonymous.media.MediaChunkManager
import com.example.anonymous.media.MediaLoadState
import com.example.anonymous.ui.theme.LocalStatusColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

// I2p start-up
@Composable
fun rememberDaemonState(daemon: I2pdDaemon = I2pdDaemon.getInstance(LocalContext.current)): State<I2pdDaemon.DaemonState> {
    val current = remember(daemon) { mutableStateOf(daemon.getState()) }
    DisposableEffect(daemon) {
        val listener = object : I2pdDaemon.DaemonStateListener {
            override fun onStateChanged(state: I2pdDaemon.DaemonState) {
                current.value = state
            }

            override fun onError(error: String, isPermanent: Boolean) {
                current.value = I2pdDaemon.DaemonState.Error(error, isPermanent)
            }

            override fun onDiagnostic(message: String) {}
        }
        daemon.addListener(listener)
        onDispose { daemon.removeListener(listener) }
    }
    return current
}

@Composable
fun rememberBootSeconds(running: Boolean): State<Int> {
    val seconds = remember { mutableIntStateOf(0) }
    LaunchedEffect(running) {
        seconds.intValue = 0
        while (running) {
            delay(1_000.milliseconds)
            seconds.intValue++
        }
    }
    return seconds
}

enum class BootPhase(val step: Int) { ROUTER(0), TUNNELS(1), NETWORK(2), SESSION(3), CONNECTED(4) }

data class BootUiState(
    val phase: BootPhase = BootPhase.ROUTER,
    val title: String = "Starting router",
    val message: String? = null,
    val error: String? = null
)

fun I2pdDaemon.DaemonState.toBootState(): BootUiState = when (this) {
    I2pdDaemon.DaemonState.Idle, I2pdDaemon.DaemonState.Starting -> BootUiState(BootPhase.ROUTER, "Starting router")
    I2pdDaemon.DaemonState.Reseeding -> BootUiState(phase = BootPhase.NETWORK, title = "Finding other routers", message = "Downloading a list of I2P routers to connect through.")
    I2pdDaemon.DaemonState.WaitingForNetwork -> BootUiState(phase = BootPhase.NETWORK, title = "Still waiting for the network", message = "This is taking longer than usual. Check your internet connection; " + "I2P keeps retrying on its own")
    I2pdDaemon.DaemonState.BuildingTunnels -> BootUiState(phase = BootPhase.TUNNELS, title = "Building tunnels", message = "Setting up the encrypted paths your messages travel through.")
    I2pdDaemon.DaemonState.Ready -> BootUiState(BootPhase.SESSION, "Opening session")
    is I2pdDaemon.DaemonState.Error -> BootUiState(phase = BootPhase.ROUTER, title = "Router problem", error = message)
}

fun BootUiState.advance(next: BootUiState): BootUiState = if (next.phase.step >= phase.step || next.error != null) next else this

private const val ELAPSED_AFTER_SECONDS = 10
private const val HINT_AFTER_SECONDS = 45
private const val BOOT_STEPS = 4

@Composable
fun I2pBootPanel(
    state: BootUiState,
    modifier: Modifier = Modifier,
    elapsedSeconds: Int? = null,
    onRetry: (() -> Unit)? = null
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BootMark(state)
        Spacer(modifier = Modifier.height(24.dp))
        Text(text = state.title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        val detail = state.error ?: state.message
        if (!detail.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.error != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center
            )
        }
        if (state.error == null) {
            Spacer(modifier = Modifier.height(28.dp))
            BootPhaseTrack(state.phase)
            val seconds = elapsedSeconds ?: 0
            if (seconds >= ELAPSED_AFTER_SECONDS) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(text = formatElapsed(seconds), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (seconds >= HINT_AFTER_SECONDS) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "The first start can take a few minutes. Keep the app open.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else if (onRetry != null) {
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onRetry, shape = MaterialTheme.shapes.large) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text("Retry")
            }
        }
    }
}

@Composable
fun BootMark(state: BootUiState, modifier: Modifier = Modifier) {
    val status = LocalStatusColors.current
    val (icon, tint) = when {
        state.error != null -> Icons.Default.ErrorOutline to status.offline
        state.phase == BootPhase.CONNECTED -> Icons.Default.Check to status.online
        else -> Icons.Default.Router to MaterialTheme.colorScheme.onSurfaceVariant
    }
    val working = state.error == null && state.phase != BootPhase.CONNECTED
    val transition = rememberInfiniteTransition(label = "bootMark")
    val ripple by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ripple"
    )

    Box(modifier = modifier.size(88.dp), contentAlignment = Alignment.Center) {
        if (working) {
            Box(
                modifier = Modifier
                    .size(56.dp + 32.dp * ripple)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = (1f - ripple) * 0.45f),
                        shape = CircleShape
                    )
            )
        }
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = tint
            )
        }
    }
}

@Composable
fun I2pBootScreen(
    state: BootUiState,
    modifier: Modifier = Modifier,
    elapsedSeconds: Int? = null,
    onRetry: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        I2pBootPanel(
            state = state,
            modifier = Modifier.padding(horizontal = 32.dp),
            elapsedSeconds = elapsedSeconds,
            onRetry = onRetry
        )
    }
}

@Composable
fun BootPhaseTrack(phase: BootPhase, modifier: Modifier = Modifier) {
    val done = phase == BootPhase.CONNECTED
    val active = phase.step.coerceIn(0, BOOT_STEPS - 1)
    val transition = rememberInfiniteTransition(label = "bootTrack")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val filled = MaterialTheme.colorScheme.onSurface
    val pending = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)

    Row(modifier = modifier.width(168.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(BOOT_STEPS) { index ->
            val reached = done || index < active
            val current = !done && index == active
            Box(
                modifier = Modifier
                    .size(if (current) 12.dp else 8.dp)
                    .background(
                        color = if (reached || current) filled.copy(alpha = if (current) pulse else 1f) else pending,
                        shape = CircleShape
                    )
            )
            if (index < BOOT_STEPS - 1) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(2.dp)
                        .background(color = if (reached) filled else pending)
                )
            }
        }
    }
}

private fun formatElapsed(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return if (m == 0) "${s}s" else "${m}m ${s}s"
}

@Composable
fun ErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    retryLabel: String = "Retry",
    onSecondary: (() -> Unit)? = null,
    secondaryLabel: String? = null
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(MaterialTheme.colorScheme.errorContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(text = title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (onRetry != null) {
            Spacer(modifier = Modifier.height(28.dp))
            Button(
                onClick = onRetry,
                shape = MaterialTheme.shapes.large
            ) {
                Text(retryLabel)
            }
        }
        if (onSecondary != null && secondaryLabel != null) {
            TextButton(onClick = onSecondary) {
                Text(text = secondaryLabel)
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onAction, shape = MaterialTheme.shapes.large) {
                Text(text = actionLabel)
            }
        }
    }
}

enum class LinkStatus { Online, Connecting, Offline }

@Composable
fun StatusDot(status: LinkStatus, modifier: Modifier = Modifier, size: Dp = 10.dp) {
    val statusColor = LocalStatusColors.current
    val color = when (status) {
        LinkStatus.Online -> statusColor.online
        LinkStatus.Connecting -> statusColor.connecting
        LinkStatus.Offline -> statusColor.offline
    }
    val transition = rememberInfiniteTransition(label = "statusDot")
    val pulse by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    Box(modifier = modifier.size(size * 2), contentAlignment = Alignment.Center) {
        if (status == LinkStatus.Connecting) {
            Box(modifier = Modifier
                .size(size * 2)
                .background(color.copy(alpha = pulse * 0.35f), CircleShape))
        }
        Box(modifier = Modifier
            .size(size)
            .background(color, CircleShape))
    }
}

@Composable
fun RouterStatusDot(
    connected: Boolean,
    connecting: Boolean,
    modifier: Modifier = Modifier
) {
    StatusDot(
        status = when {
            connected -> LinkStatus.Online
            connecting -> LinkStatus.Connecting
            else -> LinkStatus.Offline
        },
        modifier = modifier
    )
}

@Composable
fun Monogram(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val letter = name.firstOrNull() { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
    Box(
        modifier = modifier
            .size(size)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = letter,
            style = if (size >= 44.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    emphasised: Boolean = false
) {
    Box(
        modifier = modifier
            .background(
                color = if (emphasised) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                shape = CircleShape
            )
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (emphasised) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1
        )
    }
}

// Message
@Composable
fun MessageInputCard(
    modifier: Modifier = Modifier,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    canSend: Boolean,
    isSending: Boolean,
    onAttachClick: () -> Unit,
    onSendClick: () -> Unit,
    editorContent: (ColumnScope.() -> Unit)? = null,
    isCodeBlock: Boolean = false
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(8.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            if (editorContent != null) {
                editorContent()
                Spacer(modifier = Modifier.height(4.dp))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onAttachClick) {
                    Icon(
                        Icons.Default.AttachFile,
                        contentDescription = "Attach",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .weight(1f)
                        .padding(4.dp)
                        .background(
                            color = if (isCodeBlock) MaterialTheme.colorScheme.surfaceVariant
                            else Color.Transparent,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(8.dp),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontFamily = if (isCodeBlock) FontFamily.Monospace else FontFamily.Default
                    ),
                    decorationBox = { inner ->
                        Box {
                            if (value.text.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                            inner()
                        }
                    }
                )

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(onClick = onSendClick, enabled = canSend && !isSending) {
                    if (isSending) CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    else Icon(Icons.Default.Send, contentDescription = "Send")
                }
            }
        }
    }
}

// Media
@Composable
fun rememberGifLoader(): ImageLoader {
    val context = LocalContext.current
    return remember(context.applicationContext) {
        ImageLoader.Builder(context.applicationContext)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) add(ImageDecoderDecoder.Factory())
                else add(GifDecoder.Factory())
            }
            .build()
    }
}

@Composable
fun rememberTimeFormatter(): SimpleDateFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

@Composable
fun MediaAttachment(
    mediaId: String,
    mediaManager: MediaChunkManager,
    imageLoader: ImageLoader,
    modifier: Modifier,
    onRequestMedia: (() -> Unit)? = null
) {
    val state by mediaManager.stateFor(mediaId).collectAsState()

    Box(
        modifier = modifier
            .heightIn(min = 80.dp, max = 220.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        when (val s = state) {
            is MediaLoadState.Ready -> {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(s.file)
                        .crossfade(true)
                        .build(),
                    imageLoader = imageLoader,
                    contentDescription = "Shared image",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            is MediaLoadState.Loading -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(12.dp)
                ) {
                    val process = if (s.meta.chunkCount > 0) s.received.toFloat() / s.meta.chunkCount else 0f
                    CircularProgressIndicator(
                        progress = { process },
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${s.received}/${s.meta.chunkCount} chunks",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            is MediaLoadState.Pending -> {
                if (onRequestMedia != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { onRequestMedia() }
                            .padding(16.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Download image", modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap to load image\n(${s.meta.totalSize / 1024} KB)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }
            MediaLoadState.Unknown -> {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }

            MediaLoadState.Error -> {
                Text(
                    text = "Failed to load image",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
fun MediaPreviewStrip(
    uri: Uri,
    onRemove: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .height(120.dp)
            .padding(horizontal = 8.dp)
    ) {
        AsyncImage(
            model = uri,
            contentDescription = "Selected media preview",
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop
        )
        TextButton(
            onClick = onRemove,
            modifier = Modifier.align(Alignment.TopEnd)
        ) { Text("X", color = Color.White) }
    }
    Spacer(modifier = Modifier.height(4.dp))
}