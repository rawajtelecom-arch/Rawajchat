package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.GifBox
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import android.app.Activity
import android.speech.RecognizerIntent
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.SpeakerNotesOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.firebase.RawjChatRepository
import com.example.data.firebase.RealtimePresenceRepository
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MediaType
import com.example.data.model.RoomVisibility
import com.example.data.model.ScheduledMessage
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.preferences.ChatBackgroundMode
import com.example.data.preferences.ChatBackgroundPreferences
import com.example.media.ChatHistoryExporter
import com.example.media.ExportFormat
import com.example.media.SpeechToTextHelper
import com.example.media.VoiceNotePlayer
import com.example.media.VoiceNoteRecorder
import com.example.notifications.ChatNotificationHelper
import com.example.ui.components.ChatCoilImage
import com.example.ui.components.StatusPill
import com.example.ui.components.UserAvatarBadge
import com.example.ui.components.parseHexColorSafe
import com.example.ui.theme.AmberGold
import com.example.ui.theme.OnlineEmerald
import com.example.ui.viewmodel.ChatRoomViewModel
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Convenience entry point for [ChatScreen] that resolves [ChatRoomViewModel]
 * directly against the Firestore `rooms/{roomId}/messages` collection.
 */
@Composable
fun ChatScreen(
    roomId: String,
    currentUserId: String,
    currentAccount: UserAccount,
    isAdmin: Boolean = false,
    onNavigateBack: () -> Unit = {}
) {
    val chatViewModel: ChatRoomViewModel = viewModel(
        key = "chat_${currentUserId}_$roomId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                ChatRoomViewModel(
                    repository = RawjChatRepository(db),
                    roomId = roomId,
                    currentUserId = currentUserId,
                    presenceRepository = RealtimePresenceRepository.getInstance(app.applicationContext),
                    backgroundPreferences = ChatBackgroundPreferences(app.applicationContext)
                )
            }
        }
    )
    ChatScreen(
        currentUserId = currentUserId,
        currentAccount = currentAccount,
        isAdmin = isAdmin,
        viewModel = chatViewModel,
        onNavigateBack = onNavigateBack
    )
}

/**
 * Displays real-time messages from a Firestore room collection (`rooms/{roomId}/messages`)
 * together with a composer input field for sending new messages and media attachments.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    currentUserId: String,
    currentAccount: UserAccount,
    isAdmin: Boolean = false,
    viewModel: ChatRoomViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val roomState by viewModel.roomState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val isLoadingOlderMessages by viewModel.isLoadingOlderMessages.collectAsStateWithLifecycle()
    val hasMoreOlderMessages by viewModel.hasMoreOlderMessages.collectAsStateWithLifecycle()
    val olderMessagesError by viewModel.olderMessagesError.collectAsStateWithLifecycle()
    val senderProfiles by viewModel.senderProfiles.collectAsStateWithLifecycle()
    val presenceMap by viewModel.presenceMap.collectAsStateWithLifecycle()
    val roomPresenceMap by viewModel.roomPresenceMap.collectAsStateWithLifecycle()
    val presenceConnectionStatus by viewModel.presenceConnectionStatus.collectAsStateWithLifecycle()
    val pendingMedia by viewModel.pendingMedia.collectAsStateWithLifecycle()
    val isCompressing by viewModel.isCompressingMedia.collectAsStateWithLifecycle()
    val isSending by viewModel.isSending.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val editingMessage by viewModel.editingMessage.collectAsStateWithLifecycle()
    val replyingToMessage by viewModel.replyingToMessage.collectAsStateWithLifecycle()
    val composerLinkPreview by viewModel.composerLinkPreview.collectAsStateWithLifecycle()
    val isLoadingLinkPreview by viewModel.isLoadingLinkPreview.collectAsStateWithLifecycle()
    val isUpdatingModerators by viewModel.isUpdatingModerators.collectAsStateWithLifecycle()
    val isUpdatingReadOnly by viewModel.isUpdatingReadOnly.collectAsStateWithLifecycle()
    val isUpdatingAutoDelete by viewModel.isUpdatingAutoDelete.collectAsStateWithLifecycle()
    val composerAutoDeleteOverride by viewModel.composerAutoDeleteOverride.collectAsStateWithLifecycle()
    val currentTimeMillis by viewModel.currentTimeMillis.collectAsStateWithLifecycle()
    val isRoomArchived by viewModel.isRoomArchived.collectAsStateWithLifecycle()
    val isUpdatingArchive by viewModel.isUpdatingArchive.collectAsStateWithLifecycle()
    val isUpdatingPin by viewModel.isUpdatingPin.collectAsStateWithLifecycle()
    val isScheduling by viewModel.isScheduling.collectAsStateWithLifecycle()
    val scheduledMessages by viewModel.scheduledMessages.collectAsStateWithLifecycle()
    val pendingScheduledMessages by viewModel.pendingScheduledMessages.collectAsStateWithLifecycle()
    val blockedUserIds by viewModel.blockedUserIds.collectAsStateWithLifecycle()
    val friendIds by viewModel.friendIds.collectAsStateWithLifecycle()
    val roomBackground by viewModel.roomBackground.collectAsStateWithLifecycle()
    val isUpdatingBackground by viewModel.isUpdatingBackground.collectAsStateWithLifecycle()
    val isExportingChat by viewModel.isExportingChat.collectAsStateWithLifecycle()
    val exportedFileEvent by viewModel.exportedFileEvent.collectAsStateWithLifecycle()
    val gifSearchQuery by viewModel.gifSearchQuery.collectAsStateWithLifecycle()
    val gifUiState by viewModel.gifUiState.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()

    var messageInput by remember { mutableStateOf("") }
    var showAttachmentMenu by remember { mutableStateOf(false) }
    var showGifPickerSheet by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showAutoDeleteDialog by remember { mutableStateOf(false) }
    var reschedulingTarget by remember { mutableStateOf<ScheduledMessage?>(null) }
    var showScheduledSheet by remember { mutableStateOf(false) }
    var showPinnedSheet by remember { mutableStateOf(false) }
    var highlightedMessageId by remember { mutableStateOf<String?>(null) }
    var showRoomInfoSheet by remember { mutableStateOf(false) }
    var showRoomPresenceSheet by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var inspectedOtherUser by remember { mutableStateOf<UserAccount?>(null) }
    var previewImageMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var previewVideoMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var inspectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var reactionDetailsTarget by remember { mutableStateOf<Pair<ChatMessage, String?>?>(null) }
    var pendingDeleteMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showLeaveRoomConfirm by remember { mutableStateOf(false) }
    var showDeleteRoomConfirm by remember { mutableStateOf(false) }
    var activeActionBarState by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val messageInputFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var lastNotifiedMessageId by remember { mutableStateOf<String?>(null) }
    var lastObservedLatestMessageId by remember { mutableStateOf<String?>(null) }
    var hasDoneInitialScroll by remember { mutableStateOf(false) }
    var pendingAnchorMessageId by remember { mutableStateOf<String?>(null) }
    var pendingAnchorScrollOffset by remember { mutableIntStateOf(0) }
    var previousOldestMessageId by remember { mutableStateOf<String?>(null) }
    var pendingJumpTargetMessageId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && activeActionBarState != null) {
            activeActionBarState = null
        }
    }

    LaunchedEffect(replyingToMessage?.id) {
        if (replyingToMessage != null && editingMessage == null) {
            runCatching { messageInputFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    val voicePlayer = remember(context) {
        VoiceNotePlayer(
            context = context.applicationContext,
            scope = coroutineScope,
            onError = { errMsg -> viewModel.showFeedbackMessage(errMsg) }
        )
    }
    val voiceRecorder = remember(context) {
        VoiceNoteRecorder(
            context = context.applicationContext,
            scope = coroutineScope,
            onAutoStopReached = { media ->
                viewModel.attachRecordedAudio(media)
                viewModel.showFeedbackMessage("تم بلوغ الحد الأقصى للتسجيل (3 دقائق) وتجهيز الملاحظة الصوتية")
            },
            onError = { errMsg -> viewModel.showFeedbackMessage(errMsg) }
        )
    }
    val recordingState by voiceRecorder.state.collectAsStateWithLifecycle()
    val playbackState by voicePlayer.state.collectAsStateWithLifecycle()

    val submitSpokenText: (String) -> Unit = rememberUpdatedState(newValue = { spokenText: String ->
        val cleanText = spokenText.trim()
        val activeRoom = (roomState as? UiState.Success)?.data
        if (cleanText.isNotEmpty() && activeRoom != null &&
            !(activeRoom.readOnly && !activeRoom.isModerator(currentUserId) && !isAdmin)
        ) {
            viewModel.submitMessageOrEdit(
                room = activeRoom,
                sender = currentAccount,
                text = cleanText,
                isAdmin = isAdmin,
                onComplete = {
                    messageInput = ""
                    viewModel.showFeedbackMessage(context.getString(R.string.speech_sent_feedback))
                }
            )
        } else if (cleanText.isNotEmpty()) {
            messageInput = cleanText
            viewModel.onMessageInputChanged(cleanText)
        }
    }).value

    val speechHelper = remember(context) {
        SpeechToTextHelper(
            context = context.applicationContext,
            onTranscriptReady = { recognized ->
                submitSpokenText(recognized)
            },
            onError = { errMsg ->
                viewModel.showFeedbackMessage(errMsg)
            }
        )
    }
    val speechState by speechHelper.state.collectAsStateWithLifecycle()

    val speechIntentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
            val transcript = matches.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            if (transcript.isNotEmpty()) {
                submitSpokenText(transcript)
            } else {
                viewModel.showFeedbackMessage(context.getString(R.string.speech_no_match_error))
            }
        }
    }

    val startSpeechToText: () -> Unit = {
        voicePlayer.stop()
        if (!speechHelper.startListening()) {
            runCatching {
                speechIntentFallbackLauncher.launch(speechHelper.buildFallbackRecognizerIntent())
            }.onFailure {
                viewModel.showFeedbackMessage(context.getString(R.string.speech_unavailable_error))
            }
        }
    }

    DisposableEffect(voiceRecorder, voicePlayer, speechHelper) {
        onDispose {
            voiceRecorder.release()
            voicePlayer.stop()
            speechHelper.release()
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voicePlayer.stop()
            voiceRecorder.startRecording()
        } else {
            viewModel.showFeedbackMessage(context.getString(R.string.mic_permission_denied))
        }
    }

    val speechPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startSpeechToText()
        } else {
            viewModel.showFeedbackMessage(context.getString(R.string.mic_permission_denied))
        }
    }

    LaunchedEffect(editingMessage) {
        editingMessage?.let { msg ->
            messageInput = msg.text
        }
    }

    LaunchedEffect(feedback) {
        feedback?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    LaunchedEffect(exportedFileEvent) {
        val event = exportedFileEvent ?: return@LaunchedEffect
        viewModel.clearExportedFileEvent()
        val result = snackbarHostState.showSnackbar(
            message = "تم حفظ سجل المحادثة (${event.messageCount} رسالة) بصيغة ${event.format.displayLabel}",
            actionLabel = context.getString(R.string.export_chat_open_action),
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(event.uri, event.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { context.startActivity(viewIntent) }.onFailure {
                snackbarHostState.showSnackbar("تم حفظ الملف محلياً، ولا يوجد تطبيق مثبّت لفتح صيغة ${event.format.displayLabel}")
            }
        }
    }

    val galleryImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachPickedImage(context, uri)
        }
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachPickedMedia(context, uri)
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.attachPickedDocument(context, uri)
        }
    }

    val room = (roomState as? UiState.Success)?.data
    val txtExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExportFormat.TXT.mimeType)
    ) { uri ->
        val currentRoom = room
        if (uri != null && currentRoom != null) {
            showExportDialog = false
            viewModel.exportChatHistory(context, currentRoom, ExportFormat.TXT, uri)
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExportFormat.PDF.mimeType)
    ) { uri ->
        val currentRoom = room
        if (uri != null && currentRoom != null) {
            showExportDialog = false
            viewModel.exportChatHistory(context, currentRoom, ExportFormat.PDF, uri)
        }
    }
    val allMessages = (messagesState as? UiState.Success)?.data.orEmpty()
    val messages = remember(allMessages, blockedUserIds, currentTimeMillis) {
        allMessages.filterNot { msg ->
            msg.senderId in blockedUserIds ||
                (msg.autoDeleteAt != null && currentTimeMillis >= msg.autoDeleteAt.toDate().time + 1_500L)
        }
    }
    val pinnedMessages = remember(messages) {
        messages
            .filter { it.pinned }
            .sortedByDescending { it.pinnedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
    }
    val imageMessages = remember(messages) {
        messages.filter {
            (it.parsedMediaType == MediaType.IMAGE || it.parsedMediaType == MediaType.GIF) &&
                (it.mediaUrl.isNotBlank() || !it.localMediaUri.isNullOrBlank() || it.mediaPayload.isNotBlank())
        }
    }
    val hiddenBlockedCount = remember(allMessages, blockedUserIds) {
        allMessages.count { it.senderId in blockedUserIds }
    }
    val latestMessageId = messages.lastOrNull()?.id
    val onlineMembersCount = remember(room?.memberUids, presenceMap, roomPresenceMap) {
        room?.memberUids?.count { uid ->
            presenceMap[uid]?.online == true || uid in roomPresenceMap
        } ?: 0
    }
    val inRoomNowCount = remember(room?.memberUids, roomPresenceMap) {
        room?.memberUids?.count { uid -> uid in roomPresenceMap } ?: roomPresenceMap.size
    }
    val isOwnerOnline = room?.ownerId?.let {
        presenceMap[it]?.online == true || it in roomPresenceMap
    } == true
    val isModeratorOrAdmin = room?.isModerator(currentUserId) == true || isAdmin
    val isReadOnlyLockedForUser = room?.readOnly == true && !isModeratorOrAdmin

    LaunchedEffect(highlightedMessageId) {
        if (highlightedMessageId != null) {
            kotlinx.coroutines.delay(1800L)
            highlightedMessageId = null
        }
    }

    LaunchedEffect(isReadOnlyLockedForUser) {
        if (isReadOnlyLockedForUser) {
            voiceRecorder.cancelRecording()
            viewModel.cancelReplying()
            viewModel.clearPendingMedia()
        }
    }

    val showPaginationHeader = hasMoreOlderMessages ||
        isLoadingOlderMessages ||
        olderMessagesError != null ||
        messages.size > RawjChatRepository.DEFAULT_MESSAGE_PAGE_SIZE
    val headerItemOffset = if (showPaginationHeader) 1 else 0

    val triggerLoadOlder: () -> Unit = {
        if (hasMoreOlderMessages && !isLoadingOlderMessages) {
            val firstMessageInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                val keyStr = info.key as? String
                keyStr != null && keyStr != "messages_pagination_header"
            }
            if (firstMessageInfo != null) {
                pendingAnchorMessageId = firstMessageInfo.key as? String
                pendingAnchorScrollOffset = (-firstMessageInfo.offset).coerceAtLeast(0)
            } else if (messages.isNotEmpty()) {
                pendingAnchorMessageId = messages.first().id
                pendingAnchorScrollOffset = 0
            }
            viewModel.loadOlderMessages()
        }
    }

    val jumpToMessageOrLoadOlder: (String) -> Unit = { targetId ->
        val targetIdx = messages.indexOfFirst { it.id == targetId }
        if (targetIdx >= 0) {
            pendingJumpTargetMessageId = null
            highlightedMessageId = targetId
            coroutineScope.launch {
                listState.animateScrollToItem(headerItemOffset + targetIdx)
            }
        } else if (hasMoreOlderMessages) {
            pendingJumpTargetMessageId = targetId
            viewModel.showFeedbackMessage(context.getString(R.string.messages_jumping_to_older))
            triggerLoadOlder()
        }
    }

    val oldestMessageId = messages.firstOrNull()?.id
    LaunchedEffect(oldestMessageId, messages.size, headerItemOffset) {
        val anchorId = pendingAnchorMessageId
        val oldFirstId = previousOldestMessageId
        previousOldestMessageId = oldestMessageId
        if (pendingJumpTargetMessageId == null && anchorId != null && oldFirstId != null && oldestMessageId != oldFirstId) {
            val anchorIndex = messages.indexOfFirst { it.id == anchorId }
            if (anchorIndex >= 0) {
                val targetListIndex = headerItemOffset + anchorIndex
                snapshotFlow { listState.layoutInfo.totalItemsCount }
                    .first { count -> count > targetListIndex }
                listState.scrollToItem(targetListIndex, pendingAnchorScrollOffset)
            }
            pendingAnchorMessageId = null
            pendingAnchorScrollOffset = 0
        } else if (pendingJumpTargetMessageId != null) {
            pendingAnchorMessageId = null
            pendingAnchorScrollOffset = 0
        }
    }

    LaunchedEffect(messages, hasMoreOlderMessages, isLoadingOlderMessages, olderMessagesError, pendingJumpTargetMessageId, headerItemOffset) {
        val targetId = pendingJumpTargetMessageId ?: return@LaunchedEffect
        val targetIdx = messages.indexOfFirst { it.id == targetId }
        if (targetIdx >= 0) {
            pendingJumpTargetMessageId = null
            highlightedMessageId = targetId
            val listIdx = headerItemOffset + targetIdx
            snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > listIdx }
            listState.animateScrollToItem(listIdx)
        } else if (!isLoadingOlderMessages && hasMoreOlderMessages && olderMessagesError == null) {
            triggerLoadOlder()
        } else if (!isLoadingOlderMessages && !hasMoreOlderMessages) {
            pendingJumpTargetMessageId = null
        }
    }

    val shouldAutoLoadOlder by remember(
        hasMoreOlderMessages,
        isLoadingOlderMessages,
        olderMessagesError,
        hasDoneInitialScroll,
        messages.size
    ) {
        derivedStateOf {
            hasDoneInitialScroll &&
                hasMoreOlderMessages &&
                !isLoadingOlderMessages &&
                olderMessagesError == null &&
                messages.isNotEmpty() &&
                listState.firstVisibleItemIndex <= 2 &&
                (listState.isScrollInProgress || listState.canScrollForward)
        }
    }

    LaunchedEffect(shouldAutoLoadOlder) {
        if (shouldAutoLoadOlder) {
            triggerLoadOlder()
        }
    }

    val showScrollToLatestButton by remember(messages.size) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalCount = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            totalCount > 0 && lastVisibleIndex < totalCount - 1
        }
    }

    // Automatically scroll to the latest message on initial load and whenever a new message arrives near bottom
    LaunchedEffect(latestMessageId, messages.size, headerItemOffset) {
        if (messages.isEmpty() || latestMessageId == null) return@LaunchedEffect
        val targetIndex = headerItemOffset + messages.lastIndex
        snapshotFlow { listState.layoutInfo.totalItemsCount }
            .first { count -> count > targetIndex }
        if (!hasDoneInitialScroll) {
            listState.scrollToItem(targetIndex)
            hasDoneInitialScroll = true
            lastObservedLatestMessageId = latestMessageId
        } else if (latestMessageId != lastObservedLatestMessageId) {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val isNearBottom = lastVisible >= (layoutInfo.totalItemsCount - 4).coerceAtLeast(0)
            val isOwnLatest = messages.lastOrNull()?.senderId == currentUserId
            if (isNearBottom || isOwnLatest) {
                listState.animateScrollToItem(targetIndex)
            }
            lastObservedLatestMessageId = latestMessageId
        }
    }

    val unreadReceiptSignature = remember(messages, currentUserId, currentAccount.readReceiptsEnabled) {
        if (currentUserId.isBlank()) {
            ""
        } else {
            messages.filter { msg ->
                msg.id.isNotBlank() &&
                    msg.senderId != currentUserId &&
                    (currentUserId !in msg.readByUids ||
                        (currentAccount.readReceiptsEnabled && currentUserId !in msg.readReceipts))
            }.joinToString(separator = ",") { it.id }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, currentUserId) {
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.enterRoomPresence()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.enterRoomPresence()
                Lifecycle.Event.ON_PAUSE -> viewModel.leaveRoomPresence()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.leaveRoomPresence()
        }
    }

    LaunchedEffect(unreadReceiptSignature, currentAccount.readReceiptsEnabled, lifecycleOwner) {
        if (unreadReceiptSignature.isBlank()) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.markVisibleMessagesRead(messages, currentAccount.readReceiptsEnabled)
        }
    }

    LaunchedEffect(latestMessageId, messages.size) {
        if (messages.isNotEmpty()) {
            val latest = messages.last()
            if (currentAccount.notificationsEnabled &&
                latest.senderId != currentUserId &&
                latest.id != lastNotifiedMessageId &&
                lastNotifiedMessageId != null &&
                room != null
            ) {
                ChatNotificationHelper.showIncomingMessageNotification(
                    context = context,
                    roomName = room.name,
                    senderHandle = latest.senderHandle,
                    preview = latest.text.ifBlank { "مرفق وسائط" }
                )
            }
            lastNotifiedMessageId = latest.id
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "العودة"
                        )
                    }
                },
                title = {
                    if (room != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { showRoomInfoSheet = true }
                        ) {
                            UserAvatarBadge(
                                displayName = room.name,
                                colorHex = room.accentColor,
                                size = 38.dp,
                                isOnline = onlineMembersCount > 0 || isOwnerOnline
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = room.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = if (room.roomVisibility == RoomVisibility.PRIVATE) {
                                            Icons.Default.Lock
                                        } else {
                                            Icons.Default.Public
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = if (room.roomVisibility == RoomVisibility.PRIVATE) {
                                            AmberGold
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .clickable { showRoomPresenceSheet = true }
                                        .testTag("chat_presence_subtitle_trigger")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (onlineMembersCount > 0) OnlineEmerald
                                                else MaterialTheme.colorScheme.outline
                                            )
                                    )
                                    val statusText = if (inRoomNowCount > 0) {
                                        "${room.memberCount} أعضاء • $onlineMembersCount متصل • $inRoomNowCount هنا"
                                    } else {
                                        "${room.memberCount} أعضاء • $onlineMembersCount متصل"
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (onlineMembersCount > 0) {
                                            OnlineEmerald
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (room.readOnly || isRoomArchived) {
                                    Spacer(Modifier.height(2.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (room.readOnly) {
                                            StatusPill(
                                                label = stringResource(R.string.read_only_badge),
                                                containerColor = AmberGold.copy(alpha = 0.18f),
                                                contentColor = AmberGold,
                                                icon = Icons.Default.SpeakerNotesOff,
                                                modifier = Modifier.testTag("chat_read_only_badge")
                                            )
                                        }
                                        if (isRoomArchived) {
                                            StatusPill(
                                                label = stringResource(R.string.archived_badge),
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                icon = Icons.Default.Archive,
                                                modifier = Modifier.testTag("chat_archived_badge")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text("غرفة الدردشة")
                    }
                },
                actions = {
                    if (room != null) {
                        val effectiveAutoDeleteSeconds = if (room.canEditAutoDeleteTimer(currentUserId, isAdmin)) {
                            room.autoDeleteAfterReadSeconds
                        } else {
                            composerAutoDeleteOverride ?: room.autoDeleteAfterReadSeconds
                        }
                        IconButton(
                            onClick = { showAutoDeleteDialog = true },
                            modifier = Modifier.testTag("chat_auto_delete_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (effectiveAutoDeleteSeconds > 0L) {
                                        Badge(containerColor = AmberGold) {
                                            Text(ChatRoom.formatShortDurationBadge(effectiveAutoDeleteSeconds))
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoDelete,
                                    contentDescription = stringResource(R.string.auto_delete_title),
                                    tint = if (effectiveAutoDeleteSeconds > 0L) {
                                        AmberGold
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                        IconButton(
                            onClick = { showRoomPresenceSheet = true },
                            modifier = Modifier.testTag("chat_room_presence_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (onlineMembersCount > 0) {
                                        Badge(containerColor = OnlineEmerald) {
                                            Text(onlineMembersCount.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Sensors,
                                    contentDescription = stringResource(R.string.room_presence_title),
                                    tint = if (onlineMembersCount > 0) {
                                        OnlineEmerald
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                        IconButton(
                            onClick = { showScheduledSheet = true },
                            modifier = Modifier.testTag("open_scheduled_sheet_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (pendingScheduledMessages.isNotEmpty()) {
                                        Badge {
                                            Text(pendingScheduledMessages.size.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = stringResource(R.string.scheduled_messages_title)
                                )
                            }
                        }
                        IconButton(
                            onClick = { showExportDialog = true },
                            enabled = !isExportingChat,
                            modifier = Modifier.testTag("export_chat_button")
                        ) {
                            if (isExportingChat) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.FileDownload,
                                    contentDescription = stringResource(R.string.export_chat_action)
                                )
                            }
                        }
                        IconButton(
                            onClick = { showRoomInfoSheet = true },
                            modifier = Modifier.testTag("room_info_button")
                        ) {
                            Icon(Icons.Default.Info, contentDescription = "معلومات الغرفة")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .navigationBarsPadding()
                .imePadding()
        ) {
            val customBgModifier = when (roomBackground.mode) {
                ChatBackgroundMode.COLOR -> Modifier
                    .background(parseHexColorSafe(roomBackground.colorHex, MaterialTheme.colorScheme.background))
                    .testTag("chat_custom_color_background")
                else -> Modifier
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(customBgModifier),
                contentAlignment = Alignment.TopCenter
            ) {
                if (roomBackground.mode == ChatBackgroundMode.PRESET_IMAGE) {
                    val presetWallpaper = ChatBackgroundPreferences.findPresetById(roomBackground.presetImageId)
                    if (presetWallpaper != null) {
                        Image(
                            painter = painterResource(id = presetWallpaper.drawableResId),
                            contentDescription = stringResource(presetWallpaper.labelResId),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("chat_preset_image_background")
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.22f))
                        )
                    }
                } else if (roomBackground.mode == ChatBackgroundMode.IMAGE && roomBackground.imagePath.isNotBlank()) {
                    ChatCoilImage(
                        model = File(roomBackground.imagePath),
                        contentDescription = stringResource(R.string.chat_bg_image_label),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("chat_custom_image_background")
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.25f))
                    )
                }

                Box(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize()
                ) {
                    when (val state = messagesState) {
                        is UiState.Loading -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }

                        is UiState.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = state.message,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        is UiState.Success -> {
                            if (messages.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        color = if (roomBackground.mode != ChatBackgroundMode.DEFAULT) {
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
                                        } else {
                                            androidx.compose.ui.graphics.Color.Transparent
                                        },
                                        shape = MaterialTheme.shapes.large
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = "ابدأ المحادثة الآن!",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = "أرسل رسالة نصية أو أرفق صورة أو فيديو بضغط تلقائي.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    AnimatedVisibility(visible = pinnedMessages.isNotEmpty()) {
                                        PinnedMessagesTopBanner(
                                            pinnedMessages = pinnedMessages,
                                            senderProfiles = senderProfiles,
                                            canUnpin = !isReadOnlyLockedForUser,
                                            isBusy = isUpdatingPin,
                                            onJumpToMessage = { target ->
                                                jumpToMessageOrLoadOlder(target.id)
                                            },
                                            onUnpinMessage = { target ->
                                                room?.let {
                                                    viewModel.togglePinMessage(it, target, currentAccount, isAdmin)
                                                }
                                            },
                                            onOpenAllPinned = { showPinnedSheet = true }
                                        )
                                    }
                                    if (hiddenBlockedCount > 0) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showRoomInfoSheet = true }
                                                .testTag("blocked_messages_hidden_banner")
                                        ) {
                                            Text(
                                                text = "تم إخفاء $hiddenBlockedCount رسالة من مستخدمين محظورين",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                    LazyColumn(
                                        state = listState,
                                        contentPadding = PaddingValues(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .testTag("messages_list")
                                    ) {
                                        if (showPaginationHeader) {
                                            item(key = "messages_pagination_header") {
                                                MessagesPaginationHeader(
                                                    loadedCount = messages.size,
                                                    hasMoreOlder = hasMoreOlderMessages,
                                                    isLoadingOlder = isLoadingOlderMessages,
                                                    errorMessage = olderMessagesError,
                                                    onLoadOlder = triggerLoadOlder
                                                )
                                            }
                                        }
                                        items(messages, key = { it.id }) { msg ->
                                            val senderProfile = senderProfiles[msg.senderId]
                                                ?: if (msg.senderId == currentUserId) currentAccount else null
                                            val isOwnMessage = msg.senderId == currentUserId
                                            val isSenderOnline = presenceMap[msg.senderId]?.online == true ||
                                                msg.senderId in roomPresenceMap
                                            val canModerateRoom = room?.isModerator(currentUserId) == true || isAdmin
                                            val senderRoleLabel = when {
                                                msg.senderId == room?.ownerId -> stringResource(R.string.role_owner)
                                                msg.senderId in (room?.moderatorUids ?: emptyList()) -> stringResource(R.string.role_moderator)
                                                else -> null
                                            }
                                            MessageBubbleItem(
                                                message = msg,
                                                currentUserId = currentUserId,
                                                senderProfile = senderProfile,
                                                isOwnMessage = isOwnMessage,
                                                isSenderOnline = isSenderOnline,
                                                senderRoleLabel = senderRoleLabel,
                                                canReply = !isReadOnlyLockedForUser,
                                                canModerateDelete = canModerateRoom,
                                                canPinMessages = !isReadOnlyLockedForUser,
                                                currentTimeMillis = currentTimeMillis,
                                                isHighlighted = msg.id == highlightedMessageId,
                                                isReactionPickerOpen = activeActionBarState?.first == msg.id &&
                                                    activeActionBarState?.second == false,
                                                isLongPressActionsOpen = activeActionBarState?.first == msg.id &&
                                                    activeActionBarState?.second == true,
                                                onToggleReactionPicker = {
                                                    val isAlreadyOpen = activeActionBarState?.first == msg.id &&
                                                        activeActionBarState?.second == false
                                                    activeActionBarState = if (isAlreadyOpen) null else (msg.id to false)
                                                },
                                                onToggleLongPressActions = {
                                                    val isAlreadyOpen = activeActionBarState?.first == msg.id &&
                                                        activeActionBarState?.second == true
                                                    activeActionBarState = if (isAlreadyOpen) null else (msg.id to true)
                                                },
                                                onDismissActionBar = {
                                                    if (activeActionBarState?.first == msg.id) {
                                                        activeActionBarState = null
                                                    }
                                                },
                                                onImageClick = { previewImageMessage = msg },
                                                onVideoClick = { previewVideoMessage = msg },
                                                onDocumentClick = {
                                                    val docUrl = msg.mediaUrl.trim()
                                                    if (!docUrl.startsWith("https://") && !docUrl.startsWith("http://")) {
                                                        viewModel.showFeedbackMessage("رابط المستند غير متاح بعد")
                                                    } else {
                                                        val docIntent = Intent(Intent.ACTION_VIEW).apply {
                                                            val mime = msg.fileMimeType.takeIf { it.isNotBlank() }
                                                            if (mime != null) {
                                                                setDataAndType(Uri.parse(docUrl), mime)
                                                            } else {
                                                                data = Uri.parse(docUrl)
                                                            }
                                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        }
                                                        runCatching { context.startActivity(docIntent) }.onFailure {
                                                            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(docUrl))
                                                            runCatching { context.startActivity(browserIntent) }.onFailure {
                                                                viewModel.showFeedbackMessage("لا يوجد تطبيق مثبّت لفتح هذا النوع من المستندات")
                                                            }
                                                        }
                                                    }
                                                },
                                                audioPlaybackState = playbackState,
                                                onAudioTogglePlay = {
                                                    val audioSource = msg.mediaUrl.ifBlank { msg.localMediaUri.orEmpty() }
                                                    voicePlayer.togglePlayPause(msg.id, audioSource, msg.mediaDurationMs)
                                                },
                                                onAudioSeekTo = { targetMs ->
                                                    voicePlayer.seekTo(msg.id, targetMs)
                                                },
                                                onToggleReaction = { emoji -> viewModel.toggleReaction(msg, emoji) },
                                                onReactionDetailsClick = { emoji ->
                                                    viewModel.ensureSenderProfilesLoaded(msg.reactions.keys)
                                                    reactionDetailsTarget = msg to emoji
                                                },
                                                onReplyClick = {
                                                    if (isReadOnlyLockedForUser) {
                                                        viewModel.showFeedbackMessage(
                                                            context.getString(R.string.read_only_composer_notice)
                                                        )
                                                    } else {
                                                        viewModel.startReplying(msg)
                                                    }
                                                },
                                                onPinClick = {
                                                    room?.let {
                                                        viewModel.togglePinMessage(it, msg, currentAccount, isAdmin)
                                                    }
                                                },
                                                onQuotedMessageClick = { targetMessageId ->
                                                    jumpToMessageOrLoadOlder(targetMessageId)
                                                },
                                                onSenderProfileClick = {
                                                    if (!isOwnMessage) {
                                                        viewModel.ensureSenderProfilesLoaded(listOf(msg.senderId))
                                                        inspectedOtherUser = senderProfile ?: UserAccount(
                                                            id = msg.senderId,
                                                            userId = msg.senderId,
                                                            handle = msg.senderHandle,
                                                            displayName = msg.senderDisplayName,
                                                            avatarColor = msg.senderAvatarColor
                                                        )
                                                    }
                                                },
                                                onEditClick = { viewModel.startEditing(msg) },
                                                onDeleteClick = {
                                                    if (isOwnMessage || canModerateRoom) {
                                                        pendingDeleteMessage = msg
                                                    }
                                                },
                                                onDetailsClick = {
                                                    viewModel.ensureSenderProfilesLoaded(msg.readByUids + msg.readReceipts.keys)
                                                    inspectedMessage = msg
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showScrollToLatestButton && messages.isNotEmpty(),
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                if (messages.isNotEmpty()) {
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(headerItemOffset + messages.lastIndex)
                                    }
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("scroll_to_latest_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "الانتقال إلى أحدث رسالة"
                            )
                        }
                    }
                }
            }

            // Message Composer Area
            Surface(
                tonalElevation = 3.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    AutoDeleteRoomBanner(
                        roomSeconds = room?.autoDeleteAfterReadSeconds ?: 0L,
                        composerOverrideSeconds = composerAutoDeleteOverride,
                        onClick = { showAutoDeleteDialog = true }
                    )

                    if (pendingScheduledMessages.isNotEmpty()) {
                        val nextSchedule = pendingScheduledMessages.firstOrNull()
                        val nextDateLabel = remember(nextSchedule?.scheduledAt) {
                            nextSchedule?.scheduledAt?.toDate()?.let { date ->
                                SimpleDateFormat("d MMM • hh:mm a", Locale("ar")).format(date)
                            } ?: ""
                        }
                        Surface(
                            onClick = { showScheduledSheet = true },
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .testTag("scheduled_messages_banner")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ScheduleSend,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${pendingScheduledMessages.size} رسالة مجدولة (Cloud Functions) • التالي: $nextDateLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (isReadOnlyLockedForUser) {
                        Surface(
                            color = AmberGold.copy(alpha = 0.16f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .testTag("read_only_composer_banner")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SpeakerNotesOff,
                                    contentDescription = null,
                                    tint = AmberGold,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.read_only_composer_notice),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    } else if (room?.readOnly == true) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .testTag("read_only_moderator_banner")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SpeakerNotesOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.read_only_moderator_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = editingMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .testTag("editing_message_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.edit_message_action),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Text(
                                        text = "ستظهر علامة \"${stringResource(R.string.edited_badge)}\" بجانب الرسالة للجميع",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        viewModel.cancelEditing()
                                        messageInput = ""
                                    },
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("cancel_edit_button")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "إلغاء التعديل")
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = replyingToMessage != null && editingMessage == null) {
                        replyingToMessage?.let { target ->
                            val targetProfile = senderProfiles[target.senderId]
                                ?: if (target.senderId == currentUserId) currentAccount else null
                            val resolvedReplyName = targetProfile?.displayName?.takeIf { it.isNotBlank() }
                                ?: target.senderDisplayName.ifBlank { "@${target.senderHandle}" }
                            ComposerReplyBanner(
                                message = target,
                                senderDisplayName = resolvedReplyName,
                                onQuoteClick = {
                                    jumpToMessageOrLoadOlder(target.id)
                                },
                                onDismiss = viewModel::cancelReplying
                            )
                        }
                    }

                    AnimatedVisibility(visible = isLoadingLinkPreview || composerLinkPreview != null) {
                        ComposerLinkPreviewBanner(
                            isLoading = isLoadingLinkPreview,
                            preview = composerLinkPreview,
                            onDismiss = viewModel::dismissComposerLinkPreview
                        )
                    }

                    AnimatedVisibility(visible = speechState.isListening) {
                        SpeechListeningBanner(
                            speechState = speechState,
                            onToggleLanguage = speechHelper::setLanguage,
                            onStopAndSend = speechHelper::stopListening,
                            onCancel = speechHelper::cancel
                        )
                    }

                    AnimatedVisibility(visible = recordingState.isRecording) {
                        VoiceRecordingBanner(
                            recordingState = recordingState,
                            onCancel = { voiceRecorder.cancelRecording() },
                            onStopAttach = {
                                voiceRecorder.stopRecording()
                                    .onSuccess { media -> viewModel.attachRecordedAudio(media) }
                                    .onFailure { err ->
                                        viewModel.showFeedbackMessage(
                                            err.localizedMessage ?: context.getString(R.string.voice_note_too_short)
                                        )
                                    }
                            },
                            onSendNow = {
                                voiceRecorder.stopRecording()
                                    .onSuccess { media ->
                                        val activeRoom = room
                                        viewModel.attachRecordedAudio(media)
                                        if (activeRoom != null) {
                                            val caption = messageInput
                                            viewModel.submitMessageOrEdit(
                                                room = activeRoom,
                                                sender = currentAccount,
                                                text = caption,
                                                onComplete = { messageInput = "" }
                                            )
                                        }
                                    }
                                    .onFailure { err ->
                                        viewModel.showFeedbackMessage(
                                            err.localizedMessage ?: context.getString(R.string.voice_note_too_short)
                                        )
                                    }
                            }
                        )
                    }

                    AnimatedVisibility(visible = isCompressing || pendingMedia != null) {
                        val isPreviewPlaying = pendingMedia?.mediaType == MediaType.AUDIO &&
                            playbackState.activeMessageId == "pending_audio_preview" &&
                            playbackState.isPlaying
                        PendingMediaBanner(
                            isCompressing = isCompressing,
                            media = pendingMedia,
                            uploadProgress = uploadProgress,
                            isPreviewAudioPlaying = isPreviewPlaying,
                            onPreviewAudioToggle = pendingMedia?.takeIf { it.mediaType == MediaType.AUDIO }?.let { audioMedia ->
                                {
                                    voicePlayer.togglePlayPause(
                                        messageId = "pending_audio_preview",
                                        sourceUriOrUrl = audioMedia.localMediaUri.orEmpty(),
                                        fallbackDurationMs = audioMedia.durationMs
                                    )
                                }
                            },
                            onRemove = {
                                if (playbackState.activeMessageId == "pending_audio_preview") {
                                    voicePlayer.stop()
                                }
                                viewModel.clearPendingMedia()
                            }
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (editingMessage == null) {
                            Box {
                                IconButton(
                                    onClick = { showAttachmentMenu = true },
                                    enabled = !isReadOnlyLockedForUser && !isCompressing && !isSending && !recordingState.isRecording,
                                    modifier = Modifier.testTag("attach_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AttachFile,
                                        contentDescription = stringResource(R.string.attach_menu_cd),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                DropdownMenu(
                                    expanded = showAttachmentMenu,
                                    onDismissRequest = { showAttachmentMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.pick_gallery_image)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.PhotoLibrary,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        onClick = {
                                            showAttachmentMenu = false
                                            galleryImagePickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        modifier = Modifier.testTag("pick_gallery_image_button")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("إرفاق مقطع فيديو") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Videocam,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary
                                            )
                                        },
                                        onClick = {
                                            showAttachmentMenu = false
                                            mediaPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                            )
                                        },
                                        modifier = Modifier.testTag("attach_media_button")
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.attach_document)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Description,
                                                contentDescription = null,
                                                tint = com.example.ui.theme.DocumentWordBlue
                                            )
                                        },
                                        onClick = {
                                            showAttachmentMenu = false
                                            documentPickerLauncher.launch(
                                                arrayOf(
                                                    "application/pdf",
                                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                                    "application/msword"
                                                )
                                            )
                                        },
                                        modifier = Modifier.testTag("attach_document_button")
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.attach_gif)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.GifBox,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.tertiary
                                            )
                                        },
                                        onClick = {
                                            showAttachmentMenu = false
                                            showGifPickerSheet = true
                                            viewModel.loadTrendingGifs()
                                        },
                                        modifier = Modifier.testTag("attach_gif_button")
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (recordingState.isRecording) {
                                        voiceRecorder.stopRecording()
                                            .onSuccess { media -> viewModel.attachRecordedAudio(media) }
                                            .onFailure { err ->
                                                viewModel.showFeedbackMessage(
                                                    err.localizedMessage ?: context.getString(R.string.voice_note_too_short)
                                                )
                                            }
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            voicePlayer.stop()
                                            voiceRecorder.startRecording()
                                        } else {
                                            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                enabled = !isReadOnlyLockedForUser && !isCompressing && !isSending && !speechState.isListening,
                                modifier = Modifier.testTag("record_voice_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = stringResource(R.string.record_voice_note),
                                    tint = if (recordingState.isRecording) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.tertiary
                                    }
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (speechState.isListening) {
                                        speechHelper.stopListening()
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            startSpeechToText()
                                        } else {
                                            speechPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                enabled = !isReadOnlyLockedForUser && !isCompressing && !isSending && !recordingState.isRecording,
                                modifier = Modifier.testTag("speech_to_text_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RecordVoiceOver,
                                    contentDescription = stringResource(R.string.speech_to_text_action),
                                    tint = if (speechState.isListening) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = messageInput,
                            onValueChange = { updated ->
                                if (!isReadOnlyLockedForUser) {
                                    val clipped = updated.take(2000)
                                    messageInput = clipped
                                    viewModel.onMessageInputChanged(clipped)
                                }
                            },
                            enabled = !isReadOnlyLockedForUser,
                            readOnly = isReadOnlyLockedForUser,
                            placeholder = {
                                Text(
                                    stringResource(
                                        if (isReadOnlyLockedForUser) {
                                            R.string.read_only_input_placeholder
                                        } else {
                                            R.string.message_placeholder
                                        }
                                    )
                                )
                            },
                            trailingIcon = if (!isReadOnlyLockedForUser && editingMessage == null) {
                                {
                                    IconButton(
                                        onClick = {
                                            showGifPickerSheet = true
                                            viewModel.loadTrendingGifs()
                                        },
                                        enabled = !isCompressing && !isSending && !recordingState.isRecording,
                                        modifier = Modifier.testTag("open_gif_picker_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.GifBox,
                                            contentDescription = stringResource(R.string.gif_picker_title),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(messageInputFocusRequester)
                                .testTag("message_input")
                        )

                        Spacer(Modifier.width(8.dp))

                        val canSend = room != null &&
                            (!isReadOnlyLockedForUser || editingMessage != null) &&
                            !isSending && !isScheduling && !isCompressing &&
                            (messageInput.trim().isNotEmpty() || pendingMedia != null)

                        val canSchedule = room != null &&
                            !isReadOnlyLockedForUser &&
                            !isSending && !isScheduling && !isCompressing

                        if (editingMessage == null && !isReadOnlyLockedForUser) {
                            IconButton(
                                onClick = {
                                    reschedulingTarget = null
                                    showScheduleDialog = true
                                },
                                enabled = canSchedule,
                                modifier = Modifier.testTag("schedule_message_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ScheduleSend,
                                    contentDescription = stringResource(R.string.schedule_message_action),
                                    tint = if (canSchedule) MaterialTheme.colorScheme.secondary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                if (room != null) {
                                    val textToSend = messageInput
                                    viewModel.submitMessageOrEdit(
                                        room = room,
                                        sender = currentAccount,
                                        text = textToSend,
                                        isAdmin = isAdmin,
                                        onComplete = { messageInput = "" }
                                    )
                                }
                            },
                            enabled = canSend,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (canSend) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .testTag("send_message_button")
                        ) {
                            if (isSending || isScheduling) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (editingMessage != null) Icons.Default.Check else Icons.AutoMirrored.Filled.Send,
                                    contentDescription = stringResource(
                                        if (editingMessage != null) R.string.save_edit_action else R.string.send_message
                                    ),
                                    tint = if (canSend) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRoomInfoSheet && room != null) {
        RoomInfoBottomSheet(
            room = room,
            currentUserId = currentUserId,
            isOwner = room.ownerId == currentUserId,
            isAdmin = isAdmin,
            isOwnerOnline = isOwnerOnline,
            memberProfiles = senderProfiles,
            presenceMap = presenceMap,
            roomPresenceMap = roomPresenceMap,
            isUpdatingModerators = isUpdatingModerators,
            isUpdatingReadOnly = isUpdatingReadOnly,
            onToggleReadOnly = { enabled ->
                viewModel.toggleRoomReadOnly(room, enabled)
            },
            composerAutoDeleteOverride = composerAutoDeleteOverride,
            isUpdatingAutoDelete = isUpdatingAutoDelete,
            onOpenAutoDeleteConfig = {
                showRoomInfoSheet = false
                showAutoDeleteDialog = true
            },
            blockedUserIds = blockedUserIds,
            onMemberProfileClick = { memberAccount ->
                viewModel.ensureSenderProfilesLoaded(listOf(memberAccount.userId))
                showRoomInfoSheet = false
                inspectedOtherUser = memberAccount
            },
            roomBackground = roomBackground,
            isUpdatingBackground = isUpdatingBackground,
            onSelectBackgroundColor = viewModel::setRoomBackgroundColor,
            onSelectBackgroundPresetImage = viewModel::setRoomBackgroundPresetImage,
            onSelectBackgroundImage = viewModel::setRoomBackgroundImage,
            onResetBackground = viewModel::resetRoomBackground,
            isExportingChat = isExportingChat,
            onExportChatClick = {
                showRoomInfoSheet = false
                showExportDialog = true
            },
            pinnedCount = pinnedMessages.size,
            onOpenPinnedMessages = {
                showRoomInfoSheet = false
                showPinnedSheet = true
            },
            isRoomArchived = isRoomArchived,
            isUpdatingArchive = isUpdatingArchive,
            onToggleArchiveRoom = { archive ->
                viewModel.toggleArchiveRoom(room, archive)
            },
            onAddModeratorByHandle = { handle, onSuccess ->
                viewModel.addModeratorByHandle(room, handle, onSuccess)
            },
            onToggleModerator = { targetUid ->
                viewModel.toggleModerator(room, targetUid)
            },
            onDismiss = { showRoomInfoSheet = false },
            onUpdateMetadata = { name, topic, color ->
                viewModel.updateRoomMetadata(name, topic, color)
            },
            onLeaveRoom = {
                showRoomInfoSheet = false
                showLeaveRoomConfirm = true
            },
            onDeleteRoom = {
                showRoomInfoSheet = false
                showDeleteRoomConfirm = true
            }
        )
    }

    if (showExportDialog && room != null) {
        ExportChatFormatDialog(
            room = room,
            messageCount = messages.size,
            isExporting = isExportingChat,
            onExportTxt = {
                txtExportLauncher.launch(
                    ChatHistoryExporter.suggestFileName(room.name, ExportFormat.TXT)
                )
            },
            onExportPdf = {
                pdfExportLauncher.launch(
                    ChatHistoryExporter.suggestFileName(room.name, ExportFormat.PDF)
                )
            },
            onDismiss = { showExportDialog = false }
        )
    }

    inspectedOtherUser?.let { target ->
        val resolvedTarget = senderProfiles[target.userId] ?: target
        val isTargetBlocked = resolvedTarget.userId in blockedUserIds
        val targetRole = when {
            resolvedTarget.userId == room?.ownerId -> stringResource(R.string.role_owner)
            resolvedTarget.userId in (room?.moderatorUids ?: emptyList()) -> stringResource(R.string.role_moderator)
            else -> null
        }
        val resolvedDirectoryEntry = com.example.data.model.UserDirectoryEntry(
            id = resolvedTarget.userId,
            userId = resolvedTarget.userId,
            handle = resolvedTarget.handle,
            displayName = resolvedTarget.displayName,
            displayNameLower = resolvedTarget.displayName.lowercase(),
            bio = resolvedTarget.bio,
            avatarColor = resolvedTarget.avatarColor
        )
        val targetGlobalPresence = presenceMap[resolvedTarget.userId]
        val targetRoomPresence = roomPresenceMap[resolvedTarget.userId]
        val isTargetInRoom = targetRoomPresence != null ||
            (targetGlobalPresence?.online == true && targetGlobalPresence.activeRoomId == room?.id)
        val isTargetOnline = isTargetInRoom || targetGlobalPresence?.online == true
        val targetLastSeen = maxOf(
            targetRoomPresence?.lastSeenMillis ?: 0L,
            targetGlobalPresence?.lastSeenMillis ?: 0L
        )
        OtherUserProfileBottomSheet(
            targetUser = resolvedTarget,
            isOnline = isTargetOnline,
            lastSeenMillis = targetLastSeen,
            inCurrentRoom = isTargetInRoom,
            isBlocked = isTargetBlocked,
            isFriend = resolvedTarget.userId in friendIds,
            roleLabel = targetRole,
            isBusy = isSending,
            onDismiss = { inspectedOtherUser = null },
            onSendChatRequest = { note ->
                viewModel.sendChatRequest(
                    sender = currentAccount,
                    targetUserId = resolvedTarget.userId,
                    targetHandle = resolvedTarget.handle,
                    targetDisplayName = resolvedTarget.displayName,
                    note = note
                ) {
                    inspectedOtherUser = null
                }
            },
            onAddFriend = {
                viewModel.addFriend(resolvedDirectoryEntry)
            },
            onRemoveFriend = {
                viewModel.removeFriend(resolvedTarget.userId, resolvedTarget.handle)
            },
            onBlockUser = {
                viewModel.blockUser(
                    targetUserId = resolvedTarget.userId,
                    handle = resolvedTarget.handle,
                    displayName = resolvedTarget.displayName,
                    avatarColor = resolvedTarget.avatarColor
                ) {
                    inspectedOtherUser = null
                }
            },
            onUnblockUser = {
                viewModel.unblockUser(resolvedTarget.userId, resolvedTarget.handle)
            }
        )
    }

    if (showRoomPresenceSheet && room != null) {
        RoomPresenceBottomSheet(
            room = room,
            currentUserId = currentUserId,
            memberProfiles = senderProfiles,
            presenceMap = presenceMap,
            roomPresenceMap = roomPresenceMap,
            connectionStatus = presenceConnectionStatus,
            onMemberProfileClick = { memberAccount ->
                viewModel.ensureSenderProfilesLoaded(listOf(memberAccount.userId))
                showRoomPresenceSheet = false
                inspectedOtherUser = memberAccount
            },
            onDismiss = { showRoomPresenceSheet = false }
        )
    }

    previewImageMessage?.let { msg ->
        FullscreenImageViewerDialog(
            images = imageMessages.ifEmpty { listOf(msg) },
            initialMessageId = msg.id,
            senderProfiles = senderProfiles,
            onDismiss = { previewImageMessage = null }
        )
    }

    previewVideoMessage?.let { msg ->
        VideoPreviewDialog(message = msg, onDismiss = { previewVideoMessage = null })
    }

    inspectedMessage?.let { msg ->
        val liveInspected = messages.firstOrNull { it.id == msg.id } ?: msg
        MessageInfoDialog(
            message = liveInspected,
            senderProfiles = senderProfiles,
            onDismiss = { inspectedMessage = null }
        )
    }

    reactionDetailsTarget?.let { (msg, initialEmoji) ->
        val liveMessage = messages.firstOrNull { it.id == msg.id } ?: msg
        MessageReactionsBottomSheet(
            message = liveMessage,
            currentUserId = currentUserId,
            initialEmojiFilter = initialEmoji,
            senderProfiles = senderProfiles,
            onToggleReaction = { emoji -> viewModel.toggleReaction(liveMessage, emoji) },
            onDismiss = { reactionDetailsTarget = null }
        )
    }

    pendingDeleteMessage?.let { msg ->
        DeleteMessageConfirmDialog(
            message = msg,
            onConfirm = {
                pendingDeleteMessage = null
                val canModerate = room?.isModerator(currentUserId) == true || isAdmin
                viewModel.deleteMessage(msg, canModerateRoom = canModerate)
            },
            onDismiss = { pendingDeleteMessage = null }
        )
    }

    if (showLeaveRoomConfirm && room != null) {
        LeaveRoomConfirmDialog(
            room = room,
            onConfirm = {
                showLeaveRoomConfirm = false
                viewModel.leaveRoom(room, onNavigateBack)
            },
            onDismiss = { showLeaveRoomConfirm = false }
        )
    }

    if (showDeleteRoomConfirm && room != null) {
        DeleteRoomConfirmDialog(
            room = room,
            onConfirm = {
                showDeleteRoomConfirm = false
                viewModel.deleteRoom(room, onNavigateBack)
            },
            onDismiss = { showDeleteRoomConfirm = false }
        )
    }

    if (showPinnedSheet && room != null) {
        PinnedMessagesBottomSheet(
            pinnedMessages = pinnedMessages,
            senderProfiles = senderProfiles,
            canUnpin = !isReadOnlyLockedForUser,
            isBusy = isUpdatingPin,
            onJumpToMessage = { target ->
                showPinnedSheet = false
                jumpToMessageOrLoadOlder(target.id)
            },
            onUnpinMessage = { target ->
                viewModel.togglePinMessage(room, target, currentAccount, isAdmin)
            },
            onDismiss = { showPinnedSheet = false }
        )
    }

    if (showScheduledSheet && room != null) {
        ScheduledMessagesBottomSheet(
            scheduledMessages = scheduledMessages,
            isBusy = isScheduling,
            canCreateNew = !isReadOnlyLockedForUser,
            onCreateNewSchedule = {
                reschedulingTarget = null
                showScheduledSheet = false
                showScheduleDialog = true
            },
            onSendNow = { item ->
                viewModel.sendScheduledMessageNow(room, item)
            },
            onRescheduleClick = { item ->
                reschedulingTarget = item
                showScheduledSheet = false
                showScheduleDialog = true
            },
            onCancelSchedule = { item ->
                viewModel.cancelScheduledMessage(item.id)
            },
            onDeleteRecord = { item ->
                viewModel.deleteScheduledMessage(item.id)
            },
            onDismiss = { showScheduledSheet = false }
        )
    }

    if (showScheduleDialog && room != null) {
        val editingSched = reschedulingTarget
        ScheduleMessageDialog(
            initialText = messageInput,
            pendingMedia = if (editingSched == null) pendingMedia else null,
            replyToMessage = if (editingSched == null) replyingToMessage else null,
            roomAutoDeleteSeconds = room.autoDeleteAfterReadSeconds,
            existingSchedule = editingSched,
            isBusy = isScheduling,
            onConfirmSchedule = { scheduledAtMillis, updatedText ->
                if (editingSched != null) {
                    viewModel.rescheduleMessage(
                        scheduleId = editingSched.id,
                        newScheduledAtMillis = scheduledAtMillis,
                        newText = updatedText
                    ) {
                        reschedulingTarget = null
                        showScheduleDialog = false
                        showScheduledSheet = true
                    }
                } else {
                    viewModel.scheduleMessage(
                        room = room,
                        sender = currentAccount,
                        text = updatedText,
                        scheduledAtMillis = scheduledAtMillis,
                        isAdmin = isAdmin
                    ) {
                        messageInput = ""
                        showScheduleDialog = false
                    }
                }
            },
            onDismiss = {
                if (!isScheduling) {
                    reschedulingTarget = null
                    showScheduleDialog = false
                }
            }
        )
    }

    if (showGifPickerSheet && room != null) {
        GiphyGifPickerBottomSheet(
            query = gifSearchQuery,
            uiState = gifUiState,
            onQueryChange = viewModel::updateGifSearchQuery,
            onSearchNow = viewModel::searchGifsNow,
            onSelectTrending = { viewModel.loadTrendingGifs(forceRefresh = true) },
            onRetry = viewModel::retryGifSearch,
            onSendGif = { gif ->
                showGifPickerSheet = false
                val caption = messageInput
                viewModel.sendGifImmediately(
                    room = room,
                    sender = currentAccount,
                    gif = gif,
                    captionText = caption,
                    isAdmin = isAdmin,
                    onComplete = { messageInput = "" }
                )
            },
            onAttachGif = { gif ->
                showGifPickerSheet = false
                viewModel.attachGif(gif)
            },
            onDismiss = { showGifPickerSheet = false }
        )
    }

    if (showAutoDeleteDialog && room != null) {
        val canEditRoomSetting = room.canEditAutoDeleteTimer(currentUserId, isAdmin)
        val initialSeconds = if (canEditRoomSetting) {
            room.autoDeleteAfterReadSeconds
        } else {
            composerAutoDeleteOverride ?: room.autoDeleteAfterReadSeconds
        }
        AutoDeleteTimerDialog(
            initialSeconds = initialSeconds,
            canEditRoomSetting = canEditRoomSetting,
            isUpdating = isUpdatingAutoDelete,
            onSelectDuration = { chosenSeconds ->
                viewModel.updateRoomAutoDeleteTimer(
                    room = room,
                    seconds = chosenSeconds,
                    isAdmin = isAdmin
                )
                showAutoDeleteDialog = false
            },
            onDismiss = {
                if (!isUpdatingAutoDelete) {
                    showAutoDeleteDialog = false
                }
            }
        )
    }
}

@Composable
private fun MessagesPaginationHeader(
    loadedCount: Int,
    hasMoreOlder: Boolean,
    isLoadingOlder: Boolean,
    errorMessage: String?,
    onLoadOlder: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoadingOlder -> {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    tonalElevation = 2.dp,
                    modifier = Modifier.testTag("messages_loading_older_indicator")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = stringResource(R.string.messages_loading_older),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            errorMessage != null && hasMoreOlder -> {
                Surface(
                    onClick = onLoadOlder,
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("messages_retry_older_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.messages_load_older_retry),
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.messages_load_older_retry),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            hasMoreOlder -> {
                Surface(
                    onClick = onLoadOlder,
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("messages_load_older_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ExpandLess,
                            contentDescription = stringResource(R.string.messages_load_older_action, loadedCount),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.messages_load_older_action, loadedCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            else -> {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    modifier = Modifier.testTag("messages_history_start_badge")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.messages_history_start, loadedCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

