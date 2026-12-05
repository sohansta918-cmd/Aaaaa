package com.example.data

import android.content.Context
import com.example.R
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
import com.example.model.StatusMediaChunk
import com.example.model.StatusMediaType
import com.example.model.UserProfile
import com.example.model.UserStatus
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> Flow<T>.logAndRethrow(uid: String, operationType: OperationType, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, operationType, path)
            }
            throw error
        }

    fun observeMyProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, OperationType.GET, path)
        )
    }

    fun observeAppConfig(uid: String): Flow<AppConfig> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "app_config/global"
        emitAll(
            db.collection("app_config").document("global")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(AppConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: AppConfig()
                    } else {
                        AppConfig()
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(AppConfig())
                }
        )
    }

    fun observeContacts(uid: String): Flow<List<FriendContact>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "users/$uid/contacts"
        emitAll(
            db.collection("users").document(uid).collection("contacts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(FriendContact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.friendName.lowercase() }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observeChats(uid: String): Flow<List<ChatRoom>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<ChatRoom> { uid in it.pinnedBy }
                                .thenByDescending { (it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0)).seconds }
                        )
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observeMessages(uid: String, chatId: String): Flow<List<ChatMessage>> = flow {
        require(uid.isNotBlank() && chatId.isNotBlank()) { "UID and chatId must not be blank" }
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { (it.createdAt ?: Timestamp(0, 0)).toDate().time }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observeStatuses(uid: String): Flow<List<UserStatus>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "statuses"
        emitAll(
            db.collection("statuses")
                .whereArrayContains("visibleToUids", uid)
                .snapshots()
                .map { snapshot ->
                    val cutoffMs = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
                    snapshot.toObjects(UserStatus::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= cutoffMs }
                        .sortedByDescending { (it.createdAt ?: Timestamp(0, 0)).seconds }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observeCalls(uid: String): Flow<List<CallRecord>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { (it.createdAt ?: Timestamp(0, 0)).seconds }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observePhoneDirectoryEntry(uid: String, normalizedPhone: String): Flow<PhoneDirectoryEntry?> = flow {
        if (uid.isBlank() || normalizedPhone.isBlank()) {
            emit(null)
            return@flow
        }
        emitAll(
            db.collection("phone_directory").document(normalizedPhone)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(PhoneDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(null)
                }
        )
    }

    fun observePhoneDirectoryBatch(uid: String, normalizedPhones: List<String>): Flow<Map<String, PhoneDirectoryEntry>> = callbackFlow {
        val cleanKeys = normalizedPhones.map { it.trim() }.filter { it.matches(Regex("^[0-9]{6,18}$")) }.distinct().take(30)
        if (uid.isBlank() || cleanKeys.isEmpty()) {
            trySend(emptyMap())
            awaitClose {}
            return@callbackFlow
        }
        val currentMap = mutableMapOf<String, PhoneDirectoryEntry>()
        val registrations = mutableListOf<ListenerRegistration>()
        cleanKeys.forEach { phoneKey ->
            val reg = db.collection("phone_directory").document(phoneKey)
                .addSnapshotListener { snap, error ->
                    if (error != null || snap == null) return@addSnapshotListener
                    synchronized(currentMap) {
                        if (snap.exists()) {
                            snap.toObject(PhoneDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.let {
                                currentMap[phoneKey] = it
                            }
                        } else {
                            currentMap.remove(phoneKey)
                        }
                        trySend(currentMap.toMap())
                    }
                }
            registrations.add(reg)
        }
        awaitClose {
            registrations.forEach { it.remove() }
        }
    }

    suspend fun saveOrUpdateProfile(
        displayName: String,
        rawPhone: String,
        about: String,
        appPinHash: String,
        recoveryHint: String,
        showLastSeen: Boolean = true,
        showReadReceipts: Boolean = true,
        darkModeEnabled: Boolean = false
    ): Result<UserProfile> {
        val cleanName = displayName.trim().take(50)
        val normalized = PhoneUtils.normalizePhone(rawPhone)
        val formattedPhone = PhoneUtils.formatDisplayPhone(rawPhone).take(20)
        val cleanAbout = about.trim().take(160)
        val cleanHint = recoveryHint.trim().take(100)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Name is required."))
        if (normalized.length !in 6..18) {
            return Result.failure(IllegalArgumentException("Enter a valid phone number (6-18 digits)."))
        }

        val uid = auth.currentUser?.uid
        val userPath = "users/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            val userRef = db.collection("users").document(activeUid)
            val existingSnap = userRef.get().await()
            val existingProfile = existingSnap.toObject(UserProfile::class.java)

            if (existingProfile != null && existingProfile.normalizedPhone.isNotBlank() &&
                existingProfile.normalizedPhone != normalized
            ) {
                val oldDirRef = db.collection("phone_directory").document(existingProfile.normalizedPhone)
                val oldDirSnap = oldDirRef.get().await()
                if (oldDirSnap.exists() && oldDirSnap.getString("ownerUid") == activeUid) {
                    oldDirRef.delete().await()
                }
            }

            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "userId" to activeUid,
                    "displayName" to cleanName,
                    "phoneNumber" to formattedPhone,
                    "normalizedPhone" to normalized,
                    "about" to cleanAbout,
                    "appPinHash" to appPinHash,
                    "recoveryHint" to cleanHint,
                    "onlineStatus" to true,
                    "showLastSeen" to showLastSeen,
                    "showReadReceipts" to showReadReceipts,
                    "darkModeEnabled" to darkModeEnabled,
                    "banned" to false,
                    "banReason" to "",
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "displayName" to cleanName,
                    "phoneNumber" to formattedPhone,
                    "normalizedPhone" to normalized,
                    "about" to cleanAbout,
                    "appPinHash" to appPinHash,
                    "recoveryHint" to cleanHint,
                    "onlineStatus" to true,
                    "showLastSeen" to showLastSeen,
                    "showReadReceipts" to showReadReceipts,
                    "darkModeEnabled" to darkModeEnabled,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.update(updates).await()
            }

            val dirRef = db.collection("phone_directory").document(normalized)
            val dirSnap = dirRef.get().await()
            if (!dirSnap.exists()) {
                val dirPayload = mapOf(
                    "ownerUid" to activeUid,
                    "displayName" to cleanName,
                    "phoneNumber" to formattedPhone,
                    "normalizedPhone" to normalized,
                    "about" to cleanAbout,
                    "onlineStatus" to true,
                    "showLastSeen" to showLastSeen,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                dirRef.set(dirPayload).await()
            } else if (dirSnap.getString("ownerUid") == activeUid) {
                dirRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "phoneNumber" to formattedPhone,
                        "about" to cleanAbout,
                        "onlineStatus" to true,
                        "showLastSeen" to showLastSeen,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                return Result.failure(IllegalStateException("This phone number is already registered by another account."))
            }

            val saved = userRef.get().await()
                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(
                    id = activeUid,
                    userId = activeUid,
                    displayName = cleanName,
                    phoneNumber = formattedPhone,
                    normalizedPhone = normalized,
                    about = cleanAbout,
                    appPinHash = appPinHash,
                    recoveryHint = cleanHint,
                    onlineStatus = true,
                    showLastSeen = showLastSeen,
                    showReadReceipts = showReadReceipts,
                    darkModeEnabled = darkModeEnabled
                )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    suspend fun updatePresence(online: Boolean, normalizedPhone: String?): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            val profile = if (snap.exists()) {
                snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            if (snap.exists()) {
                userRef.update(
                    mapOf(
                        "onlineStatus" to online,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val effectivePhone = normalizedPhone?.takeIf { it.isNotBlank() }
                ?: profile?.normalizedPhone?.takeIf { it.isNotBlank() }
            if (!effectivePhone.isNullOrBlank()) {
                val dirRef = db.collection("phone_directory").document(effectivePhone)
                val dirSnap = dirRef.get().await()
                if (dirSnap.exists() && dirSnap.getString("ownerUid") == uid) {
                    dirRef.update(
                        mapOf(
                            "onlineStatus" to online,
                            "lastSeenAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else if (!dirSnap.exists() && profile != null && profile.displayName.isNotBlank()) {
                    dirRef.set(
                        mapOf(
                            "ownerUid" to uid,
                            "displayName" to profile.displayName.take(50),
                            "phoneNumber" to profile.phoneNumber.ifBlank { "+$effectivePhone" }.take(20),
                            "normalizedPhone" to effectivePhone,
                            "about" to profile.about.take(160),
                            "onlineStatus" to online,
                            "showLastSeen" to profile.showLastSeen,
                            "lastSeenAt" to FieldValue.serverTimestamp(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateThemeAndPrivacy(
        darkModeEnabled: Boolean,
        showLastSeen: Boolean,
        showReadReceipts: Boolean,
        normalizedPhone: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            db.collection("users").document(activeUid).update(
                mapOf(
                    "darkModeEnabled" to darkModeEnabled,
                    "showLastSeen" to showLastSeen,
                    "showReadReceipts" to showReadReceipts,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (!normalizedPhone.isNullOrBlank()) {
                val dirRef = db.collection("phone_directory").document(normalizedPhone)
                val dirSnap = dirRef.get().await()
                if (dirSnap.exists() && dirSnap.getString("ownerUid") == activeUid) {
                    dirRef.update(
                        mapOf(
                            "showLastSeen" to showLastSeen,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePinLock(appPinHash: String, recoveryHint: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            db.collection("users").document(activeUid).update(
                mapOf(
                    "appPinHash" to appPinHash.take(64),
                    "recoveryHint" to recoveryHint.trim().take(100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun lookupByPhone(rawPhone: String): Result<PhoneDirectoryEntry?> {
        val normalized = PhoneUtils.normalizePhone(rawPhone)
        if (normalized.length !in 6..18) {
            return Result.failure(IllegalArgumentException("Enter a valid phone number (6-18 digits)."))
        }
        val path = "phone_directory/$normalized"
        return try {
            requireUserId()
            val doc = db.collection("phone_directory").document(normalized).get().await()
            val entry = if (doc.exists()) {
                doc.toObject(PhoneDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            Result.success(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun addFriendContact(entry: PhoneDirectoryEntry, customAlias: String? = null): Result<FriendContact> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/contacts/${entry.ownerUid}"
        return try {
            val activeUid = requireUserId()
            if (entry.ownerUid == activeUid) {
                return Result.failure(IllegalArgumentException("You cannot add your own phone number as a friend."))
            }
            val contactName = customAlias?.trim()?.takeIf { it.isNotEmpty() }?.take(50) ?: entry.displayName
            val docRef = db.collection("users").document(activeUid).collection("contacts").document(entry.ownerUid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to activeUid,
                        "friendUid" to entry.ownerUid,
                        "friendName" to contactName,
                        "friendPhone" to entry.phoneNumber,
                        "normalizedPhone" to entry.normalizedPhone,
                        "friendAbout" to entry.about,
                        "blocked" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "friendName" to contactName,
                        "friendPhone" to entry.phoneNumber,
                        "normalizedPhone" to entry.normalizedPhone,
                        "friendAbout" to entry.about,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val saved = docRef.get().await()
                .toObject(FriendContact::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: FriendContact(
                    id = entry.ownerUid,
                    userId = activeUid,
                    friendUid = entry.ownerUid,
                    friendName = contactName,
                    friendPhone = entry.phoneNumber,
                    normalizedPhone = entry.normalizedPhone,
                    friendAbout = entry.about
                )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleBlockContact(friendUid: String, blocked: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/contacts/$friendUid"
        return try {
            val activeUid = requireUserId()
            db.collection("users").document(activeUid).collection("contacts").document(friendUid)
                .update(
                    mapOf(
                        "blocked" to blocked,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun getOrCreateDirectChat(myProfile: UserProfile, friend: FriendContact): Result<ChatRoom> {
        val activeUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val chatId = PhoneUtils.deterministicChatId(activeUid, friend.friendUid)
        val path = "chats/$chatId"
        return try {
            requireUserId()
            val chatRef = db.collection("chats").document(chatId)
            val snap = chatRef.get().await()
            if (snap.exists()) {
                val room = snap.toObject(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (room != null) return Result.success(room)
            }
            val members = listOf(activeUid, friend.friendUid).sorted()
            val payload = mapOf(
                "memberUids" to members,
                "groupChat" to false,
                "title" to "",
                "memberNames" to mapOf(
                    activeUid to myProfile.displayName,
                    friend.friendUid to friend.friendName
                ),
                "memberPhones" to mapOf(
                    activeUid to myProfile.phoneNumber,
                    friend.friendUid to friend.friendPhone
                ),
                "lastMessageText" to "Tap to start chatting",
                "lastMessageType" to "TEXT",
                "lastMessageSenderId" to "",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "typingUid" to "",
                "pinnedBy" to emptyList<String>(),
                "mutedBy" to emptyList<String>(),
                "archivedBy" to emptyList<String>(),
                "disappearingHours" to 0L,
                "wallpaperTheme" to "DEFAULT",
                "createdBy" to activeUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            chatRef.set(payload).await()
            val created = chatRef.get().await()
                .toObject(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: ChatRoom(id = chatId, memberUids = members, createdBy = activeUid)
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(
        myProfile: UserProfile,
        groupName: String,
        friends: List<FriendContact>
    ): Result<ChatRoom> {
        val cleanTitle = groupName.trim().take(80)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Group name is required."))
        if (friends.isEmpty()) return Result.failure(IllegalArgumentException("Select at least 1 friend."))
        val chatId = "grp_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "chats/$chatId"
        return try {
            val activeUid = requireUserId()
            val memberUids = (listOf(activeUid) + friends.map { it.friendUid }).distinct().take(50)
            val memberNames = buildMap {
                put(activeUid, myProfile.displayName)
                friends.forEach { put(it.friendUid, it.friendName) }
            }
            val memberPhones = buildMap {
                put(activeUid, myProfile.phoneNumber)
                friends.forEach { put(it.friendUid, it.friendPhone) }
            }
            val payload = mapOf(
                "memberUids" to memberUids,
                "groupChat" to true,
                "title" to cleanTitle,
                "memberNames" to memberNames,
                "memberPhones" to memberPhones,
                "lastMessageText" to "${myProfile.displayName} created group \"$cleanTitle\"",
                "lastMessageType" to "TEXT",
                "lastMessageSenderId" to activeUid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "typingUid" to "",
                "pinnedBy" to emptyList<String>(),
                "mutedBy" to emptyList<String>(),
                "archivedBy" to emptyList<String>(),
                "disappearingHours" to 0L,
                "wallpaperTheme" to "DEFAULT",
                "createdBy" to activeUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("chats").document(chatId).set(payload).await()
            val created = db.collection("chats").document(chatId).get().await()
                .toObject(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: ChatRoom(id = chatId, memberUids = memberUids, groupChat = true, title = cleanTitle, createdBy = activeUid)
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chatRoom: ChatRoom,
        senderName: String,
        messageType: MessageType,
        text: String,
        mediaBase64: String? = null,
        mediaName: String? = null,
        mediaDurationSec: Long? = null,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        val messageId = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "chats/${chatRoom.id}/messages/$messageId"
        val cleanText = text.trim().take(2000)
        if (messageType == MessageType.TEXT && cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty."))
        }
        return try {
            val activeUid = requireUserId()
            val msgRef = db.collection("chats").document(chatRoom.id).collection("messages").document(messageId)
            val payload = buildMap<String, Any> {
                put("chatId", chatRoom.id)
                put("senderId", activeUid)
                put("senderName", senderName.take(50).ifBlank { "User" })
                put("memberUids", chatRoom.memberUids)
                put("messageType", messageType.name)
                put("text", cleanText)
                if (!mediaBase64.isNullOrBlank()) put("mediaBase64", mediaBase64.take(700000))
                if (!mediaName.isNullOrBlank()) put("mediaName", mediaName.take(150))
                if (mediaDurationSec != null && mediaDurationSec >= 0) put("mediaDurationSec", mediaDurationSec.coerceAtMost(3600L))
                if (replyTo != null) {
                    put("replyToMessageId", replyTo.id)
                    put("replyToSenderName", replyTo.senderName.take(50))
                    put("replyToPreview", replyPreviewFor(replyTo))
                }
                put("reactions", emptyMap<String, String>())
                put("readBy", listOf(activeUid))
                put("starredBy", emptyList<String>())
                put("deletedForAll", false)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            msgRef.set(payload).await()

            val summary = when (messageType) {
                MessageType.TEXT -> cleanText.take(500)
                MessageType.IMAGE -> "📷 Photo" + if (cleanText.isNotBlank()) ": ${cleanText.take(120)}" else ""
                MessageType.VIDEO -> "🎥 Video" + if (!mediaName.isNullOrBlank()) " (${mediaName.take(40)})" else ""
                MessageType.VOICE -> "🎤 Voice message (${mediaDurationSec ?: 0}s)"
                MessageType.DOCUMENT -> "📄 ${mediaName?.take(60) ?: "Document"}"
            }
            db.collection("chats").document(chatRoom.id).update(
                mapOf(
                    "lastMessageText" to summary,
                    "lastMessageType" to messageType.name,
                    "lastMessageSenderId" to activeUid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "typingUid" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun replyPreviewFor(msg: ChatMessage): String =
        when {
            msg.deletedForAll -> "Deleted message"
            msg.resolvedType() == MessageType.IMAGE -> "📷 Photo"
            msg.resolvedType() == MessageType.VIDEO -> "🎥 Video"
            msg.resolvedType() == MessageType.VOICE -> "🎤 Voice message"
            msg.resolvedType() == MessageType.DOCUMENT -> "📄 ${msg.mediaName ?: "Document"}"
            else -> msg.text.take(160)
        }

    suspend fun setTypingStatus(chatId: String, isTyping: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            db.collection("chats").document(chatId).update(
                mapOf(
                    "typingUid" to if (isTyping) uid else "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    suspend fun markMessagesAsRead(chatId: String, messages: List<ChatMessage>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            val unread = messages.filter { it.senderId != uid && uid !in it.readBy }
            unread.forEach { msg ->
                val updated = (msg.readBy + uid).distinct().take(50)
                db.collection("chats").document(chatId).collection("messages").document(msg.id)
                    .update(
                        mapOf(
                            "readBy" to updated,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages")
            Result.failure(e)
        }
    }

    suspend fun toggleMessageReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "chats/$chatId/messages/${message.id}"
        return try {
            val activeUid = requireUserId()
            val updated = message.reactions.toMutableMap()
            if (updated[activeUid] == emoji) updated.remove(activeUid) else updated[activeUid] = emoji
            db.collection("chats").document(chatId).collection("messages").document(message.id)
                .update(
                    mapOf(
                        "reactions" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleStarMessage(chatId: String, message: ChatMessage): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "chats/$chatId/messages/${message.id}"
        return try {
            val activeUid = requireUserId()
            val updated = if (activeUid in message.starredBy) {
                message.starredBy - activeUid
            } else {
                (message.starredBy + activeUid).distinct().take(50)
            }
            db.collection("chats").document(chatId).collection("messages").document(message.id)
                .update(
                    mapOf(
                        "starredBy" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForEveryone(chatId: String, message: ChatMessage): Result<Unit> {
        val path = "chats/$chatId/messages/${message.id}"
        return try {
            val activeUid = requireUserId()
            check(message.senderId == activeUid) { "Only sender can delete for everyone." }
            db.collection("chats").document(chatId).collection("messages").document(message.id)
                .update(
                    mapOf(
                        "deletedForAll" to true,
                        "text" to "This message was deleted",
                        "mediaBase64" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateChatSettings(
        chatRoom: ChatRoom,
        pinToggle: Boolean = false,
        muteToggle: Boolean = false,
        archiveToggle: Boolean = false,
        disappearingHours: Long? = null,
        wallpaperTheme: String? = null
    ): Result<Unit> {
        val path = "chats/${chatRoom.id}"
        return try {
            val activeUid = requireUserId()
            val newPinned = if (pinToggle) {
                if (activeUid in chatRoom.pinnedBy) chatRoom.pinnedBy - activeUid else (chatRoom.pinnedBy + activeUid).distinct()
            } else chatRoom.pinnedBy
            val newMuted = if (muteToggle) {
                if (activeUid in chatRoom.mutedBy) chatRoom.mutedBy - activeUid else (chatRoom.mutedBy + activeUid).distinct()
            } else chatRoom.mutedBy
            val newArchived = if (archiveToggle) {
                if (activeUid in chatRoom.archivedBy) chatRoom.archivedBy - activeUid else (chatRoom.archivedBy + activeUid).distinct()
            } else chatRoom.archivedBy
            db.collection("chats").document(chatRoom.id).update(
                mapOf(
                    "pinnedBy" to newPinned.take(50),
                    "mutedBy" to newMuted.take(50),
                    "archivedBy" to newArchived.take(50),
                    "disappearingHours" to (disappearingHours ?: chatRoom.disappearingHours),
                    "wallpaperTheme" to (wallpaperTheme ?: chatRoom.wallpaperTheme),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun postStatus(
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
    ): Result<Unit> {
        val statusId = "st_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "statuses/$statusId"
        return try {
            val activeUid = requireUserId()
            val taggedClean = taggedFriends.filter { it.friendUid.isNotBlank() && it.friendUid != activeUid }.distinctBy { it.friendUid }.take(50)
            val taggedUids = taggedClean.map { it.friendUid }
            val taggedNames = taggedClean.associate { it.friendUid to it.friendName.take(50) }
            val visible = (listOf(activeUid) + contacts.filter { !it.blocked }.map { it.friendUid } + taggedUids)
                .distinct()
                .take(100)
            val limitedChunks = chunksBase64.take(10)
            val payload = buildMap<String, Any> {
                put("ownerUid", activeUid)
                put("ownerName", myProfile.displayName.take(50))
                put("ownerPhone", myProfile.phoneNumber.take(20))
                put("visibleToUids", visible)
                put("statusType", statusType.name)
                put("caption", caption.trim().take(500))
                put("fontStyle", fontStyle.ifBlank { "CLASSIC" })
                put("textColorHex", textColorHex.ifBlank { "#FFFFFF" }.take(16))
                put("stickers", stickers.take(16))
                put("musicTrackId", musicTrackId.take(64))
                put("musicTitle", musicTitle.take(120))
                if (!mediaBase64.isNullOrBlank()) put("mediaBase64", mediaBase64.take(600000))
                if (!audioBase64.isNullOrBlank()) put("audioBase64", audioBase64.take(600000))
                put("mediaDurationSec", mediaDurationSec.coerceIn(0L, 600L))
                put("hasChunks", limitedChunks.isNotEmpty())
                put("chunkCount", limitedChunks.size)
                put("backgroundHex", backgroundHex.take(16))
                put("taggedUids", taggedUids)
                put("taggedNames", taggedNames)
                put("viewerUids", listOf(activeUid))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val statusRef = db.collection("statuses").document(statusId)
            statusRef.set(payload).await()
            if (limitedChunks.isNotEmpty()) {
                val safeKind = if (chunkKind == "AUDIO") "AUDIO" else "VIDEO"
                limitedChunks.forEachIndexed { index, b64 ->
                    val chunkPayload = mapOf(
                        "statusId" to statusId,
                        "ownerUid" to activeUid,
                        "visibleToUids" to visible,
                        "kind" to safeKind,
                        "chunkIndex" to index,
                        "dataBase64" to b64.take(650000),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    statusRef.collection("chunks").document("chunk_$index").set(chunkPayload).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun loadStatusChunks(statusId: String): Result<List<String>> {
        val path = "statuses/$statusId/chunks"
        return try {
            val activeUid = requireUserId()
            val snap = db.collection("statuses").document(statusId).collection("chunks")
                .whereArrayContains("visibleToUids", activeUid)
                .get()
                .await()
            val chunks = snap.toObjects(StatusMediaChunk::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedBy { it.chunkIndex }
                .map { it.dataBase64 }
                .filter { it.isNotBlank() }
            Result.success(chunks)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOwnStatus(statusId: String): Result<Unit> {
        val path = "statuses/$statusId"
        return try {
            val activeUid = requireUserId()
            val statusRef = db.collection("statuses").document(statusId)
            runCatching {
                val chunks = statusRef.collection("chunks")
                    .whereArrayContains("visibleToUids", activeUid)
                    .get()
                    .await()
                chunks.documents.forEach { it.reference.delete().await() }
            }
            statusRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun replyToStatus(
        myProfile: UserProfile,
        status: UserStatus,
        replyText: String
    ): Result<Unit> {
        val clean = replyText.trim()
        if (clean.isEmpty()) return Result.success(Unit)
        if (status.ownerUid.isBlank() || status.ownerUid == myProfile.userId) return Result.success(Unit)
        return try {
            val friend = FriendContact(
                userId = myProfile.userId,
                friendUid = status.ownerUid,
                friendName = status.ownerName.ifBlank { "Friend" },
                friendPhone = status.ownerPhone,
                normalizedPhone = PhoneUtils.normalizePhone(status.ownerPhone)
            )
            val room = getOrCreateDirectChat(myProfile, friend).getOrThrow()
            val preview = status.caption.ifBlank {
                when (status.resolvedType()) {
                    StatusMediaType.VIDEO -> "Video status"
                    StatusMediaType.PHOTO -> "Photo status"
                    StatusMediaType.AUDIO -> status.musicTitle.ifBlank { "Audio status" }
                    StatusMediaType.TEXT -> "Text status"
                }
            }.take(80)
            sendMessage(
                chatRoom = room,
                senderName = myProfile.displayName,
                messageType = MessageType.TEXT,
                text = "Replied to story ($preview): $clean"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "chats")
            Result.failure(e)
        }
    }

    suspend fun markStatusViewed(status: UserStatus): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (uid in status.viewerUids) return Result.success(Unit)
        return try {
            db.collection("statuses").document(status.id).update(
                mapOf(
                    "viewerUids" to (status.viewerUids + uid).distinct().take(100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "statuses/${status.id}")
            Result.failure(e)
        }
    }

    suspend fun startCall(
        myProfile: UserProfile,
        calleeUid: String,
        calleeName: String,
        calleePhone: String,
        callType: CallType
    ): Result<CallRecord> {
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "calls/$callId"
        return try {
            val activeUid = requireUserId()
            val members = listOf(activeUid, calleeUid)
            val payload = mapOf(
                "callerUid" to activeUid,
                "callerName" to myProfile.displayName.take(50),
                "callerPhone" to myProfile.phoneNumber.take(20),
                "calleeUid" to calleeUid,
                "calleeName" to calleeName.take(50),
                "calleePhone" to calleePhone.take(20),
                "memberUids" to members,
                "callType" to callType.name,
                "callStatus" to CallStatus.RINGING.name,
                "durationSec" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("calls").document(callId).set(payload).await()
            val created = db.collection("calls").document(callId).get().await()
                .toObject(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: CallRecord(
                    id = callId,
                    callerUid = activeUid,
                    callerName = myProfile.displayName,
                    callerPhone = myProfile.phoneNumber,
                    calleeUid = calleeUid,
                    calleeName = calleeName,
                    calleePhone = calleePhone,
                    memberUids = members,
                    callType = callType.name,
                    callStatus = CallStatus.RINGING.name
                )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallStatus(callId: String, status: CallStatus, durationSec: Long = 0L): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "callStatus" to status.name,
                    "durationSec" to durationSec.coerceIn(0L, 86400L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchRecentUnreadSummaries(uid: String, sinceEpochMs: Long): List<Pair<ChatRoom, ChatMessage>> {
        if (uid.isBlank()) return emptyList()
        return try {
            val chatQuery = db.collection("chats").whereArrayContains("memberUids", uid)
            val chatSnap = runCatching { chatQuery.get(Source.SERVER).await() }.getOrElse { chatQuery.get().await() }
            val rooms = chatSnap.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val results = mutableListOf<Pair<ChatRoom, ChatMessage>>()
            for (room in rooms) {
                if (uid in room.mutedBy) continue
                val lastAtMs = (room.lastMessageAt ?: room.updatedAt)?.toDate()?.time ?: 0L
                if (lastAtMs <= sinceEpochMs) continue
                val msgQuery = db.collection("chats").document(room.id).collection("messages")
                    .whereArrayContains("memberUids", uid)
                val msgSnap = runCatching { msgQuery.get(Source.SERVER).await() }.getOrElse { msgQuery.get().await() }
                val latestUnread = msgSnap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { msg ->
                        msg.senderId != uid &&
                            uid !in msg.readBy &&
                            ((msg.createdAt?.toDate()?.time ?: 0L) > sinceEpochMs)
                    }
                    .maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
                if (latestUnread != null) {
                    results.add(room to latestUnread)
                }
            }
            results
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "chats")
            emptyList()
        }
    }

    suspend fun fetchIncomingRingingCalls(uid: String): List<CallRecord> {
        if (uid.isBlank()) return emptyList()
        return try {
            val callQuery = db.collection("calls").whereArrayContains("memberUids", uid)
            val snap = runCatching { callQuery.get(Source.SERVER).await() }.getOrElse { callQuery.get().await() }
            snap.toObjects(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.calleeUid == uid && it.resolvedStatus() == CallStatus.RINGING }
                .sortedByDescending { (it.createdAt ?: it.updatedAt)?.toDate()?.time ?: 0L }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "calls")
            emptyList()
        }
    }

    // --- Live Call Media Packet Streaming ---

    fun observeCallPackets(uid: String, callId: String): Flow<List<CallPacket>> = flow {
        require(uid.isNotBlank() && callId.isNotBlank()) { "UID and callId must not be blank" }
        val path = "calls/$callId/packets"
        emitAll(
            db.collection("calls").document(callId).collection("packets")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CallPacket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    suspend fun sendCallPacket(
        callId: String,
        memberUids: List<String>,
        seq: Long,
        kind: String,
        payloadBase64: String
    ) {
        val activeUid = auth.currentUser?.uid ?: return
        if (callId.isBlank() || memberUids.size != 2 || payloadBase64.isBlank()) return
        val docId = if (kind == "VIDEO") "vid_${activeUid}" else "aud_${activeUid}_${seq % 28}"
        val payload = mapOf(
            "callId" to callId,
            "senderId" to activeUid,
            "memberUids" to memberUids,
            "seq" to seq,
            "kind" to kind,
            "payloadBase64" to payloadBase64.take(44000),
            "createdAt" to FieldValue.serverTimestamp()
        )
        try {
            db.collection("calls").document(callId).collection("packets").document(docId)
                .set(payload)
                .await()
        } catch (_: Exception) {
        }
    }

    // --- Master Admin Operations (Authorized by Firestore Security Rules) ---

    fun observeAllUsersAdmin(uid: String): Flow<List<UserProfile>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<UserProfile> { it.onlineStatus && !it.banned }
                                .thenBy { it.displayName.lowercase() }
                        )
                }
                .logAndRethrow(uid, OperationType.LIST, "users")
        )
    }

    fun observeAllChatsAdmin(uid: String): Flow<List<ChatRoom>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        emitAll(
            db.collection("chats")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { (it.updatedAt ?: it.createdAt ?: Timestamp(0, 0)).seconds }
                }
                .logAndRethrow(uid, OperationType.LIST, "chats")
        )
    }

    fun observeAllStatusesAdmin(uid: String): Flow<List<UserStatus>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        emitAll(
            db.collection("statuses")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserStatus::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { (it.createdAt ?: Timestamp(0, 0)).seconds }
                }
                .logAndRethrow(uid, OperationType.LIST, "statuses")
        )
    }

    fun observeAllCallsAdmin(uid: String): Flow<List<CallRecord>> = flow {
        require(uid.isNotBlank()) { "UID must not be blank" }
        emitAll(
            db.collection("calls")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { (it.createdAt ?: Timestamp(0, 0)).seconds }
                }
                .logAndRethrow(uid, OperationType.LIST, "calls")
        )
    }

    suspend fun adminSetUserBan(
        targetUid: String,
        normalizedPhone: String,
        banned: Boolean,
        reason: String
    ): Result<Unit> = try {
        requireUserId()
        val cleanReason = if (banned) reason.trim().ifBlank { "Blocked by Admin" }.take(200) else ""
        val updates = buildMap<String, Any> {
            put("banned", banned)
            put("banReason", cleanReason)
            if (banned) put("onlineStatus", false)
            put("updatedAt", FieldValue.serverTimestamp())
        }
        db.collection("users").document(targetUid).update(updates).await()
        if (banned && normalizedPhone.isNotBlank()) {
            runCatching {
                db.collection("phone_directory").document(normalizedPhone).update(
                    mapOf("onlineStatus" to false, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
        Result.failure(e)
    }

    suspend fun adminBanOrUnbanAll(
        targets: List<UserProfile>,
        banAll: Boolean,
        reason: String
    ): Result<Int> = try {
        val activeUid = requireUserId()
        val filtered = targets.filter {
            if (banAll) it.userId != activeUid && !it.banned else it.banned
        }
        val cleanReason = if (banAll) reason.trim().ifBlank { "Global lock by Admin" }.take(200) else ""
        for (chunk in filtered.chunked(400)) {
            val batch = db.batch()
            chunk.forEach { u ->
                val ref = db.collection("users").document(u.userId)
                val map = buildMap<String, Any> {
                    put("banned", banAll)
                    put("banReason", cleanReason)
                    if (banAll) put("onlineStatus", false)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.update(ref, map)
            }
            batch.commit().await()
        }
        Result.success(filtered.size)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users")
        Result.failure(e)
    }

    suspend fun adminSetAllOffline(targets: List<UserProfile>): Result<Int> = try {
        requireUserId()
        val onlineUsers = targets.filter { it.onlineStatus }
        for (chunk in onlineUsers.chunked(400)) {
            val batch = db.batch()
            chunk.forEach { u ->
                batch.update(
                    db.collection("users").document(u.userId),
                    mapOf("onlineStatus" to false, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
        }
        Result.success(onlineUsers.size)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users")
        Result.failure(e)
    }

    suspend fun adminToggleUserPresence(
        targetUid: String,
        normalizedPhone: String,
        online: Boolean
    ): Result<Unit> = try {
        requireUserId()
        db.collection("users").document(targetUid).update(
            mapOf("onlineStatus" to online, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        if (normalizedPhone.isNotBlank()) {
            runCatching {
                db.collection("phone_directory").document(normalizedPhone).update(
                    mapOf("onlineStatus" to online, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
        Result.failure(e)
    }

    suspend fun adminResetUserPin(targetUid: String): Result<Unit> = try {
        requireUserId()
        db.collection("users").document(targetUid).update(
            mapOf(
                "appPinHash" to "",
                "recoveryHint" to "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
        Result.failure(e)
    }

    suspend fun adminRenameUser(
        targetUid: String,
        normalizedPhone: String,
        newName: String
    ): Result<Unit> = try {
        requireUserId()
        val clean = newName.trim().take(50)
        require(clean.isNotEmpty()) { "Name cannot be empty" }
        db.collection("users").document(targetUid).update(
            mapOf("displayName" to clean, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        if (normalizedPhone.isNotBlank()) {
            runCatching {
                db.collection("phone_directory").document(normalizedPhone).update(
                    mapOf("displayName" to clean, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
        Result.failure(e)
    }

    suspend fun adminDeleteUser(targetUid: String, normalizedPhone: String): Result<Unit> = try {
        requireUserId()
        db.collection("users").document(targetUid).delete().await()
        if (normalizedPhone.isNotBlank()) {
            runCatching {
                db.collection("phone_directory").document(normalizedPhone).delete().await()
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "users/$targetUid")
        Result.failure(e)
    }

    suspend fun adminDeleteStatus(statusId: String): Result<Unit> = try {
        requireUserId()
        db.collection("statuses").document(statusId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "statuses/$statusId")
        Result.failure(e)
    }

    suspend fun adminForceEndCall(callId: String): Result<Unit> = try {
        requireUserId()
        db.collection("calls").document(callId).update(
            mapOf("callStatus" to CallStatus.ENDED.name, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
        Result.failure(e)
    }

    suspend fun adminDeleteCall(callId: String): Result<Unit> = try {
        requireUserId()
        db.collection("calls").document(callId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "calls/$callId")
        Result.failure(e)
    }

    fun observeMessagesAdmin(uid: String, chatId: String): Flow<List<ChatMessage>> = flow {
        require(uid.isNotBlank() && chatId.isNotBlank()) { "UID and chatId must not be blank" }
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { (it.createdAt ?: Timestamp(0, 0)).toDate().time }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    suspend fun adminDeleteChatMessage(chatId: String, messageId: String): Result<Unit> = try {
        requireUserId()
        db.collection("chats").document(chatId).collection("messages").document(messageId)
            .delete()
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "chats/$chatId/messages/$messageId")
        Result.failure(e)
    }

    suspend fun adminDeleteChatRoom(chatId: String): Result<Unit> = try {
        requireUserId()
        val msgs = db.collection("chats").document(chatId).collection("messages").get().await()
        for (chunk in msgs.documents.chunked(400)) {
            val batch = db.batch()
            chunk.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
        db.collection("chats").document(chatId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "chats/$chatId")
        Result.failure(e)
    }

    suspend fun adminSaveGlobalConfig(
        broadcastBanner: String,
        maintenanceMode: Boolean,
        maintenanceMessage: String,
        allowNewRegistrations: Boolean
    ): Result<Unit> = try {
        val activeUid = requireUserId()
        val adminEmail = auth.currentUser?.email ?: activeUid
        db.collection("app_config").document("global").set(
            mapOf(
                "broadcastBanner" to broadcastBanner.trim().take(400),
                "maintenanceMode" to maintenanceMode,
                "maintenanceMessage" to maintenanceMessage.trim()
                    .ifBlank { "We are currently upgrading our servers. Please check back shortly." }
                    .take(400),
                "allowNewRegistrations" to allowNewRegistrations,
                "updatedBy" to adminEmail.take(128),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "app_config/global")
        Result.failure(e)
    }
}
