package com.example.anonymous

import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.example.anonymous.datastore.ChatCustomizationSettings
import com.example.anonymous.i2p.I2pdDaemon
import com.example.anonymous.media.MediaChunkManager
import com.example.anonymous.media.MediaLoadState
import com.example.anonymous.messaging.MessageManager
import com.example.anonymous.messaging.OfflineMessageManager
import com.example.anonymous.network.model.Message
import com.example.anonymous.repository.ContactRepository
import com.example.anonymous.repository.MessageRepository
import com.example.anonymous.utils.PrefsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

// Editor
enum class EditorFormat(
    val prefix: String,
    val suffix: String,
    val placeholder: String = ""
) {
    BOLD(prefix = "**", suffix = "**", placeholder = "bold"),
    ITALIC(prefix = "_", suffix = "_", placeholder = "italic"),
    STRIKETHROUGH(prefix = "~~", suffix = "~~", placeholder = "strikethrough"),
    INLINE_CODE(prefix = "`", suffix = "`", placeholder = "code"),
    CODE_BLOCK(prefix = "```\n", suffix = "\n```", placeholder = "code here")
}

fun applyFormat(value: TextFieldValue, format: EditorFormat): TextFieldValue {
    val text = value.text
    val selection = value.selection
    val start = selection.min
    val end = selection.max
    val hasSelection = !selection.collapsed

    val alreadyWrapped = hasSelection
            && start >= format.prefix.length
            && end + format.suffix.length <= text.length
            && text.substring(start - format.prefix.length, start) == format.prefix
            && text.substring(end, end + format.suffix.length) == format.suffix

    return when {
        alreadyWrapped -> {
            val unwrapped = text.removeRange(end, end + format.suffix.length).removeRange(start - format.prefix.length, start)
            val newStart = start - format.prefix.length
            value.copy(text = unwrapped, selection = TextRange(newStart, newStart + (end -start)))
        }
        hasSelection -> {
            val inner = text.substring(start, end)
            val newText = text.replaceRange(start, end, "${format.prefix}$inner${format.suffix}")
            val selStart = start + inner.length
            val selEnd = selStart + inner.length
            value.copy(text = newText, selection = TextRange(selStart, selEnd))
        }
        else -> {
            val insert  = "${format.prefix}${format.placeholder}${format.suffix}"
            val newText = text.replaceRange(start, start, insert)
            val selStart = start + format.prefix.length
            val selEnd   = selStart + format.placeholder.length
            value.copy(text = newText, selection = TextRange(selStart, selEnd))
        }
    }
}

private fun String.isCodeBlock() = startsWith("```") && endsWith("```") && length > 6

private fun connectionStatusInfo(connectionStatus: I2pdDaemon.DaemonState, isConnected: Boolean): Pair<String, Color> = when(connectionStatus) {
    I2pdDaemon.DaemonState.Idle -> "I2P Idle" to Color.Gray
    I2pdDaemon.DaemonState.Starting -> "Starting I2P..." to Color.Yellow
    I2pdDaemon.DaemonState.WaitingForNetwork -> "Waiting for network..." to Color.Yellow
    I2pdDaemon.DaemonState.BuildingTunnels -> "Building tunnels..." to Color.Yellow
    I2pdDaemon.DaemonState.Reseeding -> "Reseeding..." to Color.Yellow
    I2pdDaemon.DaemonState.Ready -> if (isConnected) "Connected" to Color.Green else "Connecting..." to Color.Yellow
    is I2pdDaemon.DaemonState.Error -> if (connectionStatus.isPermanent) "I2P Error (Permanent)" to Color.Red else "I2P Error" to Color.Red
}

private sealed interface ChatEntry {
    val key: String

    data class DayLabel(val day: LocalDate, val label: String) : ChatEntry {
        override val key: String get() = "day-$day"
    }

    data class Bubble(val message: Message, val isFirstInGroup: Boolean, val isLastInGroup: Boolean) : ChatEntry {
        override val key: String get() = "message-${message.id}"
    }
}

private const val GROUPING_WINDOW_MINUTES = 5
private const val GROUPING_WINDOW_MS = GROUPING_WINDOW_MINUTES * 60 * 1000L

private fun buildChatEntries(messages: List<Message>): List<ChatEntry> {
    if (messages.isEmpty()) return emptyList()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    // Tie-break same timestamps by id
    val ordered = messages.sortedWith(compareBy<Message> { it.timestamp }.thenBy { it.id })
    val days = ordered.map { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
    val entries = ArrayList<ChatEntry>(ordered.size + 1)
    ordered.forEachIndexed { index, message ->
        val day = days[index]
        val previous = ordered.getOrNull(index - 1)
        val next = ordered.getOrNull(index + 1)

        if (days.getOrNull(index - 1) != day) {
            entries += ChatEntry.DayLabel(day, dayLabel(day, today))
        }

        val continuesBefore = previous != null && previous.senderId == message.senderId && days.getOrNull(index - 1) == day && message.timestamp - previous.timestamp <= GROUPING_WINDOW_MS
        val continueAfter = next != null && next.senderId == message.senderId && days.getOrNull(index + 1) == day && next.timestamp - message.timestamp <= GROUPING_WINDOW_MS

        entries += ChatEntry.Bubble(message, !continuesBefore, !continueAfter)
    }
    return entries
}

private fun dayLabel(day: LocalDate, today: LocalDate): String = when {
    day == today -> "Today"
    day == today.minusDays(1) -> "Yesterday"
    day.year == today.year -> day.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
    else -> day.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault()))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    contactId: String,
    contactName: String,
    customizationSettings: ChatCustomizationSettings,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val messageRepository = remember { MessageRepository(context) }
    val messageManager = remember { MessageManager.getInstance(context) }
    val offlineManager = remember { OfflineMessageManager.getInstance(context) }
    val contactRepository = remember { ContactRepository.getInstance(context) }
    val mediaManager = remember { MediaChunkManager.getInstance(context) }

    val currentUserId = remember { contactRepository.getMyIdentity()?.b32Address ?: PrefsHelper.getUserUuid(context) ?: "" }

    var messages by remember { mutableStateOf(emptyList<Message>()) }
    var isHistoryLoaded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // TextField
    var fieldValue by remember { mutableStateOf(TextFieldValue("")) }
    var isLoading by remember { mutableStateOf(false) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    val coroutineScope = rememberCoroutineScope()

    val connectionState by messageManager.connectionState.collectAsState()
    val isConnected = connectionState == MessageManager.ConnectionState.Connected
    val connectionStatus = when (connectionState) {
        MessageManager.ConnectionState.Connected -> I2pdDaemon.DaemonState.Ready
        MessageManager.ConnectionState.Connecting -> I2pdDaemon.DaemonState.Starting
        MessageManager.ConnectionState.Error -> I2pdDaemon.DaemonState.Error("Session error", false)
        MessageManager.ConnectionState.Disconnected -> I2pdDaemon.DaemonState.Idle
    }

    val gifLoader = remember(context.applicationContext) {
        ImageLoader.Builder(context.applicationContext)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) add(ImageDecoderDecoder.Factory())
                else add(GifDecoder.Factory())
            }
            .build()
    }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> selectedUri = uri }

    // Load messages on start
    LaunchedEffect(contactId) {
        messages = withContext(Dispatchers.IO) { messageRepository.getMessagesForContact(contactId) }
        isHistoryLoaded = true
    }

    // Listen for incoming I2P messages
    LaunchedEffect(messageManager, contactId) {
        messageManager.incomingMessages.collect { newMessage ->
            if (newMessage.senderId == contactId || newMessage.receiverId == contactId) {
                messages = withContext(Dispatchers.IO) { messageRepository.getMessagesForContact(contactId) }
            }
        }
    }

    // Listen for message status updates
    LaunchedEffect(messageManager, contactId) {
        messageManager.messageStatus.collect { status ->
            if (status.status == MessageManager.Status.SENT || status.status == MessageManager.Status.DELIVERED) {
                messages = withContext(Dispatchers.IO) {
                    messageRepository.getMessagesForContact(contactId)
                }
            }
        }
    }

    val chatEntries = remember(messages) { buildChatEntries(messages) }
    LaunchedEffect(chatEntries.size) {
        if (chatEntries.isNotEmpty() && listState.firstVisibleItemIndex <= 1) {
            listState.animateScrollToItem(0)
        }
    }

    val (statusText, statusColor) = connectionStatusInfo(connectionStatus, isConnected)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Chat with $contactName")
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColor
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .imePadding(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (!isHistoryLoaded) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            } else if (chatEntries.isEmpty()) {
                EmptyChatState(contactName, modifier = Modifier.weight(1f))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    reverseLayout = true
                ) {
                    items(chatEntries.asReversed(), key = { it.key }) { entry ->
                        when (entry) {
                            is ChatEntry.DayLabel -> DaySeparator(entry.label)
                            is ChatEntry.Bubble -> ChatMessage(
                                message = entry.message,
                                settings = customizationSettings,
                                currentUserId = currentUserId,
                                isCode = entry.message.content.startsWith("```") && entry.message.content.endsWith("```"),
                                mediaManager = mediaManager,
                                imageLoader = gifLoader,
                                isFirstInGroup = entry.isFirstInGroup,
                                isLastInGroup = entry.isLastInGroup,
                                modifier = Modifier.padding(top = if (entry.isFirstInGroup) 10.dp else 2.dp)
                            )
                        }
                    }
                }
            }

            // Selected image preview
            selectedUri?.let { uri ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .padding(horizontal = 8.dp)
                ) {
                    AsyncImage(
                        model = uri,
                        contentDescription = "Selected image preview",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                    TextButton(
                        onClick = { selectedUri = null },
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) { Text("X", color = Color.White) }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            Card(
                modifier = Modifier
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
                    EditorToolbar(
                        fieldValue = fieldValue,
                        onValueChange = { fieldValue = it }
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    val isCodeBlock = fieldValue.text.isCodeBlock()

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { mediaPicker.launch("image/*") }) {
                            Icon(Icons.Default.AttachFile, contentDescription = "Attach", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        BasicTextField(
                            value = fieldValue,
                            onValueChange = { fieldValue = it },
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
                                    if (fieldValue.text.isEmpty()) {
                                        Text("Type a message…",
                                            style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                                    }
                                    inner()
                                }
                            }
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        IconButton(
                            onClick = {
                                val text = fieldValue.text.trim()
                                val uri = selectedUri
                                if (!isLoading && (text.isNotBlank() || uri != null)) {
                                    if (uri != null && !isConnected) {
                                        Toast.makeText(context, "Not connected yet", Toast.LENGTH_SHORT).show()
                                        return@IconButton
                                    }
                                    isLoading = true
                                    coroutineScope.launch {
                                        try {
                                            if (uri != null) {
                                                val result = messageManager.sendMedia(contactId, uri, text)
                                                if (result.isSuccess) {
                                                    messages = withContext(Dispatchers.IO) { messageRepository.getMessagesForContact(contactId) }
                                                    fieldValue = TextFieldValue("")
                                                    selectedUri = null
                                                    Log.d("ChatScreen", "Media sent")
                                                } else {
                                                    Log.w("ChatScreen", "sendMedia failed: ${result.exceptionOrNull()?.message}")
                                                    Toast.makeText(context, "Failed to send image", Toast.LENGTH_SHORT).show()
                                                }
                                            } else {
                                                val result = messageManager.sendMessage(contactId, text)
                                                if (result.isSuccess) {
                                                    messages = withContext(Dispatchers.IO) { messageRepository.getMessagesForContact(contactId) }
                                                    fieldValue = TextFieldValue("")
                                                    Log.d("ChatScreen", "Message sent via I2P")
                                                } else {
                                                    Log.w("ChatScreen", "I2P failed, queuing: ${result.exceptionOrNull()?.message}")
                                                    val queuedId = offlineManager.queueMessage(contactId, text)
                                                    Log.d("ChatScreen", "Queued: $queuedId")
                                                    fieldValue = TextFieldValue("")
                                                    Toast.makeText(context, "Message Queued", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        } catch (e: Exception) {
                                            Log.e("ChatScreen", "Error sending", e)
                                        } finally {
                                            isLoading = false
                                        }
                                    }
                                }
                            },
                            enabled = !isLoading && (fieldValue.text.isNotBlank() || selectedUri != null)
                        ) {
                            if (isLoading) CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            else Icon(Icons.Default.Send, contentDescription = "Send")
                        }
                    }
                }
            }
        }
    }
}

// Editor Toolbar
@Composable
private fun EditorToolbar(
    fieldValue: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit
) {
    val text = fieldValue.text
    val select = fieldValue.selection

    fun isActive(format: EditorFormat): Boolean {
        if (select.collapsed) return false
        val s = select.min; val e = select.max
        return s >= format.prefix.length
                && e + format.suffix.length <= text.length
                && text.substring(s - format.prefix.length, s) == format.prefix
                && text.substring(e, e + format.suffix.length) == format.suffix
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        EditorTextButton(label = "B", active = isActive(EditorFormat.BOLD), fontWeight = FontWeight.Bold) {
            onValueChange(applyFormat(fieldValue, EditorFormat.BOLD))
        }
        EditorTextButton(label = "I", active = isActive(EditorFormat.ITALIC), fontStyle = FontStyle.Italic) {
            onValueChange(applyFormat(fieldValue, EditorFormat.ITALIC))
        }
        EditorTextButton(label = "S", active = isActive(EditorFormat.STRIKETHROUGH), textDecoration = TextDecoration.LineThrough) {
            onValueChange(applyFormat(fieldValue, EditorFormat.STRIKETHROUGH))
        }

        Box(modifier = Modifier.width(1.dp).height(20.dp).background(MaterialTheme.colorScheme.outlineVariant))

        EditorIconButton(
            resId = R.drawable.code_24px,
            active = isActive(EditorFormat.INLINE_CODE),
            contentDescription = "Inline code"
        ) { onValueChange(applyFormat(fieldValue, EditorFormat.INLINE_CODE)) }

        EditorTextButton(
            label = "</>",
            active = text.isCodeBlock()
        ) { onValueChange(applyFormat(fieldValue, EditorFormat.CODE_BLOCK)) }
    }
}

@Composable
private fun EditorTextButton(
    label: String,
    active: Boolean,
    fontWeight: FontWeight = FontWeight.Normal,
    fontStyle: FontStyle = FontStyle.Normal,
    textDecoration: TextDecoration = TextDecoration.None,
    onClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) primary.copy(alpha = 0.15f) else Color.Transparent,
        modifier = Modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = fontWeight,
                    fontStyle = fontStyle,
                    textDecoration = textDecoration,
                    color = if (active) primary else onSurface,
                    fontSize = 14.sp
                )
            )
        }
    }
}

@Composable
private fun EditorIconButton(
    resId: Int,
    active: Boolean,
    contentDescription: String,
    onClick: () -> Unit
) {
    val primary   = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) primary.copy(alpha = 0.15f) else Color.Transparent,
        modifier = Modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(id = resId),
                contentDescription = contentDescription,
                tint = if (active) primary else onSurface,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun DaySeparator(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun EmptyChatState(contactName: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Text("No message yet", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Say hi to $contactName to start the secret conversation.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun ChatMessage(
    modifier: Modifier = Modifier,
    message: Message,
    settings: ChatCustomizationSettings,
    currentUserId: String,
    isCode: Boolean = false,
    mediaManager: MediaChunkManager? = null,
    imageLoader: ImageLoader? = null,
    isFirstInGroup: Boolean = true,
    isLastInGroup: Boolean = true
) {
    val isSent = message.senderId == currentUserId
    val bubbleColor = if (isSent) settings.sentBubbleColor else settings.receivedBubbleColor
    val alignEnd = isSent && settings.isSentRightAligned
    val alignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart
    val isPending = false
    val onBubble = if (bubbleColor.luminance() < 0.5f) Color.White else Color.Black
    val edgeCorner = 16.dp
    val stackCorner = 5.dp
    val bubbleShape = RoundedCornerShape(
        topStart = if (!alignEnd && !isFirstInGroup) stackCorner else edgeCorner,
        topEnd = if (alignEnd && !isFirstInGroup) stackCorner else edgeCorner,
        bottomStart = if (!alignEnd && !isLastInGroup) stackCorner else edgeCorner,
        bottomEnd = if (alignEnd && !isLastInGroup) stackCorner else edgeCorner
    )

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = alignment) {
        Surface(
            shape = bubbleShape,
            color = bubbleColor,
            contentColor = onBubble,
            shadowElevation = 2.dp,
            modifier = Modifier.widthIn(min = 50.dp, max = 280.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                val mediaId = message.mediaId
                if (mediaId != null && mediaManager != null && imageLoader != null) {
                    MediaAttachment(mediaId = mediaId, mediaManager = mediaManager, imageLoader = imageLoader)
                    Spacer(modifier = Modifier.height(6.dp))
                }

                if (message.content.isNotBlank() && message.content != "media") {
                    if (isCode) {
                        val code = message.content.removePrefix("```").removeSuffix("```").trim()
                        Text(
                            text = code,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                color = Color.White,
                                fontSize = 13.sp
                            )
                        )
                    } else {
                        FormattedText(text = message.content)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestamp)),
                        style = MaterialTheme.typography.bodyMedium.copy(color = Color.Gray, fontSize = 10.sp)
                    )
                    if (isPending) {
                        Spacer(modifier = Modifier.width(4.dp))
                        LoadingDots()
                    }
                }
            }
        }
    }
}

@Composable
private fun FormattedText(text: String) {
    val annotated = remember(text) {
        buildAnnotatedString {
            val pattern = Regex("""\*\*(.+?)\*\*|_(.+?)_|~~(.+?)~~|`(.+?)`""")
            var cursor = 0
            for (match in pattern.findAll(text)) {
                append(text.substring(cursor, match.range.first))
                val (bold, italic, strike, code) = match.destructured
                when {
                    bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold) }
                    italic.isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(italic) }
                    strike.isNotEmpty() -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(strike) }
                    code.isNotEmpty()   -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color.LightGray.copy(alpha = 0.35f))) { append(code) }
                }
                cursor = match.range.last + 1
            }
            if (cursor < text.length) append(text.substring(cursor))
        }
    }
    Text(text = annotated, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun MediaAttachment(
    mediaId: String,
    mediaManager: MediaChunkManager,
    imageLoader: ImageLoader
) {
    val state by mediaManager.stateFor(mediaId).collectAsState()

    Box(
        modifier = Modifier
            .fillMaxWidth()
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
                    val progress = if (s.meta.chunkCount > 0) s.received.toFloat() / s.meta.chunkCount else 0f
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("${s.received}/${s.meta.chunkCount} chunks",  style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is MediaLoadState.Pending, MediaLoadState.Unknown -> {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
            MediaLoadState.Error -> {
                Text("Failed to load image", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
fun LoadingDots() {
    val infiniteTransition = rememberInfiniteTransition()
    val dotAlpha = List(3) { index ->
        infiniteTransition.animateFloat(
            initialValue = 0.3f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(500, delayMillis = index * 200, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            )
        )
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        dotAlpha.forEach { alpha ->
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color.Gray.copy(alpha = alpha.value))
            )
        }
    }
}