package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SpeakerNotesOff
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChatRoom
import com.example.data.model.RoomVisibility
import com.example.data.model.UserDirectoryEntry
import com.example.data.model.UserPresence
import com.example.ui.components.PresenceStatusChip
import com.example.ui.components.StatusPill
import com.example.ui.components.UserAvatarBadge
import com.example.ui.components.parseHexColorSafe
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ElectricTeal
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

internal enum class InactivityPreset(val label: String, val durationMillis: Long) {
    QUIET("هادئة / بلا نشاط حديث", 60L * 60L * 1000L),
    ONE_DAY("أكثر من 24 ساعة", 24L * 60L * 60L * 1000L),
    SEVEN_DAYS("أكثر من 7 أيام", 7L * 24L * 60L * 60L * 1000L),
    THIRTY_DAYS("أكثر من 30 يوماً", 30L * 24L * 60L * 60L * 1000L)
}

internal fun isRoomMatchingInactivityPreset(
    room: ChatRoom,
    preset: InactivityPreset,
    nowMillis: Long = System.currentTimeMillis()
): Boolean {
    val lastActivityMs = (room.updatedAt ?: room.createdAt)?.toDate()?.time ?: 0L
    val ageMs = (nowMillis - lastActivityMs).coerceAtLeast(0L)
    return when (preset) {
        InactivityPreset.QUIET -> {
            val noMessagesYet = room.lastMessagePreview.isBlank() ||
                room.lastMessagePreview == "تم إنشاء الغرفة"
            noMessagesYet || ageMs >= preset.durationMillis
        }
        else -> ageMs >= preset.durationMillis
    }
}

@Composable
internal fun ArchivedChatsBanner(
    archivedRooms: List<ChatRoom>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewNames = remember(archivedRooms) {
        archivedRooms.take(3).joinToString("، ") { it.name }
    }

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("archived_chats_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Archive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.archived_chats_banner_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (previewNames.isNotBlank()) {
                    Text(
                        text = previewNames,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Badge(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Text(
                    text = archivedRooms.size.toString(),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.view_archive_action),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArchivedRoomsSectionScreen(
    archivedRooms: List<ChatRoom>,
    archivedAtByRoomId: Map<String, Timestamp?>,
    presenceMap: Map<String, UserPresence>,
    directoryByUid: Map<String, UserDirectoryEntry> = emptyMap(),
    currentUserId: String,
    isBusy: Boolean,
    hasActiveRoomsToArchive: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onOpenRoom: (String) -> Unit,
    onUnarchiveRoom: (ChatRoom) -> Unit,
    onOpenArchiveInactiveDialog: () -> Unit
) {
    BackHandler(onBack = onBack)

    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(archivedRooms, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) archivedRooms
        else archivedRooms.filter {
            it.name.lowercase().contains(q) ||
                it.topic.lowercase().contains(q) ||
                it.ownerHandle.lowercase().contains(q)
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
                        onClick = onBack,
                        modifier = Modifier.testTag("archive_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "العودة"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.archive_section_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${archivedRooms.size} محادثة مؤرشفة",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (hasActiveRoomsToArchive) {
                        TextButton(
                            onClick = onOpenArchiveInactiveDialog,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("archive_inactive_from_section_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.archive_inactive_action))
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize()
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث في المحادثات المؤرشفة...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "مسح البحث")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("archive_search_input")
                )

                if (filtered.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Archive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = if (searchQuery.isNotBlank()) "لا توجد نتائج مطابقة في الأرشيف" else stringResource(R.string.archive_empty_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.archive_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (hasActiveRoomsToArchive && searchQuery.isBlank()) {
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = onOpenArchiveInactiveDialog,
                                enabled = !isBusy,
                                modifier = Modifier.testTag("empty_archive_inactive_button")
                            ) {
                                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.archive_inactive_action))
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filtered, key = { it.id }) { room ->
                            ArchivedRoomCard(
                                room = room,
                                archivedAt = archivedAtByRoomId[room.id],
                                currentUserId = currentUserId,
                                presenceMap = presenceMap,
                                directoryByUid = directoryByUid,
                                isBusy = isBusy,
                                onOpenClick = { onOpenRoom(room.id) },
                                onUnarchiveClick = { onUnarchiveRoom(room) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchivedRoomCard(
    room: ChatRoom,
    archivedAt: Timestamp?,
    currentUserId: String,
    presenceMap: Map<String, UserPresence>,
    directoryByUid: Map<String, UserDirectoryEntry> = emptyMap(),
    isBusy: Boolean,
    onOpenClick: () -> Unit,
    onUnarchiveClick: () -> Unit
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
    val dateFormatter = remember { SimpleDateFormat("yyyy/MM/dd • HH:mm", Locale("ar")) }
    val archivedLabel = archivedAt?.toDate()?.let { dateFormatter.format(it) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenClick)
            .testTag("archived_room_card_${room.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatarBadge(
                    displayName = peerEntry?.displayName ?: room.name,
                    colorHex = peerEntry?.avatarColor ?: room.accentColor,
                    size = 48.dp,
                    isOnline = hasActivePresence,
                    statusIndicatorTag = "archived_room_status_dot_${room.id}"
                )
                Spacer(Modifier.width(12.dp))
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
                        if (room.readOnly) {
                            StatusPill(
                                label = stringResource(R.string.read_only_badge),
                                containerColor = AmberGold.copy(alpha = 0.16f),
                                contentColor = AmberGold,
                                icon = Icons.Default.SpeakerNotesOff
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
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
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onUnarchiveClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("unarchive_room_btn_${room.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Unarchive,
                        contentDescription = stringResource(R.string.unarchive_room_action),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (archivedLabel != null) "أُرشفت في $archivedLabel" else stringResource(R.string.archived_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PresenceStatusChip(
                        isOnline = hasActivePresence,
                        onlineCount = onlineMembersCount,
                        lastSeenMillis = peerLastSeen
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ArchiveInactiveRoomsDialog(
    activeRooms: List<ChatRoom>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmArchive: (List<ChatRoom>) -> Unit
) {
    val nowMillis = remember(activeRooms) { System.currentTimeMillis() }
    val initialPreset = remember(activeRooms) {
        when {
            activeRooms.any { isRoomMatchingInactivityPreset(it, InactivityPreset.SEVEN_DAYS, nowMillis) } -> InactivityPreset.SEVEN_DAYS
            activeRooms.any { isRoomMatchingInactivityPreset(it, InactivityPreset.ONE_DAY, nowMillis) } -> InactivityPreset.ONE_DAY
            else -> InactivityPreset.QUIET
        }
    }
    var selectedPreset by remember { mutableStateOf(initialPreset) }
    val matchingRooms = remember(activeRooms, selectedPreset, nowMillis) {
        activeRooms.filter { isRoomMatchingInactivityPreset(it, selectedPreset, nowMillis) }
    }
    var selectedRoomIds by remember { mutableStateOf(matchingRooms.map { it.id }.toSet()) }

    LaunchedEffect(selectedPreset, matchingRooms) {
        selectedRoomIds = matchingRooms.map { it.id }.toSet()
    }

    val selectedRooms = remember(matchingRooms, selectedRoomIds) {
        matchingRooms.filter { it.id in selectedRoomIds }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.archive_inactive_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = stringResource(R.string.archive_inactive_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InactivityPreset.entries.forEach { preset ->
                        val count = activeRooms.count { isRoomMatchingInactivityPreset(it, preset, nowMillis) }
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = { selectedPreset = preset },
                            label = { Text("${preset.label} ($count)") },
                            modifier = Modifier.testTag("inactivity_preset_${preset.name}")
                        )
                    }
                }
                if (matchingRooms.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "لا توجد محادثات تطابق معيار الخمول المحدد حالياً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        matchingRooms.forEach { room ->
                            val isChecked = room.id in selectedRoomIds
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedRoomIds = if (isChecked) {
                                            selectedRoomIds - room.id
                                        } else {
                                            selectedRoomIds + room.id
                                        }
                                    }
                                    .testTag("inactive_room_row_${room.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedRoomIds = if (checked) {
                                                selectedRoomIds + room.id
                                            } else {
                                                selectedRoomIds - room.id
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = room.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = room.lastMessagePreview.ifBlank { "لا توجد رسائل بعد" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmArchive(selectedRooms) },
                enabled = !isBusy && selectedRooms.isNotEmpty(),
                modifier = Modifier.testTag("confirm_archive_inactive_button")
            ) {
                Text("أرشفة (${selectedRooms.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
