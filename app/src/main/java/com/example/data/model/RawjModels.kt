package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class UserPresence(
    val userId: String = "",
    val online: Boolean = false,
    val lastSeenMillis: Long = 0L,
    val activeRoomId: String = ""
)

enum class DeliveryStatus(val wireValue: String) {
    SENT("SENT"),
    DELIVERED("DELIVERED"),
    READ("READ");

    companion object {
        fun fromWire(raw: String?): DeliveryStatus =
            entries.firstOrNull { it.wireValue == raw } ?: SENT
    }
}

enum class MediaType(val wireValue: String) {
    NONE("none"),
    IMAGE("image"),
    VIDEO("video"),
    AUDIO("audio"),
    DOCUMENT("document"),
    GIF("gif");

    companion object {
        fun fromWire(raw: String?): MediaType =
            entries.firstOrNull { it.wireValue == raw } ?: NONE
    }
}

enum class RoomVisibility(val wireValue: String) {
    PUBLIC("public"),
    PRIVATE("private");

    companion object {
        fun fromWire(raw: String?): RoomVisibility =
            entries.firstOrNull { it.wireValue == raw } ?: PUBLIC
    }
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val handle: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarColor: String = "#00BFA6",
    val notificationsEnabled: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    val twoFactorEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val action: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UsernameClaim(
    @DocumentId val id: String = "",
    val userId: String = "",
    val handle: String = "",
    val displayName: String = "",
    val avatarColor: String = "#00BFA6",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatRoom(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val ownerHandle: String = "",
    val name: String = "",
    val topic: String = "",
    val visibility: String = RoomVisibility.PUBLIC.wireValue,
    val inviteCode: String = "",
    val accentColor: String = "#00BFA6",
    val memberUids: List<String> = emptyList(),
    val moderatorUids: List<String> = emptyList(),
    val memberCount: Long = 1L,
    val readOnly: Boolean = false,
    val autoDeleteAfterReadSeconds: Long = 0L,
    val lastMessagePreview: String = "",
    val lastSenderHandle: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val roomVisibility: RoomVisibility
        get() = RoomVisibility.fromWire(visibility)

    fun isModerator(userId: String): Boolean = userId == ownerId || userId in moderatorUids

    fun canEditAutoDeleteTimer(userId: String, isAdmin: Boolean): Boolean {
        if (isModerator(userId) || isAdmin) return true
        return visibility == RoomVisibility.PRIVATE.wireValue &&
            memberCount <= 2L &&
            userId in memberUids
    }

    companion object {
        const val MAX_AUTO_DELETE_SECONDS = 2_592_000L
        val AUTO_DELETE_PRESET_SECONDS = listOf(0L, 60L, 300L, 900L, 3600L, 86400L)

        fun formatAutoDeleteDuration(seconds: Long): String = when {
            seconds <= 0L -> "إيقاف"
            seconds < 60L -> "$seconds ثانية"
            seconds == 60L -> "دقيقة واحدة"
            seconds < 3600L -> {
                val mins = seconds / 60L
                if (mins in 3L..10L) "$mins دقائق" else "$mins دقيقة"
            }
            seconds == 3600L -> "ساعة واحدة"
            seconds < 86400L -> {
                val hours = seconds / 3600L
                when (hours) {
                    2L -> "ساعتان"
                    in 3L..10L -> "$hours ساعات"
                    else -> "$hours ساعة"
                }
            }
            seconds == 86400L -> "24 ساعة"
            else -> "${seconds / 86400L} يوم"
        }

        fun formatShortDurationBadge(seconds: Long): String = when {
            seconds <= 0L -> ""
            seconds < 60L -> "${seconds}ث"
            seconds < 3600L -> "${seconds / 60L}د"
            seconds < 86400L -> "${seconds / 3600L}س"
            else -> "${seconds / 86400L}ي"
        }

        fun formatRemainingCountdown(remainingMs: Long): String {
            val totalSec = (remainingMs / 1000L).coerceAtLeast(0L)
            val days = totalSec / 86400L
            val hours = (totalSec % 86400L) / 3600L
            val mins = (totalSec % 3600L) / 60L
            val secs = totalSec % 60L
            return when {
                days > 0L -> "${days}ي ${hours}س"
                hours > 0L -> String.format(java.util.Locale.US, "%d:%02d:%02d", hours, mins, secs)
                else -> String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class LinkPreview(
    val url: String = "",
    val title: String = "",
    val description: String = "",
    val imageUrl: String = "",
    val domain: String = ""
)

@Keep
@IgnoreExtraProperties
data class ReplyQuote(
    val messageId: String = "",
    val senderId: String = "",
    val senderHandle: String = "",
    val senderDisplayName: String = "",
    val text: String = "",
    val mediaType: String = MediaType.NONE.wireValue
) {
    val parsedMediaType: MediaType
        get() = MediaType.fromWire(mediaType)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val roomVisibility: String = RoomVisibility.PUBLIC.wireValue,
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val senderHandle: String = "",
    val senderDisplayName: String = "",
    val senderAvatarColor: String = "#00BFA6",
    val text: String = "",
    val mediaType: String = MediaType.NONE.wireValue,
    val mediaPayload: String = "",
    val mediaWidth: Long = 0L,
    val mediaHeight: Long = 0L,
    val mediaDurationMs: Long = 0L,
    val mediaSizeLabel: String = "",
    val mediaUrl: String = "",
    val localMediaUri: String? = null,
    val fileName: String = "",
    val fileMimeType: String = "",
    val deliveryStatus: String = DeliveryStatus.SENT.wireValue,
    val readByUids: List<String> = emptyList(),
    val readReceipts: Map<String, Timestamp> = emptyMap(),
    val reactions: Map<String, String> = emptyMap(),
    val linkPreview: LinkPreview? = null,
    val replyTo: ReplyQuote? = null,
    val autoDeleteAfterReadSeconds: Long = 0L,
    val autoDeleteAt: Timestamp? = null,
    val edited: Boolean = false,
    val pinned: Boolean = false,
    val pinnedByUid: String = "",
    val pinnedByHandle: String = "",
    val pinnedByDisplayName: String = "",
    val pinnedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedMediaType: MediaType
        get() = MediaType.fromWire(mediaType)

    val parsedDeliveryStatus: DeliveryStatus
        get() = DeliveryStatus.fromWire(deliveryStatus)

    val hasAutoDeleteTimer: Boolean
        get() = autoDeleteAfterReadSeconds > 0L || autoDeleteAt != null

    val seenByUids: List<String>
        get() = if (readReceipts.isNotEmpty()) {
            readReceipts.keys.filter { it != senderId && it.isNotBlank() }.distinct()
        } else if (parsedDeliveryStatus == DeliveryStatus.READ) {
            readByUids.filter { it != senderId && it.isNotBlank() }.distinct()
        } else {
            emptyList()
        }

    companion object {
        val REACTION_EMOJIS = listOf("👍", "❤️", "😂", "😮", "😢", "🔥", "👏", "🎉")
    }
}

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val blockedUserId: String = "",
    val blockedHandle: String = "",
    val blockedDisplayName: String = "",
    val blockedAvatarColor: String = "#00BFA6",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ArchivedRoom(
    @DocumentId val id: String = "",
    val userId: String = "",
    val roomId: String = "",
    val roomName: String = "",
    @ServerTimestamp val archivedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserDirectoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val handle: String = "",
    val displayName: String = "",
    val displayNameLower: String = "",
    val email: String = "",
    val bio: String = "",
    val avatarColor: String = "#00BFA6",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toUserAccount(): UserAccount = UserAccount(
        id = userId,
        userId = userId,
        handle = handle,
        displayName = displayName,
        bio = bio,
        avatarColor = avatarColor
    )
}

@Keep
@IgnoreExtraProperties
data class FriendEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val friendUserId: String = "",
    val friendHandle: String = "",
    val friendDisplayName: String = "",
    val friendEmail: String = "",
    val friendAvatarColor: String = "#00BFA6",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDirectoryEntry(): UserDirectoryEntry = UserDirectoryEntry(
        id = friendUserId,
        userId = friendUserId,
        handle = friendHandle,
        displayName = friendDisplayName,
        displayNameLower = friendDisplayName.lowercase(),
        email = friendEmail,
        avatarColor = friendAvatarColor
    )

    fun toUserAccount(): UserAccount = UserAccount(
        id = friendUserId,
        userId = friendUserId,
        handle = friendHandle,
        displayName = friendDisplayName,
        avatarColor = friendAvatarColor
    )
}

enum class ChatRequestStatus(val wireValue: String) {
    PENDING("PENDING"),
    ACCEPTED("ACCEPTED"),
    DECLINED("DECLINED");

    companion object {
        fun fromWire(raw: String?): ChatRequestStatus =
            entries.firstOrNull { it.wireValue == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class ChatRequest(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderHandle: String = "",
    val senderDisplayName: String = "",
    val senderAvatarColor: String = "#00BFA6",
    val receiverId: String = "",
    val receiverHandle: String = "",
    val receiverDisplayName: String = "",
    val message: String = "",
    val status: String = ChatRequestStatus.PENDING.wireValue,
    val roomId: String = "",
    val inviteCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: ChatRequestStatus
        get() = ChatRequestStatus.fromWire(status)
}

data class ProcessedMedia(
    val mediaType: MediaType,
    val payloadBase64: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val sizeLabel: String,
    val localMediaUri: String? = null,
    val fileName: String = "",
    val mimeType: String = "",
    val remoteMediaUrl: String = ""
)

enum class ScheduledMessageStatus(val wireValue: String) {
    PENDING("PENDING"),
    SENT("SENT"),
    CANCELLED("CANCELLED"),
    FAILED("FAILED");

    companion object {
        fun fromWire(raw: String?): ScheduledMessageStatus =
            entries.firstOrNull { it.wireValue == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class ScheduledMessage(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val roomName: String = "",
    val roomVisibility: String = RoomVisibility.PUBLIC.wireValue,
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val senderHandle: String = "",
    val senderDisplayName: String = "",
    val senderAvatarColor: String = "#00BFA6",
    val text: String = "",
    val mediaType: String = MediaType.NONE.wireValue,
    val mediaPayload: String = "",
    val mediaWidth: Long = 0L,
    val mediaHeight: Long = 0L,
    val mediaDurationMs: Long = 0L,
    val mediaSizeLabel: String = "",
    val mediaUrl: String = "",
    val localMediaUri: String? = null,
    val fileName: String = "",
    val fileMimeType: String = "",
    val linkPreview: LinkPreview? = null,
    val replyTo: ReplyQuote? = null,
    val status: String = ScheduledMessageStatus.PENDING.wireValue,
    val scheduledAt: Timestamp? = null,
    val dispatchedMessageId: String = "",
    val dispatchedBy: String = "",
    val failureReason: String = "",
    @ServerTimestamp val sentAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedMediaType: MediaType
        get() = MediaType.fromWire(mediaType)

    val parsedStatus: ScheduledMessageStatus
        get() = ScheduledMessageStatus.fromWire(status)
}

