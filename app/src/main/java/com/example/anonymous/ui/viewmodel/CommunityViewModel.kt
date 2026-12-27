package com.example.anonymous.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.anonymous.community.CommunityEncryption
import com.example.anonymous.community.CommunityHostService
import com.example.anonymous.community.CommunityMemberClient
import com.example.anonymous.media.MediaChunkManager
import com.example.anonymous.media.MediaProtocol
import com.example.anonymous.network.model.Community
import com.example.anonymous.network.model.CommunityMessage
import com.example.anonymous.network.model.CommunityPacket
import com.example.anonymous.repository.CommunityRepository
import com.example.anonymous.repository.ContactRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.Base64

sealed interface CommunitySendEvent {
    data object TextSent: CommunitySendEvent
    data object MediaSent: CommunitySendEvent
    data object MediaTooLarge: CommunitySendEvent
    data object NotConnected: CommunitySendEvent
    data object HostReconnecting: CommunitySendEvent
}

class CommunityViewModel(application: Application): AndroidViewModel(application) {
    private val app = application
    private val communityRepo = CommunityRepository.getInstance(app)
    private val contactRepo = ContactRepository.getInstance(app)
    private val mediaManager = MediaChunkManager.getInstance(app)
    private val json = Json { ignoreUnknownKeys = true }

    private val _myB32 = MutableStateFlow("")
    val myB32: StateFlow<String> = _myB32.asStateFlow()
    private val _myName = MutableStateFlow("Unknown")
    private var client: CommunityMemberClient? = null
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()
    private val _events = MutableSharedFlow<CommunitySendEvent>(extraBufferCapacity = 10)
    val events: SharedFlow<CommunitySendEvent> = _events.asSharedFlow()

    private suspend fun ensureIdentity() {
        if (_myB32.value.isEmpty()) {
            contactRepo.getMyIdentity()?.let {
                _myB32.value = it.b32Address
                _myName.value = it.b32Address.take(12).ifEmpty { "Unknown" }
            }
        }
    }

    // Host start/connect
    fun connect(community: Community) {
        viewModelScope.launch {
            ensureIdentity()
            if (community.isCreator) {
                CommunityHostService.start(app, community.b32Address)
                _isConnected.value = true
            } else {
                disconnectClient()
                val memberClient = CommunityMemberClient(
                    community = community,
                    myB32 = _myB32.value,
                    myName = _myName.value,
                    onMessage = { msg ->
                        viewModelScope.launch { communityRepo.addMessage(msg) }
                    },
                    onConnectionStateChanged = { connected -> _isConnected.value = connected }
                )
                client = memberClient
                memberClient.connect(app)
            }
        }
    }

    fun disconnect() {
        disconnectClient()
        _isConnected.value = false
    }

    private fun disconnectClient() {
        runCatching { client?.disconnect() }
        client = null
    }

    fun pullMissingChunks(mediaId: String) {
        client?.pullMissingChunks(mediaId)
    }

    fun sendText(community: Community, text: String) {
        val body = text.trim()
        if (body.isEmpty() || _isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            try {
                val ts = System.currentTimeMillis()
                if (community.isCreator) {
                    val sink = CommunityHostService.localPacketSink
                    if (sink == null) {
                        CommunityHostService.start(app, community.b32Address)
                        _events.emit(CommunitySendEvent.HostReconnecting)
                        return@launch
                    }
                    withContext(Dispatchers.IO) {
                        val encrypted = CommunityEncryption.encrypt(body, decodeGroupKey(community))
                        sink(json.encodeToString(CommunityPacket(
                            type = MediaProtocol.TYPE_MSG,
                            senderB32 = _myB32.value,
                            senderName = _myName.value,
                            payload = encrypted,
                            timestamp = ts
                        )))
                    }
                    communityRepo.addMessage(CommunityMessage(
                        id = "${_myB32.value.take(8)}_$ts",
                        senderB32 = _myB32.value,
                        senderName = _myName.value,
                        content = body,
                        timestamp = ts,
                        communityB32 = community.b32Address
                    ))
                } else {
                    client?.sendMessage(body, ts)
                    communityRepo.addMessage(CommunityMessage(
                        id = "${_myB32.value.take(8)}_${ts}",
                        senderB32 = _myB32.value,
                        senderName = _myName.value,
                        content = body,
                        timestamp = ts,
                        communityB32 = community.b32Address
                    ))
                }
                _events.emit(CommunitySendEvent.TextSent)
            } finally {
                _isSending.value = false
            }
        }
    }

    fun sendMedia(community: Community, uri: Uri, caption: String) {
        if (_isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            try {
                val text = caption.trim()
                if (community.isCreator) {
                    val sink = CommunityHostService.localPacketSink
                    if (sink == null) {
                        CommunityHostService.start(app, community.b32Address)
                        _events.emit(CommunitySendEvent.HostReconnecting)
                        return@launch
                    }
                    val result = withContext(Dispatchers.IO) { mediaManager.prepareMedia(uri) }
                    if (result == null) {
                        _events.emit(CommunitySendEvent.MediaTooLarge)
                        return@launch
                    }
                    val (meta, chunks) = result
                    val ts = System.currentTimeMillis()
                    withContext(Dispatchers.IO) {
                        sink(json.encodeToString(CommunityPacket(
                            type = MediaProtocol.TYPE_MEDIA_META,
                            senderB32 = _myB32.value,
                            senderName = _myName.value,
                            timestamp = ts,
                            meta = meta
                        )))
                        val encrypted = CommunityEncryption.encrypt(text.ifBlank { "media" }, decodeGroupKey(community))
                        sink(json.encodeToString(CommunityPacket(
                            type = MediaProtocol.TYPE_MSG,
                            senderB32 = _myB32.value,
                            senderName = _myName.value,
                            payload = encrypted,
                            timestamp = ts,
                            mediaId = meta.mediaId
                        )))
                        chunks.forEachIndexed { index, chunkData ->
                            sink(json.encodeToString(CommunityPacket(
                                type = MediaProtocol.TYPE_MEDIA_CHUNK,
                                senderB32 = _myB32.value,
                                mediaId = meta.mediaId,
                                chunkIndex = index,
                                chunkData = chunkData,
                                timestamp = ts,
                            )))
                        }
                    }
                    communityRepo.addMessage(CommunityMessage(
                        id = "${_myB32.value.take(8)}_$ts",
                        senderB32 = _myB32.value,
                        senderName = _myName.value,
                        content = text.ifBlank { "media" },
                        timestamp = ts,
                        communityB32 = community.b32Address,
                        mediaId = meta.mediaId
                    ))
                    _events.emit(CommunitySendEvent.MediaSent)
                } else {
                    if (!_isConnected.value) {
                        _events.emit(CommunitySendEvent.NotConnected)
                        return@launch
                    }
                    val ts = System.currentTimeMillis()
                    val mediaId = client?.sendMedia(uri, text, ts)
                    if (mediaId != null) {
                        communityRepo.addMessage(CommunityMessage(
                            id = "${_myB32.value.take(8)}_${ts}",
                            senderB32 = _myB32.value,
                            senderName = _myName.value,
                            content = text.ifBlank { "media" },
                            timestamp = ts,
                            communityB32 = community.b32Address,
                            mediaId = mediaId
                        ))
                        _events.emit(CommunitySendEvent.MediaSent)
                    } else {
                        _events.emit(CommunitySendEvent.MediaTooLarge)
                    }
                }
            } finally {
                _isSending.value = false
            }
        }
    }

    private fun decodeGroupKey(community: Community): ByteArray = Base64.getDecoder().decode(community.groupKeyBase64)
}