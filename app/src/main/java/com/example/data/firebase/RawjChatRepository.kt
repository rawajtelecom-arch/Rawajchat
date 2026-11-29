package com.example.data.firebase

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.R
import com.example.data.model.ArchivedRoom
import com.example.data.model.AuditLog
import com.example.data.model.BlockedUser
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRequest
import com.example.data.model.ChatRequestStatus
import com.example.data.model.ChatRoom
import com.example.data.model.DeliveryStatus
import com.example.data.model.FriendEntry
import com.example.data.model.LinkPreview
import com.example.data.model.MediaType
import com.example.data.model.ProcessedMedia
import com.example.data.model.ReplyQuote
import com.example.data.model.RoomVisibility
import com.example.data.model.ScheduledMessage
import com.example.data.model.ScheduledMessageStatus
import com.example.data.model.UserAccount
import com.example.data.model.UserDirectoryEntry
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import java.io.File
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class LiveMessagesPage(
    val messages: List<ChatMessage>,
    val oldestCursor: DocumentSnapshot?,
    val hasMoreOlder: Boolean,
    val isFallbackFullStream: Boolean = false
)

data class OlderMessagesPage(
    val messages: List<ChatMessage>,
    val nextCursor: DocumentSnapshot?,
    val hasMoreOlder: Boolean
)

class RawjChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val storage: FirebaseStorage = Firebase.storage
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("يجب تسجيل الدخول عبر Google قبل الوصول إلى Firestore.")
    }

    // --- Account & Username Flows ---

    fun observeUserAccount(userId: String): Flow<UserAccount?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeAuditLogs(userId: String): Flow<List<AuditLog>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/audit_logs"
        emitAll(
            db.collection("users").document(userId).collection("audit_logs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun checkHandleAvailable(rawHandle: String): Result<Boolean> {
        val handle = rawHandle.trim().lowercase()
        val path = "usernames/$handle"
        return try {
            requireUserId()
            require(HANDLE_REGEX.matches(handle)) {
                "اسم المستخدم يجب أن يكون بين 3 و24 حرفاً (أحرف إنجليزية صغيرة وأرقام و _ فقط)"
            }
            val snap = db.collection("usernames").document(handle).get().await()
            Result.success(!snap.exists())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun claimUsernameAndCreateAccount(
        rawHandle: String,
        rawDisplayName: String,
        rawBio: String,
        avatarColor: String
    ): Result<Unit> {
        val handle = rawHandle.trim().lowercase()
        val displayName = rawDisplayName.trim().take(50)
        val bio = rawBio.trim().take(200)
        var path = "usernames/$handle"
        return try {
            val uid = requireUserId()
            require(HANDLE_REGEX.matches(handle)) {
                "اسم المستخدم يجب أن يكون 3-24 حرفاً (a-z, 0-9, _)"
            }
            require(displayName.isNotEmpty()) { "الاسم الظاهر مطلوب" }
            require(HEX_COLOR_REGEX.matches(avatarColor)) { "لون غير صالح" }

            val existingHandle = db.collection("usernames").document(handle).get().await()
            if (existingHandle.exists() && existingHandle.getString("userId") != uid) {
                return Result.failure(IllegalStateException("اسم المستخدم @$handle محجوز لمستخدم آخر"))
            }

            val batch = db.batch()
            val userRef = db.collection("users").document(uid)
            val handleRef = db.collection("usernames").document(handle)
            val auditRef = userRef.collection("audit_logs").document()

            path = userRef.path
            batch.set(
                userRef,
                mapOf(
                    "userId" to uid,
                    "handle" to handle,
                    "displayName" to displayName,
                    "bio" to bio,
                    "avatarColor" to avatarColor,
                    "notificationsEnabled" to true,
                    "readReceiptsEnabled" to true,
                    "twoFactorEnabled" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                handleRef,
                mapOf(
                    "userId" to uid,
                    "handle" to handle,
                    "displayName" to displayName,
                    "avatarColor" to avatarColor,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val directoryRef = db.collection("user_directory").document(uid)
            val currentEmail = currentNormalizedAuthEmail()
            batch.set(
                directoryRef,
                mapOf(
                    "userId" to uid,
                    "handle" to handle,
                    "displayName" to displayName,
                    "displayNameLower" to displayName.lowercase(),
                    "email" to currentEmail,
                    "bio" to bio,
                    "avatarColor" to avatarColor,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "USERNAME_CLAIMED",
                    "details" to "تم إنشاء الحساب وحجز المعرّف الفريد @$handle",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfileAndSettings(
        currentAccount: UserAccount,
        rawHandle: String,
        rawDisplayName: String,
        rawBio: String,
        avatarColor: String,
        notificationsEnabled: Boolean,
        readReceiptsEnabled: Boolean,
        twoFactorEnabled: Boolean,
        auditDetails: String? = null
    ): Result<Unit> {
        val newHandle = rawHandle.trim().lowercase()
        val displayName = rawDisplayName.trim().take(50)
        val bio = rawBio.trim().take(200)
        var path = "users/${currentAccount.userId}"
        return try {
            val uid = requireUserId()
            check(uid == currentAccount.userId) { "تبدلت الجلسة، يرجى إعادة المحاولة." }
            require(HANDLE_REGEX.matches(newHandle)) {
                "اسم المستخدم يجب أن يكون 3-24 حرفاً (a-z, 0-9, _)"
            }
            require(displayName.isNotEmpty()) { "الاسم الظاهر مطلوب" }
            require(HEX_COLOR_REGEX.matches(avatarColor)) { "لون غير صالح" }

            val handleChanged = newHandle != currentAccount.handle
            if (handleChanged) {
                path = "usernames/$newHandle"
                val existing = db.collection("usernames").document(newHandle).get().await()
                if (existing.exists() && existing.getString("userId") != uid) {
                    return Result.failure(IllegalStateException("اسم المستخدم @$newHandle محجوز بالفعل"))
                }
            }

            val batch = db.batch()
            val userRef = db.collection("users").document(uid)
            path = userRef.path
            batch.update(
                userRef,
                mapOf(
                    "handle" to newHandle,
                    "displayName" to displayName,
                    "bio" to bio,
                    "avatarColor" to avatarColor,
                    "notificationsEnabled" to notificationsEnabled,
                    "readReceiptsEnabled" to readReceiptsEnabled,
                    "twoFactorEnabled" to twoFactorEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val newHandleRef = db.collection("usernames").document(newHandle)
            if (handleChanged) {
                batch.set(
                    newHandleRef,
                    mapOf(
                        "userId" to uid,
                        "handle" to newHandle,
                        "displayName" to displayName,
                        "avatarColor" to avatarColor,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (currentAccount.handle.isNotBlank()) {
                    batch.delete(db.collection("usernames").document(currentAccount.handle))
                }
            } else {
                batch.update(
                    newHandleRef,
                    mapOf(
                        "displayName" to displayName,
                        "avatarColor" to avatarColor,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (auditDetails != null || handleChanged) {
                val auditRef = userRef.collection("audit_logs").document()
                val action = if (handleChanged) "USERNAME_UPDATED" else "SECURITY_UPDATED"
                val msg = auditDetails ?: "تم تحديث اسم المستخدم إلى @$newHandle"
                batch.set(
                    auditRef,
                    mapOf(
                        "userId" to uid,
                        "action" to action,
                        "details" to msg.take(200),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val directoryRef = db.collection("user_directory").document(uid)
            val currentEmail = currentNormalizedAuthEmail()
            batch.set(
                directoryRef,
                mapOf(
                    "userId" to uid,
                    "handle" to newHandle,
                    "displayName" to displayName,
                    "displayNameLower" to displayName.lowercase(),
                    "email" to currentEmail,
                    "bio" to bio,
                    "avatarColor" to avatarColor,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Rooms Flows & Mutations ---

    fun observeMyRooms(userId: String): Flow<List<ChatRoom>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observePublicRooms(userId: String): Flow<List<ChatRoom>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereEqualTo("visibility", RoomVisibility.PUBLIC.wireValue)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeRoom(roomId: String, userId: String): Flow<ChatRoom?> = flow {
        require(roomId.isNotBlank()) { "Room ID must not be blank" }
        val path = "rooms/$roomId"
        emitAll(
            db.collection("rooms").document(roomId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    handleFlowError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun createRoom(
        rawName: String,
        rawTopic: String,
        isPrivate: Boolean,
        accentColor: String,
        ownerHandle: String
    ): Result<String> {
        val name = rawName.trim().take(60)
        val topic = rawTopic.trim().take(180)
        var path = "rooms"
        return try {
            val uid = requireUserId()
            require(name.length >= 2) { "اسم الغرفة يجب أن يكون حرفين على الأقل" }
            require(HANDLE_REGEX.matches(ownerHandle)) { "معرّف المستخدم غير صالح" }
            require(HEX_COLOR_REGEX.matches(accentColor)) { "لون الغرفة غير صالح" }

            val roomRef = db.collection("rooms").document()
            path = roomRef.path
            val visibility = if (isPrivate) RoomVisibility.PRIVATE.wireValue else RoomVisibility.PUBLIC.wireValue
            val inviteCode = if (isPrivate) generateInviteCode() else ""

            val batch = db.batch()
            batch.set(
                roomRef,
                mapOf(
                    "ownerId" to uid,
                    "ownerHandle" to ownerHandle,
                    "name" to name,
                    "topic" to topic,
                    "visibility" to visibility,
                    "inviteCode" to inviteCode,
                    "accentColor" to accentColor,
                    "memberUids" to listOf(uid),
                    "moderatorUids" to emptyList<String>(),
                    "memberCount" to 1,
                    "readOnly" to false,
                    "lastMessagePreview" to "تم إنشاء الغرفة",
                    "lastSenderHandle" to ownerHandle,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isPrivate) {
                val inviteRef = db.collection("room_invites").document(inviteCode)
                batch.set(
                    inviteRef,
                    mapOf(
                        "roomId" to roomRef.id,
                        "ownerId" to uid,
                        "roomName" to name,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val auditRef = db.collection("users").document(uid).collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "ROOM_CREATED",
                    "details" to "أنشأ غرفة ${if (isPrivate) "خاصة" else "عامة"}: $name",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(roomRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinPublicRoom(room: ChatRoom): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            if (uid in room.memberUids) return Result.success(Unit)
            require(room.memberUids.size < 50) { "الغرفة وصلت للحد الأقصى (50 عضواً)" }

            val updatedMembers = (room.memberUids + uid).distinct()
            val batch = db.batch()
            batch.update(
                db.collection("rooms").document(room.id),
                mapOf(
                    "memberUids" to updatedMembers,
                    "memberCount" to updatedMembers.size,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val auditRef = db.collection("users").document(uid).collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "ROOM_JOINED",
                    "details" to "انضم إلى الغرفة العامة: ${room.name}".take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinPrivateRoomByInviteCode(rawCode: String): Result<String> {
        val code = rawCode.trim().uppercase()
        var path = "room_invites/$code"
        return try {
            val uid = requireUserId()
            require(INVITE_CODE_REGEX.matches(code)) { "رمز الدعوة يجب أن يتكون من 8 أحرف وأرقام إنجليزية" }

            val inviteSnap = db.collection("room_invites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("رمز الدعوة غير صحيح أو منتهي الصلاحية"))
            }
            val roomId = inviteSnap.getString("roomId")
                ?: return Result.failure(IllegalStateException("بيانات الدعوة غير مكتملة"))
            val roomName = inviteSnap.getString("roomName") ?: "غرفة خاصة"

            path = "rooms/$roomId"
            val roomSnap = db.collection("rooms").document(roomId).get().await()
            val existingRoom = roomSnap.toObject(ChatRoom::class.java)
                ?: return Result.failure(IllegalStateException("الغرفة لم تعد موجودة"))

            if (uid in existingRoom.memberUids) {
                return Result.success(roomId)
            }
            require(existingRoom.memberUids.size < 50) { "الغرفة وصلت للحد الأقصى (50 عضواً)" }

            val updatedMembers = (existingRoom.memberUids + uid).distinct()
            val batch = db.batch()
            batch.update(
                db.collection("rooms").document(roomId),
                mapOf(
                    "memberUids" to updatedMembers,
                    "memberCount" to updatedMembers.size,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val auditRef = db.collection("users").document(uid).collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "ROOM_JOINED",
                    "details" to "انضم لغرفة خاصة ($roomName) عبر رمز الدعوة".take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRoomMetadata(
        roomId: String,
        rawName: String,
        rawTopic: String,
        accentColor: String
    ): Result<Unit> {
        val name = rawName.trim().take(60)
        val topic = rawTopic.trim().take(180)
        val path = "rooms/$roomId"
        return try {
            requireUserId()
            require(name.length >= 2) { "اسم الغرفة يجب أن يكون حرفين على الأقل" }
            require(HEX_COLOR_REGEX.matches(accentColor)) { "لون غير صالح" }
            db.collection("rooms").document(roomId)
                .update(
                    mapOf(
                        "name" to name,
                        "topic" to topic,
                        "accentColor" to accentColor,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setRoomReadOnly(room: ChatRoom, readOnly: Boolean): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            val isVerifiedAdmin = com.example.data.model.AppOwnerConfig.isVerifiedAdmin(
                auth.currentUser?.email,
                auth.currentUser?.isEmailVerified == true
            )
            check(room.isModerator(uid) || isVerifiedAdmin) {
                "فقط مالك الغرفة أو المشرفون يمكنهم تغيير وضع القراءة فقط"
            }

            val batch = db.batch()
            batch.update(
                db.collection("rooms").document(room.id),
                mapOf(
                    "readOnly" to readOnly,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val auditRef = db.collection("users").document(uid).collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "ROOM_READ_ONLY_CHANGED",
                    "details" to "${if (readOnly) "تفعيل" else "إلغاء"} وضع القراءة فقط في ${room.name}".take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRoomAutoDeleteTimer(room: ChatRoom, seconds: Long): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            require(seconds in 0L..ChatRoom.MAX_AUTO_DELETE_SECONDS) {
                "مدة الحذف التلقائي غير صالحة"
            }
            val isVerifiedAdmin = com.example.data.model.AppOwnerConfig.isVerifiedAdmin(
                auth.currentUser?.email,
                auth.currentUser?.isEmailVerified == true
            )
            check(room.canEditAutoDeleteTimer(uid, isVerifiedAdmin)) {
                "فقط مالك الغرفة أو المشرفون (أو طرفا المحادثة الخاصة) يمكنهم ضبط مؤقت الحذف التلقائي"
            }

            val batch = db.batch()
            batch.update(
                db.collection("rooms").document(room.id),
                mapOf(
                    "autoDeleteAfterReadSeconds" to seconds,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val auditRef = db.collection("users").document(uid).collection("audit_logs").document()
            val detailText = if (seconds > 0L) {
                "ضبط الحذف التلقائي بعد القراءة (${ChatRoom.formatAutoDeleteDuration(seconds)}) في ${room.name}"
            } else {
                "إيقاف الحذف التلقائي بعد القراءة في ${room.name}"
            }
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "ROOM_AUTO_DELETE_CHANGED",
                    "details" to detailText.take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(room: ChatRoom): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            require(room.ownerId != uid) { "لا يمكن لمالك الغرفة المغادرة، يمكنك حذف الغرفة بدلاً من ذلك" }
            val updatedMembers = room.memberUids.filterNot { it == uid }
            val updates = mutableMapOf<String, Any>(
                "memberUids" to updatedMembers,
                "memberCount" to updatedMembers.size,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (uid in room.moderatorUids) {
                updates["moderatorUids"] = room.moderatorUids.filterNot { it == uid }
            }
            db.collection("rooms").document(room.id)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addModeratorByHandle(room: ChatRoom, rawHandle: String): Result<String> {
        val cleanHandle = rawHandle.trim().removePrefix("@").lowercase()
        var path = "usernames/$cleanHandle"
        return try {
            val uid = requireUserId()
            val isVerifiedAdmin = com.example.data.model.AppOwnerConfig.isVerifiedAdmin(
                auth.currentUser?.email,
                auth.currentUser?.isEmailVerified == true
            )
            check(room.ownerId == uid || isVerifiedAdmin) { "فقط مالك المجموعة أو القناة يمكنه إضافة مشرفين" }
            require(HANDLE_REGEX.matches(cleanHandle)) { "يرجى إدخال اسم مستخدم صحيح (3-24 حرفاً إنجليزياً أو أرقاماً أو _)" }

            val claimSnap = db.collection("usernames").document(cleanHandle).get().await()
            if (!claimSnap.exists()) {
                return Result.failure(IllegalArgumentException("لم يتم العثور على مستخدم بالمعرّف @$cleanHandle"))
            }
            val targetUid = claimSnap.getString("userId")?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("بيانات المستخدم غير مكتملة"))
            val targetDisplayName = claimSnap.getString("displayName")?.takeIf { it.isNotBlank() }
                ?: "@$cleanHandle"

            if (targetUid == room.ownerId) {
                return Result.failure(IllegalArgumentException("مالك الغرفة يمتلك صلاحيات الإدارة بالفعل"))
            }
            if (targetUid in room.moderatorUids) {
                return Result.failure(IllegalArgumentException("@$cleanHandle مشرف بالفعل في هذه الغرفة"))
            }
            require(room.moderatorUids.size < 20) { "تم بلوغ الحد الأقصى للمشرفين (20 مشرفاً)" }
            require(targetUid in room.memberUids || room.memberUids.size < 50) {
                "الغرفة وصلت للحد الأقصى من الأعضاء (50 عضواً)"
            }

            val updatedMembers = (room.memberUids + targetUid).distinct()
            val updatedModerators = (room.moderatorUids + targetUid).distinct()
            path = "rooms/${room.id}"

            val batch = db.batch()
            batch.update(
                db.collection("rooms").document(room.id),
                mapOf(
                    "memberUids" to updatedMembers,
                    "memberCount" to updatedMembers.size,
                    "moderatorUids" to updatedModerators,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val auditRef = db.collection("users").document(uid).collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "MODERATOR_ADDED",
                    "details" to "تمت ترقية @$cleanHandle إلى مشرف في ${room.name}".take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(targetDisplayName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setMemberModerator(
        room: ChatRoom,
        targetUserId: String,
        makeModerator: Boolean
    ): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            val isVerifiedAdmin = com.example.data.model.AppOwnerConfig.isVerifiedAdmin(
                auth.currentUser?.email,
                auth.currentUser?.isEmailVerified == true
            )
            check(room.ownerId == uid || isVerifiedAdmin) { "فقط مالك المجموعة أو القناة يمكنه إدارة المشرفين" }
            require(targetUserId.isNotBlank() && targetUserId != room.ownerId) {
                "لا يمكن تغيير صلاحيات مالك الغرفة"
            }
            require(targetUserId in room.memberUids) { "المستخدم ليس عضواً في هذه الغرفة" }
            if (makeModerator) {
                require(room.moderatorUids.size < 20) { "تم بلوغ الحد الأقصى للمشرفين (20 مشرفاً)" }
            }

            val updatedModerators = if (makeModerator) {
                (room.moderatorUids + targetUserId).distinct()
            } else {
                room.moderatorUids.filterNot { it == targetUserId }
            }

            val batch = db.batch()
            batch.update(
                db.collection("rooms").document(room.id),
                mapOf(
                    "moderatorUids" to updatedModerators,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val auditRef = db.collection("users").document(uid).collection("audit_logs").document()
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to if (makeModerator) "MODERATOR_ADDED" else "MODERATOR_REMOVED",
                    "details" to "${if (makeModerator) "تعيين" else "إزالة"} مشرف في ${room.name}".take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRoom(room: ChatRoom): Result<Unit> {
        val path = "rooms/${room.id}"
        return try {
            val uid = requireUserId()
            val isVerifiedAdmin = com.example.data.model.AppOwnerConfig.isVerifiedAdmin(
                auth.currentUser?.email,
                auth.currentUser?.isEmailVerified == true
            )
            check(room.ownerId == uid || isVerifiedAdmin) { "فقط مالك الغرفة أو مدير التطبيق يمكنه حذفها" }
            val batch = db.batch()
            batch.delete(db.collection("rooms").document(room.id))
            if (room.visibility == RoomVisibility.PRIVATE.wireValue && room.inviteCode.isNotBlank()) {
                batch.delete(db.collection("room_invites").document(room.inviteCode))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Archived Rooms Flows & Mutations ---

    fun observeArchivedRooms(userId: String): Flow<List<ArchivedRoom>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/archived_rooms"
        emitAll(
            db.collection("users").document(userId).collection("archived_rooms")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ArchivedRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.archivedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun archiveRoom(room: ChatRoom): Result<Unit> {
        var path = "users/archived_rooms/${room.id}"
        return try {
            val uid = requireUserId()
            require(room.id.isNotBlank()) { "معرّف الغرفة غير صالح" }
            val safeName = room.name.trim().take(60).ifEmpty { "غرفة دردشة" }
            val archiveRef = db.collection("users").document(uid)
                .collection("archived_rooms").document(room.id)
            val auditRef = db.collection("users").document(uid)
                .collection("audit_logs").document()
            path = archiveRef.path

            val batch = db.batch()
            batch.set(
                archiveRef,
                mapOf(
                    "userId" to uid,
                    "roomId" to room.id,
                    "roomName" to safeName,
                    "archivedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "ROOM_ARCHIVED",
                    "details" to "تمت أرشفة المحادثة: $safeName".take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun archiveRooms(rooms: List<ChatRoom>): Result<Int> {
        val validRooms = rooms.filter { it.id.isNotBlank() }.distinctBy { it.id }
        if (validRooms.isEmpty()) return Result.success(0)
        var path = "users/archived_rooms"
        return try {
            val uid = requireUserId()
            path = "users/$uid/archived_rooms"

            validRooms.chunked(350).forEachIndexed { index, chunk ->
                val batch = db.batch()
                chunk.forEach { room ->
                    val safeName = room.name.trim().take(60).ifEmpty { "غرفة دردشة" }
                    val archiveRef = db.collection("users").document(uid)
                        .collection("archived_rooms").document(room.id)
                    batch.set(
                        archiveRef,
                        mapOf(
                            "userId" to uid,
                            "roomId" to room.id,
                            "roomName" to safeName,
                            "archivedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (index == 0) {
                    val auditRef = db.collection("users").document(uid)
                        .collection("audit_logs").document()
                    batch.set(
                        auditRef,
                        mapOf(
                            "userId" to uid,
                            "action" to "ROOMS_BATCH_ARCHIVED",
                            "details" to "تمت أرشفة ${validRooms.size} محادثة غير نشطة".take(200),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(validRooms.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun unarchiveRoom(roomId: String, roomName: String): Result<Unit> {
        var path = "users/archived_rooms/$roomId"
        return try {
            val uid = requireUserId()
            require(roomId.isNotBlank()) { "معرّف الغرفة غير صالح" }
            val safeName = roomName.trim().take(60).ifEmpty { "غرفة دردشة" }
            val archiveRef = db.collection("users").document(uid)
                .collection("archived_rooms").document(roomId)
            val auditRef = db.collection("users").document(uid)
                .collection("audit_logs").document()
            path = archiveRef.path

            val batch = db.batch()
            batch.delete(archiveRef)
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "ROOM_UNARCHIVED",
                    "details" to "تمت استعادة المحادثة من الأرشيف: $safeName".take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Messages Flows & Mutations ---

    fun observeMessages(roomId: String, roomVisibility: String, userId: String): Flow<List<ChatMessage>> = flow {
        require(roomId.isNotBlank()) { "Room ID must not be blank" }
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "rooms/$roomId/messages"
        val baseCollection = db.collection("rooms").document(roomId).collection("messages")
        val alignedQuery = if (roomVisibility == RoomVisibility.PRIVATE.wireValue) {
            baseCollection.whereArrayContains("memberUids", userId)
        } else {
            baseCollection.whereEqualTo("roomVisibility", RoomVisibility.PUBLIC.wireValue)
        }

        emitAll(
            alignedQuery.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeLatestMessages(
        roomId: String,
        roomVisibility: String,
        userId: String,
        pageSize: Int = DEFAULT_MESSAGE_PAGE_SIZE
    ): Flow<LiveMessagesPage> = flow {
        require(roomId.isNotBlank()) { "Room ID must not be blank" }
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val safePageSize = pageSize.coerceIn(10, 100)
        val path = "rooms/$roomId/messages"
        val baseCollection = db.collection("rooms").document(roomId).collection("messages")
        val alignedQuery = if (roomVisibility == RoomVisibility.PRIVATE.wireValue) {
            baseCollection.whereArrayContains("memberUids", userId)
        } else {
            baseCollection.whereEqualTo("roomVisibility", RoomVisibility.PUBLIC.wireValue)
        }

        val paginatedQuery = alignedQuery
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(safePageSize.toLong())

        emitAll(
            paginatedQuery.snapshots()
                .map { snapshot ->
                    val docs = snapshot.documents
                    val items = docs.mapNotNull { doc ->
                        doc.toObject(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.sortedWith(
                        compareBy<ChatMessage> { it.createdAt ?: Timestamp(0, 0) }.thenBy { it.id }
                    )
                    LiveMessagesPage(
                        messages = items,
                        oldestCursor = docs.lastOrNull(),
                        hasMoreOlder = docs.size >= safePageSize,
                        isFallbackFullStream = false
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                        Log.w(
                            "RawjChatRepo",
                            "Paginated messages query requires composite index; falling back to progressive client windowing",
                            firestoreError
                        )
                        emitAll(
                            alignedQuery.snapshots()
                                .map { snapshot ->
                                    val items = snapshot.toObjects(
                                        ChatMessage::class.java,
                                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                    ).sortedWith(
                                        compareBy<ChatMessage> { it.createdAt ?: Timestamp(0, 0) }.thenBy { it.id }
                                    )
                                    LiveMessagesPage(
                                        messages = items,
                                        oldestCursor = null,
                                        hasMoreOlder = false,
                                        isFallbackFullStream = true
                                    )
                                }
                                .catch { fallbackErr ->
                                    handleFlowError(fallbackErr, OperationType.LIST, path, userId)
                                    throw fallbackErr
                                }
                        )
                    } else {
                        handleFlowError(error, OperationType.LIST, path, userId)
                        throw error
                    }
                }
        )
    }

    suspend fun fetchOlderMessagesPage(
        roomId: String,
        roomVisibility: String,
        userId: String,
        cursorSnapshot: DocumentSnapshot,
        pageSize: Int = DEFAULT_MESSAGE_PAGE_SIZE
    ): Result<OlderMessagesPage> {
        val path = "rooms/$roomId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "تبدلت الجلسة، يرجى المحاولة مجدداً." }
            val safePageSize = pageSize.coerceIn(10, 100)
            val baseCollection = db.collection("rooms").document(roomId).collection("messages")
            val alignedQuery = if (roomVisibility == RoomVisibility.PRIVATE.wireValue) {
                baseCollection.whereArrayContains("memberUids", uid)
            } else {
                baseCollection.whereEqualTo("roomVisibility", RoomVisibility.PUBLIC.wireValue)
            }
            val snapshot = alignedQuery
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .startAfter(cursorSnapshot)
                .limit(safePageSize.toLong())
                .get()
                .await()
            val docs = snapshot.documents
            val items = docs.mapNotNull { doc ->
                doc.toObject(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedWith(
                compareBy<ChatMessage> { it.createdAt ?: Timestamp(0, 0) }.thenBy { it.id }
            )
            Result.success(
                OlderMessagesPage(
                    messages = items,
                    nextCursor = docs.lastOrNull(),
                    hasMoreOlder = docs.size >= safePageSize
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchAllRoomMessages(room: ChatRoom): Result<List<ChatMessage>> {
        val path = "rooms/${room.id}/messages"
        return try {
            val uid = requireUserId()
            val baseCollection = db.collection("rooms").document(room.id).collection("messages")
            val alignedQuery = if (room.visibility == RoomVisibility.PRIVATE.wireValue) {
                baseCollection.whereArrayContains("memberUids", uid)
            } else {
                baseCollection.whereEqualTo("roomVisibility", RoomVisibility.PUBLIC.wireValue)
            }
            val snapshot = alignedQuery.get().await()
            val messages = snapshot
                .toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedBy { it.createdAt ?: Timestamp(0, 0) }
            Result.success(messages)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        room: ChatRoom,
        sender: UserAccount,
        rawText: String,
        media: ProcessedMedia?,
        linkPreview: LinkPreview? = null,
        replyTo: ReplyQuote? = null,
        autoDeleteAfterReadSecondsOverride: Long? = null,
        onUploadProgress: (Float) -> Unit = {}
    ): Result<Unit> {
        val text = rawText.trim().take(2000)
        var path = "rooms/${room.id}/messages"
        return try {
            val uid = requireUserId()
            check(uid == sender.userId) { "تبدلت الجلسة، يرجى المحاولة مجدداً." }
            val isVerifiedAdmin = com.example.data.model.AppOwnerConfig.isVerifiedAdmin(
                auth.currentUser?.email,
                auth.currentUser?.isEmailVerified == true
            )
            if (room.readOnly && !room.isModerator(uid) && !isVerifiedAdmin) {
                return Result.failure(
                    IllegalStateException("الغرفة في وضع القراءة فقط — الإرسال متاح للمشرفين فقط")
                )
            }
            require(text.isNotEmpty() || media != null) { "أدخل نصاً أو أرفق صورة/فيديو/مستنداً للإرسال" }

            val msgRef = db.collection("rooms").document(room.id).collection("messages").document()
            path = msgRef.path

            var uploadedMediaUrl = ""
            var cachedMediaFile: File? = null
            if (media != null) {
                val remoteHttps = media.remoteMediaUrl.trim()
                if (remoteHttps.startsWith("https://")) {
                    uploadedMediaUrl = remoteHttps
                } else {
                    val uploadResult = uploadMediaToStorageIfNeeded(
                        roomId = room.id,
                        uid = uid,
                        docId = msgRef.id,
                        media = media,
                        onUploadProgress = onUploadProgress
                    ).getOrElse { err ->
                        return Result.failure(err)
                    }
                    uploadedMediaUrl = uploadResult.first
                    cachedMediaFile = uploadResult.second
                }
            }

            val safeMembers = (room.memberUids + uid).distinct().take(50)
            val mediaTypeWire = media?.mediaType?.wireValue ?: MediaType.NONE.wireValue
            val firestoreLocalUri = if (media?.mediaType == MediaType.VIDEO) media.localMediaUri else null
            val linkPreviewMap = buildSanitizedLinkPreviewMap(linkPreview)
            val replyToMap = buildSanitizedReplyToMap(replyTo)

            val effectiveAutoDeleteSeconds = (autoDeleteAfterReadSecondsOverride ?: room.autoDeleteAfterReadSeconds)
                .coerceIn(0L, ChatRoom.MAX_AUTO_DELETE_SECONDS)

            val payload = mutableMapOf<String, Any?>(
                "roomId" to room.id,
                "roomVisibility" to room.visibility,
                "memberUids" to safeMembers,
                "senderId" to uid,
                "senderHandle" to sender.handle,
                "senderDisplayName" to sender.displayName,
                "senderAvatarColor" to sender.avatarColor,
                "text" to text,
                "mediaType" to mediaTypeWire,
                "mediaPayload" to (if (uploadedMediaUrl.isNotBlank()) "" else (media?.payloadBase64 ?: "")),
                "mediaWidth" to (media?.width ?: 0),
                "mediaHeight" to (media?.height ?: 0),
                "mediaDurationMs" to (media?.durationMs ?: 0L),
                "mediaSizeLabel" to (media?.sizeLabel?.take(80) ?: ""),
                "mediaUrl" to uploadedMediaUrl,
                "localMediaUri" to firestoreLocalUri,
                "fileName" to media?.fileName?.trim()?.take(140)?.takeIf { it.isNotEmpty() },
                "fileMimeType" to media?.mimeType?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                "deliveryStatus" to DeliveryStatus.SENT.wireValue,
                "readByUids" to listOf(uid),
                "reactions" to emptyMap<String, String>(),
                "linkPreview" to linkPreviewMap,
                "replyTo" to replyToMap,
                "autoDeleteAfterReadSeconds" to effectiveAutoDeleteSeconds.takeIf { it > 0L },
                "edited" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val preview = buildMessagePreviewText(text, mediaTypeWire, media?.fileName.orEmpty())

            val batch = db.batch()
            batch.set(msgRef, payload)
            batch.update(
                db.collection("rooms").document(room.id),
                mapOf(
                    "lastMessagePreview" to preview,
                    "lastSenderHandle" to sender.handle,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            runCatching { cachedMediaFile?.delete() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Scheduled Messages (Cloud Functions Queue) ---

    fun observeAllUserScheduledMessages(userId: String): Flow<List<ScheduledMessage>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "collectionGroup/scheduled_messages"
        val query = db.collectionGroup("scheduled_messages")
            .whereEqualTo("senderId", userId)

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScheduledMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<ScheduledMessage> {
                            if (it.parsedStatus == ScheduledMessageStatus.PENDING) 0 else 1
                        }.thenBy { item ->
                            val ms = item.scheduledAt?.toDate()?.time ?: Long.MAX_VALUE
                            if (item.parsedStatus == ScheduledMessageStatus.PENDING) ms else -ms
                        }
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeScheduledMessages(roomId: String, userId: String): Flow<List<ScheduledMessage>> = flow {
        require(roomId.isNotBlank()) { "Room ID must not be blank" }
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "rooms/$roomId/scheduled_messages"
        val query = db.collection("rooms")
            .document(roomId)
            .collection("scheduled_messages")
            .whereEqualTo("senderId", userId)

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScheduledMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<ScheduledMessage> {
                            if (it.parsedStatus == ScheduledMessageStatus.PENDING) 0 else 1
                        }.thenBy { item ->
                            val ms = item.scheduledAt?.toDate()?.time ?: Long.MAX_VALUE
                            if (item.parsedStatus == ScheduledMessageStatus.PENDING) ms else -ms
                        }
                    )
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun scheduleMessage(
        room: ChatRoom,
        sender: UserAccount,
        rawText: String,
        scheduledAtMillis: Long,
        media: ProcessedMedia?,
        linkPreview: LinkPreview? = null,
        replyTo: ReplyQuote? = null,
        onUploadProgress: (Float) -> Unit = {}
    ): Result<Unit> {
        val text = rawText.trim().take(2000)
        var path = "rooms/${room.id}/scheduled_messages"
        return try {
            val uid = requireUserId()
            check(uid == sender.userId) { "تبدلت الجلسة، يرجى المحاولة مجدداً." }
            val isVerifiedAdmin = com.example.data.model.AppOwnerConfig.isVerifiedAdmin(
                auth.currentUser?.email,
                auth.currentUser?.isEmailVerified == true
            )
            if (room.readOnly && !room.isModerator(uid) && !isVerifiedAdmin) {
                return Result.failure(
                    IllegalStateException("الغرفة في وضع القراءة فقط — الجدولة متاحة للمشرفين فقط")
                )
            }
            require(text.isNotEmpty() || media != null) { "أدخل نصاً أو أرفق وسائط/مستنداً للجدولة" }
            val nowMs = System.currentTimeMillis()
            if (scheduledAtMillis <= nowMs + 10_000L) {
                return Result.failure(
                    IllegalArgumentException("يرجى اختيار موعد مستقبلي بعد الوقت الحالي.")
                )
            }
            if (scheduledAtMillis > nowMs + 365L * 24L * 60L * 60L * 1000L) {
                return Result.failure(
                    IllegalArgumentException("الحد الأقصى للجدولة هو 365 يوماً من الآن.")
                )
            }

            val schedRef = db.collection("rooms")
                .document(room.id)
                .collection("scheduled_messages")
                .document()
            path = schedRef.path

            var uploadedMediaUrl = ""
            var cachedMediaFile: File? = null
            if (media != null) {
                val remoteHttps = media.remoteMediaUrl.trim()
                if (remoteHttps.startsWith("https://")) {
                    uploadedMediaUrl = remoteHttps
                } else {
                    val uploadResult = uploadMediaToStorageIfNeeded(
                        roomId = room.id,
                        uid = uid,
                        docId = schedRef.id,
                        media = media,
                        onUploadProgress = onUploadProgress
                    ).getOrElse { err ->
                        return Result.failure(err)
                    }
                    uploadedMediaUrl = uploadResult.first
                    cachedMediaFile = uploadResult.second
                }
            }

            val safeMembers = (room.memberUids + uid).distinct().take(50)
            val mediaTypeWire = media?.mediaType?.wireValue ?: MediaType.NONE.wireValue
            val firestoreLocalUri = if (media?.mediaType == MediaType.VIDEO) media.localMediaUri else null
            val payload = mutableMapOf<String, Any?>(
                "roomId" to room.id,
                "roomName" to room.name.take(60),
                "roomVisibility" to room.visibility,
                "memberUids" to safeMembers,
                "senderId" to uid,
                "senderHandle" to sender.handle,
                "senderDisplayName" to sender.displayName,
                "senderAvatarColor" to sender.avatarColor,
                "text" to text,
                "mediaType" to mediaTypeWire,
                "mediaPayload" to (if (uploadedMediaUrl.isNotBlank()) "" else (media?.payloadBase64 ?: "")),
                "mediaWidth" to (media?.width ?: 0),
                "mediaHeight" to (media?.height ?: 0),
                "mediaDurationMs" to (media?.durationMs ?: 0L),
                "mediaSizeLabel" to (media?.sizeLabel?.take(80) ?: ""),
                "mediaUrl" to uploadedMediaUrl,
                "localMediaUri" to firestoreLocalUri,
                "fileName" to media?.fileName?.trim()?.take(140)?.takeIf { it.isNotEmpty() },
                "fileMimeType" to media?.mimeType?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                "linkPreview" to buildSanitizedLinkPreviewMap(linkPreview),
                "replyTo" to buildSanitizedReplyToMap(replyTo),
                "status" to ScheduledMessageStatus.PENDING.wireValue,
                "scheduledAt" to Timestamp(Date(scheduledAtMillis)),
                "dispatchedMessageId" to "",
                "dispatchedBy" to "",
                "failureReason" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            schedRef.set(payload).await()
            runCatching { cachedMediaFile?.delete() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun rescheduleMessage(
        roomId: String,
        scheduleId: String,
        newScheduledAtMillis: Long,
        rawNewText: String? = null,
        linkPreview: LinkPreview? = null,
        updateLinkPreview: Boolean = false
    ): Result<Unit> {
        val path = "rooms/$roomId/scheduled_messages/$scheduleId"
        return try {
            requireUserId()
            val nowMs = System.currentTimeMillis()
            if (newScheduledAtMillis <= nowMs + 10_000L) {
                return Result.failure(
                    IllegalArgumentException("يرجى اختيار موعد مستقبلي بعد الوقت الحالي.")
                )
            }
            if (newScheduledAtMillis > nowMs + 365L * 24L * 60L * 60L * 1000L) {
                return Result.failure(
                    IllegalArgumentException("الحد الأقصى للجدولة هو 365 يوماً من الآن.")
                )
            }
            val updates = mutableMapOf<String, Any>(
                "scheduledAt" to Timestamp(Date(newScheduledAtMillis)),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (rawNewText != null) {
                updates["text"] = rawNewText.trim().take(2000)
            }
            if (updateLinkPreview) {
                val sanitized = buildSanitizedLinkPreviewMap(linkPreview)
                updates["linkPreview"] = sanitized ?: FieldValue.delete()
            }
            db.collection("rooms")
                .document(roomId)
                .collection("scheduled_messages")
                .document(scheduleId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelScheduledMessage(roomId: String, scheduleId: String): Result<Unit> {
        val path = "rooms/$roomId/scheduled_messages/$scheduleId"
        return try {
            requireUserId()
            db.collection("rooms")
                .document(roomId)
                .collection("scheduled_messages")
                .document(scheduleId)
                .update(
                    mapOf(
                        "status" to ScheduledMessageStatus.CANCELLED.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteScheduledMessage(roomId: String, scheduleId: String): Result<Unit> {
        val path = "rooms/$roomId/scheduled_messages/$scheduleId"
        return try {
            requireUserId()
            db.collection("rooms")
                .document(roomId)
                .collection("scheduled_messages")
                .document(scheduleId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Idempotently dispatches a PENDING scheduled message into rooms/{roomId}/messages/{scheduleId}.
     * Used when tapping "إرسال الآن" or as a client fallback if Cloud Functions has not yet deployed.
     */
    suspend fun dispatchScheduledMessageIdempotently(
        room: ChatRoom,
        scheduled: ScheduledMessage,
        dispatchedBy: String = "client_fallback"
    ): Result<Boolean> {
        val path = "rooms/${room.id}/scheduled_messages/${scheduled.id}"
        return try {
            val uid = requireUserId()
            check(uid == scheduled.senderId) { "يمكن للمرسل فقط تنفيذ هذه الرسالة المجدولة." }
            val isVerifiedAdmin = com.example.data.model.AppOwnerConfig.isVerifiedAdmin(
                auth.currentUser?.email,
                auth.currentUser?.isEmailVerified == true
            )
            if (room.readOnly && !room.isModerator(uid) && !isVerifiedAdmin) {
                return Result.failure(
                    IllegalStateException("الغرفة في وضع القراءة فقط — الإرسال متاح للمشرفين فقط")
                )
            }

            val roomRef = db.collection("rooms").document(room.id)
            val schedRef = roomRef.collection("scheduled_messages").document(scheduled.id)
            val msgRef = roomRef.collection("messages").document(scheduled.id)

            val dispatched = db.runTransaction { tx ->
                val schedSnap = tx.get(schedRef)
                if (!schedSnap.exists() || schedSnap.getString("status") != ScheduledMessageStatus.PENDING.wireValue) {
                    return@runTransaction false
                }
                val roomSnap = tx.get(roomRef)
                if (!roomSnap.exists()) {
                    throw IllegalStateException("الغرفة غير موجودة")
                }

                val safeMembers = (room.memberUids + uid).distinct().take(50)
                val linkPreviewMap = buildSanitizedLinkPreviewMap(scheduled.linkPreview)
                val replyToMap = buildSanitizedReplyToMap(scheduled.replyTo)
                val roomAutoDeleteSeconds = (roomSnap.getLong("autoDeleteAfterReadSeconds")
                    ?: room.autoDeleteAfterReadSeconds)
                    .coerceIn(0L, ChatRoom.MAX_AUTO_DELETE_SECONDS)
                val msgPayload = mutableMapOf<String, Any?>(
                    "roomId" to room.id,
                    "roomVisibility" to room.visibility,
                    "memberUids" to safeMembers,
                    "senderId" to uid,
                    "senderHandle" to scheduled.senderHandle,
                    "senderDisplayName" to scheduled.senderDisplayName,
                    "senderAvatarColor" to scheduled.senderAvatarColor,
                    "text" to scheduled.text,
                    "mediaType" to scheduled.mediaType,
                    "mediaPayload" to scheduled.mediaPayload,
                    "mediaWidth" to scheduled.mediaWidth,
                    "mediaHeight" to scheduled.mediaHeight,
                    "mediaDurationMs" to scheduled.mediaDurationMs,
                    "mediaSizeLabel" to scheduled.mediaSizeLabel.take(80),
                    "mediaUrl" to scheduled.mediaUrl,
                    "localMediaUri" to scheduled.localMediaUri?.takeIf { it.isNotBlank() },
                    "fileName" to scheduled.fileName.trim().take(140).takeIf { it.isNotEmpty() },
                    "fileMimeType" to scheduled.fileMimeType.trim().take(120).takeIf { it.isNotEmpty() },
                    "deliveryStatus" to DeliveryStatus.SENT.wireValue,
                    "readByUids" to listOf(uid),
                    "reactions" to emptyMap<String, String>(),
                    "linkPreview" to linkPreviewMap,
                    "replyTo" to replyToMap,
                    "autoDeleteAfterReadSeconds" to roomAutoDeleteSeconds.takeIf { it > 0L },
                    "edited" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>

                val preview = buildMessagePreviewText(
                    scheduled.text,
                    scheduled.mediaType,
                    scheduled.fileName
                )
                tx.set(msgRef, msgPayload)
                tx.update(
                    roomRef,
                    mapOf(
                        "lastMessagePreview" to preview,
                        "lastSenderHandle" to scheduled.senderHandle,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    schedRef,
                    mapOf(
                        "status" to ScheduledMessageStatus.SENT.wireValue,
                        "dispatchedMessageId" to scheduled.id,
                        "dispatchedBy" to dispatchedBy,
                        "sentAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                true
            }.await()
            Result.success(dispatched)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun uploadMediaToStorageIfNeeded(
        roomId: String,
        uid: String,
        docId: String,
        media: ProcessedMedia,
        onUploadProgress: (Float) -> Unit
    ): Result<Pair<String, File?>> {
        if ((media.mediaType != MediaType.IMAGE &&
                media.mediaType != MediaType.AUDIO &&
                media.mediaType != MediaType.DOCUMENT) ||
            media.localMediaUri.isNullOrBlank()
        ) {
            return Result.success("" to null)
        }

        val localUri = Uri.parse(media.localMediaUri)
        val cachedMediaFile = localUri.path?.let(::File)
        val (storagePath, uploadContentType, mediaNoun) = when (media.mediaType) {
            MediaType.AUDIO -> Triple(
                "chat_audio/$roomId/${uid}_$docId.m4a",
                "audio/mp4",
                "الملاحظة الصوتية"
            )
            MediaType.DOCUMENT -> {
                val mime = media.mimeType.ifBlank { "application/pdf" }
                val ext = when {
                    mime.contains("wordprocessingml") || media.fileName.lowercase().endsWith(".docx") -> "docx"
                    mime.contains("msword") || media.fileName.lowercase().endsWith(".doc") -> "doc"
                    else -> "pdf"
                }
                Triple(
                    "chat_documents/$roomId/${uid}_$docId.$ext",
                    mime,
                    "المستند"
                )
            }
            else -> Triple(
                "chat_images/$roomId/${uid}_$docId.jpg",
                "image/jpeg",
                "الصورة"
            )
        }
        val storageRef = storage.reference.child(storagePath)
        val metadata = storageMetadata {
            contentType = uploadContentType
        }
        return try {
            onUploadProgress(0.05f)
            val uploadTask = storageRef.putFile(localUri, metadata)
            uploadTask.addOnProgressListener { taskSnapshot ->
                val total = taskSnapshot.totalByteCount.coerceAtLeast(1L)
                val fraction = (taskSnapshot.bytesTransferred.toFloat() / total.toFloat())
                    .coerceIn(0.05f, 0.95f)
                onUploadProgress(fraction)
            }
            uploadTask.await()
            val url = storageRef.downloadUrl.await().toString()
            onUploadProgress(1f)
            Result.success(url to cachedMediaFile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: StorageException) {
            Result.failure(
                IllegalStateException(
                    "تعذر رفع $mediaNoun إلى Firebase Storage (${e.errorCode}). تأكد من تفعيل Firebase Storage ونشر قواعد storage.rules في لوحة تحكم Firebase.",
                    e
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "تعذر رفع $mediaNoun إلى Firebase Storage: ${e.localizedMessage ?: "خطأ غير معروف"}",
                    e
                )
            )
        }
    }

    private fun buildSanitizedLinkPreviewMap(linkPreview: LinkPreview?): Map<String, Any>? {
        return linkPreview?.takeIf { it.url.isNotBlank() }?.let { lp ->
            mapOf(
                "url" to lp.url.take(1000),
                "title" to lp.title.take(200),
                "description" to lp.description.take(400),
                "imageUrl" to lp.imageUrl.take(1000),
                "domain" to lp.domain.take(120)
            )
        }
    }

    private fun buildSanitizedReplyToMap(replyTo: ReplyQuote?): Map<String, Any>? {
        return replyTo?.takeIf {
            USER_ID_REGEX.matches(it.messageId.trim()) &&
                it.senderId.isNotBlank()
        }?.let { rq ->
            val cleanHandle = rq.senderHandle.trim().lowercase().take(24)
                .takeIf { HANDLE_REGEX.matches(it) } ?: "user"
            val cleanDisplayName = rq.senderDisplayName.trim().take(50).ifEmpty { cleanHandle }
            val cleanMediaType = if (rq.mediaType in listOf(
                    MediaType.NONE.wireValue,
                    MediaType.IMAGE.wireValue,
                    MediaType.VIDEO.wireValue,
                    MediaType.AUDIO.wireValue,
                    MediaType.DOCUMENT.wireValue,
                    MediaType.GIF.wireValue
                )
            ) rq.mediaType else MediaType.NONE.wireValue
            val cleanText = rq.text.trim().take(300).let { trimmed ->
                if (trimmed.isEmpty() && cleanMediaType == MediaType.NONE.wireValue) "رسالة" else trimmed
            }
            mapOf(
                "messageId" to rq.messageId.trim().take(128),
                "senderId" to rq.senderId.trim().take(128),
                "senderHandle" to cleanHandle,
                "senderDisplayName" to cleanDisplayName,
                "text" to cleanText,
                "mediaType" to cleanMediaType
            )
        }
    }

    private fun buildMessagePreviewText(text: String, mediaTypeWire: String, fileName: String): String {
        return when {
            text.isNotEmpty() -> text.take(110)
            mediaTypeWire == MediaType.IMAGE.wireValue -> "📷 صورة مرفقة"
            mediaTypeWire == MediaType.GIF.wireValue -> "🎞️ صورة متحركة GIF"
            mediaTypeWire == MediaType.VIDEO.wireValue -> "🎬 مقطع فيديو"
            mediaTypeWire == MediaType.AUDIO.wireValue -> "🎤 رسالة صوتية"
            mediaTypeWire == MediaType.DOCUMENT.wireValue -> "📄 ${fileName.ifBlank { "مستند مرفق" }}".take(110)
            else -> "رسالة جديدة"
        }
    }

    suspend fun editMessage(
        roomId: String,
        messageId: String,
        rawNewText: String,
        linkPreview: LinkPreview? = null,
        senderHandle: String = "",
        isLatestMessage: Boolean = false
    ): Result<Unit> {
        val newText = rawNewText.trim().take(2000)
        val path = "rooms/$roomId/messages/$messageId"
        return try {
            requireUserId()
            require(newText.isNotEmpty()) { "نص الرسالة لا يمكن أن يكون فارغاً" }
            val linkPreviewValue: Any = linkPreview?.takeIf { it.url.isNotBlank() }?.let { lp ->
                mapOf(
                    "url" to lp.url.take(1000),
                    "title" to lp.title.take(200),
                    "description" to lp.description.take(400),
                    "imageUrl" to lp.imageUrl.take(1000),
                    "domain" to lp.domain.take(120)
                )
            } ?: FieldValue.delete()

            val msgRef = db.collection("rooms").document(roomId)
                .collection("messages").document(messageId)
            val msgUpdates = mapOf(
                "text" to newText,
                "edited" to true,
                "linkPreview" to linkPreviewValue,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (isLatestMessage && HANDLE_REGEX.matches(senderHandle.trim().lowercase())) {
                val cleanHandle = senderHandle.trim().lowercase()
                val batch = db.batch()
                batch.update(msgRef, msgUpdates)
                batch.update(
                    db.collection("rooms").document(roomId),
                    mapOf(
                        "lastMessagePreview" to "معدلة: ${newText.take(100)}".take(120),
                        "lastSenderHandle" to cleanHandle,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
            } else {
                msgRef.update(msgUpdates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePinMessage(
        room: ChatRoom,
        message: ChatMessage,
        actor: UserAccount,
        pin: Boolean
    ): Result<Unit> {
        val path = "rooms/${room.id}/messages/${message.id}"
        return try {
            val uid = requireUserId()
            check(uid == actor.userId) { "تبدلت الجلسة، يرجى المحاولة مجدداً." }
            val isVerifiedAdmin = com.example.data.model.AppOwnerConfig.isVerifiedAdmin(
                auth.currentUser?.email,
                auth.currentUser?.isEmailVerified == true
            )
            if (room.visibility == RoomVisibility.PRIVATE.wireValue && uid !in room.memberUids && !isVerifiedAdmin) {
                return Result.failure(IllegalStateException("لا يمكنك تثبيت رسائل في غرفة لست عضواً فيها"))
            }
            if (room.readOnly && !room.isModerator(uid) && !isVerifiedAdmin) {
                return Result.failure(
                    IllegalStateException("الغرفة في وضع القراءة فقط — التثبيت متاح للمشرفين فقط")
                )
            }

            val cleanHandle = actor.handle.trim().lowercase().take(24)
                .takeIf { HANDLE_REGEX.matches(it) } ?: "user"
            val cleanDisplayName = actor.displayName.trim().take(50).ifEmpty { "@$cleanHandle" }

            val updates: Map<String, Any> = if (pin) {
                mapOf(
                    "pinned" to true,
                    "pinnedByUid" to uid,
                    "pinnedByHandle" to cleanHandle,
                    "pinnedByDisplayName" to cleanDisplayName,
                    "pinnedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "pinned" to false,
                    "pinnedByUid" to "",
                    "pinnedByHandle" to "",
                    "pinnedByDisplayName" to "",
                    "pinnedAt" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }

            db.collection("rooms")
                .document(room.id)
                .collection("messages")
                .document(message.id)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(
        roomId: String,
        message: ChatMessage,
        allowModeration: Boolean = false
    ): Result<Unit> {
        val path = "rooms/$roomId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            check(message.senderId == uid || allowModeration) { "يمكنك حذف رسائلك الخاصة فقط" }
            if (message.mediaUrl.isNotBlank()) {
                runCatching {
                    storage.getReferenceFromUrl(message.mediaUrl).delete().await()
                }
            }
            db.collection("rooms").document(roomId)
                .collection("messages").document(message.id)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMessageReaction(
        roomId: String,
        message: ChatMessage,
        emoji: String
    ): Result<Unit> {
        val path = "rooms/$roomId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            require(emoji in ChatMessage.REACTION_EMOJIS) { "رمز التفاعل غير مدعوم" }
            val currentEmoji = message.reactions[uid]
            if (currentEmoji == null && message.reactions.size >= 50) {
                return Result.failure(IllegalStateException("وصلت الرسالة إلى الحد الأقصى للتفاعلات"))
            }
            val targetValue: Any = if (currentEmoji == emoji) FieldValue.delete() else emoji
            db.collection("rooms").document(roomId)
                .collection("messages").document(message.id)
                .update(
                    FieldPath.of("reactions", uid), targetValue,
                    FieldPath.of("updatedAt"), FieldValue.serverTimestamp()
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markMessagesDeliveredOrRead(
        roomId: String,
        messages: List<ChatMessage>,
        readReceiptsEnabled: Boolean
    ): Result<Unit> {
        val path = "rooms/$roomId/messages"
        return try {
            val uid = requireUserId()
            val toUpdate = messages.filter { msg ->
                if (msg.id.isBlank() || msg.senderId == uid) {
                    false
                } else {
                    val canFitInReadByUids = uid in msg.readByUids || msg.readByUids.size < 50
                    if (!canFitInReadByUids) {
                        false
                    } else {
                        val needsReadByUid = uid !in msg.readByUids
                        val needsReadTimestamp = readReceiptsEnabled &&
                            uid !in msg.readReceipts &&
                            msg.readReceipts.size < 50
                        val needsAutoDeleteStart = msg.autoDeleteAfterReadSeconds > 0L &&
                            msg.autoDeleteAt == null
                        needsReadByUid || needsReadTimestamp || needsAutoDeleteStart
                    }
                }
            }

            if (toUpdate.isEmpty()) return Result.success(Unit)

            toUpdate.chunked(400).forEach { chunk ->
                val batch = db.batch()
                val perMessageUpdates = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()
                chunk.forEach { msg ->
                    val ref = db.collection("rooms").document(roomId)
                        .collection("messages").document(msg.id)
                    val updatedReaders = if (uid in msg.readByUids) {
                        msg.readByUids
                    } else {
                        (msg.readByUids + uid).distinct().take(50)
                    }
                    val shouldRecordRead = readReceiptsEnabled &&
                        (uid in msg.readReceipts || msg.readReceipts.size < 50)
                    val targetStatus = if (shouldRecordRead ||
                        msg.parsedDeliveryStatus == DeliveryStatus.READ ||
                        msg.autoDeleteAfterReadSeconds > 0L
                    ) {
                        DeliveryStatus.READ.wireValue
                    } else {
                        DeliveryStatus.DELIVERED.wireValue
                    }
                    val updates = linkedMapOf<String, Any>(
                        "readByUids" to updatedReaders,
                        "deliveryStatus" to targetStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (shouldRecordRead && uid !in msg.readReceipts) {
                        updates["readReceipts.$uid"] = FieldValue.serverTimestamp()
                    }
                    if (targetStatus == DeliveryStatus.READ.wireValue &&
                        msg.autoDeleteAfterReadSeconds > 0L &&
                        msg.autoDeleteAt == null
                    ) {
                        val baseReadMillis = maxOf(
                            System.currentTimeMillis(),
                            msg.createdAt?.toDate()?.time ?: 0L
                        )
                        val deleteAtMillis = baseReadMillis + (msg.autoDeleteAfterReadSeconds * 1000L)
                        updates["autoDeleteAt"] = Timestamp(Date(deleteAtMillis))
                    }
                    perMessageUpdates.add(ref to updates)
                    batch.update(ref, updates)
                }
                try {
                    batch.commit().await()
                } catch (batchError: FirebaseFirestoreException) {
                    if (batchError.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                        perMessageUpdates.forEach { (ref, updates) ->
                            try {
                                ref.update(updates).await()
                            } catch (singleError: FirebaseFirestoreException) {
                                if (singleError.code != FirebaseFirestoreException.Code.NOT_FOUND) {
                                    throw singleError
                                }
                            }
                        }
                    } else {
                        throw batchError
                    }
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

    suspend fun fetchUserProfilesByIds(userIds: Collection<String>): Result<Map<String, UserAccount>> {
        val validIds = userIds
            .map { it.trim() }
            .filter { it.isNotBlank() && USER_ID_REGEX.matches(it) }
            .distinct()
        if (validIds.isEmpty()) return Result.success(emptyMap())

        return try {
            requireUserId()
            val resolved = coroutineScope {
                validIds.map { uid ->
                    async {
                        val path = "users/$uid"
                        try {
                            val snapshot = db.collection("users").document(uid).get().await()
                            if (snapshot.exists()) {
                                val account = snapshot.toObject(
                                    UserAccount::class.java,
                                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                )
                                account?.let { uid to it }
                            } else {
                                null
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            handleFirestoreError(e, OperationType.GET, path)
                            null
                        }
                    }
                }.awaitAll().filterNotNull().toMap()
            }
            Result.success(resolved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users")
            Result.failure(e)
        }
    }

    // --- Blocked Users & Direct Chat Requests ---

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/blocked_users"
        emitAll(
            db.collection("users").document(userId).collection("blocked_users")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeIncomingChatRequests(userId: String): Flow<List<ChatRequest>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "chat_requests"
        emitAll(
            db.collection("chat_requests")
                .whereEqualTo("receiverId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeOutgoingChatRequests(userId: String): Flow<List<ChatRequest>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "chat_requests"
        emitAll(
            db.collection("chat_requests")
                .whereEqualTo("senderId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun fetchUserProfileByHandle(rawHandle: String): Result<UserAccount?> {
        val cleanHandle = rawHandle.trim().removePrefix("@").lowercase()
        var path = "usernames/$cleanHandle"
        return try {
            requireUserId()
            require(HANDLE_REGEX.matches(cleanHandle)) {
                "يرجى إدخال اسم مستخدم صحيح (3-24 حرفاً إنجليزياً أو أرقاماً أو _)"
            }
            val claimSnap = db.collection("usernames").document(cleanHandle).get().await()
            if (!claimSnap.exists()) {
                return Result.success(null)
            }
            val targetUid = claimSnap.getString("userId")?.takeIf { it.isNotBlank() }
                ?: return Result.success(null)
            val fallbackName = claimSnap.getString("displayName")?.takeIf { it.isNotBlank() } ?: "@$cleanHandle"
            val fallbackColor = claimSnap.getString("avatarColor")?.takeIf { HEX_COLOR_REGEX.matches(it) } ?: "#00BFA6"

            path = "users/$targetUid"
            val userSnap = db.collection("users").document(targetUid).get().await()
            val account = if (userSnap.exists()) {
                userSnap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                UserAccount(
                    id = targetUid,
                    userId = targetUid,
                    handle = cleanHandle,
                    displayName = fallbackName,
                    avatarColor = fallbackColor
                )
            }
            Result.success(account)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun blockUser(
        targetUserId: String,
        targetHandle: String,
        targetDisplayName: String,
        targetAvatarColor: String
    ): Result<Unit> {
        val cleanTargetUid = targetUserId.trim()
        val cleanHandle = targetHandle.trim().removePrefix("@").lowercase().take(24)
            .takeIf { HANDLE_REGEX.matches(it) } ?: "user"
        val cleanName = targetDisplayName.trim().take(50).ifEmpty { "@$cleanHandle" }
        val cleanColor = targetAvatarColor.trim().takeIf { HEX_COLOR_REGEX.matches(it) } ?: "#00BFA6"
        var path = "users/$cleanTargetUid"
        return try {
            val uid = requireUserId()
            require(USER_ID_REGEX.matches(cleanTargetUid) && cleanTargetUid != uid) {
                "لا يمكن حظر هذا الحساب"
            }

            val blockRef = db.collection("users").document(uid)
                .collection("blocked_users").document(cleanTargetUid)
            val auditRef = db.collection("users").document(uid)
                .collection("audit_logs").document()
            path = blockRef.path

            val batch = db.batch()
            batch.set(
                blockRef,
                mapOf(
                    "userId" to uid,
                    "blockedUserId" to cleanTargetUid,
                    "blockedHandle" to cleanHandle,
                    "blockedDisplayName" to cleanName,
                    "blockedAvatarColor" to cleanColor,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "USER_BLOCKED",
                    "details" to "تم حظر المستخدم @$cleanHandle وإخفاء رسائله".take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            // Best-effort cleanup: decline any pending incoming chat requests from the blocked user
            runCatching {
                val pendingFromBlocked = db.collection("chat_requests")
                    .whereEqualTo("receiverId", uid)
                    .get()
                    .await()
                    .documents
                    .filter { doc ->
                        doc.getString("senderId") == cleanTargetUid &&
                            doc.getString("status") == ChatRequestStatus.PENDING.wireValue
                    }
                if (pendingFromBlocked.isNotEmpty()) {
                    val reqBatch = db.batch()
                    pendingFromBlocked.forEach { doc ->
                        reqBatch.update(
                            doc.reference,
                            mapOf(
                                "status" to ChatRequestStatus.DECLINED.wireValue,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    reqBatch.commit().await()
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUserId: String, targetHandle: String): Result<Unit> {
        val cleanTargetUid = targetUserId.trim()
        val cleanHandle = targetHandle.trim().removePrefix("@").lowercase()
        var path = "users/$cleanTargetUid"
        return try {
            val uid = requireUserId()
            require(USER_ID_REGEX.matches(cleanTargetUid)) { "معرّف غير صالح" }
            val blockRef = db.collection("users").document(uid)
                .collection("blocked_users").document(cleanTargetUid)
            val auditRef = db.collection("users").document(uid)
                .collection("audit_logs").document()
            path = blockRef.path

            val batch = db.batch()
            batch.delete(blockRef)
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "USER_UNBLOCKED",
                    "details" to "تم إلغاء حظر المستخدم @$cleanHandle".take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun sendChatRequest(
        sender: UserAccount,
        targetUserId: String,
        targetHandle: String,
        targetDisplayName: String,
        rawNote: String = ""
    ): Result<Unit> {
        val cleanTargetUid = targetUserId.trim()
        val cleanTargetHandle = targetHandle.trim().removePrefix("@").lowercase().take(24)
            .takeIf { HANDLE_REGEX.matches(it) } ?: "user"
        val cleanTargetName = targetDisplayName.trim().take(50).ifEmpty { "@$cleanTargetHandle" }
        val note = rawNote.trim().take(200)
        var path = "chat_requests"
        return try {
            val uid = requireUserId()
            check(uid == sender.userId) { "تبدلت الجلسة، يرجى المحاولة مجدداً." }
            require(USER_ID_REGEX.matches(cleanTargetUid) && cleanTargetUid != uid) {
                "لا يمكنك إرسال طلب دردشة إلى نفسك"
            }

            val blockedByMe = db.collection("users").document(uid)
                .collection("blocked_users").document(cleanTargetUid).get().await()
            if (blockedByMe.exists()) {
                return Result.failure(IllegalStateException("لا يمكنك إرسال طلب دردشة لمستخدم قمت بحظره"))
            }

            val existingPending = db.collection("chat_requests")
                .whereEqualTo("senderId", uid)
                .get()
                .await()
                .documents
                .any { doc ->
                    doc.getString("receiverId") == cleanTargetUid &&
                        doc.getString("status") == ChatRequestStatus.PENDING.wireValue
                }
            if (existingPending) {
                return Result.failure(IllegalStateException("يوجد طلب دردشة قيد الانتظار بالفعل لهذا المستخدم"))
            }

            val reqRef = db.collection("chat_requests").document()
            path = reqRef.path
            reqRef.set(
                mapOf(
                    "senderId" to uid,
                    "senderHandle" to sender.handle,
                    "senderDisplayName" to sender.displayName,
                    "senderAvatarColor" to sender.avatarColor,
                    "receiverId" to cleanTargetUid,
                    "receiverHandle" to cleanTargetHandle,
                    "receiverDisplayName" to cleanTargetName,
                    "message" to note,
                    "status" to ChatRequestStatus.PENDING.wireValue,
                    "roomId" to "",
                    "inviteCode" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            handleFirestoreError(e, OperationType.CREATE, path)
            val friendly = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                IllegalStateException("تعذر إرسال طلب الدردشة لأن هذا المستخدم قام بحظرك")
            } else {
                e
            }
            Result.failure(friendly)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendChatRequestByHandle(
        sender: UserAccount,
        rawHandle: String,
        rawNote: String = ""
    ): Result<String> {
        return try {
            val targetAccount = fetchUserProfileByHandle(rawHandle).getOrThrow()
                ?: return Result.failure(IllegalArgumentException("لم يتم العثور على مستخدم بهذا المعرّف"))
            sendChatRequest(
                sender = sender,
                targetUserId = targetAccount.userId,
                targetHandle = targetAccount.handle,
                targetDisplayName = targetAccount.displayName,
                rawNote = rawNote
            ).getOrThrow()
            Result.success(targetAccount.displayName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun respondToChatRequest(
        request: ChatRequest,
        accept: Boolean,
        receiverAccount: UserAccount
    ): Result<String?> {
        val path = "chat_requests/${request.id}"
        return try {
            val uid = requireUserId()
            check(request.receiverId == uid) { "غير مصرح بالرد على هذا الطلب" }
            val reqRef = db.collection("chat_requests").document(request.id)

            if (!accept) {
                reqRef.update(
                    mapOf(
                        "status" to ChatRequestStatus.DECLINED.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(null)
            }

            val blockedCheck = db.collection("users").document(uid)
                .collection("blocked_users").document(request.senderId).get().await()
            if (blockedCheck.exists()) {
                reqRef.update(
                    mapOf(
                        "status" to ChatRequestStatus.DECLINED.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.failure(IllegalStateException("لا يمكن قبول طلب من مستخدم محظور"))
            }

            if (request.roomId.isNotBlank() && INVITE_CODE_REGEX.matches(request.inviteCode)) {
                val roomSnap = db.collection("rooms").document(request.roomId).get().await()
                if (roomSnap.exists()) {
                    val members = (roomSnap.get("memberUids") as? List<*>)
                        ?.mapNotNull { it as? String }
                        .orEmpty()
                    if (uid !in members) {
                        joinPrivateRoomByInviteCode(request.inviteCode).getOrThrow()
                    }
                    reqRef.update(
                        mapOf(
                            "status" to ChatRequestStatus.ACCEPTED.wireValue,
                            "roomId" to request.roomId,
                            "inviteCode" to request.inviteCode,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    return Result.success(request.roomId)
                }
            }

            val roomRef = db.collection("rooms").document()
            val inviteCode = generateInviteCode()
            val roomName = "${receiverAccount.displayName} و ${request.senderDisplayName}".take(60)
            val inviteRef = db.collection("room_invites").document(inviteCode)

            val batch = db.batch()
            batch.set(
                roomRef,
                mapOf(
                    "ownerId" to uid,
                    "ownerHandle" to receiverAccount.handle,
                    "name" to roomName,
                    "topic" to "محادثة مباشرة",
                    "visibility" to RoomVisibility.PRIVATE.wireValue,
                    "inviteCode" to inviteCode,
                    "accentColor" to receiverAccount.avatarColor,
                    "memberUids" to listOf(uid),
                    "moderatorUids" to emptyList<String>(),
                    "memberCount" to 1,
                    "lastMessagePreview" to "تم قبول طلب الدردشة",
                    "lastSenderHandle" to receiverAccount.handle,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                inviteRef,
                mapOf(
                    "roomId" to roomRef.id,
                    "ownerId" to uid,
                    "roomName" to roomName,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                reqRef,
                mapOf(
                    "status" to ChatRequestStatus.ACCEPTED.wireValue,
                    "roomId" to roomRef.id,
                    "inviteCode" to inviteCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(roomRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelOutgoingChatRequest(requestId: String): Result<Unit> {
        val path = "chat_requests/$requestId"
        return try {
            requireUserId()
            db.collection("chat_requests").document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- User Directory Search & Friends List ---

    private fun currentNormalizedAuthEmail(): String =
        auth.currentUser?.email?.trim()?.lowercase()?.take(160).orEmpty()

    suspend fun syncCurrentUserDirectory(account: UserAccount): Result<Unit> {
        val path = "user_directory/${account.userId}"
        return try {
            val uid = requireUserId()
            if (uid != account.userId || !HANDLE_REGEX.matches(account.handle)) {
                return Result.success(Unit)
            }
            val displayName = account.displayName.trim().take(50).ifEmpty { account.handle }
            val bio = account.bio.trim().take(200)
            val color = account.avatarColor.takeIf { HEX_COLOR_REGEX.matches(it) } ?: "#00BFA6"
            val email = currentNormalizedAuthEmail()

            db.collection("user_directory").document(uid)
                .set(
                    mapOf(
                        "userId" to uid,
                        "handle" to account.handle,
                        "displayName" to displayName,
                        "displayNameLower" to displayName.lowercase(),
                        "email" to email,
                        "bio" to bio,
                        "avatarColor" to color,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserDirectory(): Flow<List<UserDirectoryEntry>> = flow {
        val uid = requireUserId()
        val path = "user_directory"
        emitAll(
            db.collection("user_directory")
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UserDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.userId.isNotBlank() && it.userId != uid }
                        .sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeFriends(userId: String): Flow<List<FriendEntry>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/friends"
        emitAll(
            db.collection("users").document(userId).collection("friends")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(FriendEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.friendDisplayName.lowercase() }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun searchUsersByNameOrEmail(rawQuery: String): Result<List<UserDirectoryEntry>> {
        val query = rawQuery.trim()
        val path = "user_directory"
        return try {
            val uid = requireUserId()
            if (query.isEmpty()) {
                return Result.success(emptyList())
            }
            val needle = query.lowercase()
            val handleCandidate = needle.removePrefix("@")

            val matchesByUid = LinkedHashMap<String, UserDirectoryEntry>()

            // 1. Exact email lookup (fast indexed query even on large directories)
            if (needle.contains("@") && !needle.startsWith("@")) {
                val byEmailSnap = db.collection("user_directory")
                    .whereEqualTo("email", needle)
                    .limit(10)
                    .get()
                    .await()
                byEmailSnap.toObjects(UserDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.userId.isNotBlank() && it.userId != uid }
                    .forEach { matchesByUid[it.userId] = it }
            }

            // 2. General directory scan (covers partial name, email substring, or handle matches)
            val directorySnap = db.collection("user_directory")
                .limit(100)
                .get()
                .await()
            directorySnap.toObjects(UserDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { entry ->
                    entry.userId.isNotBlank() && entry.userId != uid && (
                        entry.displayNameLower.contains(needle) ||
                            entry.displayName.contains(query, ignoreCase = true) ||
                            (entry.email.isNotBlank() && entry.email.contains(needle)) ||
                            entry.handle.contains(handleCandidate)
                        )
                }
                .forEach { entry ->
                    matchesByUid.putIfAbsent(entry.userId, entry)
                }

            // 3. Fallback handle lookup in /usernames for legacy users without a directory doc yet
            if (HANDLE_REGEX.matches(handleCandidate) &&
                matchesByUid.values.none { it.handle == handleCandidate }
            ) {
                val claimSnap = db.collection("usernames").document(handleCandidate).get().await()
                if (claimSnap.exists()) {
                    val targetUid = claimSnap.getString("userId").orEmpty()
                    if (targetUid.isNotBlank() && targetUid != uid && targetUid !in matchesByUid) {
                        val accountSnap = db.collection("users").document(targetUid).get().await()
                        val displayName = accountSnap.getString("displayName")
                            ?: claimSnap.getString("displayName")
                            ?: "@$handleCandidate"
                        val bio = accountSnap.getString("bio").orEmpty()
                        val color = accountSnap.getString("avatarColor")
                            ?: claimSnap.getString("avatarColor")
                            ?: "#00BFA6"
                        matchesByUid[targetUid] = UserDirectoryEntry(
                            id = targetUid,
                            userId = targetUid,
                            handle = handleCandidate,
                            displayName = displayName,
                            displayNameLower = displayName.lowercase(),
                            email = "",
                            bio = bio,
                            avatarColor = color
                        )
                    }
                }
            }

            val sorted = matchesByUid.values.sortedWith(
                compareByDescending<UserDirectoryEntry> {
                    it.email == needle || it.handle == handleCandidate || it.displayNameLower == needle
                }.thenBy { it.displayNameLower }
            )
            Result.success(sorted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun addFriend(target: UserDirectoryEntry): Result<Unit> {
        val cleanFriendUid = target.userId.trim()
        val cleanHandle = target.handle.trim().removePrefix("@").lowercase().take(24)
            .takeIf { HANDLE_REGEX.matches(it) } ?: "user"
        val cleanName = target.displayName.trim().take(50).ifEmpty { "@$cleanHandle" }
        val cleanEmail = target.email.trim().lowercase().take(160)
        val cleanColor = target.avatarColor.trim().takeIf { HEX_COLOR_REGEX.matches(it) } ?: "#00BFA6"
        var path = "users/$cleanFriendUid"
        return try {
            val uid = requireUserId()
            require(USER_ID_REGEX.matches(cleanFriendUid) && cleanFriendUid != uid) {
                "لا يمكن إضافة هذا الحساب لقائمة الأصدقاء"
            }

            val blockedCheck = db.collection("users").document(uid)
                .collection("blocked_users").document(cleanFriendUid).get().await()
            if (blockedCheck.exists()) {
                return Result.failure(IllegalStateException("لا يمكن إضافة مستخدم محظور إلى قائمة الأصدقاء"))
            }

            val friendRef = db.collection("users").document(uid)
                .collection("friends").document(cleanFriendUid)
            val auditRef = db.collection("users").document(uid)
                .collection("audit_logs").document()
            path = friendRef.path

            val batch = db.batch()
            batch.set(
                friendRef,
                mapOf(
                    "userId" to uid,
                    "friendUserId" to cleanFriendUid,
                    "friendHandle" to cleanHandle,
                    "friendDisplayName" to cleanName,
                    "friendEmail" to cleanEmail,
                    "friendAvatarColor" to cleanColor,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "FRIEND_ADDED",
                    "details" to "تمت إضافة $cleanName (@$cleanHandle) إلى قائمة الأصدقاء".take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFriend(friendUserId: String, friendHandle: String): Result<Unit> {
        val cleanFriendUid = friendUserId.trim()
        val cleanHandle = friendHandle.trim().removePrefix("@").lowercase()
        var path = "users/$cleanFriendUid"
        return try {
            val uid = requireUserId()
            require(USER_ID_REGEX.matches(cleanFriendUid)) { "معرّف غير صالح" }
            val friendRef = db.collection("users").document(uid)
                .collection("friends").document(cleanFriendUid)
            val auditRef = db.collection("users").document(uid)
                .collection("audit_logs").document()
            path = friendRef.path

            val batch = db.batch()
            batch.delete(friendRef)
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "FRIEND_REMOVED",
                    "details" to "تمت إزالة @$cleanHandle من قائمة الأصدقاء".take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun startDirectChat(
        sender: UserAccount,
        target: UserDirectoryEntry
    ): Result<String> {
        val cleanTargetUid = target.userId.trim()
        val cleanTargetHandle = target.handle.trim().removePrefix("@").lowercase().take(24)
            .takeIf { HANDLE_REGEX.matches(it) } ?: "user"
        val cleanTargetName = target.displayName.trim().take(50).ifEmpty { "@$cleanTargetHandle" }
        var path = "rooms"
        return try {
            val uid = requireUserId()
            check(uid == sender.userId) { "تبدلت الجلسة، يرجى إعادة المحاولة." }
            require(USER_ID_REGEX.matches(cleanTargetUid) && cleanTargetUid != uid) {
                "لا يمكنك بدء محادثة مع نفسك"
            }

            val blockedByMe = db.collection("users").document(uid)
                .collection("blocked_users").document(cleanTargetUid).get().await()
            if (blockedByMe.exists()) {
                return Result.failure(IllegalStateException("لا يمكنك بدء محادثة مع مستخدم قمت بحظره"))
            }

            // 1. Reuse existing 1-on-1 private chat room if both users are already members
            val myRooms = db.collection("rooms")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
                .toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val existingDirectRoom = myRooms.firstOrNull { room ->
                room.roomVisibility == RoomVisibility.PRIVATE &&
                    cleanTargetUid in room.memberUids &&
                    room.memberUids.size <= 2
            }
            if (existingDirectRoom != null) {
                return Result.success(existingDirectRoom.id)
            }

            // 2. If the target already sent a pending request to us, accept & enter it
            val incomingFromTarget = db.collection("chat_requests")
                .whereEqualTo("receiverId", uid)
                .get()
                .await()
                .toObjects(ChatRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .firstOrNull { req ->
                    req.senderId == cleanTargetUid && req.parsedStatus == ChatRequestStatus.PENDING
                }
            if (incomingFromTarget != null) {
                val joinedRoomId = respondToChatRequest(
                    request = incomingFromTarget,
                    accept = true,
                    receiverAccount = sender
                ).getOrThrow()
                if (!joinedRoomId.isNullOrBlank()) {
                    return Result.success(joinedRoomId)
                }
            }

            // 3. Check outgoing requests already linked to a room
            val existingOutgoing = db.collection("chat_requests")
                .whereEqualTo("senderId", uid)
                .get()
                .await()
                .toObjects(ChatRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .firstOrNull { req ->
                    req.receiverId == cleanTargetUid &&
                        req.parsedStatus != ChatRequestStatus.DECLINED &&
                        req.roomId.isNotBlank()
                }
            if (existingOutgoing != null) {
                val linkedRoomSnap = db.collection("rooms").document(existingOutgoing.roomId).get().await()
                if (linkedRoomSnap.exists()) {
                    return Result.success(existingOutgoing.roomId)
                }
            }

            // 4. Create a dedicated private DM room + invite + direct request so sender enters immediately
            val roomRef = db.collection("rooms").document()
            val inviteCode = generateInviteCode()
            val roomName = "${sender.displayName} و $cleanTargetName".take(60)
            val inviteRef = db.collection("room_invites").document(inviteCode)
            val reqRef = db.collection("chat_requests").document()
            val auditRef = db.collection("users").document(uid)
                .collection("audit_logs").document()
            path = roomRef.path

            val batch = db.batch()
            batch.set(
                roomRef,
                mapOf(
                    "ownerId" to uid,
                    "ownerHandle" to sender.handle,
                    "name" to roomName,
                    "topic" to "محادثة مباشرة",
                    "visibility" to RoomVisibility.PRIVATE.wireValue,
                    "inviteCode" to inviteCode,
                    "accentColor" to sender.avatarColor,
                    "memberUids" to listOf(uid),
                    "moderatorUids" to emptyList<String>(),
                    "memberCount" to 1,
                    "readOnly" to false,
                    "lastMessagePreview" to "تم إنشاء محادثة جديدة",
                    "lastSenderHandle" to sender.handle,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                inviteRef,
                mapOf(
                    "roomId" to roomRef.id,
                    "ownerId" to uid,
                    "roomName" to roomName,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                reqRef,
                mapOf(
                    "senderId" to uid,
                    "senderHandle" to sender.handle,
                    "senderDisplayName" to sender.displayName,
                    "senderAvatarColor" to sender.avatarColor,
                    "receiverId" to cleanTargetUid,
                    "receiverHandle" to cleanTargetHandle,
                    "receiverDisplayName" to cleanTargetName,
                    "message" to "دعوة لبدء محادثة مباشرة",
                    "status" to ChatRequestStatus.PENDING.wireValue,
                    "roomId" to roomRef.id,
                    "inviteCode" to inviteCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                auditRef,
                mapOf(
                    "userId" to uid,
                    "action" to "ROOM_CREATED",
                    "details" to "تم بدء محادثة جديدة مع @$cleanTargetHandle".take(200),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(roomRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            handleFirestoreError(e, OperationType.CREATE, path)
            val friendly = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                IllegalStateException("تعذر بدء المحادثة لأن هذا المستخدم قام بحظرك")
            } else {
                e
            }
            Result.failure(friendly)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    companion object {
        const val DEFAULT_MESSAGE_PAGE_SIZE = 25
        val HANDLE_REGEX = Regex("^[a-z0-9_]{3,24}$")
        val USER_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
        val INVITE_CODE_REGEX = Regex("^[A-Z0-9]{8}$")
        val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        fun generateInviteCode(): String = buildString {
            repeat(8) {
                append(CODE_ALPHABET.random())
            }
        }
    }
}
