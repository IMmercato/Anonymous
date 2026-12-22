package com.example.anonymous

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.anonymous.community.CommunityHostService
import com.example.anonymous.controller.Controller
import com.example.anonymous.datastore.ChatCustomizationSettings
import com.example.anonymous.datastore.CommunityCustomizationSettings
import com.example.anonymous.datastore.getChatCustomizationSettings
import com.example.anonymous.datastore.getCommunityCustomizationSettings
import com.example.anonymous.i2p.I2pdDaemon
import com.example.anonymous.i2p.I2pdService
import com.example.anonymous.i2p.SAMClient
import com.example.anonymous.messaging.MessageManager
import com.example.anonymous.network.model.Community
import com.example.anonymous.network.model.Contact
import com.example.anonymous.repository.CommunityRepository
import com.example.anonymous.ui.components.BootPhase
import com.example.anonymous.ui.components.BootUiState
import com.example.anonymous.ui.components.ErrorState
import com.example.anonymous.ui.components.I2pBootScreen
import com.example.anonymous.ui.components.RouterStatusDot
import com.example.anonymous.ui.components.advance
import com.example.anonymous.ui.components.rememberBootSeconds
import com.example.anonymous.ui.components.rememberDaemonState
import com.example.anonymous.ui.components.toBootState
import com.example.anonymous.ui.theme.AnonymousTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            Log.i("MainActivity", "Notification permission granted")
        } else {
            Log.w("MainActivity", "Notification permission DENIED — foreground service may be killed by Android")
        }
        startI2pdService()
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.isFrameRatePowerSavingsBalanced = false
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        requestBatteryOptimizationExemption()
        requestNotificationPermissionThenStartService()

        setContent {
            AnonymousTheme {
                val navController = rememberNavController()
                NavHost(navController = navController, startDestination = "splash") {
                    composable("splash") { SplashScreen(navController) }
                    composable("registration") { RegistrationScreen(navController) }
                    composable("main") { MainScreen(navController) }
                }
            }
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryOptimizationExemption() {
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                Log.i("MainActivity", "Requesting battery optimization exemption...")
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = "package:$packageName".toUri()
                }
                startActivity(intent)
            } else {
                Log.i("MainActivity", "Battery optimization already exempted ✓")
            }
        } catch (e: Exception) {
            Log.w("MainActivity", "Could not request battery exemption: ${e.message}")
        }
    }

    private fun requestNotificationPermissionThenStartService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (granted) {
                Log.i("MainActivity", "Notification permission already granted")
                startI2pdService()
            } else {
                Log.i("MainActivity", "Requesting notification permission...")
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            startI2pdService()
        }
    }

    private fun startI2pdService() {
        Log.i("MainActivity", "Starting I2pdService from MainActivity")
        I2pdService.start(this)
    }

    override fun onStop() {
        super.onStop()
        Log.i("MainActivity", "onStop - NOT stopping I2P")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i("MainActivity", "onDestroy - NOT stopping I2P")
    }
}

private suspend fun restartCommunityHostServices(context: Context) {
    val creatorCommunities = withContext(Dispatchers.IO) {
        CommunityRepository.getInstance(context).getAllCreatorCommunities()
    }
    if (creatorCommunities.isEmpty()) return
    Log.i("Main Activity", "Restarting host service for ${creatorCommunities.size} creator community/ies")
    creatorCommunities.forEach { community ->
        CommunityHostService.start(context, community.b32Address)
    }
}

// Guide
private const val PREFS_ONBOARDING = "onboarding"
private const val KEY_GUIDE_SEEN = "guide_seen"

private fun hadSeenGuide(context: Context): Boolean = context.getSharedPreferences(PREFS_ONBOARDING, Context.MODE_PRIVATE).getBoolean(KEY_GUIDE_SEEN, false)
private fun markGuideSeen(context: Context) {
    context.getSharedPreferences(PREFS_ONBOARDING, Context.MODE_PRIVATE)
        .edit { putBoolean(KEY_GUIDE_SEEN, true) }
}

// I2P start-up
private const val SESSION_READY_TIMEOUT_MS = 20_000L
private const val CONNECTED_MARK_MS = 450L
private const val SAM_CONNECT_ATTEMPTS = 60

private suspend fun MessageManager.awaitConnected(sessionId: String): Boolean {
    startListening(sessionId)
    return withTimeoutOrNull(SESSION_READY_TIMEOUT_MS.milliseconds) {
        connectionState.first { it == MessageManager.ConnectionState.Connected }
    } != null
}

@Composable
fun SplashScreen(navController: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showLogo by remember { mutableStateOf(true) }
    var showSlogan by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf(false) }
    var showButton by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(1500.milliseconds)
        showLogo = false
        delay(1000.milliseconds)
        showSlogan = true
        delay(500.milliseconds)
        showText = true
        delay(1000.milliseconds)
        showButton = true
    }

    LaunchedEffect(showButton) {
        if (showButton) {
            delay(500.milliseconds)
            val identityFileName = "qr_identity.png"
            val identityBitmap = withContext(Dispatchers.IO) {
                Controller.checkIdentityExists(context, identityFileName)
            }

            if (identityBitmap != null) {
                Log.i("SplashScreen", "Identity found, going to main")
                navController.navigate("main") {
                    popUpTo("splash") { inclusive = true }
                }
            } else {
                Log.i("SplashScreen", "No identity, going to registration")
                navController.navigate("registration") {
                    popUpTo("splash") { inclusive = true }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AnimatedVisibility(
            visible = showLogo,
            exit = fadeOut(animationSpec = tween(800)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Text(
                text = "Anonymous",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(
                    start = 16.dp,
                    top = 16.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                )
        ) {
            AnimatedVisibility(
                visible = showSlogan,
                enter = fadeIn(animationSpec = tween(1000)) + scaleIn(initialScale = 0.9f)
            ) {
                Text(
                    text = "Your Identity,\nYour Secret",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            AnimatedVisibility(
                visible = showText,
                enter = fadeIn(animationSpec = tween(1000))
            ) {
                Text(
                    text = "Register now and embrace anonymity.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        AnimatedVisibility(
            visible = showButton,
            enter = fadeIn(animationSpec = tween(1000)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = 16.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                )
        ) {
            Box(
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* handled by LaunchedEffect auto-navigate */ }
            ) {
                Text(
                    text = "Get Started",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(navController: NavHostController) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val daemon = remember { I2pdDaemon.getInstance(context) }
    val daemonState by rememberDaemonState(daemon)
    val samClient = remember { SAMClient.getInstance() }
    val messageManager = remember { MessageManager.getInstance(context) }

    var connectionError by remember { mutableStateOf<String?>(null) }
    var selectedContact by remember { mutableStateOf<Contact?>(null) }
    var selectedCommunity by remember { mutableStateOf<Community?>(null) }
    val selectedTab = remember { mutableStateOf(Icons.Default.Home) }
    var showCustomHome by remember { mutableStateOf(false) }
    var showingAuthor by remember { mutableStateOf(false) }
    var accountIcon by remember { mutableStateOf(Icons.Default.Person) }
    var iconScale by remember { mutableStateOf(1f) }
    val animatedIconScale by animateFloatAsState(
        targetValue = iconScale,
        animationSpec = tween(200),
        label = "iconScale"
    )

    val chatCustomizationSettings by getChatCustomizationSettings(context)
        .collectAsState(initial = ChatCustomizationSettings())
    val communityCustomizationSettings by getCommunityCustomizationSettings(context)
        .collectAsState(initial = CommunityCustomizationSettings())

    var isConnecting by remember { mutableStateOf(true) }
    var retryKey by remember { mutableStateOf(0) }

    var hasConnectedOnce by remember { mutableStateOf(false) }
    var showConnectedMark by remember { mutableStateOf(false) }

    // Guide state
    var showGuide by remember { mutableStateOf(!hadSeenGuide(context)) }
    var guideStep by remember { mutableStateOf(0) }

    var boot by remember { mutableStateOf(daemon.getState().toBootState()) }
    LaunchedEffect(daemonState) {
        if (boot.phase.step < BootPhase.SESSION.step) {
            boot = boot.advance(daemonState.toBootState())
        }
    }
    val bootSeconds by rememberBootSeconds(running = isConnecting || showConnectedMark)
    LaunchedEffect(showConnectedMark) {
        if (showConnectedMark) {
            delay(CONNECTED_MARK_MS.milliseconds)
            showConnectedMark = false
        }
    }

    LaunchedEffect(retryKey) {
        val wasConnected = messageManager.connectionState.value == MessageManager.ConnectionState.Connected
        isConnecting = true
        showConnectedMark = true
        connectionError = null
        boot = daemon.getState().toBootState()

        var session = samClient.getIdentitySession() ?: samClient.getActiveSessions().firstOrNull { it.style == SAMClient.SessionStyle.STREAM }
        if (session != null) {
            Log.i("MainScreen", "Reusing registration session: ${session.id}")
        } else {
            val savedPrivateKey = context.getSharedPreferences("i2p_identity", Context.MODE_PRIVATE).getString("sam_priv_key", null)
            if (savedPrivateKey == null) {
                connectionError = "No identity found — please re-register."
                isConnecting = false
                return@LaunchedEffect
            }

            var attempts = 0
            while (attempts < SAM_CONNECT_ATTEMPTS) {
                val routerError = daemon.getState() as? I2pdDaemon.DaemonState.Error
                if (routerError != null && routerError.isPermanent) {
                    connectionError = routerError.message
                    isConnecting = false
                    return@LaunchedEffect
                }
                delay(2000.milliseconds)
                val ok = withContext(Dispatchers.IO) {
                    try { samClient.connect() } catch (_: Exception) { false }
                }
                if (ok) break
                attempts++
            }
            if (attempts >= SAM_CONNECT_ATTEMPTS) {
                connectionError = "I2P not ready after 2 minutes"
                isConnecting = false
                return@LaunchedEffect
            }

            boot = BootUiState(BootPhase.SESSION, "Opening session")
            session = withContext(Dispatchers.IO) {
                samClient.createStreamSession(savedPrivateKey = savedPrivateKey).getOrNull()
            }
            if (session == null) {
                connectionError = "Failed to restore I2P session"
                isConnecting = false
                return@LaunchedEffect
            }

            samClient.markAsIdentitySession(session.id)
            Log.i("MainScreen", "Recreated session after i2pd restart: ${session.id}")
        }
        boot = BootUiState(BootPhase.SESSION, "Opening session")
        if (!messageManager.awaitConnected(session.id)) {
            connectionError = "I2P session did not open"
            isConnecting = false
            return@LaunchedEffect
        }
        restartCommunityHostServices(context)

        hasConnectedOnce = true
        boot = BootUiState(BootPhase.CONNECTED, "Connected")
        showConnectedMark = !wasConnected
        isConnecting = false
    }

    val connectionState by messageManager.connectionState.collectAsState()
    LaunchedEffect(connectionState) {
        when (connectionState) {
            MessageManager.ConnectionState.Connected -> {
                connectionError = null
                hasConnectedOnce = true
            }
            MessageManager.ConnectionState.Disconnected -> {
                if (hasConnectedOnce && !isConnecting) {
                    connectionError = "I2P connection lost"
                    isConnecting = false
                }
            }
            MessageManager.ConnectionState.Error -> {
                if (hasConnectedOnce && !isConnecting) {
                    connectionError = "I2P session lost — tap Retry"
                }
            }

            MessageManager.ConnectionState.Connecting -> Unit
        }
    }

    when {
        isConnecting || showConnectedMark -> I2pBootScreen(
            state = boot,
            elapsedSeconds = bootSeconds
        )

        connectionError != null -> {
            val needsReregister = connectionError!!.contains("re-register", ignoreCase = true)
            ErrorState(
                title = "Couldn't reach the I2P network",
                message = connectionError!!,
                onRetry = { retryKey++ },
                onSecondary = if (needsReregister) {
                    {
                        navController.navigate("registration") {
                            popUpTo("main") { inclusive = true }
                        }
                    }
                } else null,
                secondaryLabel = if (needsReregister) "Go to registration" else null
            )
        }
        else -> {
            if (showGuide) {
                GuideDialog(
                    step = guideStep,
                    onContinue = {
                        if (guideStep < 1) {
                            guideStep++
                        } else {
                            showGuide = false
                            markGuideSeen(context)
                        }
                    },
                    onSkip = {
                        showGuide = false
                        markGuideSeen(context)
                    }
                )
            }

            if (selectedCommunity != null) {
                CommunityScreen(
                    community = selectedCommunity!!,
                    onBack = { selectedCommunity = null },
                    customization = communityCustomizationSettings
                )
            } else if (selectedContact != null) {
                ChatScreen(
                    contactId = selectedContact!!.b32Address,
                    contactName = selectedContact!!.name,
                    customizationSettings = chatCustomizationSettings,
                    onBack = { selectedContact = null }
                )
            } else {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("Anonymous")
                                    RouterStatusDot(
                                        connected = connectionState == MessageManager.ConnectionState.Connected,
                                        connecting = connectionState == MessageManager.ConnectionState.Connecting
                                    )
                                }
                            },
                            actions = {
                                IconButton(onClick = {
                                    iconScale = 1.2f
                                    coroutineScope.launch {
                                        delay(200.milliseconds)
                                        iconScale = 1f
                                    }
                                    if (accountIcon == Icons.Default.Person) {
                                        showCustomHome = true
                                        accountIcon = Icons.Default.Face
                                    } else {
                                        showCustomHome = false
                                        accountIcon = Icons.Default.Person
                                    }
                                }) {
                                    Icon(imageVector = accountIcon, contentDescription = "Account",
                                        modifier = Modifier.scale(animatedIconScale))
                                }
                            }
                        )
                    },
                    bottomBar = {
                        MainNavigationBar(
                            selectedTab = selectedTab.value,
                            onSelect = { selectedTab.value = it }
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        when (selectedTab.value) {
                            Icons.Default.Home -> HomeScreen(
                                isCommunity = showCustomHome,
                                onOpenChat = { contact -> selectedContact = contact },
                                onOpenCommunity = { community -> selectedCommunity = community }
                            )
                            Icons.Default.Search -> SearchScreen()
                            Icons.Default.Add -> PubblicScreen()
                            Icons.Default.PlayArrow -> {
                                if (showingAuthor) {
                                    AuthorScreen(onBack = { showingAuthor = false })
                                } else {
                                    XScreen(onSwipeRight = { showingAuthor = true })
                                }
                            }
                            Icons.Default.Person -> SettingsScreen()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainNavigationBar(
    selectedTab: ImageVector,
    onSelect: (ImageVector) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp
    ) {
        NavTab(
            icon = Icons.Default.Home,
            contentDescription = "Chats",
            selected = selectedTab == Icons.Default.Home,
            onSelect = onSelect,
            modifier = Modifier.weight(1f)
        )
        NavTab(
            icon = Icons.Default.Search,
            contentDescription = "Search",
            selected = selectedTab == Icons.Default.Search,
            onSelect = onSelect,
            modifier = Modifier.weight(1f)
        )
        NavTab(
            icon = Icons.Default.Add,
            contentDescription = "Post",
            selected = selectedTab == Icons.Default.Add,
            onSelect = onSelect,
            modifier = Modifier.weight(1f)
        )
        NavTab(
            icon = Icons.Default.PlayArrow,
            contentDescription = "Feed",
            selected = selectedTab == Icons.Default.PlayArrow,
            onSelect = onSelect,
            modifier = Modifier.weight(1f)
        )
        NavTab(
            icon = Icons.Default.Person,
            contentDescription = "Settings",
            selected = selectedTab == Icons.Default.Person,
            onSelect = onSelect,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun NavTab(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onSelect: (ImageVector) -> Unit,
    modifier: Modifier = Modifier
) {
    val tint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "navTint"
    )
    val circle by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(220),
        label = "navCircle"
    )

    Box(
        modifier = modifier
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = { onSelect(icon) }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .scale(0.82f + 0.18f * circle)
                .background(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = circle),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(26.dp),
                tint = tint
            )
        }
    }
}

@Composable
fun GuideDialog(
    step: Int,
    onContinue: () -> Unit,
    onSkip: () -> Unit
) {
    val steps = 2
    val isLastStep = step == steps - 1

    AlertDialog(
        onDismissRequest = onSkip,
        title = {
            Text(
                text = when (step) {
                    0 -> "Switch Chats & Communities"
                    else -> "Add Your First Contact"
                },
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(steps) { i ->
                        Box(
                            modifier = Modifier
                                .size(if (i == step) 10.dp else 8.dp)
                                .background(
                                    color = if (i == step) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                                    shape = CircleShape
                                )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Icon(
                    imageVector = when (step) {
                        0 -> Icons.Default.Person
                        else -> Icons.Default.Add
                    },
                    contentDescription = null,
                    modifier = Modifier.size(50.dp),
                    tint = MaterialTheme.colorScheme.primary
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = when (step) {
                        0 -> "Tap the icon in the top-right corner to toggle between your Chats list and your Communities.\n\n" +
                                "The icon changes — 👤 for Chats, 🙂 for Communities"
                        else -> "Tap the ＋ button in the bottom-right corner to add a new " +
                                "contact.\n\nAsk your friend to share their QR code, then scan it.\n" +
                                "Once added, just tap their name to start messaging Anonymously."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            Button(onClick = onContinue) { Text(if (isLastStep) "Done" else "Continue") }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text("Skip") }
        }
    )
}