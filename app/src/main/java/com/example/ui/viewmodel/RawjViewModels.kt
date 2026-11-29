package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.PresenceConnectionStatus
import com.example.data.firebase.RawjChatRepository
import com.example.data.firebase.RealtimePresenceRepository
import com.example.data.model.ArchivedRoom
import com.example.data.model.AuditLog
import com.example.data.model.BlockedUser
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRequest
import com.example.data.model.ChatRequestStatus
import com.example.data.model.ChatRoom
import com.example.data.model.FriendEntry
import com.example.data.model.LinkPreview
import com.example.data.model.MediaType
import com.example.data.model.ProcessedMedia
import com.example.data.model.ReplyQuote
import com.example.data.model.ScheduledMessage
import com.example.data.model.ScheduledMessageStatus
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.model.UserDirectoryEntry
import com.example.data.model.UserPresence
import com.example.data.preferences.ChatBackgroundPreferences
import com.example.data.preferences.ChatRoomBackground
import com.example.data.preferences.SecurityPreferences
import com.example.media.ChatHistoryExporter
import com.example.media.ExportFormat
import com.example.media.GiphyApiClient
import com.example.media.GiphyGifItem
import com.example.media.GiphySearchResult
import com.example.media.LinkPreviewFetcher
import com.example.media.MediaProcessor
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val STOP_TIMEOUT_MILLIS = 5000L

internal fun <T> Flow<T>.asUiState(
    tag: String,
    fallbackMessage: String
): Flow<UiState<T>> =
    map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(tag, fallbackMessage, rootError)
            emit(UiState.Error(rootError.localizedMessage ?: fallbackMessage))
        }

sealed interface HandleCheckState {
    data object Idle : HandleCheckState
    data object Checking : HandleCheckState
    data object Available : HandleCheckState
    data object Taken : HandleCheckState
    data class Invalid(val reason: String) : HandleCheckState
}

sealed interface UserSearchUiState {
    data object Idle : UserSearchUiState
    data object Loading : UserSearchUiState
    data class Results(val query: String, val items: List<UserDirectoryEntry>) : UserSearchUiState
    data class Error(val message: String) : UserSearchUiState
}

sealed interface GiphyPickerUiState {
    data object Idle : GiphyPickerUiState
    data object Loading : GiphyPickerUiState
    data class Success(
        val items: List<GiphyGifItem>,
        val isTrending: Boolean,
        val query: String
    ) : GiphyPickerUiState
    data object MissingApiKey : GiphyPickerUiState
    data class Error(val message: String) : GiphyPickerUiState
}

class RawjSessionViewModel(
    private val repository: RawjChatRepository,
    private val securityPreferences: SecurityPreferences,
    private val currentUserId: String,
    private val backgroundPreferences: ChatBackgroundPreferences? = null
) : ViewModel() {

    private var hasSyncedDirectory = false

    val userAccountState: StateFlow<UiState<UserAccount?>> =
        repository.observeUserAccount(currentUserId)
            .onEach { account ->
                if (account != null && !hasSyncedDirectory) {
                    hasSyncedDirectory = true
                    viewModelScope.launch {
                        repository.syncCurrentUserDirectory(account)
                    }
                }
            }
            .asUiState("RawjSessionVM", "تعذر تحميل ملف الحساب")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val auditLogsState: StateFlow<UiState<List<AuditLog>>> =
        repository.observeAuditLogs(currentUserId)
            .asUiState("RawjSessionVM", "تعذر تحميل سجل الأمان")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val hasLocalPin: StateFlow<Boolean> =
        securityPreferences.hasPinFlow(currentUserId)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = false
            )

    val isBiometricLockEnabled: StateFlow<Boolean> =
        securityPreferences.isBiometricLockEnabledFlow(currentUserId)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = false
            )

    val blockedUsersState: StateFlow<UiState<List<BlockedUser>>> =
        repository.observeBlockedUsers(currentUserId)
            .asUiState("RawjSessionVM", "تعذر تحميل قائمة المحظورين")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val blockedUserIds: StateFlow<Set<String>> =
        repository.observeBlockedUsers(currentUserId)
            .map { list -> list.map { it.blockedUserId }.toSet() }
            .catch { emit(emptySet()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptySet()
            )

    val incomingChatRequestsState: StateFlow<UiState<List<ChatRequest>>> =
        repository.observeIncomingChatRequests(currentUserId)
            .asUiState("RawjSessionVM", "تعذر تحميل طلبات الدردشة الواردة")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val outgoingChatRequestsState: StateFlow<UiState<List<ChatRequest>>> =
        repository.observeOutgoingChatRequests(currentUserId)
            .asUiState("RawjSessionVM", "تعذر تحميل طلبات الدردشة الصادرة")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val friendsState: StateFlow<UiState<List<FriendEntry>>> =
        repository.observeFriends(currentUserId)
            .asUiState("RawjSessionVM", "تعذر تحميل قائمة الأصدقاء")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val friendIds: StateFlow<Set<String>> =
        repository.observeFriends(currentUserId)
            .map { list -> list.map { it.friendUserId }.toSet() }
            .catch { emit(emptySet()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptySet()
            )

    private val _userSearchQuery = MutableStateFlow("")
    val userSearchQuery: StateFlow<String> = _userSearchQuery.asStateFlow()

    private val _userSearchState = MutableStateFlow<UserSearchUiState>(UserSearchUiState.Idle)
    val userSearchState: StateFlow<UserSearchUiState> = _userSearchState.asStateFlow()

    private var userSearchJob: Job? = null

    private val _isTwoFactorUnlocked = MutableStateFlow(false)
    val isTwoFactorUnlocked: StateFlow<Boolean> = _isTwoFactorUnlocked.asStateFlow()

    private val _isBiometricUnlocked = MutableStateFlow(false)
    val isBiometricUnlocked: StateFlow<Boolean> = _isBiometricUnlocked.asStateFlow()

    private val _handleCheckState = MutableStateFlow<HandleCheckState>(HandleCheckState.Idle)
    val handleCheckState: StateFlow<HandleCheckState> = _handleCheckState.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    val globalChatBackground: StateFlow<ChatRoomBackground> =
        (backgroundPreferences?.observeGlobalBackground(currentUserId) ?: flowOf(ChatRoomBackground()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = ChatRoomBackground()
            )

    private val _isUpdatingChatBackground = MutableStateFlow(false)
    val isUpdatingChatBackground: StateFlow<Boolean> = _isUpdatingChatBackground.asStateFlow()

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun checkHandle(rawHandle: String) {
        val handle = rawHandle.trim().lowercase()
        if (handle.isEmpty()) {
            _handleCheckState.value = HandleCheckState.Idle
            return
        }
        if (!RawjChatRepository.HANDLE_REGEX.matches(handle)) {
            _handleCheckState.value = HandleCheckState.Invalid(
                "3–24 حرفاً إنجليزياً صغيراً أو أرقاماً أو _"
            )
            return
        }
        viewModelScope.launch {
            _handleCheckState.value = HandleCheckState.Checking
            repository.checkHandleAvailable(handle)
                .onSuccess { available ->
                    _handleCheckState.value = if (available) {
                        HandleCheckState.Available
                    } else {
                        HandleCheckState.Taken
                    }
                }
                .onFailure { err ->
                    _handleCheckState.value = HandleCheckState.Invalid(
                        err.localizedMessage ?: "تعذر التحقق من المعرّف"
                    )
                }
        }
    }

    fun claimUsername(
        handle: String,
        displayName: String,
        bio: String,
        avatarColor: String
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.claimUsernameAndCreateAccount(handle, displayName, bio, avatarColor)
                .onSuccess {
                    _actionMessage.value = "تم تفعيل حسابك بنجاح!"
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر إنشاء الحساب"
                }
            _isSubmitting.value = false
        }
    }

    fun updateProfile(
        currentAccount: UserAccount,
        handle: String,
        displayName: String,
        bio: String,
        avatarColor: String
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.updateProfileAndSettings(
                currentAccount = currentAccount,
                rawHandle = handle,
                rawDisplayName = displayName,
                rawBio = bio,
                avatarColor = avatarColor,
                notificationsEnabled = currentAccount.notificationsEnabled,
                readReceiptsEnabled = currentAccount.readReceiptsEnabled,
                twoFactorEnabled = currentAccount.twoFactorEnabled,
                auditDetails = "تم تحديث الملف الشخصي (@${handle.trim().lowercase()})"
            ).onSuccess {
                _actionMessage.value = "تم حفظ تغييرات الملف الشخصي"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "تعذر حفظ التغييرات"
            }
            _isSubmitting.value = false
        }
    }

    fun updatePrivacyToggle(
        currentAccount: UserAccount,
        notificationsEnabled: Boolean = currentAccount.notificationsEnabled,
        readReceiptsEnabled: Boolean = currentAccount.readReceiptsEnabled,
        twoFactorEnabled: Boolean = currentAccount.twoFactorEnabled,
        auditDetails: String
    ) {
        viewModelScope.launch {
            repository.updateProfileAndSettings(
                currentAccount = currentAccount,
                rawHandle = currentAccount.handle,
                rawDisplayName = currentAccount.displayName,
                rawBio = currentAccount.bio,
                avatarColor = currentAccount.avatarColor,
                notificationsEnabled = notificationsEnabled,
                readReceiptsEnabled = readReceiptsEnabled,
                twoFactorEnabled = twoFactorEnabled,
                auditDetails = auditDetails
            ).onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "تعذر تحديث إعدادات الأمان"
            }
        }
    }

    fun enableTwoFactorWithPin(currentAccount: UserAccount, pin: String) {
        viewModelScope.launch {
            if (pin.length != 6 || !pin.all { it.isDigit() }) {
                _actionMessage.value = "يرجى إدخال رمز تحقق مكون من 6 أرقام"
                return@launch
            }
            securityPreferences.savePin(currentUserId, pin)
            _isTwoFactorUnlocked.value = true
            updatePrivacyToggle(
                currentAccount = currentAccount,
                twoFactorEnabled = true,
                auditDetails = "تم تفعيل التحقق الثنائي"
            )
            _actionMessage.value = "تم تفعيل التحقق الثنائي بنجاح"
        }
    }

    fun disableTwoFactor(currentAccount: UserAccount) {
        viewModelScope.launch {
            securityPreferences.clearPin(currentUserId)
            _isTwoFactorUnlocked.value = true
            updatePrivacyToggle(
                currentAccount = currentAccount,
                twoFactorEnabled = false,
                auditDetails = "تم تعطيل التحقق الثنائي"
            )
            _actionMessage.value = "تم إيقاف التحقق الثنائي"
        }
    }

    fun verifyTwoFactorPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = securityPreferences.verifyPin(currentUserId, pin)
            if (ok) {
                _isTwoFactorUnlocked.value = true
            }
            onResult(ok)
        }
    }

    fun enableBiometricLock(currentAccount: UserAccount) {
        viewModelScope.launch {
            securityPreferences.setBiometricLockEnabled(currentUserId, true)
            _isBiometricUnlocked.value = true
            updatePrivacyToggle(
                currentAccount = currentAccount,
                auditDetails = "تم تفعيل حماية التطبيق بالبصمة"
            )
            _actionMessage.value = "تم تفعيل حماية التطبيق بالبصمة بنجاح"
        }
    }

    fun disableBiometricLock(currentAccount: UserAccount) {
        viewModelScope.launch {
            securityPreferences.setBiometricLockEnabled(currentUserId, false)
            _isBiometricUnlocked.value = true
            updatePrivacyToggle(
                currentAccount = currentAccount,
                auditDetails = "تم تعطيل حماية التطبيق بالبصمة"
            )
            _actionMessage.value = "تم إيقاف قفل البصمة"
        }
    }

    fun onBiometricUnlockSucceeded() {
        _isBiometricUnlocked.value = true
        _isTwoFactorUnlocked.value = true
    }

    fun lockBiometricSession() {
        _isBiometricUnlocked.value = false
    }

    fun showSecurityMessage(message: String) {
        _actionMessage.value = message
    }

    fun blockUser(
        targetUserId: String,
        handle: String,
        displayName: String,
        avatarColor: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.blockUser(targetUserId, handle, displayName, avatarColor)
                .onSuccess {
                    _actionMessage.value = "تم حظر @$handle وإخفاء رسائله"
                    onSuccess()
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر حظر المستخدم"
                }
            _isSubmitting.value = false
        }
    }

    fun unblockUser(targetUserId: String, handle: String) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.unblockUser(targetUserId, handle)
                .onSuccess {
                    _actionMessage.value = "تم إلغاء حظر @$handle"
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر إلغاء الحظر"
                }
            _isSubmitting.value = false
        }
    }

    fun lookupUserByHandle(rawHandle: String, onResult: (UserAccount?) -> Unit) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.fetchUserProfileByHandle(rawHandle)
                .onSuccess { account ->
                    if (account == null) {
                        _actionMessage.value = "لم يتم العثور على مستخدم بهذا المعرّف"
                    }
                    onResult(account)
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر البحث عن المستخدم"
                    onResult(null)
                }
            _isSubmitting.value = false
        }
    }

    fun sendChatRequest(
        sender: UserAccount,
        target: UserAccount,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.sendChatRequest(
                sender = sender,
                targetUserId = target.userId,
                targetHandle = target.handle,
                targetDisplayName = target.displayName,
                rawNote = note
            )
                .onSuccess {
                    _actionMessage.value = "تم إرسال طلب الدردشة إلى @${target.handle}"
                    onSuccess()
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر إرسال طلب الدردشة"
                }
            _isSubmitting.value = false
        }
    }

    fun sendChatRequestByHandle(
        sender: UserAccount,
        rawHandle: String,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.sendChatRequestByHandle(sender, rawHandle, note)
                .onSuccess { targetName ->
                    _actionMessage.value = "تم إرسال طلب الدردشة إلى $targetName"
                    onSuccess()
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر إرسال طلب الدردشة"
                }
            _isSubmitting.value = false
        }
    }

    fun respondToChatRequest(
        request: ChatRequest,
        accept: Boolean,
        receiverAccount: UserAccount,
        onRoomReady: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.respondToChatRequest(request, accept, receiverAccount)
                .onSuccess { roomId ->
                    if (accept && !roomId.isNullOrBlank()) {
                        _actionMessage.value = "تم قبول طلب الدردشة"
                        onRoomReady(roomId)
                    } else {
                        _actionMessage.value = "تم رفض طلب الدردشة"
                    }
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر معالجة طلب الدردشة"
                }
            _isSubmitting.value = false
        }
    }

    fun openAcceptedRequestRoom(inviteCode: String, existingRoomId: String, onOpen: (String) -> Unit) {
        viewModelScope.launch {
            if (inviteCode.isNotBlank()) {
                _isSubmitting.value = true
                repository.joinPrivateRoomByInviteCode(inviteCode)
                    .onSuccess { roomId -> onOpen(roomId) }
                    .onFailure {
                        if (existingRoomId.isNotBlank()) onOpen(existingRoomId)
                    }
                _isSubmitting.value = false
            } else if (existingRoomId.isNotBlank()) {
                onOpen(existingRoomId)
            }
        }
    }

    fun cancelOutgoingChatRequest(requestId: String) {
        viewModelScope.launch {
            repository.cancelOutgoingChatRequest(requestId)
                .onSuccess { _actionMessage.value = "تم إلغاء طلب الدردشة" }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر إلغاء الطلب"
                }
        }
    }

    fun updateUserSearchQuery(rawQuery: String) {
        _userSearchQuery.value = rawQuery
        val trimmed = rawQuery.trim()
        userSearchJob?.cancel()
        if (trimmed.isEmpty()) {
            _userSearchState.value = UserSearchUiState.Idle
            return
        }
        if (trimmed.length < 2) return
        userSearchJob = viewModelScope.launch {
            delay(320L)
            executeUserSearch(trimmed)
        }
    }

    fun searchUsers(explicitQuery: String = _userSearchQuery.value) {
        val trimmed = explicitQuery.trim()
        userSearchJob?.cancel()
        if (trimmed.isEmpty()) {
            _userSearchState.value = UserSearchUiState.Idle
            return
        }
        userSearchJob = viewModelScope.launch {
            executeUserSearch(trimmed)
        }
    }

    fun clearUserSearch() {
        userSearchJob?.cancel()
        _userSearchQuery.value = ""
        _userSearchState.value = UserSearchUiState.Idle
    }

    private suspend fun executeUserSearch(query: String) {
        _userSearchState.value = UserSearchUiState.Loading
        repository.searchUsersByNameOrEmail(query)
            .onSuccess { entries ->
                _userSearchState.value = UserSearchUiState.Results(query, entries)
            }
            .onFailure { err ->
                _userSearchState.value = UserSearchUiState.Error(
                    err.localizedMessage ?: "تعذر البحث عن المستخدمين"
                )
            }
    }

    fun addFriend(target: UserDirectoryEntry, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.addFriend(target)
                .onSuccess {
                    _actionMessage.value = "تمت إضافة ${target.displayName} إلى قائمة الأصدقاء"
                    onSuccess()
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر إضافة الصديق"
                }
            _isSubmitting.value = false
        }
    }

    fun removeFriend(friendUserId: String, friendHandle: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.removeFriend(friendUserId, friendHandle)
                .onSuccess {
                    _actionMessage.value = "تمت إزالة @$friendHandle من قائمة الأصدقاء"
                    onSuccess()
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر إزالة الصديق"
                }
            _isSubmitting.value = false
        }
    }

    fun startDirectChat(
        sender: UserAccount,
        target: UserDirectoryEntry,
        onRoomReady: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.startDirectChat(sender, target)
                .onSuccess { roomId ->
                    onRoomReady(roomId)
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر بدء المحادثة"
                }
            _isSubmitting.value = false
        }
    }

    fun setGlobalBackgroundColor(colorHex: String) {
        val prefs = backgroundPreferences ?: return
        viewModelScope.launch {
            _isUpdatingChatBackground.value = true
            runCatching { prefs.setGlobalBackgroundColor(currentUserId, colorHex) }
                .onSuccess { _actionMessage.value = "تم تحديث لون خلفية غرف الدردشة" }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر حفظ لون الخلفية"
                }
            _isUpdatingChatBackground.value = false
        }
    }

    fun setGlobalBackgroundPresetImage(presetId: String) {
        val prefs = backgroundPreferences ?: return
        viewModelScope.launch {
            _isUpdatingChatBackground.value = true
            runCatching { prefs.setGlobalBackgroundPresetImage(currentUserId, presetId) }
                .onSuccess { _actionMessage.value = "تم تعيين الخلفية الجاهزة لغرف الدردشة" }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر حفظ الخلفية المختارة"
                }
            _isUpdatingChatBackground.value = false
        }
    }

    fun setGlobalBackgroundImage(uri: Uri) {
        val prefs = backgroundPreferences ?: return
        viewModelScope.launch {
            _isUpdatingChatBackground.value = true
            prefs.setGlobalBackgroundImage(currentUserId, uri)
                .onSuccess { _actionMessage.value = "تم تعيين صورة خلفية غرف الدردشة" }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر حفظ صورة الخلفية"
                }
            _isUpdatingChatBackground.value = false
        }
    }

    fun resetGlobalBackground() {
        val prefs = backgroundPreferences ?: return
        viewModelScope.launch {
            _isUpdatingChatBackground.value = true
            runCatching { prefs.resetGlobalBackground(currentUserId) }
                .onSuccess { _actionMessage.value = "تمت استعادة الخلفية الافتراضية لغرف الدردشة" }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر استعادة الخلفية"
                }
            _isUpdatingChatBackground.value = false
        }
    }

    fun applyGlobalBackgroundToAllRooms() {
        val prefs = backgroundPreferences ?: return
        viewModelScope.launch {
            _isUpdatingChatBackground.value = true
            runCatching { prefs.clearAllPerRoomOverrides(currentUserId) }
                .onSuccess { _actionMessage.value = "تم تطبيق هذه الخلفية على جميع غرف الدردشة" }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "تعذر تطبيق الخلفية على جميع الغرف"
                }
            _isUpdatingChatBackground.value = false
        }
    }
}

class RoomsViewModel(
    private val repository: RawjChatRepository,
    private val currentUserId: String,
    private val presenceRepository: RealtimePresenceRepository? = null
) : ViewModel() {

    val presenceMap: StateFlow<Map<String, UserPresence>> =
        (presenceRepository?.observeAllPresence(currentUserId) ?: flowOf(emptyMap()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyMap()
            )

    val userDirectory: StateFlow<List<UserDirectoryEntry>> =
        repository.observeUserDirectory()
            .catch { emit(emptyList()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val myRoomsState: StateFlow<UiState<List<ChatRoom>>> =
        repository.observeMyRooms(currentUserId)
            .asUiState("RoomsVM", "تعذر تحميل غرفك")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val publicRoomsState: StateFlow<UiState<List<ChatRoom>>> =
        repository.observePublicRooms(currentUserId)
            .asUiState("RoomsVM", "تعذر تحميل الغرف العامة")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val archivedRoomsState: StateFlow<List<ArchivedRoom>> =
        repository.observeArchivedRooms(currentUserId)
            .catch { emit(emptyList()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val archivedRoomIds: StateFlow<Set<String>> =
        archivedRoomsState
            .map { list -> list.map { it.roomId }.toSet() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptySet()
            )

    val archivedAtByRoomId: StateFlow<Map<String, Timestamp?>> =
        archivedRoomsState
            .map { list -> list.associate { it.roomId to it.archivedAt } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyMap()
            )

    val allScheduledMessages: StateFlow<List<ScheduledMessage>> =
        repository.observeAllUserScheduledMessages(currentUserId)
            .catch { emit(emptyList()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val allPendingScheduledMessages: StateFlow<List<ScheduledMessage>> =
        allScheduledMessages
            .map { list -> list.filter { it.parsedStatus == ScheduledMessageStatus.PENDING } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun cancelScheduledMessageInRoom(roomId: String, scheduleId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.cancelScheduledMessage(roomId, scheduleId)
                .onSuccess { _feedback.value = "تم إلغاء الرسالة المجدولة" }
                .onFailure { err -> _feedback.value = err.localizedMessage ?: "تعذر إلغاء الجدولة" }
            _isBusy.value = false
        }
    }

    fun deleteScheduledMessageInRoom(roomId: String, scheduleId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.deleteScheduledMessage(roomId, scheduleId)
                .onSuccess { _feedback.value = "تم حذف السجل" }
                .onFailure { err -> _feedback.value = err.localizedMessage ?: "تعذر الحذف" }
            _isBusy.value = false
        }
    }

    fun rescheduleMessageInRoom(
        roomId: String,
        scheduleId: String,
        newScheduledAtMillis: Long,
        newText: String?,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val resolvedPreview = newText?.let { txt ->
                LinkPreviewFetcher.extractFirstUrl(txt)?.let { LinkPreviewFetcher.fetchPreview(it) }
            }
            repository.rescheduleMessage(
                roomId = roomId,
                scheduleId = scheduleId,
                newScheduledAtMillis = newScheduledAtMillis,
                rawNewText = newText,
                linkPreview = resolvedPreview,
                updateLinkPreview = newText != null
            )
                .onSuccess {
                    _feedback.value = "تم تحديث موعد إرسال الرسالة"
                    onComplete()
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر تعديل موعد الجدولة"
                }
            _isBusy.value = false
        }
    }

    fun sendScheduledMessageNowInRoom(scheduled: ScheduledMessage) {
        val rooms = (myRoomsState.value as? UiState.Success)?.data.orEmpty()
        val room = rooms.firstOrNull { it.id == scheduled.roomId }
            ?: (publicRoomsState.value as? UiState.Success)?.data.orEmpty()
                .firstOrNull { it.id == scheduled.roomId }
        if (room == null) {
            _feedback.value = "افتح الغرفة لتنفيذ الإرسال الفوري لهذه الرسالة"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.dispatchScheduledMessageIdempotently(room, scheduled, dispatchedBy = "client_fallback")
                .onSuccess { dispatched ->
                    _feedback.value = if (dispatched) {
                        "تم إرسال الرسالة المجدولة فوراً"
                    } else {
                        "تم إرسال هذه الرسالة مسبقاً"
                    }
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر إرسال الرسالة الآن"
                }
            _isBusy.value = false
        }
    }

    fun createRoom(
        name: String,
        topic: String,
        isPrivate: Boolean,
        accentColor: String,
        ownerHandle: String,
        onRoomCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.createRoom(name, topic, isPrivate, accentColor, ownerHandle)
                .onSuccess { roomId ->
                    _isBusy.value = false
                    onRoomCreated(roomId)
                }
                .onFailure { err ->
                    _isBusy.value = false
                    _feedback.value = err.localizedMessage ?: "تعذر إنشاء الغرفة"
                }
        }
    }

    fun joinPublicRoom(room: ChatRoom, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.joinPublicRoom(room)
                .onSuccess {
                    _isBusy.value = false
                    onJoined(room.id)
                }
                .onFailure { err ->
                    _isBusy.value = false
                    _feedback.value = err.localizedMessage ?: "تعذر الانضمام للغرفة"
                }
        }
    }

    fun joinPrivateRoom(inviteCode: String, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.joinPrivateRoomByInviteCode(inviteCode)
                .onSuccess { roomId ->
                    _isBusy.value = false
                    onJoined(roomId)
                }
                .onFailure { err ->
                    _isBusy.value = false
                    _feedback.value = err.localizedMessage ?: "رمز الدعوة غير صحيح"
                }
        }
    }

    fun archiveRoom(room: ChatRoom) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.archiveRoom(room)
                .onSuccess {
                    _feedback.value = "تم نقل «${room.name}» إلى الأرشيف"
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر أرشفة المحادثة"
                }
            _isBusy.value = false
        }
    }

    fun unarchiveRoom(room: ChatRoom) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.unarchiveRoom(room.id, room.name)
                .onSuccess {
                    _feedback.value = "تمت استعادة «${room.name}» إلى القائمة الرئيسية"
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر استعادة المحادثة"
                }
            _isBusy.value = false
        }
    }

    fun archiveInactiveRooms(rooms: List<ChatRoom>, onComplete: () -> Unit = {}) {
        if (rooms.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            repository.archiveRooms(rooms)
                .onSuccess { count ->
                    _feedback.value = "تمت أرشفة $count محادثة ونقلها إلى الأرشيف"
                    onComplete()
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر أرشفة المحادثات غير النشطة"
                }
            _isBusy.value = false
        }
    }
}

class ChatRoomViewModel(
    private val repository: RawjChatRepository,
    private val roomId: String,
    private val currentUserId: String,
    private val presenceRepository: RealtimePresenceRepository? = null,
    private val backgroundPreferences: ChatBackgroundPreferences? = null
) : ViewModel() {

    val roomBackground: StateFlow<ChatRoomBackground> =
        (backgroundPreferences?.observeRoomBackground(currentUserId, roomId)
            ?: flowOf(ChatRoomBackground()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = ChatRoomBackground()
            )

    private val _isUpdatingBackground = MutableStateFlow(false)
    val isUpdatingBackground: StateFlow<Boolean> = _isUpdatingBackground.asStateFlow()

    val presenceMap: StateFlow<Map<String, UserPresence>> =
        (presenceRepository?.observeAllPresence(currentUserId) ?: flowOf(emptyMap()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyMap()
            )

    val roomPresenceMap: StateFlow<Map<String, UserPresence>> =
        (presenceRepository?.observeRoomPresence(roomId, currentUserId) ?: flowOf(emptyMap()))
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyMap()
            )

    val presenceConnectionStatus: StateFlow<PresenceConnectionStatus> =
        presenceRepository?.connectionStatus ?: MutableStateFlow(PresenceConnectionStatus.UNAVAILABLE)

    fun enterRoomPresence() {
        presenceRepository?.enterRoom(currentUserId, roomId)
    }

    fun leaveRoomPresence() {
        presenceRepository?.leaveRoom(currentUserId, roomId)
    }

    override fun onCleared() {
        super.onCleared()
        presenceRepository?.leaveRoom(currentUserId, roomId)
    }

    val blockedUsers: StateFlow<List<BlockedUser>> =
        repository.observeBlockedUsers(currentUserId)
            .catch { emit(emptyList()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val blockedUserIds: StateFlow<Set<String>> =
        blockedUsers
            .map { list -> list.map { it.blockedUserId }.toSet() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptySet()
            )

    val friendIds: StateFlow<Set<String>> =
        repository.observeFriends(currentUserId)
            .map { list -> list.map { it.friendUserId }.toSet() }
            .catch { emit(emptySet()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptySet()
            )

    val roomState: StateFlow<UiState<ChatRoom?>> =
        repository.observeRoom(roomId, currentUserId)
            .asUiState("ChatRoomVM", "تعذر تحميل بيانات الغرفة")
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _olderMessagesMap = MutableStateFlow<Map<String, ChatMessage>>(emptyMap())

    private val _isLoadingOlderMessages = MutableStateFlow(false)
    val isLoadingOlderMessages: StateFlow<Boolean> = _isLoadingOlderMessages.asStateFlow()

    private val _hasMoreOlderMessages = MutableStateFlow(false)
    val hasMoreOlderMessages: StateFlow<Boolean> = _hasMoreOlderMessages.asStateFlow()

    private val _olderMessagesError = MutableStateFlow<String?>(null)
    val olderMessagesError: StateFlow<String?> = _olderMessagesError.asStateFlow()

    private val _fallbackVisibleCount = MutableStateFlow(RawjChatRepository.DEFAULT_MESSAGE_PAGE_SIZE)
    private var olderCursorSnapshot: DocumentSnapshot? = null
    private var isCursorInitialized: Boolean = false
    private var isUsingFallbackStream: Boolean = false
    private var lastFallbackTotalCount: Int = 0
    private var previousLiveMessages: Map<String, ChatMessage> = emptyMap()

    @OptIn(ExperimentalCoroutinesApi::class)
    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        roomState
            .onEach { rState ->
                val room = (rState as? UiState.Success)?.data
                if (room != null) {
                    ensureSenderProfilesLoaded(room.memberUids + room.moderatorUids + room.ownerId)
                }
            }
            .distinctUntilChanged { old, new ->
                when {
                    old is UiState.Loading && new is UiState.Loading -> true
                    old is UiState.Error && new is UiState.Error -> old.message == new.message
                    old is UiState.Success && new is UiState.Success -> {
                        old.data?.id == new.data?.id && old.data?.visibility == new.data?.visibility
                    }
                    else -> false
                }
            }
            .flatMapLatest { rState ->
                when (rState) {
                    is UiState.Loading -> flowOf(UiState.Loading)
                    is UiState.Error -> flowOf(UiState.Error(rState.message))
                    is UiState.Success -> {
                        val room = rState.data
                        if (room == null) {
                            flowOf(UiState.Success(emptyList()))
                        } else {
                            combine(
                                repository.observeLatestMessages(
                                    roomId = room.id,
                                    roomVisibility = room.visibility,
                                    userId = currentUserId,
                                    pageSize = RawjChatRepository.DEFAULT_MESSAGE_PAGE_SIZE
                                ).onEach { page ->
                                    isUsingFallbackStream = page.isFallbackFullStream
                                    if (page.isFallbackFullStream) {
                                        lastFallbackTotalCount = page.messages.size
                                        _hasMoreOlderMessages.value =
                                            page.messages.size > _fallbackVisibleCount.value
                                    } else {
                                        if (!isCursorInitialized) {
                                            olderCursorSnapshot = page.oldestCursor
                                            _hasMoreOlderMessages.value = page.hasMoreOlder
                                            isCursorInitialized = true
                                        }
                                        val newLiveMap = page.messages.associateBy { it.id }
                                        val oldestNewMillis = page.messages.firstOrNull()?.createdAt?.toDate()?.time
                                            ?: Long.MAX_VALUE
                                        val currentOlder = _olderMessagesMap.value.toMutableMap()
                                        var olderChanged = false

                                        for ((prevId, prevMsg) in previousLiveMessages) {
                                            if (prevId !in newLiveMap) {
                                                val prevMillis = prevMsg.createdAt?.toDate()?.time ?: 0L
                                                if (prevMillis < oldestNewMillis &&
                                                    page.messages.size >= RawjChatRepository.DEFAULT_MESSAGE_PAGE_SIZE
                                                ) {
                                                    currentOlder[prevId] = prevMsg
                                                    olderChanged = true
                                                } else if (currentOlder.remove(prevId) != null) {
                                                    olderChanged = true
                                                }
                                            }
                                        }
                                        for (liveId in newLiveMap.keys) {
                                            if (currentOlder.remove(liveId) != null) {
                                                olderChanged = true
                                            }
                                        }
                                        previousLiveMessages = newLiveMap
                                        if (olderChanged) {
                                            _olderMessagesMap.value = currentOlder
                                        }
                                    }
                                },
                                _olderMessagesMap,
                                _fallbackVisibleCount
                            ) { livePage, olderMap, fallbackLimit ->
                                if (livePage.isFallbackFullStream) {
                                    val allMsgs = livePage.messages
                                    lastFallbackTotalCount = allMsgs.size
                                    _hasMoreOlderMessages.value = allMsgs.size > fallbackLimit
                                    allMsgs.takeLast(fallbackLimit)
                                } else {
                                    val merged = LinkedHashMap<String, ChatMessage>(
                                        olderMap.size + livePage.messages.size
                                    )
                                    merged.putAll(olderMap)
                                    for (msg in livePage.messages) {
                                        merged[msg.id] = msg
                                    }
                                    merged.values.sortedWith(
                                        compareBy<ChatMessage> { it.createdAt ?: Timestamp(0, 0) }
                                            .thenBy { it.id }
                                    )
                                }
                            }
                                .asUiState("ChatRoomVM", "تعذر تحميل الرسائل")
                                .onEach { msgState ->
                                    if (msgState is UiState.Success) {
                                        ensureSenderProfilesLoaded(
                                            msgState.data.flatMap { msg ->
                                                listOf(msg.senderId) +
                                                    msg.readByUids +
                                                    msg.readReceipts.keys +
                                                    msg.reactions.keys
                                            }
                                        )
                                    }
                                }
                        }
                    }
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    fun loadOlderMessages() {
        if (_isLoadingOlderMessages.value || !_hasMoreOlderMessages.value) return
        val room = (roomState.value as? UiState.Success)?.data ?: return

        if (isUsingFallbackStream) {
            _olderMessagesError.value = null
            val nextLimit = _fallbackVisibleCount.value + RawjChatRepository.DEFAULT_MESSAGE_PAGE_SIZE
            _fallbackVisibleCount.value = nextLimit
            _hasMoreOlderMessages.value = lastFallbackTotalCount > nextLimit
            return
        }

        val cursor = olderCursorSnapshot
        if (cursor == null) {
            _hasMoreOlderMessages.value = false
            return
        }

        viewModelScope.launch {
            _isLoadingOlderMessages.value = true
            _olderMessagesError.value = null
            repository.fetchOlderMessagesPage(
                roomId = room.id,
                roomVisibility = room.visibility,
                userId = currentUserId,
                cursorSnapshot = cursor,
                pageSize = RawjChatRepository.DEFAULT_MESSAGE_PAGE_SIZE
            )
                .onSuccess { page ->
                    if (page.messages.isNotEmpty()) {
                        val updated = _olderMessagesMap.value.toMutableMap()
                        for (msg in page.messages) {
                            if (msg.id !in previousLiveMessages) {
                                updated[msg.id] = msg
                            }
                        }
                        _olderMessagesMap.value = updated
                    }
                    olderCursorSnapshot = page.nextCursor
                    _hasMoreOlderMessages.value = page.hasMoreOlder && page.nextCursor != null
                }
                .onFailure { err ->
                    _olderMessagesError.value = err.localizedMessage ?: "تعذر تحميل الرسائل الأقدم"
                }
            _isLoadingOlderMessages.value = false
        }
    }

    private val _senderProfiles = MutableStateFlow<Map<String, UserAccount>>(emptyMap())
    val senderProfiles: StateFlow<Map<String, UserAccount>> = _senderProfiles.asStateFlow()

    private val requestedSenderIds = mutableSetOf<String>()

    private val _pendingMedia = MutableStateFlow<ProcessedMedia?>(null)
    val pendingMedia: StateFlow<ProcessedMedia?> = _pendingMedia.asStateFlow()

    private val _isCompressingMedia = MutableStateFlow(false)
    val isCompressingMedia: StateFlow<Boolean> = _isCompressingMedia.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _uploadProgress = MutableStateFlow<Float?>(null)
    val uploadProgress: StateFlow<Float?> = _uploadProgress.asStateFlow()

    private val _editingMessage = MutableStateFlow<ChatMessage?>(null)
    val editingMessage: StateFlow<ChatMessage?> = _editingMessage.asStateFlow()

    private val _replyingToMessage = MutableStateFlow<ChatMessage?>(null)
    val replyingToMessage: StateFlow<ChatMessage?> = _replyingToMessage.asStateFlow()

    private val _composerLinkPreview = MutableStateFlow<LinkPreview?>(null)
    val composerLinkPreview: StateFlow<LinkPreview?> = _composerLinkPreview.asStateFlow()

    private val _isLoadingLinkPreview = MutableStateFlow(false)
    val isLoadingLinkPreview: StateFlow<Boolean> = _isLoadingLinkPreview.asStateFlow()

    private val _isUpdatingModerators = MutableStateFlow(false)
    val isUpdatingModerators: StateFlow<Boolean> = _isUpdatingModerators.asStateFlow()

    private val _isUpdatingReadOnly = MutableStateFlow(false)
    val isUpdatingReadOnly: StateFlow<Boolean> = _isUpdatingReadOnly.asStateFlow()

    private val _isUpdatingAutoDelete = MutableStateFlow(false)
    val isUpdatingAutoDelete: StateFlow<Boolean> = _isUpdatingAutoDelete.asStateFlow()

    private val _composerAutoDeleteOverride = MutableStateFlow<Long?>(null)
    val composerAutoDeleteOverride: StateFlow<Long?> = _composerAutoDeleteOverride.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentTimeMillis: StateFlow<Long> =
        messagesState
            .map { state -> (state as? UiState.Success)?.data?.any { it.autoDeleteAt != null } == true }
            .distinctUntilChanged()
            .flatMapLatest { hasActiveCountdowns ->
                flow {
                    emit(System.currentTimeMillis())
                    while (hasActiveCountdowns) {
                        delay(1_000L)
                        emit(System.currentTimeMillis())
                    }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = System.currentTimeMillis()
            )

    private val attemptedAutoDeleteFallbackIds = mutableSetOf<String>()

    private val _isUpdatingArchive = MutableStateFlow(false)
    val isUpdatingArchive: StateFlow<Boolean> = _isUpdatingArchive.asStateFlow()

    val isRoomArchived: StateFlow<Boolean> =
        repository.observeArchivedRooms(currentUserId)
            .map { list -> list.any { it.roomId == roomId } }
            .catch { emit(false) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = false
            )

    private val _isUpdatingPin = MutableStateFlow(false)
    val isUpdatingPin: StateFlow<Boolean> = _isUpdatingPin.asStateFlow()

    private val _isScheduling = MutableStateFlow(false)
    val isScheduling: StateFlow<Boolean> = _isScheduling.asStateFlow()

    val scheduledMessages: StateFlow<List<ScheduledMessage>> =
        repository.observeScheduledMessages(roomId, currentUserId)
            .catch { emit(emptyList()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    val pendingScheduledMessages: StateFlow<List<ScheduledMessage>> =
        scheduledMessages
            .map { list -> list.filter { it.parsedStatus == ScheduledMessageStatus.PENDING } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    private val _isExportingChat = MutableStateFlow(false)
    val isExportingChat: StateFlow<Boolean> = _isExportingChat.asStateFlow()

    private val _exportedFileEvent = MutableStateFlow<ExportedFileEvent?>(null)
    val exportedFileEvent: StateFlow<ExportedFileEvent?> = _exportedFileEvent.asStateFlow()

    private val _gifSearchQuery = MutableStateFlow("")
    val gifSearchQuery: StateFlow<String> = _gifSearchQuery.asStateFlow()

    private val _gifUiState = MutableStateFlow<GiphyPickerUiState>(GiphyPickerUiState.Idle)
    val gifUiState: StateFlow<GiphyPickerUiState> = _gifUiState.asStateFlow()

    private var gifSearchJob: Job? = null

    private var dismissedPreviewUrl: String? = null
    private var linkPreviewJob: Job? = null

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                delay(5_000L)
                val room = (roomState.value as? UiState.Success)?.data ?: continue
                val now = System.currentTimeMillis()
                // Wait 8s past scheduledAt so Cloud Functions (Cloud Tasks / Scheduler) executes first in production;
                // if still PENDING (e.g. emulator / Functions not yet deployed), dispatch idempotently.
                val dueList = pendingScheduledMessages.value.filter { item ->
                    val targetMs = item.scheduledAt?.toDate()?.time ?: Long.MAX_VALUE
                    targetMs <= now - 8_000L
                }
                for (dueItem in dueList) {
                    repository.dispatchScheduledMessageIdempotently(
                        room = room,
                        scheduled = dueItem,
                        dispatchedBy = "client_fallback"
                    )
                }

                // Wait 8s past autoDeleteAt so Cloud Functions deletes expired messages authoritatively first;
                // only run client fallback deletion for messages the current user has permission to delete.
                val currentMsgs = (messagesState.value as? UiState.Success)?.data.orEmpty()
                val canMod = room.isModerator(currentUserId)
                val expiredMsgs = currentMsgs.filter { msg ->
                    val deleteAtMs = msg.autoDeleteAt?.toDate()?.time ?: Long.MAX_VALUE
                    msg.id.isNotBlank() &&
                        deleteAtMs <= now - 8_000L &&
                        msg.id !in attemptedAutoDeleteFallbackIds &&
                        (msg.senderId == currentUserId || canMod)
                }
                for (expired in expiredMsgs) {
                    attemptedAutoDeleteFallbackIds.add(expired.id)
                    repository.deleteMessage(room.id, expired, allowModeration = canMod)
                }
            }
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun clearExportedFileEvent() {
        _exportedFileEvent.value = null
    }

    fun ensureSenderProfilesLoaded(senderIds: Collection<String>) {
        val missingIds = senderIds
            .map { it.trim() }
            .filter { it.isNotBlank() && it !in _senderProfiles.value && it !in requestedSenderIds }
            .distinct()
        if (missingIds.isEmpty()) return

        requestedSenderIds.addAll(missingIds)
        viewModelScope.launch {
            repository.fetchUserProfilesByIds(missingIds)
                .onSuccess { fetched ->
                    if (fetched.isNotEmpty()) {
                        _senderProfiles.value = _senderProfiles.value + fetched
                    }
                    // Allow retrying any UIDs that were not returned due to transient errors
                    val unresolved = missingIds - fetched.keys
                    requestedSenderIds.removeAll(unresolved.toSet())
                }
                .onFailure {
                    requestedSenderIds.removeAll(missingIds.toSet())
                }
        }
    }

    fun attachPickedMedia(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isCompressingMedia.value = true
            MediaProcessor.processPickedMedia(context.applicationContext, uri)
                .onSuccess { processed ->
                    _pendingMedia.value = processed
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر معالجة الوسائط المختارة"
                }
            _isCompressingMedia.value = false
        }
    }

    fun attachPickedImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isCompressingMedia.value = true
            MediaProcessor.processPickedImage(context.applicationContext, uri)
                .onSuccess { processed ->
                    _pendingMedia.value = processed
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر قراءة الصورة المختارة من المعرض"
                }
            _isCompressingMedia.value = false
        }
    }

    fun attachPickedDocument(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isCompressingMedia.value = true
            MediaProcessor.processPickedDocument(context.applicationContext, uri)
                .onSuccess { processed ->
                    _editingMessage.value = null
                    _pendingMedia.value = processed
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر تجهيز المستند المختار"
                }
            _isCompressingMedia.value = false
        }
    }

    fun clearPendingMedia() {
        _pendingMedia.value = null
    }

    fun attachRecordedAudio(media: ProcessedMedia) {
        _editingMessage.value = null
        _pendingMedia.value = media
    }

    fun loadTrendingGifs(forceRefresh: Boolean = false) {
        val currentState = _gifUiState.value
        if (!forceRefresh && currentState is GiphyPickerUiState.Success && currentState.isTrending && _gifSearchQuery.value.isBlank()) {
            return
        }
        gifSearchJob?.cancel()
        _gifSearchQuery.value = ""
        gifSearchJob = viewModelScope.launch {
            _gifUiState.value = GiphyPickerUiState.Loading
            _gifUiState.value = when (val res = GiphyApiClient.fetchTrending()) {
                is GiphySearchResult.Success -> GiphyPickerUiState.Success(
                    items = res.items,
                    isTrending = true,
                    query = ""
                )
                is GiphySearchResult.MissingApiKey -> GiphyPickerUiState.MissingApiKey
                is GiphySearchResult.Failure -> GiphyPickerUiState.Error(res.message)
            }
        }
    }

    fun updateGifSearchQuery(query: String) {
        val clipped = query.take(80)
        _gifSearchQuery.value = clipped
        gifSearchJob?.cancel()
        val trimmed = clipped.trim()
        if (trimmed.isEmpty()) {
            loadTrendingGifs(forceRefresh = true)
            return
        }
        gifSearchJob = viewModelScope.launch {
            delay(380L)
            _gifUiState.value = GiphyPickerUiState.Loading
            _gifUiState.value = when (val res = GiphyApiClient.search(trimmed)) {
                is GiphySearchResult.Success -> GiphyPickerUiState.Success(
                    items = res.items,
                    isTrending = false,
                    query = trimmed
                )
                is GiphySearchResult.MissingApiKey -> GiphyPickerUiState.MissingApiKey
                is GiphySearchResult.Failure -> GiphyPickerUiState.Error(res.message)
            }
        }
    }

    fun searchGifsNow(query: String) {
        val clipped = query.take(80)
        _gifSearchQuery.value = clipped
        gifSearchJob?.cancel()
        val trimmed = clipped.trim()
        if (trimmed.isEmpty()) {
            loadTrendingGifs(forceRefresh = true)
            return
        }
        gifSearchJob = viewModelScope.launch {
            _gifUiState.value = GiphyPickerUiState.Loading
            _gifUiState.value = when (val res = GiphyApiClient.search(trimmed)) {
                is GiphySearchResult.Success -> GiphyPickerUiState.Success(
                    items = res.items,
                    isTrending = false,
                    query = trimmed
                )
                is GiphySearchResult.MissingApiKey -> GiphyPickerUiState.MissingApiKey
                is GiphySearchResult.Failure -> GiphyPickerUiState.Error(res.message)
            }
        }
    }

    fun retryGifSearch() {
        searchGifsNow(_gifSearchQuery.value)
    }

    fun attachGif(gif: GiphyGifItem) {
        _editingMessage.value = null
        _pendingMedia.value = gif.toProcessedMedia()
    }

    fun sendGifImmediately(
        room: ChatRoom,
        sender: UserAccount,
        gif: GiphyGifItem,
        captionText: String,
        isAdmin: Boolean = false,
        onComplete: () -> Unit
    ) {
        _editingMessage.value = null
        _pendingMedia.value = gif.toProcessedMedia()
        submitMessageOrEdit(
            room = room,
            sender = sender,
            text = captionText,
            isAdmin = isAdmin,
            onComplete = onComplete
        )
    }

    fun showFeedbackMessage(message: String) {
        _feedback.value = message
    }

    fun startEditing(message: ChatMessage) {
        _replyingToMessage.value = null
        _pendingMedia.value = null
        _editingMessage.value = message
        dismissedPreviewUrl = null
        _composerLinkPreview.value = message.linkPreview
        onMessageInputChanged(message.text)
    }

    fun cancelEditing() {
        _editingMessage.value = null
        clearComposerLinkPreview()
    }

    fun setRoomBackgroundColor(colorHex: String) {
        val prefs = backgroundPreferences ?: return
        viewModelScope.launch {
            _isUpdatingBackground.value = true
            runCatching { prefs.setRoomBackgroundColor(currentUserId, roomId, colorHex) }
                .onSuccess { _feedback.value = "تم تحديث لون خلفية المحادثة" }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر حفظ لون الخلفية"
                }
            _isUpdatingBackground.value = false
        }
    }

    fun setRoomBackgroundPresetImage(presetId: String) {
        val prefs = backgroundPreferences ?: return
        viewModelScope.launch {
            _isUpdatingBackground.value = true
            runCatching { prefs.setRoomBackgroundPresetImage(currentUserId, roomId, presetId) }
                .onSuccess { _feedback.value = "تم تعيين الخلفية الجاهزة للمحادثة" }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر حفظ الخلفية المختارة"
                }
            _isUpdatingBackground.value = false
        }
    }

    fun setRoomBackgroundImage(uri: Uri) {
        val prefs = backgroundPreferences ?: return
        viewModelScope.launch {
            _isUpdatingBackground.value = true
            prefs.setRoomBackgroundImage(currentUserId, roomId, uri)
                .onSuccess { _feedback.value = "تم تعيين صورة خلفية المحادثة" }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر حفظ صورة الخلفية"
                }
            _isUpdatingBackground.value = false
        }
    }

    fun resetRoomBackground() {
        val prefs = backgroundPreferences ?: return
        viewModelScope.launch {
            _isUpdatingBackground.value = true
            runCatching { prefs.resetRoomBackground(currentUserId, roomId) }
                .onSuccess { _feedback.value = "تمت استعادة الخلفية الافتراضية" }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر استعادة الخلفية"
                }
            _isUpdatingBackground.value = false
        }
    }

    fun startReplying(message: ChatMessage) {
        _editingMessage.value = null
        _replyingToMessage.value = message
    }

    fun cancelReplying() {
        _replyingToMessage.value = null
    }

    fun onMessageInputChanged(text: String) {
        val detectedUrl = LinkPreviewFetcher.extractFirstUrl(text)
        if (detectedUrl == null) {
            linkPreviewJob?.cancel()
            _isLoadingLinkPreview.value = false
            _composerLinkPreview.value = null
            dismissedPreviewUrl = null
            return
        }
        if (detectedUrl == dismissedPreviewUrl || detectedUrl == _composerLinkPreview.value?.url) {
            return
        }
        linkPreviewJob?.cancel()
        linkPreviewJob = viewModelScope.launch {
            delay(400L)
            _isLoadingLinkPreview.value = true
            val preview = LinkPreviewFetcher.fetchPreview(detectedUrl)
            _composerLinkPreview.value = preview
            _isLoadingLinkPreview.value = false
        }
    }

    fun dismissComposerLinkPreview() {
        linkPreviewJob?.cancel()
        dismissedPreviewUrl = _composerLinkPreview.value?.url ?: dismissedPreviewUrl
        _isLoadingLinkPreview.value = false
        _composerLinkPreview.value = null
    }

    private fun clearComposerLinkPreview() {
        linkPreviewJob?.cancel()
        dismissedPreviewUrl = null
        _isLoadingLinkPreview.value = false
        _composerLinkPreview.value = null
    }

    fun submitMessageOrEdit(
        room: ChatRoom,
        sender: UserAccount,
        text: String,
        isAdmin: Boolean = false,
        onComplete: () -> Unit
    ) {
        val editing = _editingMessage.value
        if (editing == null && room.readOnly && !room.isModerator(currentUserId) && !isAdmin) {
            _feedback.value = "الغرفة في وضع القراءة فقط — الإرسال متاح للمشرفين فقط"
            return
        }
        val detectedUrl = LinkPreviewFetcher.extractFirstUrl(text)
        val cachedPreview = _composerLinkPreview.value
        val shouldResolveUrl = detectedUrl != null && detectedUrl != dismissedPreviewUrl

        if (editing != null) {
            viewModelScope.launch {
                _isSending.value = true
                val resolvedPreview = when {
                    !shouldResolveUrl -> null
                    cachedPreview?.url == detectedUrl -> cachedPreview
                    else -> LinkPreviewFetcher.fetchPreview(detectedUrl!!)
                }
                val currentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()
                val isLatest = currentMessages.lastOrNull()?.id == editing.id
                repository.editMessage(
                    roomId = room.id,
                    messageId = editing.id,
                    rawNewText = text,
                    linkPreview = resolvedPreview,
                    senderHandle = sender.handle,
                    isLatestMessage = isLatest
                )
                    .onSuccess {
                        if (editing.id in _olderMessagesMap.value) {
                            val updated = _olderMessagesMap.value.toMutableMap()
                            updated[editing.id] = editing.copy(
                                text = text.trim().take(2000),
                                edited = true,
                                linkPreview = resolvedPreview
                            )
                            _olderMessagesMap.value = updated
                        }
                        _editingMessage.value = null
                        clearComposerLinkPreview()
                        _feedback.value = "تم تعديل الرسالة"
                        onComplete()
                    }
                    .onFailure { err ->
                        _feedback.value = err.localizedMessage ?: "تعذر تعديل الرسالة"
                    }
                _isSending.value = false
            }
        } else {
            val media = _pendingMedia.value
            val replyTarget = _replyingToMessage.value
            viewModelScope.launch {
                _isSending.value = true
                _uploadProgress.value = if (media?.mediaType == MediaType.IMAGE ||
                    media?.mediaType == MediaType.AUDIO ||
                    media?.mediaType == MediaType.DOCUMENT
                ) {
                    0.05f
                } else {
                    null
                }
                val resolvedPreview = when {
                    !shouldResolveUrl -> null
                    cachedPreview?.url == detectedUrl -> cachedPreview
                    else -> LinkPreviewFetcher.fetchPreview(detectedUrl!!)
                }
                val replyQuote = replyTarget?.takeIf { it.id.isNotBlank() }?.let { target ->
                    val resolvedProfile = _senderProfiles.value[target.senderId]
                    val resolvedName = resolvedProfile?.displayName?.takeIf { it.isNotBlank() }
                        ?: target.senderDisplayName.takeIf { it.isNotBlank() }
                        ?: target.senderHandle
                    val resolvedHandle = resolvedProfile?.handle?.takeIf { it.isNotBlank() }
                        ?: target.senderHandle
                    val mediaTypeWire = target.parsedMediaType.wireValue
                    val snippetText = target.text.trim().take(300).ifEmpty {
                        if (target.parsedMediaType == MediaType.DOCUMENT) {
                            target.fileName.trim().take(300)
                        } else {
                            ""
                        }
                    }
                    ReplyQuote(
                        messageId = target.id,
                        senderId = target.senderId,
                        senderHandle = resolvedHandle,
                        senderDisplayName = resolvedName,
                        text = if (snippetText.isNotEmpty() || mediaTypeWire != MediaType.NONE.wireValue) {
                            snippetText
                        } else {
                            "رسالة"
                        },
                        mediaType = mediaTypeWire
                    )
                }
                repository.sendMessage(
                    room = room,
                    sender = sender,
                    rawText = text,
                    media = media,
                    linkPreview = resolvedPreview,
                    replyTo = replyQuote,
                    autoDeleteAfterReadSecondsOverride = _composerAutoDeleteOverride.value,
                    onUploadProgress = { progress -> _uploadProgress.value = progress }
                )
                    .onSuccess {
                        _pendingMedia.value = null
                        _replyingToMessage.value = null
                        clearComposerLinkPreview()
                        onComplete()
                    }
                    .onFailure { err ->
                        _feedback.value = err.localizedMessage ?: "تعذر إرسال الرسالة"
                    }
                _uploadProgress.value = null
                _isSending.value = false
            }
        }
    }

    fun scheduleMessage(
        room: ChatRoom,
        sender: UserAccount,
        text: String,
        scheduledAtMillis: Long,
        isAdmin: Boolean = false,
        onComplete: () -> Unit
    ) {
        if (room.readOnly && !room.isModerator(currentUserId) && !isAdmin) {
            _feedback.value = "الغرفة في وضع القراءة فقط — الجدولة متاحة للمشرفين فقط"
            return
        }
        val media = _pendingMedia.value
        val replyTarget = _replyingToMessage.value
        val detectedUrl = LinkPreviewFetcher.extractFirstUrl(text)
        val cachedPreview = _composerLinkPreview.value
        val shouldResolveUrl = detectedUrl != null && detectedUrl != dismissedPreviewUrl

        viewModelScope.launch {
            _isScheduling.value = true
            _uploadProgress.value = if (media?.mediaType == MediaType.IMAGE ||
                media?.mediaType == MediaType.AUDIO ||
                media?.mediaType == MediaType.DOCUMENT
            ) {
                0.05f
            } else {
                null
            }
            val resolvedPreview = when {
                !shouldResolveUrl -> null
                cachedPreview?.url == detectedUrl -> cachedPreview
                else -> LinkPreviewFetcher.fetchPreview(detectedUrl!!)
            }
            val replyQuote = replyTarget?.takeIf { it.id.isNotBlank() }?.let { target ->
                val resolvedProfile = _senderProfiles.value[target.senderId]
                val resolvedName = resolvedProfile?.displayName?.takeIf { it.isNotBlank() }
                    ?: target.senderDisplayName.takeIf { it.isNotBlank() }
                    ?: target.senderHandle
                val resolvedHandle = resolvedProfile?.handle?.takeIf { it.isNotBlank() }
                    ?: target.senderHandle
                val mediaTypeWire = target.parsedMediaType.wireValue
                val snippetText = target.text.trim().take(300).ifEmpty {
                    if (target.parsedMediaType == MediaType.DOCUMENT) {
                        target.fileName.trim().take(300)
                    } else {
                        ""
                    }
                }
                ReplyQuote(
                    messageId = target.id,
                    senderId = target.senderId,
                    senderHandle = resolvedHandle,
                    senderDisplayName = resolvedName,
                    text = if (snippetText.isNotEmpty() || mediaTypeWire != MediaType.NONE.wireValue) {
                        snippetText
                    } else {
                        "رسالة"
                    },
                    mediaType = mediaTypeWire
                )
            }
            repository.scheduleMessage(
                room = room,
                sender = sender,
                rawText = text,
                scheduledAtMillis = scheduledAtMillis,
                media = media,
                linkPreview = resolvedPreview,
                replyTo = replyQuote,
                onUploadProgress = { progress -> _uploadProgress.value = progress }
            )
                .onSuccess {
                    _pendingMedia.value = null
                    _replyingToMessage.value = null
                    clearComposerLinkPreview()
                    _feedback.value = "تمت جدولة الرسالة للإرسال تلقائياً عبر Cloud Functions"
                    onComplete()
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر جدولة الرسالة"
                }
            _uploadProgress.value = null
            _isScheduling.value = false
        }
    }

    fun rescheduleMessage(
        scheduleId: String,
        newScheduledAtMillis: Long,
        newText: String?,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isScheduling.value = true
            val resolvedPreview = newText?.let { txt ->
                LinkPreviewFetcher.extractFirstUrl(txt)?.let { LinkPreviewFetcher.fetchPreview(it) }
            }
            repository.rescheduleMessage(
                roomId = roomId,
                scheduleId = scheduleId,
                newScheduledAtMillis = newScheduledAtMillis,
                rawNewText = newText,
                linkPreview = resolvedPreview,
                updateLinkPreview = newText != null
            )
                .onSuccess {
                    _feedback.value = "تم تحديث موعد إرسال الرسالة"
                    onComplete()
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر تعديل موعد الجدولة"
                }
            _isScheduling.value = false
        }
    }

    fun cancelScheduledMessage(scheduleId: String) {
        viewModelScope.launch {
            repository.cancelScheduledMessage(roomId, scheduleId)
                .onSuccess { _feedback.value = "تم إلغاء الرسالة المجدولة" }
                .onFailure { err -> _feedback.value = err.localizedMessage ?: "تعذر إلغاء الجدولة" }
        }
    }

    fun sendScheduledMessageNow(room: ChatRoom, scheduled: ScheduledMessage) {
        viewModelScope.launch {
            _isScheduling.value = true
            repository.dispatchScheduledMessageIdempotently(room, scheduled, dispatchedBy = "client_fallback")
                .onSuccess { dispatched ->
                    _feedback.value = if (dispatched) {
                        "تم إرسال الرسالة المجدولة فوراً"
                    } else {
                        "تم إرسال هذه الرسالة مسبقاً"
                    }
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر إرسال الرسالة الآن"
                }
            _isScheduling.value = false
        }
    }

    fun deleteScheduledMessage(scheduleId: String) {
        viewModelScope.launch {
            repository.deleteScheduledMessage(roomId, scheduleId)
                .onSuccess { _feedback.value = "تم حذف السجل" }
                .onFailure { err -> _feedback.value = err.localizedMessage ?: "تعذر الحذف" }
        }
    }

    fun deleteMessage(message: ChatMessage, canModerateRoom: Boolean = false) {
        if (message.senderId != currentUserId && !canModerateRoom) {
            _feedback.value = "يمكنك حذف رسائلك الخاصة فقط"
            return
        }
        if (_editingMessage.value?.id == message.id) {
            _editingMessage.value = null
        }
        if (_replyingToMessage.value?.id == message.id) {
            _replyingToMessage.value = null
        }
        viewModelScope.launch {
            repository.deleteMessage(roomId, message, allowModeration = canModerateRoom)
                .onSuccess {
                    if (message.id in _olderMessagesMap.value) {
                        val updated = _olderMessagesMap.value.toMutableMap()
                        updated.remove(message.id)
                        _olderMessagesMap.value = updated
                    }
                    _feedback.value = "تم حذف الرسالة"
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر حذف الرسالة"
                }
        }
    }

    fun addModeratorByHandle(room: ChatRoom, rawHandle: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isUpdatingModerators.value = true
            repository.addModeratorByHandle(room, rawHandle)
                .onSuccess { targetName ->
                    _feedback.value = "تم تعيين $targetName مشرفاً"
                    onSuccess()
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر إضافة المشرف"
                }
            _isUpdatingModerators.value = false
        }
    }

    fun toggleModerator(room: ChatRoom, targetUserId: String) {
        val isCurrentlyMod = targetUserId in room.moderatorUids
        viewModelScope.launch {
            _isUpdatingModerators.value = true
            repository.setMemberModerator(
                room = room,
                targetUserId = targetUserId,
                makeModerator = !isCurrentlyMod
            )
                .onSuccess {
                    _feedback.value = if (!isCurrentlyMod) {
                        "تمت ترقية العضو إلى مشرف"
                    } else {
                        "تمت إزالة صلاحية الإشراف"
                    }
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر تحديث صلاحيات المشرف"
                }
            _isUpdatingModerators.value = false
        }
    }

    fun toggleReaction(message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            repository.toggleMessageReaction(roomId, message, emoji)
                .onSuccess {
                    if (message.id in _olderMessagesMap.value) {
                        val updated = _olderMessagesMap.value.toMutableMap()
                        val existing = updated[message.id] ?: message
                        val newReactions = existing.reactions.toMutableMap()
                        if (newReactions[currentUserId] == emoji) {
                            newReactions.remove(currentUserId)
                        } else {
                            newReactions[currentUserId] = emoji
                        }
                        updated[message.id] = existing.copy(reactions = newReactions)
                        _olderMessagesMap.value = updated
                    }
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر إرسال التفاعل"
                }
        }
    }

    fun togglePinMessage(
        room: ChatRoom,
        message: ChatMessage,
        actor: UserAccount,
        isAdmin: Boolean = false
    ) {
        if (room.readOnly && !room.isModerator(currentUserId) && !isAdmin) {
            _feedback.value = "الغرفة في وضع القراءة فقط — التثبيت متاح للمشرفين فقط"
            return
        }
        val targetPinned = !message.pinned
        viewModelScope.launch {
            _isUpdatingPin.value = true
            repository.togglePinMessage(room, message, actor, targetPinned)
                .onSuccess {
                    if (message.id in _olderMessagesMap.value) {
                        val updated = _olderMessagesMap.value.toMutableMap()
                        val existing = updated[message.id] ?: message
                        updated[message.id] = existing.copy(pinned = targetPinned)
                        _olderMessagesMap.value = updated
                    }
                    _feedback.value = if (targetPinned) {
                        "تم تثبيت الرسالة في أعلى الغرفة"
                    } else {
                        "تم إلغاء تثبيت الرسالة"
                    }
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر تحديث حالة التثبيت"
                }
            _isUpdatingPin.value = false
        }
    }

    fun markVisibleMessagesRead(messages: List<ChatMessage>, readReceiptsEnabled: Boolean) {
        viewModelScope.launch {
            repository.markMessagesDeliveredOrRead(roomId, messages, readReceiptsEnabled)
        }
    }

    fun updateRoomMetadata(name: String, topic: String, accentColor: String) {
        viewModelScope.launch {
            repository.updateRoomMetadata(roomId, name, topic, accentColor)
                .onSuccess { _feedback.value = "تم تحديث إعدادات الغرفة" }
                .onFailure { err -> _feedback.value = err.localizedMessage ?: "تعذر تحديث الغرفة" }
        }
    }

    fun toggleRoomReadOnly(room: ChatRoom, enabled: Boolean) {
        viewModelScope.launch {
            _isUpdatingReadOnly.value = true
            repository.setRoomReadOnly(room, enabled)
                .onSuccess {
                    _feedback.value = if (enabled) {
                        "تم تفعيل وضع القراءة فقط في الغرفة"
                    } else {
                        "تم إيقاف وضع القراءة فقط وإتاحة الإرسال للأعضاء"
                    }
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر تغيير وضع القراءة فقط"
                }
            _isUpdatingReadOnly.value = false
        }
    }

    fun setComposerAutoDeleteSeconds(seconds: Long?) {
        val sanitized = seconds?.coerceIn(0L, ChatRoom.MAX_AUTO_DELETE_SECONDS)
        _composerAutoDeleteOverride.value = sanitized
        _feedback.value = if (sanitized == null || sanitized == 0L) {
            "تم إيقاف مؤقت الحذف التلقائي لرسائلك الجديدة"
        } else {
            "سيتم حذف رسائلك الجديدة بعد ${ChatRoom.formatAutoDeleteDuration(sanitized)} من قراءتها"
        }
    }

    fun updateRoomAutoDeleteTimer(room: ChatRoom, seconds: Long, isAdmin: Boolean = false) {
        val sanitized = seconds.coerceIn(0L, ChatRoom.MAX_AUTO_DELETE_SECONDS)
        if (!room.canEditAutoDeleteTimer(currentUserId, isAdmin)) {
            setComposerAutoDeleteSeconds(sanitized)
            return
        }
        viewModelScope.launch {
            _isUpdatingAutoDelete.value = true
            repository.updateRoomAutoDeleteTimer(room, sanitized)
                .onSuccess {
                    _composerAutoDeleteOverride.value = null
                    _feedback.value = if (sanitized > 0L) {
                        "تم ضبط الحذف التلقائي للرسائل بعد القراءة (${ChatRoom.formatAutoDeleteDuration(sanitized)}) عبر Cloud Functions"
                    } else {
                        "تم إيقاف الحذف التلقائي للرسائل في الغرفة"
                    }
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر تحديث مؤقت الحذف التلقائي"
                }
            _isUpdatingAutoDelete.value = false
        }
    }

    fun toggleArchiveRoom(room: ChatRoom, archive: Boolean) {
        viewModelScope.launch {
            _isUpdatingArchive.value = true
            val result = if (archive) {
                repository.archiveRoom(room)
            } else {
                repository.unarchiveRoom(room.id, room.name)
            }
            result
                .onSuccess {
                    _feedback.value = if (archive) {
                        "تم نقل «${room.name}» إلى قسم الأرشيف"
                    } else {
                        "تمت استعادة «${room.name}» إلى القائمة الرئيسية"
                    }
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر تحديث حالة الأرشفة"
                }
            _isUpdatingArchive.value = false
        }
    }

    fun leaveRoom(room: ChatRoom, onLeft: () -> Unit) {
        viewModelScope.launch {
            repository.leaveRoom(room)
                .onSuccess { onLeft() }
                .onFailure { err -> _feedback.value = err.localizedMessage ?: "تعذر مغادرة الغرفة" }
        }
    }

    fun deleteRoom(room: ChatRoom, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteRoom(room)
                .onSuccess { onDeleted() }
                .onFailure { err -> _feedback.value = err.localizedMessage ?: "تعذر حذف الغرفة" }
        }
    }

    fun blockUser(
        targetUserId: String,
        handle: String,
        displayName: String,
        avatarColor: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.blockUser(targetUserId, handle, displayName, avatarColor)
                .onSuccess {
                    if (_replyingToMessage.value?.senderId == targetUserId) {
                        _replyingToMessage.value = null
                    }
                    _feedback.value = "تم حظر @$handle وإخفاء رسائله"
                    onSuccess()
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر حظر المستخدم"
                }
        }
    }

    fun unblockUser(targetUserId: String, handle: String) {
        viewModelScope.launch {
            repository.unblockUser(targetUserId, handle)
                .onSuccess {
                    _feedback.value = "تم إلغاء حظر @$handle"
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر إلغاء الحظر"
                }
        }
    }

    fun sendChatRequest(
        sender: UserAccount,
        targetUserId: String,
        targetHandle: String,
        targetDisplayName: String,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.sendChatRequest(
                sender = sender,
                targetUserId = targetUserId,
                targetHandle = targetHandle,
                targetDisplayName = targetDisplayName,
                rawNote = note
            )
                .onSuccess {
                    _feedback.value = "تم إرسال طلب الدردشة إلى @$targetHandle"
                    onSuccess()
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر إرسال طلب الدردشة"
                }
        }
    }

    fun addFriend(target: UserDirectoryEntry) {
        viewModelScope.launch {
            repository.addFriend(target)
                .onSuccess {
                    _feedback.value = "تمت إضافة ${target.displayName} إلى قائمة الأصدقاء"
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر إضافة الصديق"
                }
        }
    }

    fun removeFriend(friendUserId: String, friendHandle: String) {
        viewModelScope.launch {
            repository.removeFriend(friendUserId, friendHandle)
                .onSuccess {
                    _feedback.value = "تمت إزالة @$friendHandle من قائمة الأصدقاء"
                }
                .onFailure { err ->
                    _feedback.value = err.localizedMessage ?: "تعذر إزالة الصديق"
                }
        }
    }

    fun exportChatHistory(
        context: Context,
        room: ChatRoom,
        format: ExportFormat,
        outputUri: Uri
    ) {
        if (_isExportingChat.value) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isExportingChat.value = true
            try {
                val fetchedMessages = repository.fetchAllRoomMessages(room)
                    .getOrElse {
                        (messagesState.value as? UiState.Success)?.data ?: throw it
                    }
                val blocked = blockedUserIds.value
                val exportableMessages = fetchedMessages.filterNot { it.senderId in blocked }

                val missingSenderIds = exportableMessages
                    .map { it.senderId }
                    .distinct()
                    .filter { it.isNotBlank() && it !in _senderProfiles.value }
                if (missingSenderIds.isNotEmpty()) {
                    repository.fetchUserProfilesByIds(missingSenderIds)
                        .onSuccess { fetched ->
                            if (fetched.isNotEmpty()) {
                                _senderProfiles.value = _senderProfiles.value + fetched
                            }
                        }
                }
                val profilesSnapshot = _senderProfiles.value

                val writeResult = withContext(Dispatchers.IO) {
                    ChatHistoryExporter.writeExportToUri(
                        context = appContext,
                        outputUri = outputUri,
                        format = format,
                        room = room,
                        messages = exportableMessages,
                        senderProfiles = profilesSnapshot
                    )
                }
                writeResult
                    .onSuccess { count ->
                        _exportedFileEvent.value = ExportedFileEvent(
                            uri = outputUri,
                            mimeType = format.mimeType,
                            messageCount = count,
                            format = format
                        )
                    }
                    .onFailure { err ->
                        _feedback.value = err.localizedMessage ?: "تعذر حفظ ملف التصدير"
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _feedback.value = e.localizedMessage ?: "تعذر تصدير سجل المحادثة"
            } finally {
                _isExportingChat.value = false
            }
        }
    }
}

data class ExportedFileEvent(
    val uri: Uri,
    val mimeType: String,
    val messageCount: Int,
    val format: ExportFormat
)
