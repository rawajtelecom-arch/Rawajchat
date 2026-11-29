package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SpeakerNotesOff
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AuditLog
import com.example.data.model.BlockedUser
import com.example.data.model.ChatRequestStatus
import com.example.data.model.ChatRoom
import com.example.data.model.FriendEntry
import com.example.data.model.RoomVisibility
import com.example.data.model.ScheduledMessage
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.model.UserDirectoryEntry
import com.example.data.model.UserPresence
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricCapability
import com.example.ui.components.AVATAR_PALETTE
import com.example.ui.components.AvatarColorPickerRow
import com.example.ui.components.PresenceStatusChip
import com.example.ui.components.SetupTwoFactorPinDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.UserAvatarBadge
import com.example.ui.components.parseHexColorSafe
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ElectricTeal
import com.example.ui.theme.OfflineGray
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.WarmCoral
import com.example.ui.viewmodel.HandleCheckState
import com.example.ui.viewmodel.RawjSessionViewModel
import com.example.ui.viewmodel.RoomsViewModel
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainHomeShell(
    currentUserId: String,
    account: UserAccount,
    isAdmin: Boolean = false,
    sessionViewModel: RawjSessionViewModel,
    roomsViewModel: RoomsViewModel,
    onOpenRoom: (String) -> Unit,
    onSignOut: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showArchiveSection by rememberSaveable { mutableStateOf(false) }
    var showArchiveInactiveDialog by remember { mutableStateOf(false) }
    var showCreateRoomSheet by remember { mutableStateOf(false) }
    var showJoinInviteDialog by remember { mutableStateOf(false) }
    var showChatRequestsSheet by remember { mutableStateOf(false) }
    var showFriendsSearchSheet by remember { mutableStateOf(false) }
    var friendsSheetInitialTab by remember { mutableIntStateOf(0) }
    var inspectedOtherUser by remember { mutableStateOf<UserAccount?>(null) }
    var inspectedOtherUserEmail by remember { mutableStateOf("") }
    var showAllScheduledSheet by remember { mutableStateOf(false) }
    var reschedulingGlobalTarget by remember { mutableStateOf<ScheduledMessage?>(null) }

    val myRoomsState by roomsViewModel.myRoomsState.collectAsStateWithLifecycle()
    val publicRoomsState by roomsViewModel.publicRoomsState.collectAsStateWithLifecycle()
    val archivedRoomIds by roomsViewModel.archivedRoomIds.collectAsStateWithLifecycle()
    val archivedAtByRoomId by roomsViewModel.archivedAtByRoomId.collectAsStateWithLifecycle()
    val allScheduledMessages by roomsViewModel.allScheduledMessages.collectAsStateWithLifecycle()
    val allPendingScheduledMessages by roomsViewModel.allPendingScheduledMessages.collectAsStateWithLifecycle()
    val presenceMap by roomsViewModel.presenceMap.collectAsStateWithLifecycle()
    val directoryUsers by roomsViewModel.userDirectory.collectAsStateWithLifecycle()
    val searchQuery by roomsViewModel.searchQuery.collectAsStateWithLifecycle()
    val roomsBusy by roomsViewModel.isBusy.collectAsStateWithLifecycle()
    val roomsFeedback by roomsViewModel.feedback.collectAsStateWithLifecycle()
    val sessionFeedback by sessionViewModel.actionMessage.collectAsStateWithLifecycle()
    val blockedUsersState by sessionViewModel.blockedUsersState.collectAsStateWithLifecycle()
    val blockedUserIds by sessionViewModel.blockedUserIds.collectAsStateWithLifecycle()
    val friendsState by sessionViewModel.friendsState.collectAsStateWithLifecycle()
    val friendIds by sessionViewModel.friendIds.collectAsStateWithLifecycle()
    val userSearchQuery by sessionViewModel.userSearchQuery.collectAsStateWithLifecycle()
    val userSearchState by sessionViewModel.userSearchState.collectAsStateWithLifecycle()
    val incomingChatRequestsState by sessionViewModel.incomingChatRequestsState.collectAsStateWithLifecycle()
    val outgoingChatRequestsState by sessionViewModel.outgoingChatRequestsState.collectAsStateWithLifecycle()
    val isSessionSubmitting by sessionViewModel.isSubmitting.collectAsStateWithLifecycle()
    val isCurrentUserOnline = presenceMap[currentUserId]?.online == true
    val visibleDirectoryUsers = remember(directoryUsers, blockedUserIds) {
        directoryUsers.filterNot { it.userId in blockedUserIds }
    }
    val directoryByUid = remember(directoryUsers) {
        directoryUsers.associateBy { it.userId }
    }
    val pendingIncomingCount = remember(incomingChatRequestsState, blockedUserIds) {
        (incomingChatRequestsState as? UiState.Success)?.data?.count { req ->
            req.parsedStatus == ChatRequestStatus.PENDING && req.senderId !in blockedUserIds
        } ?: 0
    }
    val allMyRooms = (myRoomsState as? UiState.Success)?.data.orEmpty()
    val activeMyRooms = remember(allMyRooms, archivedRoomIds) {
        allMyRooms.filterNot { it.id in archivedRoomIds }
    }
    val archivedMyRooms = remember(allMyRooms, archivedRoomIds) {
        allMyRooms.filter { it.id in archivedRoomIds }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(roomsFeedback) {
        roomsFeedback?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            roomsViewModel.clearFeedback()
        }
    }
    LaunchedEffect(sessionFeedback) {
        sessionFeedback?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            sessionViewModel.clearActionMessage()
        }
    }

    if (showArchiveSection) {
        ArchivedRoomsSectionScreen(
            archivedRooms = archivedMyRooms,
            archivedAtByRoomId = archivedAtByRoomId,
            presenceMap = presenceMap,
            directoryByUid = directoryByUid,
            currentUserId = currentUserId,
            isBusy = roomsBusy,
            hasActiveRoomsToArchive = activeMyRooms.isNotEmpty(),
            snackbarHostState = snackbarHostState,
            onBack = { showArchiveSection = false },
            onOpenRoom = onOpenRoom,
            onUnarchiveRoom = roomsViewModel::unarchiveRoom,
            onOpenArchiveInactiveDialog = { showArchiveInactiveDialog = true }
        )
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    header = {
                        Spacer(Modifier.height(12.dp))
                        UserAvatarBadge(
                            displayName = account.displayName,
                            colorHex = account.avatarColor,
                            size = 40.dp,
                            isOnline = isCurrentUserOnline
                        )
                    }
                ) {
                    Spacer(Modifier.height(16.dp))
                    NavigationRailItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = {
                            Icon(
                                if (selectedTab == 0) Icons.Filled.Forum else Icons.Outlined.Forum,
                                contentDescription = stringResource(R.string.tab_my_rooms)
                            )
                        },
                        label = { Text(stringResource(R.string.tab_my_rooms)) },
                        modifier = Modifier.testTag("nav_my_rooms")
                    )
                    NavigationRailItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = {
                            Icon(
                                if (selectedTab == 1) Icons.Filled.Explore else Icons.Outlined.Explore,
                                contentDescription = stringResource(R.string.tab_discover)
                            )
                        },
                        label = { Text(stringResource(R.string.tab_discover)) },
                        modifier = Modifier.testTag("nav_discover")
                    )
                    NavigationRailItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = {
                            Icon(
                                if (selectedTab == 2) Icons.Filled.Person else Icons.Outlined.Person,
                                contentDescription = stringResource(R.string.tab_profile)
                            )
                        },
                        label = { Text(stringResource(R.string.tab_profile)) },
                        modifier = Modifier.testTag("nav_profile")
                    )
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                UserAvatarBadge(
                                    displayName = account.displayName,
                                    colorHex = account.avatarColor,
                                    size = 36.dp,
                                    isOnline = isCurrentUserOnline
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = when (selectedTab) {
                                            0 -> "روج شات"
                                            1 -> "استكشاف الغرف"
                                            else -> "الحساب والأمان"
                                        },
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "@${account.handle}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        PresenceStatusChip(
                                            isOnline = isCurrentUserOnline,
                                            modifier = Modifier.testTag("current_user_presence_chip")
                                        )
                                    }
                                }
                            }
                        },
                        actions = {
                            if (selectedTab == 0) {
                                IconButton(
                                    onClick = { showArchiveSection = true },
                                    modifier = Modifier.testTag("archive_section_button")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (archivedMyRooms.isNotEmpty()) {
                                                Badge { Text("${archivedMyRooms.size}") }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Archive,
                                            contentDescription = stringResource(R.string.archive_section_title)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    friendsSheetInitialTab = 0
                                    showFriendsSearchSheet = true
                                },
                                modifier = Modifier.testTag("friends_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PersonSearch,
                                    contentDescription = stringResource(R.string.friends_and_search_title)
                                )
                            }
                            IconButton(
                                onClick = { showChatRequestsSheet = true },
                                modifier = Modifier.testTag("chat_requests_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (pendingIncomingCount > 0) {
                                            Badge { Text("$pendingIncomingCount") }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Mail,
                                        contentDescription = stringResource(R.string.chat_requests_title)
                                    )
                                }
                            }
                            if (selectedTab != 2) {
                                TextButton(
                                    onClick = { showJoinInviteDialog = true },
                                    modifier = Modifier.testTag("join_invite_button")
                                ) {
                                    Icon(
                                        Icons.Default.Key,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("رمز دعوة")
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = {
                                    Icon(
                                        if (selectedTab == 0) Icons.Filled.Forum else Icons.Outlined.Forum,
                                        contentDescription = stringResource(R.string.tab_my_rooms)
                                    )
                                },
                                label = { Text(stringResource(R.string.tab_my_rooms)) },
                                modifier = Modifier.testTag("nav_my_rooms")
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = {
                                    Icon(
                                        if (selectedTab == 1) Icons.Filled.Explore else Icons.Outlined.Explore,
                                        contentDescription = stringResource(R.string.tab_discover)
                                    )
                                },
                                label = { Text(stringResource(R.string.tab_discover)) },
                                modifier = Modifier.testTag("nav_discover")
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                icon = {
                                    Icon(
                                        if (selectedTab == 2) Icons.Filled.Person else Icons.Outlined.Person,
                                        contentDescription = stringResource(R.string.tab_profile)
                                    )
                                },
                                label = { Text(stringResource(R.string.tab_profile)) },
                                modifier = Modifier.testTag("nav_profile")
                            )
                        }
                    }
                },
                floatingActionButton = {
                    if (selectedTab != 2) {
                        FloatingActionButton(
                            onClick = { showCreateRoomSheet = true },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("create_room_fab")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.create_room)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                        when (selectedTab) {
                            0 -> RoomsListTab(
                                roomsState = myRoomsState,
                                presenceMap = presenceMap,
                                directoryUsers = visibleDirectoryUsers,
                                directoryByUid = directoryByUid,
                                searchQuery = searchQuery,
                                onSearchChange = roomsViewModel::updateSearchQuery,
                                currentUserId = currentUserId,
                                isDiscoverMode = false,
                                isBusy = roomsBusy,
                                archivedRoomIds = archivedRoomIds,
                                pendingScheduledMessages = allPendingScheduledMessages,
                                onOpenArchiveSection = { showArchiveSection = true },
                                onOpenArchiveInactiveDialog = { showArchiveInactiveDialog = true },
                                onOpenScheduledMessages = { showAllScheduledSheet = true },
                                onArchiveRoom = roomsViewModel::archiveRoom,
                                onUserStatusClick = { user ->
                                    sessionViewModel.startDirectChat(account, user) { roomId ->
                                        onOpenRoom(roomId)
                                    }
                                },
                                onRoomClick = { room -> onOpenRoom(room.id) },
                                onJoinClick = { room -> roomsViewModel.joinPublicRoom(room, onOpenRoom) },
                                onCreateClick = { showCreateRoomSheet = true }
                            )

                            1 -> RoomsListTab(
                                roomsState = publicRoomsState,
                                presenceMap = presenceMap,
                                directoryByUid = directoryByUid,
                                searchQuery = searchQuery,
                                onSearchChange = roomsViewModel::updateSearchQuery,
                                currentUserId = currentUserId,
                                isDiscoverMode = true,
                                isBusy = roomsBusy,
                                onRoomClick = { room ->
                                    if (currentUserId in room.memberUids) {
                                        onOpenRoom(room.id)
                                    } else {
                                        roomsViewModel.joinPublicRoom(room, onOpenRoom)
                                    }
                                },
                                onJoinClick = { room -> roomsViewModel.joinPublicRoom(room, onOpenRoom) },
                                onCreateClick = { showCreateRoomSheet = true }
                            )

                            2 -> ProfileSecurityTab(
                                account = account,
                                isAdmin = isAdmin,
                                sessionViewModel = sessionViewModel,
                                blockedUsersState = blockedUsersState,
                                friendsState = friendsState,
                                presenceMap = presenceMap,
                                totalScheduledCount = allScheduledMessages.size,
                                pendingScheduledCount = allPendingScheduledMessages.size,
                                onOpenScheduledMessages = { showAllScheduledSheet = true },
                                onOpenChatRequests = { showChatRequestsSheet = true },
                                onOpenFriendsSearch = { tab ->
                                    friendsSheetInitialTab = tab
                                    showFriendsSearchSheet = true
                                },
                                onStartDirectChat = { friend ->
                                    sessionViewModel.startDirectChat(account, friend.toDirectoryEntry()) { roomId ->
                                        onOpenRoom(roomId)
                                    }
                                },
                                onSignOut = onSignOut
                            )
                        }
                    }
                }
            }
        }
    }
    }

    if (showArchiveInactiveDialog) {
        ArchiveInactiveRoomsDialog(
            activeRooms = activeMyRooms,
            isBusy = roomsBusy,
            onDismiss = { showArchiveInactiveDialog = false },
            onConfirmArchive = { roomsToArchive ->
                roomsViewModel.archiveInactiveRooms(roomsToArchive) {
                    showArchiveInactiveDialog = false
                }
            }
        )
    }

    if (showCreateRoomSheet) {
        CreateRoomBottomSheet(
            isBusy = roomsBusy,
            onDismiss = { showCreateRoomSheet = false },
            onCreate = { name, topic, isPrivate, accentColor ->
                roomsViewModel.createRoom(
                    name = name,
                    topic = topic,
                    isPrivate = isPrivate,
                    accentColor = accentColor,
                    ownerHandle = account.handle,
                    onRoomCreated = { roomId ->
                        showCreateRoomSheet = false
                        onOpenRoom(roomId)
                    }
                )
            }
        )
    }

    if (showJoinInviteDialog) {
        JoinPrivateRoomDialog(
            isBusy = roomsBusy,
            onDismiss = { showJoinInviteDialog = false },
            onJoin = { code ->
                roomsViewModel.joinPrivateRoom(code) { roomId ->
                    showJoinInviteDialog = false
                    onOpenRoom(roomId)
                }
            }
        )
    }

    if (showChatRequestsSheet) {
        ChatRequestsAndLookupBottomSheet(
            currentAccount = account,
            incomingState = incomingChatRequestsState,
            outgoingState = outgoingChatRequestsState,
            blockedUserIds = blockedUserIds,
            presenceMap = presenceMap,
            isBusy = isSessionSubmitting,
            onLookupUser = { handle, onFound ->
                sessionViewModel.lookupUserByHandle(handle) { found ->
                    if (found != null && found.userId != currentUserId) {
                        onFound(found)
                        showChatRequestsSheet = false
                        inspectedOtherUser = found
                    }
                }
            },
            onSendRequestByHandle = { handle, note, onSuccess ->
                sessionViewModel.sendChatRequestByHandle(account, handle, note, onSuccess)
            },
            onAcceptRequest = { req ->
                sessionViewModel.respondToChatRequest(req, accept = true, receiverAccount = account) { roomId ->
                    showChatRequestsSheet = false
                    onOpenRoom(roomId)
                }
            },
            onDeclineRequest = { req ->
                sessionViewModel.respondToChatRequest(req, accept = false, receiverAccount = account)
            },
            onCancelOutgoingRequest = sessionViewModel::cancelOutgoingChatRequest,
            onOpenAcceptedRoom = { inviteCode, roomId ->
                sessionViewModel.openAcceptedRequestRoom(inviteCode, roomId) { openedId ->
                    showChatRequestsSheet = false
                    onOpenRoom(openedId)
                }
            },
            onOpenSenderProfile = { req ->
                showChatRequestsSheet = false
                inspectedOtherUserEmail = ""
                inspectedOtherUser = UserAccount(
                    id = req.senderId,
                    userId = req.senderId,
                    handle = req.senderHandle,
                    displayName = req.senderDisplayName,
                    avatarColor = req.senderAvatarColor
                )
            },
            onDismiss = { showChatRequestsSheet = false }
        )
    }

    if (showFriendsSearchSheet) {
        FriendsAndUserSearchBottomSheet(
            initialTab = friendsSheetInitialTab,
            searchQuery = userSearchQuery,
            searchState = userSearchState,
            friendsState = friendsState,
            friendIds = friendIds,
            blockedUserIds = blockedUserIds,
            presenceMap = presenceMap,
            isBusy = isSessionSubmitting,
            onQueryChange = sessionViewModel::updateUserSearchQuery,
            onSearchSubmit = { sessionViewModel.searchUsers() },
            onClearSearch = sessionViewModel::clearUserSearch,
            onAddFriend = { entry -> sessionViewModel.addFriend(entry) },
            onRemoveFriend = { uid, handle -> sessionViewModel.removeFriend(uid, handle) },
            onStartDirectChat = { entry ->
                sessionViewModel.startDirectChat(account, entry) { roomId ->
                    showFriendsSearchSheet = false
                    onOpenRoom(roomId)
                }
            },
            onInspectUser = { entry ->
                showFriendsSearchSheet = false
                inspectedOtherUserEmail = entry.email
                inspectedOtherUser = entry.toUserAccount()
            },
            onDismiss = { showFriendsSearchSheet = false }
        )
    }

    inspectedOtherUser?.let { target ->
        val targetDirectoryEntry = UserDirectoryEntry(
            id = target.userId,
            userId = target.userId,
            handle = target.handle,
            displayName = target.displayName,
            displayNameLower = target.displayName.lowercase(),
            email = inspectedOtherUserEmail,
            bio = target.bio,
            avatarColor = target.avatarColor
        )
        val targetPresence = presenceMap[target.userId]
        OtherUserProfileBottomSheet(
            targetUser = target,
            isOnline = targetPresence?.online == true,
            lastSeenMillis = targetPresence?.lastSeenMillis ?: 0L,
            isBlocked = target.userId in blockedUserIds,
            isFriend = target.userId in friendIds,
            email = inspectedOtherUserEmail,
            isBusy = isSessionSubmitting,
            onDismiss = {
                inspectedOtherUser = null
                inspectedOtherUserEmail = ""
            },
            onSendChatRequest = { note ->
                sessionViewModel.sendChatRequest(account, target, note) {
                    inspectedOtherUser = null
                    inspectedOtherUserEmail = ""
                }
            },
            onStartDirectChat = {
                sessionViewModel.startDirectChat(account, targetDirectoryEntry) { roomId ->
                    inspectedOtherUser = null
                    inspectedOtherUserEmail = ""
                    onOpenRoom(roomId)
                }
            },
            onAddFriend = {
                sessionViewModel.addFriend(targetDirectoryEntry)
            },
            onRemoveFriend = {
                sessionViewModel.removeFriend(target.userId, target.handle)
            },
            onBlockUser = {
                sessionViewModel.blockUser(
                    targetUserId = target.userId,
                    handle = target.handle,
                    displayName = target.displayName,
                    avatarColor = target.avatarColor
                ) {
                    inspectedOtherUser = null
                    inspectedOtherUserEmail = ""
                }
            },
            onUnblockUser = {
                sessionViewModel.unblockUser(target.userId, target.handle)
            }
        )
    }

    if (showAllScheduledSheet) {
        ScheduledMessagesBottomSheet(
            scheduledMessages = allScheduledMessages,
            isBusy = roomsBusy,
            title = stringResource(R.string.schedule_all_rooms_title),
            showRoomBadges = true,
            canCreateNew = false,
            onOpenRoom = { item ->
                showAllScheduledSheet = false
                onOpenRoom(item.roomId)
            },
            onSendNow = roomsViewModel::sendScheduledMessageNowInRoom,
            onRescheduleClick = { item ->
                reschedulingGlobalTarget = item
                showAllScheduledSheet = false
            },
            onCancelSchedule = { item ->
                roomsViewModel.cancelScheduledMessageInRoom(item.roomId, item.id)
            },
            onDeleteRecord = { item ->
                roomsViewModel.deleteScheduledMessageInRoom(item.roomId, item.id)
            },
            onDismiss = { showAllScheduledSheet = false }
        )
    }

    reschedulingGlobalTarget?.let { target ->
        val targetRoomAutoDelete = remember(allMyRooms, target.roomId) {
            allMyRooms.firstOrNull { it.id == target.roomId }?.autoDeleteAfterReadSeconds ?: 0L
        }
        ScheduleMessageDialog(
            initialText = target.text,
            pendingMedia = null,
            roomAutoDeleteSeconds = targetRoomAutoDelete,
            existingSchedule = target,
            isBusy = roomsBusy,
            onConfirmSchedule = { newMillis, updatedText ->
                roomsViewModel.rescheduleMessageInRoom(
                    roomId = target.roomId,
                    scheduleId = target.id,
                    newScheduledAtMillis = newMillis,
                    newText = updatedText.takeIf { it.isNotBlank() && it != target.text },
                    onComplete = { reschedulingGlobalTarget = null }
                )
            },
            onDismiss = { reschedulingGlobalTarget = null }
        )
    }
}

@Composable
private fun RoomsListTab(
    roomsState: UiState<List<ChatRoom>>,
    presenceMap: Map<String, UserPresence>,
    directoryUsers: List<UserDirectoryEntry> = emptyList(),
    directoryByUid: Map<String, UserDirectoryEntry> = emptyMap(),
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    currentUserId: String,
    isDiscoverMode: Boolean,
    isBusy: Boolean,
    archivedRoomIds: Set<String> = emptySet(),
    pendingScheduledMessages: List<ScheduledMessage> = emptyList(),
    onOpenArchiveSection: () -> Unit = {},
    onOpenArchiveInactiveDialog: () -> Unit = {},
    onOpenScheduledMessages: (() -> Unit)? = null,
    onArchiveRoom: ((ChatRoom) -> Unit)? = null,
    onUserStatusClick: ((UserDirectoryEntry) -> Unit)? = null,
    onRoomClick: (ChatRoom) -> Unit,
    onJoinClick: (ChatRoom) -> Unit,
    onCreateClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("ابحث عن غرفة أو موضوع أو @معرف...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "مسح البحث")
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("rooms_search_input")
        )

        when (roomsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
                        text = roomsState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            is UiState.Success -> {
                val activeBaseRooms = remember(roomsState.data, archivedRoomIds, isDiscoverMode) {
                    if (isDiscoverMode) roomsState.data
                    else roomsState.data.filterNot { it.id in archivedRoomIds }
                }
                val archivedRooms = remember(roomsState.data, archivedRoomIds, isDiscoverMode) {
                    if (isDiscoverMode) emptyList()
                    else roomsState.data.filter { it.id in archivedRoomIds }
                }
                val filtered = remember(activeBaseRooms, searchQuery) {
                    val q = searchQuery.trim().lowercase()
                    if (q.isEmpty()) activeBaseRooms
                    else activeBaseRooms.filter {
                        it.name.lowercase().contains(q) ||
                            it.topic.lowercase().contains(q) ||
                            it.ownerHandle.lowercase().contains(q)
                    }
                }

                if (filtered.isEmpty() && archivedRooms.isEmpty()) {
                    EmptyRoomsState(
                        isDiscoverMode = isDiscoverMode,
                        onCreateClick = onCreateClick
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 96.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!isDiscoverMode && directoryUsers.isNotEmpty() && searchQuery.isBlank() && onUserStatusClick != null) {
                            item(key = "user_status_strip") {
                                UserStatusStrip(
                                    users = directoryUsers,
                                    presenceMap = presenceMap,
                                    onUserClick = onUserStatusClick
                                )
                            }
                        }

                        if (!isDiscoverMode && archivedRooms.isNotEmpty() && searchQuery.isBlank()) {
                            item(key = "archived_banner") {
                                ArchivedChatsBanner(
                                    archivedRooms = archivedRooms,
                                    onClick = onOpenArchiveSection
                                )
                            }
                        }

                        if (!isDiscoverMode && pendingScheduledMessages.isNotEmpty() && searchQuery.isBlank() && onOpenScheduledMessages != null) {
                            item(key = "all_scheduled_banner") {
                                AllScheduledMessagesBanner(
                                    pendingMessages = pendingScheduledMessages,
                                    onClick = onOpenScheduledMessages
                                )
                            }
                        }

                        if (!isDiscoverMode && activeBaseRooms.isNotEmpty() && searchQuery.isBlank()) {
                            item(key = "active_rooms_header") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "المحادثات النشطة (${activeBaseRooms.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        onClick = onOpenArchiveInactiveDialog,
                                        enabled = !isBusy,
                                        modifier = Modifier.testTag("archive_inactive_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Schedule,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.archive_inactive_action))
                                    }
                                }
                            }
                        }

                        if (filtered.isEmpty()) {
                            item(key = "all_archived_notice") {
                                Card(
                                    shape = MaterialTheme.shapes.extraLarge,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Archive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = if (searchQuery.isNotBlank()) "لا توجد محادثات نشطة مطابقة" else stringResource(R.string.archive_all_organized_title),
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        if (archivedRooms.isNotEmpty() && searchQuery.isBlank()) {
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = "توجد ${archivedRooms.size} محادثة في قسم الأرشيف.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.height(12.dp))
                                            OutlinedButton(
                                                onClick = onOpenArchiveSection,
                                                modifier = Modifier.testTag("open_archive_from_empty_active")
                                            ) {
                                                Text(stringResource(R.string.view_archive_action))
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            items(filtered, key = { it.id }) { room ->
                                val isMember = currentUserId in room.memberUids
                                RoomCard(
                                    room = room,
                                    currentUserId = currentUserId,
                                    presenceMap = presenceMap,
                                    directoryByUid = directoryByUid,
                                    isMember = isMember,
                                    isBusy = isBusy,
                                    onArchiveClick = if (!isDiscoverMode && isMember && onArchiveRoom != null) {
                                        { onArchiveRoom(room) }
                                    } else {
                                        null
                                    },
                                    onClick = { onRoomClick(room) },
                                    onJoinClick = { onJoinClick(room) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserStatusStrip(
    users: List<UserDirectoryEntry>,
    presenceMap: Map<String, UserPresence>,
    onUserClick: (UserDirectoryEntry) -> Unit
) {
    val sortedUsers = remember(users, presenceMap) {
        users.sortedWith(
            compareByDescending<UserDirectoryEntry> { presenceMap[it.userId]?.online == true }
                .thenBy { it.displayName.lowercase() }
        )
    }
    val onlineCount = remember(sortedUsers, presenceMap) {
        sortedUsers.count { presenceMap[it.userId]?.online == true }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_list_user_status_strip")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.user_status_section_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                color = if (onlineCount > 0) {
                    OnlineEmerald.copy(alpha = 0.14f)
                } else {
                    OfflineGray.copy(alpha = 0.14f)
                },
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (onlineCount > 0) OnlineEmerald else OfflineGray)
                    )
                    Text(
                        text = "$onlineCount ${stringResource(R.string.status_online)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (onlineCount > 0) OnlineEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(sortedUsers, key = { it.userId }) { user ->
                val isUserOnline = presenceMap[user.userId]?.online == true
                val dotColor = if (isUserOnline) OnlineEmerald else OfflineGray
                Surface(
                    onClick = { onUserClick(user) },
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .width(96.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("user_status_item_${user.userId}")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        UserAvatarBadge(
                            displayName = user.displayName,
                            colorHex = user.avatarColor,
                            size = 46.dp,
                            isOnline = isUserOnline,
                            statusIndicatorTag = "user_status_dot_${user.userId}"
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = stringResource(
                                    if (isUserOnline) R.string.status_online else R.string.status_offline
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUserOnline) OnlineEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun RoomCard(
    room: ChatRoom,
    currentUserId: String,
    presenceMap: Map<String, UserPresence>,
    directoryByUid: Map<String, UserDirectoryEntry> = emptyMap(),
    isMember: Boolean,
    isBusy: Boolean,
    onArchiveClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    onJoinClick: () -> Unit
) {
    val accent = parseHexColorSafe(room.accentColor, ElectricTeal)
    val isPrivate = room.roomVisibility == RoomVisibility.PRIVATE
    val otherParticipantUids = remember(room.memberUids, room.ownerId, currentUserId) {
        (room.memberUids + room.ownerId)
            .filter { it.isNotBlank() && it != currentUserId }
            .distinct()
    }
    val onlineMembersCount = remember(otherParticipantUids, presenceMap) {
        otherParticipantUids.count { uid -> presenceMap[uid]?.online == true }
    }
    val hasActivePresence = onlineMembersCount > 0
    val peerEntry = remember(otherParticipantUids, isPrivate, directoryByUid) {
        if (isPrivate && otherParticipantUids.size == 1) {
            directoryByUid[otherParticipantUids.first()]
        } else {
            null
        }
    }
    val peerLastSeen = remember(otherParticipantUids, presenceMap, hasActivePresence) {
        if (!hasActivePresence && otherParticipantUids.size == 1) {
            presenceMap[otherParticipantUids.first()]?.lastSeenMillis ?: 0L
        } else {
            0L
        }
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("room_card_${room.id}")
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatarBadge(
                displayName = peerEntry?.displayName ?: room.name,
                colorHex = peerEntry?.avatarColor ?: room.accentColor,
                size = 50.dp,
                isOnline = hasActivePresence,
                statusIndicatorTag = "room_status_dot_${room.id}"
            )
            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = room.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusPill(
                        label = if (isPrivate) "خاصة" else "عامة",
                        containerColor = if (isPrivate) AmberGold.copy(alpha = 0.18f) else accent.copy(alpha = 0.16f),
                        contentColor = if (isPrivate) AmberGold else accent,
                        icon = if (isPrivate) Icons.Default.Lock else Icons.Default.Public
                    )
                    if (currentUserId in room.moderatorUids) {
                        StatusPill(
                            label = stringResource(R.string.role_moderator),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (room.readOnly) {
                        StatusPill(
                            label = stringResource(R.string.read_only_badge),
                            containerColor = AmberGold.copy(alpha = 0.16f),
                            contentColor = AmberGold,
                            icon = Icons.Default.SpeakerNotesOff
                        )
                    }
                }

                if (room.topic.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = room.topic,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val previewText = if (room.lastSenderHandle.isNotBlank()) {
                        "@${room.lastSenderHandle}: ${room.lastMessagePreview}"
                    } else {
                        room.lastMessagePreview.ifBlank { "لا توجد رسائل بعد" }
                    }
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PresenceStatusChip(
                            isOnline = hasActivePresence,
                            onlineCount = onlineMembersCount,
                            lastSeenMillis = peerLastSeen,
                            modifier = Modifier.testTag("room_presence_${room.id}")
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Group,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "${room.memberCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (!isMember) {
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = onJoinClick,
                    enabled = !isBusy,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.testTag("join_room_btn_${room.id}")
                ) {
                    Text("انضمام", style = MaterialTheme.typography.labelMedium)
                }
            } else if (onArchiveClick != null) {
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = onArchiveClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("archive_room_btn_${room.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Archive,
                        contentDescription = stringResource(R.string.archive_room_action),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyRoomsState(
    isDiscoverMode: Boolean,
    onCreateClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_chat),
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(170.dp)
                .clip(MaterialTheme.shapes.extraLarge),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = if (isDiscoverMode) "لا توجد غرف عامة مطابقة" else stringResource(R.string.empty_rooms_title),
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.empty_rooms_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onCreateClick, shape = MaterialTheme.shapes.large) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.create_room))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateRoomBottomSheet(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (name: String, topic: String, isPrivate: Boolean, accentColor: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }
    var accentColor by remember { mutableStateOf(AVATAR_PALETTE.first()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Text("إنشاء غرفة دردشة جديدة", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                label = { Text("اسم الغرفة") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_room_name_input")
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it.take(180) },
                label = { Text("وصف أو موضوع الغرفة (اختياري)") },
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_room_topic_input")
            )
            Spacer(Modifier.height(14.dp))

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPrivate) "غرفة خاصة (برمز دعوة)" else "غرفة عامة (مفتوحة للجميع)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (isPrivate) {
                                "يتم توليد رمز دعوة فريد ولا تظهر في الاكتشاف العام"
                            } else {
                                "تظهر في قائمة الاستكشاف ويمكن للجميع الانضمام"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isPrivate,
                        onCheckedChange = { isPrivate = it },
                        modifier = Modifier.testTag("create_room_private_switch")
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("لون الغرفة", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            AvatarColorPickerRow(selectedHex = accentColor, onSelect = { accentColor = it })

            Spacer(Modifier.height(22.dp))
            Button(
                onClick = { onCreate(name, topic, isPrivate, accentColor) },
                enabled = !isBusy && name.trim().length >= 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_create_room_button"),
                shape = MaterialTheme.shapes.large
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("إنشاء الغرفة وبدء الدردشة")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun JoinPrivateRoomDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit
) {
    var code by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("الانضمام لغرفة خاصة") },
        text = {
            Column {
                Text(
                    text = "أدخل رمز الدعوة المكون من 8 أحرف وأرقام إنجليزية للانضمام المباشر.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { raw ->
                        code = raw.uppercase().filter { it.isLetterOrDigit() }.take(8)
                    },
                    label = { Text("رمز الدعوة (مثال: RWJ8K2M9)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("invite_code_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onJoin(code) },
                enabled = !isBusy && code.length == 8,
                modifier = Modifier.testTag("confirm_join_invite_button")
            ) {
                Text("انضمام")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
fun ProfileSecurityTab(
    account: UserAccount,
    isAdmin: Boolean = false,
    sessionViewModel: RawjSessionViewModel,
    blockedUsersState: UiState<List<BlockedUser>> = UiState.Success(emptyList()),
    friendsState: UiState<List<FriendEntry>> = UiState.Success(emptyList()),
    presenceMap: Map<String, UserPresence> = emptyMap(),
    totalScheduledCount: Int = 0,
    pendingScheduledCount: Int = 0,
    onOpenScheduledMessages: () -> Unit = {},
    onOpenChatRequests: () -> Unit = {},
    onOpenFriendsSearch: (initialTab: Int) -> Unit = {},
    onStartDirectChat: (FriendEntry) -> Unit = {},
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val blockedIds by sessionViewModel.blockedUserIds.collectAsStateWithLifecycle()
    val auditLogsState by sessionViewModel.auditLogsState.collectAsStateWithLifecycle()
    val handleCheckState by sessionViewModel.handleCheckState.collectAsStateWithLifecycle()
    val isSubmitting by sessionViewModel.isSubmitting.collectAsStateWithLifecycle()
    val globalChatBackground by sessionViewModel.globalChatBackground.collectAsStateWithLifecycle()
    val isUpdatingChatBackground by sessionViewModel.isUpdatingChatBackground.collectAsStateWithLifecycle()
    val isBiometricLockEnabled by sessionViewModel.isBiometricLockEnabled.collectAsStateWithLifecycle()
    var biometricCapability by remember {
        mutableStateOf(BiometricAuthHelper.checkCapability(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                biometricCapability = BiometricAuthHelper.checkCapability(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showSetupPinDialog by remember { mutableStateOf(false) }
    var showBiometricEnrollDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        sessionViewModel.updatePrivacyToggle(
            currentAccount = account,
            notificationsEnabled = granted,
            auditDetails = if (granted) "تفعيل الإشعارات الفورية" else "تم رفض إذن الإشعارات"
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UserAvatarBadge(account.displayName, account.avatarColor, size = 62.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(account.displayName, style = MaterialTheme.typography.titleLarge)
                                if (isAdmin) {
                                    StatusPill(
                                        label = "مدير التطبيق",
                                        containerColor = AmberGold.copy(alpha = 0.22f),
                                        contentColor = AmberGold
                                    )
                                }
                            }
                            Text(
                                text = "@${account.handle}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (account.bio.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = account.bio,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = { showEditProfileDialog = true },
                            modifier = Modifier.testTag("edit_profile_button")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "تعديل الملف الشخصي")
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.testTag("app_owner_info_card")
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Security,
                            contentDescription = null,
                            tint = AmberGold
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("إدارة التطبيق والتواصل مع المالك", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(12.dp))
                    OwnerInfoRow(label = "المالك والإدارة", value = com.example.data.model.AppOwnerConfig.OWNER_NAME)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    OwnerInfoRow(label = "حساب الإدارة", value = "@${com.example.data.model.AppOwnerConfig.ADMIN_HANDLE}")
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    OwnerInfoRow(label = "المحافظة", value = com.example.data.model.AppOwnerConfig.GOVERNORATE)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    OwnerInfoRow(
                        label = "البريد الإلكتروني",
                        value = com.example.data.model.AppOwnerConfig.ADMIN_EMAIL,
                        onClick = {
                            val intent = android.content.Intent(
                                android.content.Intent.ACTION_SENDTO,
                                android.net.Uri.parse("mailto:${com.example.data.model.AppOwnerConfig.ADMIN_EMAIL}")
                            )
                            runCatching { context.startActivity(intent) }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    OwnerInfoRow(
                        label = "رقم الواتساب",
                        value = com.example.data.model.AppOwnerConfig.WHATSAPP_NUMBER,
                        onClick = {
                            val intent = android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://wa.me/967${com.example.data.model.AppOwnerConfig.WHATSAPP_NUMBER}")
                            )
                            runCatching { context.startActivity(intent) }
                        }
                    )
                }
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("الخصوصية والإشعارات والأمان", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(14.dp))

                    SettingSwitchRow(
                        icon = Icons.Default.NotificationsActive,
                        title = "الإشعارات الفورية للرسائل",
                        subtitle = "تنبيهك عند وصول رسائل جديدة في الغرف",
                        checked = account.notificationsEnabled,
                        tag = "toggle_notifications",
                        onCheckedChange = { enable ->
                            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!granted) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    return@SettingSwitchRow
                                }
                            }
                            sessionViewModel.updatePrivacyToggle(
                                currentAccount = account,
                                notificationsEnabled = enable,
                                auditDetails = if (enable) "تفعيل الإشعارات الفورية" else "تعطيل الإشعارات الفورية"
                            )
                        }
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingSwitchRow(
                        icon = Icons.Default.DoneAll,
                        title = "إيصالات القراءة",
                        subtitle = "إظهار علامة القراءة الزرقاء عند فتح الرسائل",
                        checked = account.readReceiptsEnabled,
                        tag = "toggle_read_receipts",
                        onCheckedChange = { enable ->
                            sessionViewModel.updatePrivacyToggle(
                                currentAccount = account,
                                readReceiptsEnabled = enable,
                                auditDetails = if (enable) "تفعيل إيصالات القراءة" else "إخفاء إيصالات القراءة"
                            )
                        }
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    SettingSwitchRow(
                        icon = Icons.Default.Lock,
                        title = "التحقق الثنائي",
                        subtitle = "حماية الدخول برمز تحقق شخصي من 6 أرقام",
                        checked = account.twoFactorEnabled,
                        tag = "toggle_2fa",
                        onCheckedChange = { enable ->
                            if (enable) {
                                showSetupPinDialog = true
                            } else {
                                sessionViewModel.disableTwoFactor(account)
                            }
                        }
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    val enableTitle = stringResource(R.string.biometric_prompt_enable_title)
                    val enableSubtitle = stringResource(R.string.biometric_prompt_enable_subtitle)
                    val disableTitle = stringResource(R.string.biometric_prompt_disable_title)
                    val disableSubtitle = stringResource(R.string.biometric_prompt_disable_subtitle)
                    val cancelLabel = stringResource(R.string.biometric_prompt_negative_cancel)
                    val unavailableMsg = stringResource(R.string.biometric_unavailable_error)
                    val biometricSubtitle = when (biometricCapability) {
                        BiometricCapability.AVAILABLE -> stringResource(R.string.biometric_lock_subtitle)
                        BiometricCapability.NONE_ENROLLED -> stringResource(R.string.biometric_lock_not_enrolled_subtitle)
                        BiometricCapability.HARDWARE_UNAVAILABLE -> stringResource(R.string.biometric_lock_unavailable_subtitle)
                    }

                    SettingSwitchRow(
                        icon = Icons.Default.Fingerprint,
                        title = stringResource(R.string.biometric_lock_title),
                        subtitle = biometricSubtitle,
                        checked = isBiometricLockEnabled,
                        tag = "toggle_biometric_lock",
                        onCheckedChange = { enable ->
                            val capability = BiometricAuthHelper.checkCapability(context)
                            biometricCapability = capability
                            val activity = BiometricAuthHelper.findFragmentActivity(context)
                            if (enable) {
                                when (capability) {
                                    BiometricCapability.AVAILABLE -> {
                                        if (activity != null) {
                                            BiometricAuthHelper.authenticate(
                                                activity = activity,
                                                title = enableTitle,
                                                subtitle = enableSubtitle,
                                                negativeButtonText = cancelLabel,
                                                onSuccess = {
                                                    sessionViewModel.enableBiometricLock(account)
                                                },
                                                onError = { msg ->
                                                    sessionViewModel.showSecurityMessage(msg)
                                                }
                                            )
                                        } else {
                                            sessionViewModel.showSecurityMessage(unavailableMsg)
                                        }
                                    }
                                    BiometricCapability.NONE_ENROLLED -> {
                                        showBiometricEnrollDialog = true
                                    }
                                    BiometricCapability.HARDWARE_UNAVAILABLE -> {
                                        sessionViewModel.showSecurityMessage(unavailableMsg)
                                    }
                                }
                            } else {
                                if (capability == BiometricCapability.AVAILABLE && activity != null) {
                                    BiometricAuthHelper.authenticate(
                                        activity = activity,
                                        title = disableTitle,
                                        subtitle = disableSubtitle,
                                        negativeButtonText = cancelLabel,
                                        onSuccess = {
                                            sessionViewModel.disableBiometricLock(account)
                                        },
                                        onError = { msg ->
                                            sessionViewModel.showSecurityMessage(msg)
                                        }
                                    )
                                } else {
                                    sessionViewModel.disableBiometricLock(account)
                                }
                            }
                        }
                    )

                    if (isBiometricLockEnabled) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { sessionViewModel.lockBiometricSession() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("lock_app_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.biometric_lock_now_action))
                        }
                    }
                }
            }
        }

        item {
            Surface(
                onClick = onOpenScheduledMessages,
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("profile_scheduled_messages_row")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ScheduleSend,
                            contentDescription = stringResource(R.string.schedule_all_rooms_title),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.scheduled_messages_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (pendingScheduledCount > 0) {
                                "$pendingScheduledCount رسالة قيد الانتظار للإرسال عبر Cloud Functions"
                            } else if (totalScheduledCount > 0) {
                                "$totalScheduledCount سجل مجدول محفوظ في Firestore"
                            } else {
                                "عرض وإدارة الرسائل المجدولة عبر جميع محادثاتك"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (pendingScheduledCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Text(
                                text = pendingScheduledCount.toString(),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.testTag("settings_chat_background_card")
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_chat_bg_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = stringResource(R.string.settings_chat_bg_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill(
                            label = chatBackgroundModeLabel(globalChatBackground),
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    ChatBackgroundPickerPanel(
                        background = globalChatBackground,
                        isUpdating = isUpdatingChatBackground,
                        tagPrefix = "settings",
                        showPreview = true,
                        onSelectColor = sessionViewModel::setGlobalBackgroundColor,
                        onSelectPresetImage = sessionViewModel::setGlobalBackgroundPresetImage,
                        onSelectCustomImage = sessionViewModel::setGlobalBackgroundImage,
                        onReset = sessionViewModel::resetGlobalBackground,
                        onApplyToAllRooms = sessionViewModel::applyGlobalBackgroundToAllRooms
                    )
                }
            }
        }

        item {
            FriendsProfileSectionCard(
                friendsState = friendsState,
                blockedUserIds = blockedIds,
                presenceMap = presenceMap,
                onOpenSearchUsers = { onOpenFriendsSearch(0) },
                onOpenFriendsList = { onOpenFriendsSearch(1) },
                onStartDirectChat = onStartDirectChat
            )
        }

        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.testTag("blocked_users_card")
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Block,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.blocked_users_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        TextButton(
                            onClick = onOpenChatRequests,
                            modifier = Modifier.testTag("open_requests_from_profile_button")
                        ) {
                            Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("إدارة / بحث")
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    when (blockedUsersState) {
                        is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        is UiState.Error -> Text(
                            text = blockedUsersState.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                        is UiState.Success -> {
                            val blockedList = blockedUsersState.data
                            if (blockedList.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.blocked_users_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                blockedList.forEachIndexed { idx, blocked ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("blocked_user_row_${blocked.blockedUserId}")
                                    ) {
                                        UserAvatarBadge(
                                            displayName = blocked.blockedDisplayName,
                                            colorHex = blocked.blockedAvatarColor,
                                            size = 38.dp
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = blocked.blockedDisplayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "@${blocked.blockedHandle}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                sessionViewModel.unblockUser(
                                                    blocked.blockedUserId,
                                                    blocked.blockedHandle
                                                )
                                            },
                                            modifier = Modifier.testTag("unblock_btn_${blocked.blockedUserId}")
                                        ) {
                                            Text("إلغاء الحظر")
                                        }
                                    }
                                    if (idx < blockedList.lastIndex) {
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("سجل النشاط والتدقيق الأمني", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))

                    when (auditLogsState) {
                        is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        is UiState.Error -> Text(
                            text = (auditLogsState as UiState.Error).message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                        is UiState.Success -> {
                            val logs = (auditLogsState as UiState.Success<List<AuditLog>>).data.take(8)
                            if (logs.isEmpty()) {
                                Text(
                                    text = "لا توجد أحداث مسجلة بعد.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                logs.forEachIndexed { idx, log ->
                                    AuditLogRow(log)
                                    if (idx < logs.lastIndex) {
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button"),
                shape = MaterialTheme.shapes.large
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.sign_out))
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showSetupPinDialog) {
        SetupTwoFactorPinDialog(
            onDismiss = { showSetupPinDialog = false },
            onConfirmPin = { pin ->
                showSetupPinDialog = false
                sessionViewModel.enableTwoFactorWithPin(account, pin)
            }
        )
    }

    if (showEditProfileDialog) {
        EditProfileDialog(
            account = account,
            handleCheckState = handleCheckState,
            isSubmitting = isSubmitting,
            onCheckHandle = sessionViewModel::checkHandle,
            onDismiss = { showEditProfileDialog = false },
            onSave = { handle, name, bio, color ->
                sessionViewModel.updateProfile(account, handle, name, bio, color)
                showEditProfileDialog = false
            }
        )
    }

    if (showBiometricEnrollDialog) {
        AlertDialog(
            onDismissRequest = { showBiometricEnrollDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Fingerprint,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.biometric_not_enrolled_dialog_title)) },
            text = {
                Text(
                    text = stringResource(R.string.biometric_not_enrolled_dialog_body),
                    modifier = Modifier.testTag("biometric_not_enrolled_dialog")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBiometricEnrollDialog = false
                        runCatching {
                            context.startActivity(BiometricAuthHelper.buildEnrollIntent())
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.biometric_open_settings))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showBiometricEnrollDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun AuditLogRow(log: AuditLog) {
    val formatter = remember { SimpleDateFormat("dd MMM • HH:mm", Locale("ar")) }
    val dateLabel = log.createdAt?.toDate()?.let { formatter.format(it) } ?: "الآن"
    val actionLabel = when (log.action) {
        "USERNAME_CLAIMED" -> "إنشاء حساب وحجز المعرّف"
        "USERNAME_UPDATED" -> "تحديث اسم المستخدم"
        "SECURITY_UPDATED" -> "تحديث إعدادات الأمان"
        "ROOM_CREATED" -> "إنشاء غرفة دردشة"
        "ROOM_JOINED" -> "انضمام لغرفة"
        "ROOM_UPDATED" -> "تحديث إعدادات الغرفة"
        "ROOM_LEFT" -> "مغادرة غرفة"
        "ROOM_DELETED" -> "حذف غرفة"
        "USER_BLOCKED" -> "حظر مستخدم"
        "USER_UNBLOCKED" -> "إلغاء حظر مستخدم"
        "FRIEND_ADDED" -> "إضافة صديق"
        "FRIEND_REMOVED" -> "إزالة صديق"
        else -> log.action
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(log.details, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = dateLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EditProfileDialog(
    account: UserAccount,
    handleCheckState: HandleCheckState,
    isSubmitting: Boolean,
    onCheckHandle: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (handle: String, displayName: String, bio: String, color: String) -> Unit
) {
    var handle by remember { mutableStateOf(account.handle) }
    var displayName by remember { mutableStateOf(account.displayName) }
    var bio by remember { mutableStateOf(account.bio) }
    var selectedColor by remember { mutableStateOf(account.avatarColor) }

    val handleValid = handle == account.handle || handleCheckState == HandleCheckState.Available

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل الملف الشخصي") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = handle,
                    onValueChange = { raw ->
                        val clean = raw.lowercase().filter { it.isLetterOrDigit() || it == '_' }.take(24)
                        handle = clean
                        if (clean != account.handle) onCheckHandle(clean)
                    },
                    label = { Text("اسم المستخدم الفريد") },
                    leadingIcon = { Icon(Icons.Default.AlternateEmail, contentDescription = null) },
                    trailingIcon = {
                        if (handle != account.handle && handleCheckState == HandleCheckState.Available) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = OnlineEmerald)
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(50) },
                    label = { Text("الاسم الظاهر") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(200) },
                    label = { Text("النبذة") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                AvatarColorPickerRow(selectedHex = selectedColor, onSelect = { selectedColor = it })
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(handle, displayName, bio, selectedColor) },
                enabled = !isSubmitting && handleValid && displayName.isNotBlank()
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
private fun OwnerInfoRow(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun AllScheduledMessagesBanner(
    pendingMessages: List<ScheduledMessage>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formatter = remember { SimpleDateFormat("EEE، d MMM • hh:mm a", Locale("ar")) }
    val nextTimeLabel = remember(pendingMessages) {
        val next = pendingMessages
            .mapNotNull { it.scheduledAt?.toDate() }
            .minByOrNull { it.time }
        next?.let { formatter.format(it) } ?: "قريباً"
    }

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("all_scheduled_messages_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ScheduleSend,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.schedule_all_rooms_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.schedule_all_rooms_banner, pendingMessages.size, nextTimeLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            Badge(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Text(
                    text = pendingMessages.size.toString(),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

