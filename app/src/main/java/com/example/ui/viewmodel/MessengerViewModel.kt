package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatRepository
import com.example.model.AppConfig
import com.example.model.CallPacket
import com.example.model.CallRecord
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.FriendContact
import com.example.model.MessageType
import com.example.model.PhoneDirectoryEntry
import com.example.model.PhoneUtils
import com.example.model.StatusMediaType
import com.example.model.UserProfile
import com.example.model.UserStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import com.example.notifications.AppForegroundState

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class MessengerViewModel(
    private val repository: ChatRepository,
    val currentUserId: String
) : ViewModel() {

    private fun <T> Flow<T>.toUiStateFlow(tag: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(tag, "Stream error", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to sync data"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeMyProfile(currentUserId).toUiStateFlow("ProfileVM")

    val appConfigState: StateFlow<AppConfig> =
        repository.observeAppConfig(currentUserId).stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = AppConfig()
        )

    val contactsState: StateFlow<UiState<List<FriendContact>>> =
        repository.observeContacts(currentUserId).toUiStateFlow("ContactsVM")

    val chatsState: StateFlow<UiState<List<ChatRoom>>> =
        repository.observeChats(currentUserId).toUiStateFlow("ChatsVM")

    val statusesState: StateFlow<UiState<List<UserStatus>>> =
        repository.observeStatuses(currentUserId).toUiStateFlow("StatusVM")

    val callsState: StateFlow<UiState<List<CallRecord>>> =
        repository.observeCalls(currentUserId).toUiStateFlow("CallsVM")

    private val messageFlows = mutableMapOf<String, StateFlow<UiState<List<ChatMessage>>>>()
    private val adminMessageFlows = mutableMapOf<String, StateFlow<UiState<List<ChatMessage>>>>()
    private val callPacketFlows = mutableMapOf<String, StateFlow<List<CallPacket>>>()
    private val peerPresenceFlows = mutableMapOf<String, StateFlow<PhoneDirectoryEntry?>>()

    fun messagesForChat(chatId: String): StateFlow<UiState<List<ChatMessage>>> {
        return messageFlows.getOrPut(chatId) {
            repository.observeMessages(currentUserId, chatId).toUiStateFlow("MsgVM_$chatId")
        }
    }

    fun adminMessagesForChat(chatId: String): StateFlow<UiState<List<ChatMessage>>> {
        return adminMessageFlows.getOrPut(chatId) {
            repository.observeMessagesAdmin(currentUserId, chatId).toUiStateFlow("AdminMsgVM_$chatId")
        }
    }

    fun observePeerPresence(normalizedPhone: String): StateFlow<PhoneDirectoryEntry?> {
        val clean = PhoneUtils.normalizePhone(normalizedPhone)
        return peerPresenceFlows.getOrPut(clean) {
            repository.observePhoneDirectoryEntry(currentUserId, clean)
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = null
                )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val peerPresenceMapState: StateFlow<Map<String, PhoneDirectoryEntry>> =
        combine(contactsState, chatsState) { contactsUi, chatsUi ->
            val contactPhones = (contactsUi as? UiState.Success)?.data.orEmpty().map {
                it.normalizedPhone.ifBlank { PhoneUtils.normalizePhone(it.friendPhone) }
            }
            val chatPhones = (chatsUi as? UiState.Success)?.data.orEmpty().mapNotNull { room ->
                if (room.groupChat) null else {
                    val p = room.otherMemberPhone(currentUserId)
                    PhoneUtils.normalizePhone(p).takeIf { it.isNotBlank() }
                }
            }
            (contactPhones + chatPhones)
                .map { PhoneUtils.normalizePhone(it) }
                .filter { it.length in 6..18 }
                .distinct()
                .sorted()
        }
            .distinctUntilChanged()
            .flatMapLatest { phones ->
                repository.observePhoneDirectoryBatch(currentUserId, phones)
            }
            .catch { emit(emptyMap()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyMap()
            )

    fun callPacketsForCall(callId: String): StateFlow<List<CallPacket>> {
        return callPacketFlows.getOrPut(callId) {
            repository.observeCallPackets(currentUserId, callId)
                .catch { emit(emptyList()) }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = emptyList()
                )
        }
    }

    fun adminUsersFlow(): StateFlow<UiState<List<UserProfile>>> = adminUsersLazy
    private val adminUsersLazy: StateFlow<UiState<List<UserProfile>>> by lazy {
        repository.observeAllUsersAdmin(currentUserId).toUiStateFlow("AdminUsersVM")
    }

    fun adminChatsFlow(): StateFlow<UiState<List<ChatRoom>>> = adminChatsLazy
    private val adminChatsLazy: StateFlow<UiState<List<ChatRoom>>> by lazy {
        repository.observeAllChatsAdmin(currentUserId).toUiStateFlow("AdminChatsVM")
    }

    fun adminStatusesFlow(): StateFlow<UiState<List<UserStatus>>> = adminStatusesLazy
    private val adminStatusesLazy: StateFlow<UiState<List<UserStatus>>> by lazy {
        repository.observeAllStatusesAdmin(currentUserId).toUiStateFlow("AdminStatusesVM")
    }

    fun adminCallsFlow(): StateFlow<UiState<List<CallRecord>>> = adminCallsLazy
    private val adminCallsLazy: StateFlow<UiState<List<CallRecord>>> by lazy {
        repository.observeAllCallsAdmin(currentUserId).toUiStateFlow("AdminCallsVM")
    }

    private val _isPinUnlocked = MutableStateFlow(false)
    val isPinUnlocked: StateFlow<Boolean> = _isPinUnlocked.asStateFlow()

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _lookupState = MutableStateFlow<Result<PhoneDirectoryEntry?>?>(null)
    val lookupState: StateFlow<Result<PhoneDirectoryEntry?>?> = _lookupState.asStateFlow()

    private val _isLookingUp = MutableStateFlow(false)
    val isLookingUp: StateFlow<Boolean> = _isLookingUp.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun setActiveChat(chatId: String?) {
        _activeChatId.value = chatId
        AppForegroundState.activeChatId = chatId
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun postBanner(message: String) {
        _bannerMessage.value = message
    }

    fun clearLookup() {
        _lookupState.value = null
    }

    fun unlockWithPin(enteredPin: String, expectedHash: String): Boolean {
        val ok = expectedHash.isBlank() || PhoneUtils.hashPin(enteredPin) == expectedHash
        if (ok) {
            _isPinUnlocked.value = true
        } else {
            _bannerMessage.value = "Incorrect PIN. Try again or tap Forgot PIN."
        }
        return ok
    }

    fun bypassPinAfterGoogleVerify() {
        _isPinUnlocked.value = true
    }

    fun saveProfile(
        displayName: String,
        phone: String,
        about: String,
        pinCode: String,
        recoveryHint: String,
        existingPinHash: String? = null,
        showLastSeen: Boolean = true,
        showReadReceipts: Boolean = true,
        darkModeEnabled: Boolean = false,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val pinHash = existingPinHash ?: if (pinCode.isBlank()) "" else PhoneUtils.hashPin(pinCode)
            val result = repository.saveOrUpdateProfile(
                displayName = displayName,
                rawPhone = phone,
                about = about,
                appPinHash = pinHash,
                recoveryHint = recoveryHint,
                showLastSeen = showLastSeen,
                showReadReceipts = showReadReceipts,
                darkModeEnabled = darkModeEnabled
            )
            _isBusy.value = false
            result.onSuccess {
                _isPinUnlocked.value = true
                _bannerMessage.value = "Profile saved"
                onSaved()
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not save profile"
            }
        }
    }

    fun updatePinLock(newPin: String, hint: String) {
        viewModelScope.launch {
            val hash = if (newPin.isBlank()) "" else PhoneUtils.hashPin(newPin)
            val res = repository.updatePinLock(hash, hint)
            res.onSuccess {
                _isPinUnlocked.value = true
                _bannerMessage.value = if (hash.isEmpty()) "App PIN lock disabled" else "App PIN lock updated"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to update PIN"
            }
        }
    }

    fun updateThemeAndPrivacy(
        darkModeEnabled: Boolean,
        showLastSeen: Boolean,
        showReadReceipts: Boolean,
        normalizedPhone: String?
    ) {
        viewModelScope.launch {
            repository.updateThemeAndPrivacy(darkModeEnabled, showLastSeen, showReadReceipts, normalizedPhone)
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Could not save settings"
                }
        }
    }

    fun updatePresence(online: Boolean, normalizedPhone: String?) {
        viewModelScope.launch {
            repository.updatePresence(online, normalizedPhone)
        }
    }

    fun lookupFriendByPhone(rawPhone: String) {
        viewModelScope.launch {
            _isLookingUp.value = true
            _lookupState.value = repository.lookupByPhone(rawPhone)
            _isLookingUp.value = false
        }
    }

    fun addFriendAndOpenChat(
        entry: PhoneDirectoryEntry,
        customAlias: String?,
        myProfile: UserProfile,
        onOpenChat: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val addRes = repository.addFriendContact(entry, customAlias)
            addRes.onSuccess { friend ->
                val chatRes = repository.getOrCreateDirectChat(myProfile, friend)
                _isBusy.value = false
                chatRes.onSuccess { room ->
                    _lookupState.value = null
                    onOpenChat(room.id)
                }.onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Failed to open chat"
                }
            }.onFailure { err ->
                _isBusy.value = false
                _bannerMessage.value = err.localizedMessage ?: "Failed to add contact"
            }
        }
    }

    fun openChatWithFriend(myProfile: UserProfile, friend: FriendContact, onOpenChat: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.getOrCreateDirectChat(myProfile, friend)
            _isBusy.value = false
            res.onSuccess { room -> onOpenChat(room.id) }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Unable to start chat" }
        }
    }

    fun createGroup(
        myProfile: UserProfile,
        groupName: String,
        selectedFriends: List<FriendContact>,
        onOpenChat: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createGroupChat(myProfile, groupName, selectedFriends)
            _isBusy.value = false
            res.onSuccess { room -> onOpenChat(room.id) }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Unable to create group" }
        }
    }

    fun toggleBlockFriend(friend: FriendContact) {
        viewModelScope.launch {
            repository.toggleBlockContact(friend.friendUid, !friend.blocked)
                .onSuccess {
                    _bannerMessage.value = if (!friend.blocked) "${friend.friendName} blocked" else "${friend.friendName} unblocked"
                }
                .onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Action failed"
                }
        }
    }

    fun sendMessage(
        chatRoom: ChatRoom,
        senderName: String,
        messageType: MessageType,
        text: String,
        mediaBase64: String? = null,
        mediaName: String? = null,
        mediaDurationSec: Long? = null,
        replyTo: ChatMessage? = null
    ) {
        viewModelScope.launch {
            repository.sendMessage(
                chatRoom = chatRoom,
                senderName = senderName,
                messageType = messageType,
                text = text,
                mediaBase64 = mediaBase64,
                mediaName = mediaName,
                mediaDurationSec = mediaDurationSec,
                replyTo = replyTo
            ).onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to send message"
            }
        }
    }

    fun setTyping(chatId: String, typing: Boolean) {
        viewModelScope.launch {
            repository.setTypingStatus(chatId, typing)
        }
    }

    fun markChatRead(chatId: String, messages: List<ChatMessage>) {
        viewModelScope.launch {
            repository.markMessagesAsRead(chatId, messages)
        }
    }

    fun toggleReaction(chatId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            repository.toggleMessageReaction(chatId, message, emoji)
        }
    }

    fun toggleStar(chatId: String, message: ChatMessage) {
        viewModelScope.launch {
            repository.toggleStarMessage(chatId, message)
        }
    }

    fun deleteForEveryone(chatId: String, message: ChatMessage) {
        viewModelScope.launch {
            repository.deleteMessageForEveryone(chatId, message)
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Delete failed" }
        }
    }

    fun updateChatSettings(
        chatRoom: ChatRoom,
        pinToggle: Boolean = false,
        muteToggle: Boolean = false,
        archiveToggle: Boolean = false,
        disappearingHours: Long? = null,
        wallpaperTheme: String? = null
    ) {
        viewModelScope.launch {
            repository.updateChatSettings(
                chatRoom = chatRoom,
                pinToggle = pinToggle,
                muteToggle = muteToggle,
                archiveToggle = archiveToggle,
                disappearingHours = disappearingHours,
                wallpaperTheme = wallpaperTheme
            ).onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to update chat"
            }
        }
    }

    fun postStatus(
        myProfile: UserProfile,
        contacts: List<FriendContact>,
        statusType: StatusMediaType,
        caption: String,
        fontStyle: String,
        textColorHex: String,
        stickers: List<String>,
        musicTrackId: String,
        musicTitle: String,
        mediaBase64: String?,
        audioBase64: String?,
        mediaDurationSec: Long,
        chunksBase64: List<String>,
        chunkKind: String,
        backgroundHex: String,
        taggedFriends: List<FriendContact>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.postStatus(
                myProfile = myProfile,
                contacts = contacts,
                statusType = statusType,
                caption = caption,
                fontStyle = fontStyle,
                textColorHex = textColorHex,
                stickers = stickers,
                musicTrackId = musicTrackId,
                musicTitle = musicTitle,
                mediaBase64 = mediaBase64,
                audioBase64 = audioBase64,
                mediaDurationSec = mediaDurationSec,
                chunksBase64 = chunksBase64,
                chunkKind = chunkKind,
                backgroundHex = backgroundHex,
                taggedFriends = taggedFriends
            )
                .onSuccess { _bannerMessage.value = "Story shared!" }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed to post status" }
            _isBusy.value = false
        }
    }

    suspend fun loadStatusChunks(statusId: String): List<String> {
        return repository.loadStatusChunks(statusId).getOrDefault(emptyList())
    }

    fun deleteOwnStatus(statusId: String) {
        viewModelScope.launch {
            repository.deleteOwnStatus(statusId)
                .onSuccess { _bannerMessage.value = "Story deleted" }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed to delete story" }
        }
    }

    fun replyToStatus(myProfile: UserProfile, status: UserStatus, replyText: String) {
        viewModelScope.launch {
            repository.replyToStatus(myProfile, status, replyText)
                .onSuccess { _bannerMessage.value = "Reply sent to ${status.ownerName}" }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed to send reply" }
        }
    }

    fun markStatusViewed(status: UserStatus) {
        viewModelScope.launch {
            repository.markStatusViewed(status)
        }
    }

    fun startCall(
        myProfile: UserProfile,
        calleeUid: String,
        calleeName: String,
        calleePhone: String,
        callType: CallType
    ) {
        viewModelScope.launch {
            repository.startCall(myProfile, calleeUid, calleeName, calleePhone, callType)
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Call failed" }
        }
    }

    fun updateCallStatus(callId: String, status: CallStatus, durationSec: Long = 0L) {
        viewModelScope.launch {
            repository.updateCallStatus(callId, status, durationSec)
        }
    }

    fun sendCallMediaPacket(
        callId: String,
        memberUids: List<String>,
        seq: Long,
        kind: String,
        payloadBase64: String
    ) {
        viewModelScope.launch {
            repository.sendCallPacket(callId, memberUids, seq, kind, payloadBase64)
        }
    }

    fun adminSetUserBan(user: UserProfile, banned: Boolean, reason: String) {
        viewModelScope.launch {
            repository.adminSetUserBan(user.userId, user.normalizedPhone, banned, reason)
                .onSuccess {
                    _bannerMessage.value = if (banned) "${user.displayName} banned" else "${user.displayName} unbanned"
                }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Action failed" }
        }
    }

    fun adminBanOrUnbanAll(targets: List<UserProfile>, banAll: Boolean, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.adminBanOrUnbanAll(targets, banAll, reason)
                .onSuccess { count ->
                    _bannerMessage.value = if (banAll) "$count users banned" else "$count users unbanned"
                }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Bulk action failed" }
            _isBusy.value = false
        }
    }

    fun adminSetAllOffline(targets: List<UserProfile>) {
        viewModelScope.launch {
            repository.adminSetAllOffline(targets)
                .onSuccess { count -> _bannerMessage.value = "$count users set offline" }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed" }
        }
    }

    fun adminToggleUserPresence(user: UserProfile) {
        viewModelScope.launch {
            repository.adminToggleUserPresence(user.userId, user.normalizedPhone, !user.onlineStatus)
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed" }
        }
    }

    fun adminResetUserPin(user: UserProfile) {
        viewModelScope.launch {
            repository.adminResetUserPin(user.userId)
                .onSuccess { _bannerMessage.value = "PIN reset for ${user.displayName}" }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed" }
        }
    }

    fun adminRenameUser(user: UserProfile, newName: String) {
        viewModelScope.launch {
            repository.adminRenameUser(user.userId, user.normalizedPhone, newName)
                .onSuccess { _bannerMessage.value = "Renamed to $newName" }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed" }
        }
    }

    fun adminDeleteUser(user: UserProfile) {
        viewModelScope.launch {
            repository.adminDeleteUser(user.userId, user.normalizedPhone)
                .onSuccess { _bannerMessage.value = "Deleted ${user.displayName}" }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Delete failed" }
        }
    }

    fun adminDeleteStatus(statusId: String) {
        viewModelScope.launch {
            repository.adminDeleteStatus(statusId)
                .onSuccess { _bannerMessage.value = "Status deleted" }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed" }
        }
    }

    fun adminForceEndCall(callId: String) {
        viewModelScope.launch {
            repository.adminForceEndCall(callId)
                .onSuccess { _bannerMessage.value = "Call ended" }
        }
    }

    fun adminDeleteCall(callId: String) {
        viewModelScope.launch {
            repository.adminDeleteCall(callId)
                .onSuccess { _bannerMessage.value = "Call record deleted" }
        }
    }

    fun adminDeleteChatRoom(chatId: String) {
        viewModelScope.launch {
            repository.adminDeleteChatRoom(chatId)
                .onSuccess { _bannerMessage.value = "Chat room deleted" }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Failed" }
        }
    }

    fun adminDeleteChatMessage(chatId: String, messageId: String) {
        viewModelScope.launch {
            repository.adminDeleteChatMessage(chatId, messageId)
                .onSuccess { _bannerMessage.value = "Message deleted" }
                .onFailure { err -> _bannerMessage.value = err.localizedMessage ?: "Delete failed" }
        }
    }

    fun adminSaveGlobalConfig(
        broadcastBanner: String,
        maintenanceMode: Boolean,
        maintenanceMessage: String,
        allowNewRegistrations: Boolean
    ) {
        viewModelScope.launch {
            repository.adminSaveGlobalConfig(
                broadcastBanner = broadcastBanner,
                maintenanceMode = maintenanceMode,
                maintenanceMessage = maintenanceMessage,
                allowNewRegistrations = allowNewRegistrations
            ).onSuccess {
                _bannerMessage.value = "Global settings published"
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to save config"
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
