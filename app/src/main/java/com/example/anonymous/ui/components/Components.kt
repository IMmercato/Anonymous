package com.example.anonymous.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.anonymous.i2p.I2pdDaemon
import com.example.anonymous.ui.theme.StatusAmber

// Phase of I2P stack
enum class BootPhase { ROUTER, TUNNELS, SAM, SESSION, CONNECTED }

data class BootUiState(
    val phase: BootPhase = BootPhase.ROUTER,
    val detail: String? = null,
    val elapsedSeconds: Int? = null,
    val patienceHint: Boolean = false,
    val error: String? = null
)

fun I2pdDaemon.DaemonState.toBootPhase(): BootPhase = when (this) {
    I2pdDaemon.DaemonState.BuildingTunnels -> BootPhase.TUNNELS
    I2pdDaemon.DaemonState.Ready -> BootPhase.SAM
    else -> BootPhase.ROUTER
}

fun I2pdDaemon.DaemonState.toBootDetail(): String = when (this) {
    I2pdDaemon.DaemonState.Idle -> "Starting the router..."
    I2pdDaemon.DaemonState.Starting -> "Starting the router..."
    I2pdDaemon.DaemonState.Reseeding -> "Reseeding the network database..."
    I2pdDaemon.DaemonState.WaitingForNetwork -> "Waiting for the network..."
    I2pdDaemon.DaemonState.BuildingTunnels -> "Building tunnels..."
    I2pdDaemon.DaemonState.Ready -> "Router ready"
    is I2pdDaemon.DaemonState.Error -> message
}

private val BOOT_STEPS = listOf(
    "I2P router" to BootPhase.TUNNELS,
    "Building tunnels" to BootPhase.SAM,
    "SAM bridge" to BootPhase.SESSION,
    "Opening session" to BootPhase.CONNECTED
)

@Composable
fun BootStepsList(state: BootUiState, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BOOT_STEPS.forEachIndexed { index, (label, doneAt) ->
            val pDoneAt = if (index == 0) BootPhase.ROUTER else BOOT_STEPS[index -1].second
            val done = state.phase.ordinal >= doneAt.ordinal
            val active = !done && state.phase.ordinal >= pDoneAt.ordinal

            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    done -> Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
                        }
                    }
                    active -> CircularProgressIndicator(
                        modifier = Modifier.size(30.dp).padding(5.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    else -> Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), CircleShape)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.size(14.dp))

                Column {
                    Text(text = label, style = MaterialTheme.typography.bodyMedium, color = if (done || active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    if (active && !state.detail.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = state.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun BootMark(modifier: Modifier = Modifier, size: Int = 90) {
    val transition = rememberInfiniteTransition(label = "bootMark")
    val breathe by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier.size(size.dp).scale(breathe)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(Icons.Default.Router, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size((size*0.44f).dp))
        }
    }
}

@Composable
fun I2pBootScreen(
    state: BootUiState,
    modifier: Modifier = Modifier,
    title: String = "Connecting to the I2P network",
    onRetry: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BootMark()
            Spacer(modifier = Modifier.height(28.dp))
            Text(text = title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            if (state.error != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = state.error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                if (onRetry != null) {
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(onClick = onRetry, shape = MaterialTheme.shapes.medium) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Retry")
                    }
                }
            } else {
                state.detail?.let {
                    if (it.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp)) {
                        BootStepsList(state)
                        if (state.elapsedSeconds != null) {
                            Spacer(modifier = Modifier.height(18.dp))
                            Text(text = formatElapsed(state.elapsedSeconds), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (state.patienceHint) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = "First launch takes a few minutes - the router builds its tunnels once and reuses them afterwards.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

private fun formatElapsed(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return if (m > 0) "${m}m ${s}s elapsed" else "${s}s elapsed"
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
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(32.dp))
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(text = title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (onRetry != null) {
            Spacer(modifier = Modifier.height(28.dp))
            Button(
                onClick = onRetry,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(retryLabel)
            }
        }
        if (onSecondary != null && secondaryLabel != null) {
            TextButton(onClick = onSecondary) {
                Text(text = secondaryLabel, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(76.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(32.dp))
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun RouterStatusDot(
    connected: Boolean,
    connecting: Boolean,
    modifier: Modifier = Modifier
) {
    val color = when {
        connected -> MaterialTheme.colorScheme.primary
        connecting -> StatusAmber
        else -> MaterialTheme.colorScheme.error
    }
    val transition = rememberInfiniteTransition(label = "statusDot")
    val pulse by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(contentAlignment = Alignment.Center, modifier = modifier.size(14.dp)) {
        if (connecting) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .scale(1f + pulse * 0.4f)
                    .background(color.copy(alpha = 0.35f), CircleShape)
            )
        }
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )
    }
}