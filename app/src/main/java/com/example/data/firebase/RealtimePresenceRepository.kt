package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.UserPresence
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.google.firebase.database.database
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

enum class PresenceConnectionStatus {
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
    UNAVAILABLE
}

class RealtimePresenceRepository(
    private val context: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val database: FirebaseDatabase? by lazy { resolveDatabase(context.applicationContext) }
    private val _connectionStatus = MutableStateFlow(PresenceConnectionStatus.CONNECTING)
    val connectionStatus: StateFlow<PresenceConnectionStatus> = _connectionStatus.asStateFlow()

    private var activeConnectionRef: DatabaseReference? = null
    private var activeConnectionListener: ValueEventListener? = null
    private var activeAuthStateListener: FirebaseAuth.AuthStateListener? = null
    private var trackedUid: String? = null
    private var activeRoomId: String? = null

    fun startTracking(userId: String) {
        if (userId.isBlank() || auth.currentUser?.uid != userId) return
        val db = database
        if (db == null) {
            _connectionStatus.value = PresenceConnectionStatus.UNAVAILABLE
            return
        }

        if (trackedUid == userId && activeConnectionListener != null) {
            markOnline(userId)
            return
        }

        stopTracking(trackedUid.orEmpty(), markOffline = false)
        trackedUid = userId
        _connectionStatus.value = PresenceConnectionStatus.CONNECTING

        val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            if (firebaseAuth.currentUser?.uid != userId) {
                stopTracking(userId, markOffline = false)
                _connectionStatus.value = PresenceConnectionStatus.DISCONNECTED
            }
        }
        auth.addAuthStateListener(authListener)
        activeAuthStateListener = authListener

        runCatching {
            val connectedRef = db.getReference(".info/connected")
            val userPresenceRef = db.getReference("presence").child(userId)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val connected = snapshot.getValue(Boolean::class.java) == true
                    if (!connected) {
                        _connectionStatus.value = PresenceConnectionStatus.DISCONNECTED
                        return
                    }
                    if (auth.currentUser?.uid != userId) return

                    _connectionStatus.value = PresenceConnectionStatus.CONNECTED
                    val currentRoom = activeRoomId.orEmpty()

                    userPresenceRef.onDisconnect().setValue(
                        mapOf(
                            "online" to false,
                            "lastSeen" to ServerValue.TIMESTAMP,
                            "activeRoomId" to ""
                        )
                    )
                    userPresenceRef.setValue(
                        mapOf(
                            "online" to true,
                            "lastSeen" to ServerValue.TIMESTAMP,
                            "activeRoomId" to currentRoom
                        )
                    )

                    if (currentRoom.isNotBlank()) {
                        val roomUserRef = db.getReference("room_presence").child(currentRoom).child(userId)
                        roomUserRef.onDisconnect().removeValue()
                        roomUserRef.setValue(
                            mapOf(
                                "online" to true,
                                "lastSeen" to ServerValue.TIMESTAMP
                            )
                        )
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "RTDB .info/connected cancelled: ${error.message}")
                    _connectionStatus.value = PresenceConnectionStatus.UNAVAILABLE
                }
            }
            connectedRef.addValueEventListener(listener)
            activeConnectionRef = connectedRef
            activeConnectionListener = listener
        }.onFailure { err ->
            Log.w(TAG, "Unable to attach RTDB presence listener: ${err.localizedMessage}")
            _connectionStatus.value = PresenceConnectionStatus.UNAVAILABLE
        }
    }

    fun enterRoom(userId: String, roomId: String) {
        if (userId.isBlank() || roomId.isBlank() || auth.currentUser?.uid != userId) return
        val db = database ?: return

        val previousRoom = activeRoomId
        if (!previousRoom.isNullOrBlank() && previousRoom != roomId) {
            clearRoomPresenceNode(db, previousRoom, userId)
        }
        activeRoomId = roomId

        if (trackedUid != userId || activeConnectionListener == null) {
            startTracking(userId)
        }

        runCatching {
            val roomUserRef = db.getReference("room_presence").child(roomId).child(userId)
            roomUserRef.onDisconnect().removeValue()
            roomUserRef.setValue(
                mapOf(
                    "online" to true,
                    "lastSeen" to ServerValue.TIMESTAMP
                )
            )

            val userPresenceRef = db.getReference("presence").child(userId)
            userPresenceRef.onDisconnect().setValue(
                mapOf(
                    "online" to false,
                    "lastSeen" to ServerValue.TIMESTAMP,
                    "activeRoomId" to ""
                )
            )
            userPresenceRef.setValue(
                mapOf(
                    "online" to true,
                    "lastSeen" to ServerValue.TIMESTAMP,
                    "activeRoomId" to roomId
                )
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to update room RTDB presence: ${err.localizedMessage}")
        }
    }

    fun leaveRoom(userId: String, roomId: String) {
        if (userId.isBlank() || roomId.isBlank()) return
        val db = database ?: return
        if (activeRoomId == roomId) {
            activeRoomId = null
        }
        if (auth.currentUser?.uid != userId) return

        clearRoomPresenceNode(db, roomId, userId)
        runCatching {
            db.getReference("presence").child(userId).setValue(
                mapOf(
                    "online" to true,
                    "lastSeen" to ServerValue.TIMESTAMP,
                    "activeRoomId" to ""
                )
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to clear activeRoomId on leave: ${err.localizedMessage}")
        }
    }

    fun markOnline(userId: String) {
        if (userId.isBlank() || auth.currentUser?.uid != userId) return
        val db = database ?: return
        val currentRoom = activeRoomId.orEmpty()
        runCatching {
            val userPresenceRef = db.getReference("presence").child(userId)
            userPresenceRef.onDisconnect().setValue(
                mapOf(
                    "online" to false,
                    "lastSeen" to ServerValue.TIMESTAMP,
                    "activeRoomId" to ""
                )
            )
            userPresenceRef.setValue(
                mapOf(
                    "online" to true,
                    "lastSeen" to ServerValue.TIMESTAMP,
                    "activeRoomId" to currentRoom
                )
            )
            if (currentRoom.isNotBlank()) {
                val roomUserRef = db.getReference("room_presence").child(currentRoom).child(userId)
                roomUserRef.onDisconnect().removeValue()
                roomUserRef.setValue(
                    mapOf(
                        "online" to true,
                        "lastSeen" to ServerValue.TIMESTAMP
                    )
                )
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to mark user online: ${err.localizedMessage}")
        }
    }

    fun markOffline(userId: String) {
        if (userId.isBlank() || auth.currentUser?.uid != userId) return
        val db = database ?: return
        val currentRoom = activeRoomId
        if (!currentRoom.isNullOrBlank()) {
            clearRoomPresenceNode(db, currentRoom, userId)
        }
        runCatching {
            db.getReference("presence").child(userId).setValue(
                mapOf(
                    "online" to false,
                    "lastSeen" to ServerValue.TIMESTAMP,
                    "activeRoomId" to ""
                )
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to mark user offline: ${err.localizedMessage}")
        }
    }

    suspend fun stopTrackingAndAwaitOffline(userId: String) {
        val db = database
        val currentRoom = activeRoomId
        activeRoomId = null
        if (db != null && userId.isNotBlank() && auth.currentUser?.uid == userId) {
            withTimeoutOrNull(1500L) {
                if (!currentRoom.isNullOrBlank()) {
                    runCatching {
                        val roomRef = db.getReference("room_presence").child(currentRoom).child(userId)
                        roomRef.onDisconnect().cancel().await()
                        roomRef.removeValue().await()
                    }
                }
                runCatching {
                    val userRef = db.getReference("presence").child(userId)
                    userRef.onDisconnect().cancel().await()
                    userRef.setValue(
                        mapOf(
                            "online" to false,
                            "lastSeen" to ServerValue.TIMESTAMP,
                            "activeRoomId" to ""
                        )
                    ).await()
                }
            }
        }
        stopTracking(userId, markOffline = false)
    }

    fun stopTracking(userId: String, markOffline: Boolean) {
        if (markOffline && userId.isNotBlank()) {
            markOffline(userId)
        }
        val authListener = activeAuthStateListener
        if (authListener != null) {
            runCatching { auth.removeAuthStateListener(authListener) }
        }
        activeAuthStateListener = null
        val ref = activeConnectionRef
        val listener = activeConnectionListener
        if (ref != null && listener != null) {
            runCatching { ref.removeEventListener(listener) }
        }
        activeConnectionRef = null
        activeConnectionListener = null
        if (trackedUid == userId) {
            trackedUid = null
        }
        activeRoomId = null
    }

    fun observeAllPresence(currentUserId: String): Flow<Map<String, UserPresence>> {
        if (currentUserId.isBlank()) return flowOf(emptyMap())
        val db = database ?: return flowOf(emptyMap())

        return callbackFlow {
            if (auth.currentUser?.uid != currentUserId) {
                trySend(emptyMap())
                close()
                return@callbackFlow
            }

            val presenceRef = db.getReference("presence")
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val map = buildMap {
                        for (child in snapshot.children) {
                            val uid = child.key ?: continue
                            val online = child.child("online").getValue(Boolean::class.java) == true
                            val lastSeen = (child.child("lastSeen").value as? Number)?.toLong() ?: 0L
                            val roomId = child.child("activeRoomId").getValue(String::class.java).orEmpty()
                            put(
                                uid,
                                UserPresence(
                                    userId = uid,
                                    online = online,
                                    lastSeenMillis = lastSeen,
                                    activeRoomId = roomId
                                )
                            )
                        }
                    }
                    trySend(map)
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "RTDB presence observation cancelled: ${error.message}")
                    trySend(emptyMap())
                }
            }

            val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                if (firebaseAuth.currentUser?.uid != currentUserId) {
                    trySend(emptyMap())
                }
            }
            auth.addAuthStateListener(authListener)
            presenceRef.addValueEventListener(listener)
            awaitClose {
                runCatching { auth.removeAuthStateListener(authListener) }
                runCatching { presenceRef.removeEventListener(listener) }
            }
        }
    }

    fun observeRoomPresence(roomId: String, currentUserId: String): Flow<Map<String, UserPresence>> {
        if (roomId.isBlank() || currentUserId.isBlank()) return flowOf(emptyMap())
        val db = database ?: return flowOf(emptyMap())

        return callbackFlow {
            if (auth.currentUser?.uid != currentUserId) {
                trySend(emptyMap())
                close()
                return@callbackFlow
            }

            val roomRef = db.getReference("room_presence").child(roomId)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val map = buildMap {
                        for (child in snapshot.children) {
                            val uid = child.key ?: continue
                            val online = child.child("online").getValue(Boolean::class.java) == true
                            if (!online) continue
                            val lastSeen = (child.child("lastSeen").value as? Number)?.toLong() ?: 0L
                            put(
                                uid,
                                UserPresence(
                                    userId = uid,
                                    online = true,
                                    lastSeenMillis = lastSeen,
                                    activeRoomId = roomId
                                )
                            )
                        }
                    }
                    trySend(map)
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "RTDB room_presence observation cancelled: ${error.message}")
                    trySend(emptyMap())
                }
            }

            roomRef.addValueEventListener(listener)
            awaitClose {
                runCatching { roomRef.removeEventListener(listener) }
            }
        }
    }

    private fun clearRoomPresenceNode(db: FirebaseDatabase, roomId: String, userId: String) {
        runCatching {
            val roomRef = db.getReference("room_presence").child(roomId).child(userId)
            roomRef.onDisconnect().cancel()
            roomRef.removeValue()
        }.onFailure { err ->
            Log.w(TAG, "Failed to remove room_presence node: ${err.localizedMessage}")
        }
    }

    private fun resolveDatabase(appContext: Context): FirebaseDatabase? {
        return runCatching {
            Firebase.database
        }.getOrElse {
            runCatching {
                val resId = appContext.resources.getIdentifier(
                    "firebase_database_url",
                    "string",
                    appContext.packageName
                )
                val configuredUrl = if (resId != 0) appContext.getString(resId).trim() else ""
                if (configuredUrl.startsWith("https://")) {
                    Firebase.database(configuredUrl)
                } else {
                    val projectId = appContext.getString(R.string.project_id)
                    Firebase.database("https://$projectId-default-rtdb.firebaseio.com")
                }
            }.onFailure { err ->
                Log.w(TAG, "Firebase Realtime Database not configured yet: ${err.localizedMessage}")
            }.getOrNull()
        }
    }

    companion object {
        private const val TAG = "RealtimePresenceRepo"

        @Volatile
        private var sharedInstance: RealtimePresenceRepository? = null

        fun getInstance(context: Context): RealtimePresenceRepository {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: RealtimePresenceRepository(context.applicationContext).also {
                    sharedInstance = it
                }
            }
        }
    }
}
