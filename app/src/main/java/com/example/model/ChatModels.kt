package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class MessageType {
    TEXT, IMAGE, VIDEO, VOICE, DOCUMENT;

    companion object {
        fun fromRaw(raw: String?): MessageType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class WallpaperTheme(val label: String) {
    DEFAULT("Classic"),
    EMERALD("Emerald"),
    MIDNIGHT("Midnight"),
    SAND("Warm Sand");

    companion object {
        fun fromRaw(raw: String?): WallpaperTheme =
            entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}

enum class CallType {
    AUDIO, VIDEO;

    companion object {
        fun fromRaw(raw: String?): CallType =
            entries.firstOrNull { it.name == raw } ?: AUDIO
    }
}

enum class CallStatus {
    RINGING, ACTIVE, ENDED, MISSED, DECLINED;

    companion object {
        fun fromRaw(raw: String?): CallStatus =
            entries.firstOrNull { it.name == raw } ?: ENDED
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val phoneNumber: String = "",
    val normalizedPhone: String = "",
    val about: String = "Hey there! I am using STA SOHAN CHOWDHURY.",
    val appPinHash: String = "",
    val recoveryHint: String = "",
    val onlineStatus: Boolean = true,
    val showLastSeen: Boolean = true,
    val showReadReceipts: Boolean = true,
    val darkModeEnabled: Boolean = false,
    val banned: Boolean = false,
    val banReason: String = "",
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "global",
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "We are currently upgrading our servers. Please check back shortly.",
    val broadcastBanner: String = "",
    val allowNewRegistrations: Boolean = true,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PhoneDirectoryEntry(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val displayName: String = "",
    val phoneNumber: String = "",
    val normalizedPhone: String = "",
    val about: String = "",
    val onlineStatus: Boolean = false,
    val showLastSeen: Boolean = true,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendContact(
    @DocumentId val id: String = "",
    val userId: String = "",
    val friendUid: String = "",
    val friendName: String = "",
    val friendPhone: String = "",
    val normalizedPhone: String = "",
    val friendAbout: String = "",
    val blocked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatRoom(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val groupChat: Boolean = false,
    val title: String = "",
    val memberNames: Map<String, String> = emptyMap(),
    val memberPhones: Map<String, String> = emptyMap(),
    val lastMessageText: String = "",
    val lastMessageType: String = "TEXT",
    val lastMessageSenderId: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val typingUid: String = "",
    val pinnedBy: List<String> = emptyList(),
    val mutedBy: List<String> = emptyList(),
    val archivedBy: List<String> = emptyList(),
    val disappearingHours: Long = 0L,
    val wallpaperTheme: String = "DEFAULT",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun displayTitleFor(currentUid: String): String {
        if (groupChat && title.isNotBlank()) return title
        val otherUid = memberUids.firstOrNull { it != currentUid }
        return otherUid?.let { memberNames[it] }?.takeIf { it.isNotBlank() } ?: "Friend"
    }

    fun otherMemberUid(currentUid: String): String? =
        if (groupChat) null else memberUids.firstOrNull { it != currentUid }

    fun otherMemberPhone(currentUid: String): String =
        otherMemberUid(currentUid)?.let { memberPhones[it] }.orEmpty()
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = "TEXT",
    val text: String = "",
    val mediaBase64: String? = null,
    val mediaName: String? = null,
    val mediaDurationSec: Long? = null,
    val replyToMessageId: String? = null,
    val replyToSenderName: String? = null,
    val replyToPreview: String? = null,
    val reactions: Map<String, String> = emptyMap(),
    val readBy: List<String> = emptyList(),
    val starredBy: List<String> = emptyList(),
    val deletedForAll: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): MessageType = MessageType.fromRaw(messageType)
}

enum class StatusMediaType {
    TEXT, PHOTO, VIDEO, AUDIO;

    companion object {
        fun fromRaw(raw: String?): StatusMediaType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class StatusFontStyle(val label: String) {
    CLASSIC("Classic"),
    BOLD("Bold"),
    SERIF("Serif"),
    MONO("Typewriter"),
    PLAYFUL("Playful");

    companion object {
        fun fromRaw(raw: String?): StatusFontStyle =
            entries.firstOrNull { it.name == raw } ?: CLASSIC
    }
}

@Keep
@IgnoreExtraProperties
data class UserStatus(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerPhone: String = "",
    val visibleToUids: List<String> = emptyList(),
    val statusType: String = "TEXT",
    val caption: String = "",
    val fontStyle: String = "CLASSIC",
    val textColorHex: String = "#FFFFFF",
    val stickers: List<String> = emptyList(),
    val musicTrackId: String = "",
    val musicTitle: String = "",
    val mediaBase64: String? = null,
    val audioBase64: String? = null,
    val mediaDurationSec: Long = 0L,
    val hasChunks: Boolean = false,
    val chunkCount: Int = 0,
    val backgroundHex: String = "#005C4B",
    val taggedUids: List<String> = emptyList(),
    val taggedNames: Map<String, String> = emptyMap(),
    val viewerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): StatusMediaType = when {
        statusType.isNotBlank() && StatusMediaType.entries.any { it.name == statusType } -> StatusMediaType.fromRaw(statusType)
        !mediaBase64.isNullOrBlank() -> StatusMediaType.PHOTO
        !audioBase64.isNullOrBlank() || musicTrackId.isNotBlank() -> StatusMediaType.AUDIO
        else -> StatusMediaType.TEXT
    }

    fun resolvedFont(): StatusFontStyle = StatusFontStyle.fromRaw(fontStyle)
}

@Keep
@IgnoreExtraProperties
data class StatusMediaChunk(
    @DocumentId val id: String = "",
    val statusId: String = "",
    val ownerUid: String = "",
    val visibleToUids: List<String> = emptyList(),
    val kind: String = "VIDEO",
    val chunkIndex: Int = 0,
    val dataBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallRecord(
    @DocumentId val id: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val callerPhone: String = "",
    val calleeUid: String = "",
    val calleeName: String = "",
    val calleePhone: String = "",
    val memberUids: List<String> = emptyList(),
    val callType: String = "AUDIO",
    val callStatus: String = "RINGING",
    val durationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): CallType = CallType.fromRaw(callType)
    fun resolvedStatus(): CallStatus = CallStatus.fromRaw(callStatus)
}

@Keep
@IgnoreExtraProperties
data class CallPacket(
    @DocumentId val id: String = "",
    val callId: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val seq: Long = 0L,
    val kind: String = "AUDIO",
    val payloadBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSignal(
    @DocumentId val id: String = "",
    val callId: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val signalType: String = "ICE",
    val sdp: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

object PhoneUtils {
    fun normalizePhone(input: String): String {
        val digits = input.filter { it.isDigit() }
        return when {
            digits.length == 14 && digits.startsWith("88001") -> "880" + digits.substring(4)
            digits.length == 11 && digits.startsWith("01") -> "88$digits"
            else -> digits
        }
    }

    fun formatDisplayPhone(input: String): String {
        val trimmed = input.trim()
        val norm = normalizePhone(trimmed)
        return if (norm.startsWith("880") && norm.length == 13) {
            "+$norm"
        } else if (trimmed.startsWith("+")) {
            trimmed
        } else if (norm.isNotEmpty()) {
            "+$norm"
        } else {
            trimmed
        }
    }

    fun hashPin(pin: String): String {
        if (pin.isBlank()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(pin.trim().toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun deterministicChatId(uidA: String, uidB: String): String =
        listOf(uidA, uidB).sorted().joinToString("_")
}

data class PeerPresenceDisplay(
    val isOnline: Boolean = false,
    val label: String = ""
)

object PresenceFormatter {
    private const val STALE_HEARTBEAT_MS = 180_000L

    fun format(
        entry: PhoneDirectoryEntry?,
        fallbackLabel: String = "",
        nowMs: Long = System.currentTimeMillis()
    ): PeerPresenceDisplay {
        if (entry == null) {
            return PeerPresenceDisplay(isOnline = false, label = fallbackLabel)
        }
        if (!entry.showLastSeen) {
            return PeerPresenceDisplay(
                isOnline = false,
                label = fallbackLabel.ifBlank { "last seen hidden" }
            )
        }
        val lastMs = (entry.lastSeenAt ?: entry.updatedAt)?.toDate()?.time ?: 0L
        val isHeartbeatFresh = lastMs <= 0L || (nowMs - lastMs) <= STALE_HEARTBEAT_MS
        if (entry.onlineStatus && isHeartbeatFresh) {
            return PeerPresenceDisplay(isOnline = true, label = "Online")
        }
        if (lastMs <= 0L) {
            return PeerPresenceDisplay(isOnline = false, label = "Offline")
        }
        val diffMs = (nowMs - lastMs).coerceAtLeast(0L)
        val totalMinutes = diffMs / 60_000L
        val totalHours = diffMs / 3_600_000L
        val totalDays = diffMs / 86_400_000L
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
        val text = when {
            diffMs < 60_000L -> "Last seen just now"
            totalMinutes < 60L -> "Last seen ${totalMinutes}m ago"
            totalHours < 24L -> {
                val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
                val thenCal = Calendar.getInstance().apply { timeInMillis = lastMs }
                val sameDay = nowCal.get(Calendar.YEAR) == thenCal.get(Calendar.YEAR) &&
                    nowCal.get(Calendar.DAY_OF_YEAR) == thenCal.get(Calendar.DAY_OF_YEAR)
                if (sameDay) {
                    "Last seen ${totalHours}h ago (${timeFmt.format(Date(lastMs))})"
                } else {
                    "Last seen ${totalHours}h ago (yesterday)"
                }
            }
            totalDays == 1L -> "Last seen yesterday (${timeFmt.format(Date(lastMs))})"
            totalDays < 7L -> "Last seen ${totalDays}d ago"
            else -> {
                val dateFmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                "Last seen ${dateFmt.format(Date(lastMs))}"
            }
        }
        return PeerPresenceDisplay(isOnline = false, label = text)
    }
}
