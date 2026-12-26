package com.example.anonymous.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.anonymous.messaging.MessageManager
import com.example.anonymous.messaging.OfflineMessageManager
import com.example.anonymous.repository.ContactRepository
import com.example.anonymous.repository.MessageRepository
import com.example.anonymous.utils.PrefsHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ChatSendEvent {
    data object TextSent: ChatSendEvent
    data object MessageQueued: ChatSendEvent
    data object MediaSent: ChatSendEvent
    data object MediaFailed: ChatSendEvent
    data object NotConnectedForMedia: ChatSendEvent
}

class ChatViewModel(application: Application): AndroidViewModel(application) {
    companion object {
        private const val TAG = "ChatViewModel"
    }

    private val app = application
    private val messageManager = MessageManager.getInstance(app)
    private val messageRepository = MessageRepository(app)
    private val offlineManager = OfflineMessageManager.getInstance(app)
    private val contactRepository = ContactRepository.getInstance(app)

    private val _currentUserId = MutableStateFlow("")
    val currentUserId: StateFlow<String> = _currentUserId.asStateFlow()

    val connectionState = messageManager.connectionState

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _events = MutableSharedFlow<ChatSendEvent>(extraBufferCapacity = 10)
    val events: SharedFlow<ChatSendEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            _currentUserId.value = contactRepository.getMyIdentity()?.b32Address ?: PrefsHelper.getUserUuid(app) ?: ""
        }
    }

    fun messagesFor(contactId: String) = messageRepository.messagesForContactFlow(contactId)

    fun send(contactId: String, text: String, uri: Uri?, isConnected: Boolean) {
        if (_isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            try {
                if (uri != null) {
                    if (isConnected) {
                        _events.emit(ChatSendEvent.NotConnectedForMedia)
                        return@launch
                    }
                    val result = messageManager.sendMedia(contactId, uri, text)
                    if (result.isSuccess) {
                        Log.d(TAG, "Media sent")
                        _events.emit(ChatSendEvent.MediaSent)
                    } else {
                        Log.w(TAG, "sendMedia failed: ${result.exceptionOrNull()?.message}")
                        _events.emit(ChatSendEvent.MediaFailed)
                    }
                } else {
                    val result = messageManager.sendMessage(contactId, text)
                    if (result.isSuccess) {
                        Log.d(TAG, "Message sent via I2P")
                        _events.emit(ChatSendEvent.TextSent)
                    } else {
                        Log.w(TAG, "I2P failed: ${result.exceptionOrNull()?.message}")
                        val queuedId = offlineManager.queueMessage(contactId, text)
                        Log.d(TAG, "Queued: ${queuedId}")
                        _events.emit(ChatSendEvent.MessageQueued)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error sending", e)
            } finally {
                _isSending.value = false
            }
        }
    }
}