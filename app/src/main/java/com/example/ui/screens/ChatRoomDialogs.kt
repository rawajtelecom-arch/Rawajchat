package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RemoveModerator
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SpeakerNotesOff
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.DeliveryStatus
import com.example.data.model.MediaType
import com.example.data.model.RoomVisibility
import com.example.data.model.UserAccount
import com.example.data.model.UserPresence
import com.example.data.preferences.ChatRoomBackground
import com.example.ui.components.AvatarColorPickerRow
import com.example.ui.components.Base64Image
import com.example.ui.components.ChatCoilImage
import com.example.ui.components.PresenceStatusChip
import com.example.ui.components.StatusPill
import com.example.ui.components.UserAvatarBadge
import com.example.ui.components.parseHexColorSafe
import com.example.ui.theme.AmberGold
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun RoomInfoBottomSheet(
    room: ChatRoom,
    currentUserId: String,
    isOwner: Boolean,
    isAdmin: Boolean = false,
    isOwnerOnline: Boolean = false,
    memberProfiles: Map<String, UserAccount> = emptyMap(),
    presenceMap: Map<String, UserPresence> = emptyMap(),
    roomPresenceMap: Map<String, UserPresence> = emptyMap(),
    isUpdatingModerators: Boolean = false,
    isUpdatingReadOnly: Boolean = false,
    onToggleReadOnly: (Boolean) -> Unit = {},
    composerAutoDeleteOverride: Long? = null,
    isUpdatingAutoDelete: Boolean = false,
    onOpenAutoDeleteConfig: () -> Unit = {},
    blockedUserIds: Set<String> = emptySet(),
    onMemberProfileClick: (UserAccount) -> Unit = {},
    roomBackground: ChatRoomBackground = ChatRoomBackground(),
    isUpdatingBackground: Boolean = false,
    onSelectBackgroundColor: (String) -> Unit = {},
    onSelectBackgroundPresetImage: (String) -> Unit = {},
    onSelectBackgroundImage: (Uri) -> Unit = {},
    onResetBackground: () -> Unit = {},
    isExportingChat: Boolean = false,
    onExportChatClick: () -> Unit = {},
    pinnedCount: Int = 0,
    onOpenPinnedMessages: () -> Unit = {},
    isRoomArchived: Boolean = false,
    isUpdatingArchive: Boolean = false,
    onToggleArchiveRoom: (Boolean) -> Unit = {},
    onAddModeratorByHandle: (String, onSuccess: () -> Unit) -> Unit = { _, _ -> },
    onToggleModerator: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onUpdateMetadata: (name: String, topic: String, color: String) -> Unit,
    onLeaveRoom: () -> Unit,
    onDeleteRoom: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    var copiedNotice by remember { mutableStateOf(false) }

    var editName by remember { mutableStateOf(room.name) }
    var editTopic by remember { mutableStateOf(room.topic) }
    var editColor by remember { mutableStateOf(room.accentColor) }
    var moderatorHandleInput by remember { mutableStateOf("") }

    val canManageModerators = isOwner || isAdmin
    val canEditMetadata = canManageModerators || room.isModerator(currentUserId)
    val orderedMembers = remember(room.ownerId, room.moderatorUids, room.memberUids) {
        val unique = (listOf(room.ownerId) + room.moderatorUids + room.memberUids)
            .filter { it.isNotBlank() }
            .distinct()
        unique.sortedBy { uid ->
            when {
                uid == room.ownerId -> 0
                uid in room.moderatorUids -> 1
                else -> 2
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatarBadge(
                    displayName = room.name,
                    colorHex = room.accentColor,
                    size = 50.dp,
                    isOnline = isOwnerOnline
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(room.name, style = MaterialTheme.typography.titleLarge)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "المالك: @${room.ownerHandle} • ${room.memberCount} أعضاء",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PresenceStatusChip(isOnline = isOwnerOnline)
                    }
                }
                StatusPill(
                    label = if (room.roomVisibility == RoomVisibility.PRIVATE) "خاصة" else "عامة",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            if (room.roomVisibility == RoomVisibility.PRIVATE && room.inviteCode.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("رمز الدعوة للانضمام", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = room.inviteCode,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(room.inviteCode))
                                copiedNotice = true
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (copiedNotice) "تم النسخ ✓" else "نسخ الرمز")
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chat_background_settings_section")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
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
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.chat_bg_section_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.chat_bg_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill(
                            label = chatBackgroundModeLabel(roomBackground),
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    ChatBackgroundPickerPanel(
                        background = roomBackground,
                        isUpdating = isUpdatingBackground,
                        tagPrefix = "room",
                        showPreview = false,
                        onSelectColor = onSelectBackgroundColor,
                        onSelectPresetImage = onSelectBackgroundPresetImage,
                        onSelectCustomImage = onSelectBackgroundImage,
                        onReset = onResetBackground
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("room_info_export_section")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.export_chat_action),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.export_chat_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = onExportChatClick,
                        enabled = !isExportingChat,
                        modifier = Modifier.testTag("room_info_export_button")
                    ) {
                        if (isExportingChat) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("تصدير")
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Surface(
                onClick = onOpenPinnedMessages,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("room_info_pinned_section")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.pinned_messages_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.pinned_messages_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    StatusPill(
                        label = "$pinnedCount",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Surface(
                color = if (isRoomArchived) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
                },
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("room_info_archive_section")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isRoomArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(
                                    if (isRoomArchived) R.string.unarchive_room_action else R.string.archive_room_action
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(
                                    if (isRoomArchived) R.string.unarchive_room_subtitle else R.string.archive_room_subtitle
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(
                        checked = isRoomArchived,
                        onCheckedChange = onToggleArchiveRoom,
                        enabled = !isUpdatingArchive,
                        modifier = Modifier.testTag("toggle_room_archive_switch")
                    )
                }
            }

            if (canEditMetadata || room.readOnly) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = if (room.readOnly) {
                        AmberGold.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
                    },
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("room_read_only_section")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SpeakerNotesOff,
                                contentDescription = null,
                                tint = if (room.readOnly) AmberGold else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.read_only_mode_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.read_only_mode_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        if (canEditMetadata) {
                            Switch(
                                checked = room.readOnly,
                                onCheckedChange = onToggleReadOnly,
                                enabled = !isUpdatingReadOnly,
                                modifier = Modifier.testTag("toggle_read_only_switch")
                            )
                        } else {
                            StatusPill(
                                label = stringResource(R.string.read_only_badge),
                                containerColor = AmberGold.copy(alpha = 0.2f),
                                contentColor = AmberGold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            AutoDeleteSettingsCard(
                currentRoomSeconds = room.autoDeleteAfterReadSeconds,
                composerOverrideSeconds = composerAutoDeleteOverride,
                canEditRoomSetting = room.canEditAutoDeleteTimer(currentUserId, isAdmin),
                isUpdating = isUpdatingAutoDelete,
                onOpenConfig = onOpenAutoDeleteConfig
            )

            Spacer(Modifier.height(18.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("moderators_section")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.moderators_section_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        StatusPill(
                            label = "${room.moderatorUids.size} مشرف",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    if (canManageModerators) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = moderatorHandleInput,
                                onValueChange = { raw ->
                                    moderatorHandleInput = raw.trim().lowercase().take(25)
                                },
                                placeholder = { Text(stringResource(R.string.add_moderator_hint)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.AlternateEmail,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                singleLine = true,
                                enabled = !isUpdatingModerators,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_moderator_input")
                            )
                            Button(
                                onClick = {
                                    onAddModeratorByHandle(moderatorHandleInput) {
                                        moderatorHandleInput = ""
                                    }
                                },
                                enabled = !isUpdatingModerators && moderatorHandleInput.removePrefix("@").length >= 3,
                                modifier = Modifier.testTag("add_moderator_button")
                            ) {
                                if (isUpdatingModerators) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.PersonAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.add_moderator_button))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    orderedMembers.forEachIndexed { index, memberUid ->
                        val profile = memberProfiles[memberUid]
                        val isRoomOwner = memberUid == room.ownerId
                        val isRoomMod = memberUid in room.moderatorUids
                        val globalPresence = presenceMap[memberUid]
                        val roomPresence = roomPresenceMap[memberUid]
                        val isInCurrentRoom = roomPresence != null ||
                            (globalPresence?.online == true && globalPresence.activeRoomId == room.id)
                        val isMemberOnline = isInCurrentRoom || globalPresence?.online == true
                        val memberLastSeen = maxOf(
                            roomPresence?.lastSeenMillis ?: 0L,
                            globalPresence?.lastSeenMillis ?: 0L
                        )
                        val resolvedName = profile?.displayName?.takeIf { it.isNotBlank() }
                            ?: if (isRoomOwner) "@${room.ownerHandle}" else "عضو"
                        val resolvedHandle = profile?.handle?.takeIf { it.isNotBlank() }
                            ?: if (isRoomOwner) room.ownerHandle else memberUid.take(8)
                        val resolvedColor = profile?.avatarColor?.takeIf { it.isNotBlank() }
                            ?: room.accentColor

                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                        }

                        val resolvedMemberAccount = profile ?: UserAccount(
                            id = memberUid,
                            userId = memberUid,
                            handle = resolvedHandle,
                            displayName = resolvedName,
                            avatarColor = resolvedColor
                        )
                        val isBlockedMember = memberUid in blockedUserIds

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (memberUid != currentUserId) {
                                        Modifier.clickable { onMemberProfileClick(resolvedMemberAccount) }
                                    } else {
                                        Modifier
                                    }
                                )
                                .testTag("member_row_$memberUid")
                        ) {
                            UserAvatarBadge(
                                displayName = resolvedName,
                                colorHex = resolvedColor,
                                size = 36.dp,
                                isOnline = isMemberOnline
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (memberUid == currentUserId) "$resolvedName (أنت)" else resolvedName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    when {
                                        isBlockedMember -> StatusPill(
                                            label = stringResource(R.string.blocked_status_pill),
                                            containerColor = MaterialTheme.colorScheme.errorContainer,
                                            contentColor = MaterialTheme.colorScheme.error
                                        )
                                        isRoomOwner -> StatusPill(
                                            label = stringResource(R.string.role_owner),
                                            containerColor = AmberGold.copy(alpha = 0.22f),
                                            contentColor = AmberGold
                                        )
                                        isRoomMod -> StatusPill(
                                            label = stringResource(R.string.role_moderator),
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "@$resolvedHandle",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    PresenceStatusChip(
                                        isOnline = isMemberOnline,
                                        lastSeenMillis = memberLastSeen,
                                        inCurrentRoom = isInCurrentRoom
                                    )
                                }
                            }
                            if (canManageModerators && !isRoomOwner) {
                                TextButton(
                                    onClick = { onToggleModerator(memberUid) },
                                    enabled = !isUpdatingModerators,
                                    modifier = Modifier.testTag("toggle_moderator_$memberUid")
                                ) {
                                    Icon(
                                        imageVector = if (isRoomMod) Icons.Default.RemoveModerator else Icons.Default.Shield,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (isRoomMod) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(
                                            if (isRoomMod) R.string.demote_moderator else R.string.promote_moderator
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isRoomMod) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (canEditMetadata) {
                Spacer(Modifier.height(18.dp))
                Text("تعديل إعدادات الغرفة", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it.take(60) },
                    label = { Text("اسم الغرفة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = editTopic,
                    onValueChange = { editTopic = it.take(180) },
                    label = { Text("الموضوع") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                AvatarColorPickerRow(selectedHex = editColor, onSelect = { editColor = it })
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        onUpdateMetadata(editName, editTopic, editColor)
                        onDismiss()
                    },
                    enabled = editName.trim().length >= 2,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("حفظ التعديلات")
                }
                if (canManageModerators) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onDeleteRoom,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("delete_room_button")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.delete_room_action))
                    }
                }
            }
            if (!isOwner) {
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onLeaveRoom,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("leave_room_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.leave_room_action))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
internal fun VideoPreviewDialog(
    message: ChatMessage,
    onDismiss: () -> Unit
) {
    val localUri = message.localMediaUri?.let { Uri.parse(it) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (localUri != null) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(localUri)
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        if (message.mediaPayload.isNotBlank()) {
                            Base64Image(
                                payload = message.mediaPayload,
                                contentDescription = "إطار معاينة الفيديو",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(260.dp)
                                    .clip(MaterialTheme.shapes.large)
                            )
                            Spacer(Modifier.height(16.dp))
                        }
                        Text(
                            text = "معاينة الفيديو (${message.mediaSizeLabel})",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "تتم مزامنة الإطار المضغوط والبيانات الوصفية عبر السحابة، بينما يتطلب بث ملف الفيديو الكامل ربط مخزن وسائط سحابي.",
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = Color.White)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MessageInfoDialog(
    message: ChatMessage,
    senderProfiles: Map<String, com.example.data.model.UserAccount> = emptyMap(),
    onDismiss: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale("ar")) }
    val seenFormatter = remember { SimpleDateFormat("yyyy/MM/dd • HH:mm", Locale("ar")) }
    val sentTime = message.createdAt?.toDate()?.let { formatter.format(it) } ?: "قيد الإرسال"
    val updatedTime = message.updatedAt?.toDate()?.let { formatter.format(it) } ?: sentTime
    val seenReaders = remember(message.seenByUids, message.readReceipts) {
        message.seenByUids.sortedByDescending { uid ->
            message.readReceipts[uid]?.toDate()?.time ?: 0L
        }
    }
    val seenAtPrefix = stringResource(R.string.seen_at_prefix)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delivery_read_details_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("المرسل: ${message.senderDisplayName} (@${message.senderHandle})")
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("حالة التسليم:")
                    MessageStatusIndicator(
                        status = message.parsedDeliveryStatus,
                        messageId = "dialog_${message.id}",
                        seenCount = seenReaders.size
                    )
                }
                Text("وقت الإرسال: $sentTime")
                if (message.edited) {
                    Text("آخر تعديل: $updatedTime")
                }
                if (message.mediaSizeLabel.isNotBlank()) {
                    Text("الوسائط: ${message.mediaSizeLabel}")
                }
                if (message.hasAutoDeleteTimer) {
                    val autoDeleteDetail = message.autoDeleteAt?.toDate()?.let { deleteAt ->
                        stringResource(R.string.auto_delete_scheduled_detail, formatter.format(deleteAt))
                    } ?: stringResource(
                        R.string.auto_delete_waiting_read_detail,
                        ChatRoom.formatAutoDeleteDuration(message.autoDeleteAfterReadSeconds)
                    )
                    Text(
                        text = autoDeleteDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberGold,
                        fontWeight = FontWeight.Medium
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(
                    text = "${stringResource(R.string.seen_by_section_title)} (${seenReaders.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("message_info_seen_list")
                ) {
                    if (seenReaders.isEmpty()) {
                        Text(
                            text = stringResource(R.string.not_seen_yet),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        seenReaders.forEach { readerUid ->
                            val profile = senderProfiles[readerUid]
                            val readerName = profile?.displayName?.ifBlank { null }
                                ?: profile?.handle?.ifBlank { null }?.let { "@$it" }
                                ?: "عضو الغرفة"
                            val readerHandle = profile?.handle?.takeIf { it.isNotBlank() }
                            val readerColor = profile?.avatarColor ?: "#00BFA6"
                            val seenTimestampText = message.readReceipts[readerUid]?.toDate()?.let { date ->
                                "$seenAtPrefix ${seenFormatter.format(date)}"
                            } ?: stringResource(R.string.status_read)

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    UserAvatarBadge(
                                        displayName = readerName,
                                        colorHex = readerColor,
                                        size = 32.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = readerName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (readerHandle != null) {
                                            Text(
                                                text = "@$readerHandle",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = seenTimestampText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                if (message.reactions.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "${stringResource(R.string.reactions_section_title)} (${message.reactions.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val groupedReactions = remember(message.reactions) {
                        message.reactions.entries
                            .groupBy({ it.value }, { it.key })
                            .entries
                            .sortedByDescending { it.value.size }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("message_info_reactions_summary")
                    ) {
                        groupedReactions.forEach { (emoji, reactorUids) ->
                            val reactorNames = reactorUids.take(3).joinToString("، ") { uid ->
                                senderProfiles[uid]?.displayName?.takeIf { it.isNotBlank() }
                                    ?: senderProfiles[uid]?.handle?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                    ?: "عضو"
                            } + if (reactorUids.size > 3) " +${reactorUids.size - 3}" else ""
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Text(text = emoji, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "${reactorUids.size} ($reactorNames)",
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )
}

@Composable
internal fun DeleteMessageConfirmDialog(
    message: ChatMessage,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val mediaFallback = when (message.parsedMediaType) {
        MediaType.IMAGE -> stringResource(R.string.quoted_photo_label)
        MediaType.VIDEO -> stringResource(R.string.quoted_video_label)
        MediaType.AUDIO -> stringResource(R.string.quoted_audio_label)
        MediaType.DOCUMENT -> stringResource(R.string.quoted_document_label)
        MediaType.GIF -> stringResource(R.string.quoted_gif_label)
        MediaType.NONE -> "مرفق وسائط"
    }
    val snippet = message.text.trim().take(80).ifEmpty {
        message.mediaSizeLabel.ifBlank { mediaFallback }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(stringResource(R.string.delete_message_confirm_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("delete_message_confirm_dialog")
            ) {
                Text(stringResource(R.string.delete_message_confirm_body))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        if (message.senderDisplayName.isNotBlank()) {
                            Text(
                                text = message.senderDisplayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = snippet,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_delete_message_button")
            ) {
                Text(stringResource(R.string.confirm_delete))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("cancel_delete_message_button")
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
internal fun LeaveRoomConfirmDialog(
    room: ChatRoom,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(stringResource(R.string.leave_room_confirm_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("leave_room_confirm_dialog")
            ) {
                Text(stringResource(R.string.leave_room_confirm_body, room.name))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        UserAvatarBadge(
                            displayName = room.name,
                            colorHex = room.accentColor,
                            size = 36.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = room.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${room.memberCount} أعضاء • ${if (room.roomVisibility == RoomVisibility.PRIVATE) "خاصة" else "عامة"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_leave_room_button")
            ) {
                Text(stringResource(R.string.confirm_leave_room))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("cancel_leave_room_button")
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
internal fun DeleteRoomConfirmDialog(
    room: ChatRoom,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text(stringResource(R.string.delete_room_confirm_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("delete_room_confirm_dialog")
            ) {
                Text(stringResource(R.string.delete_room_confirm_body, room.name))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        UserAvatarBadge(
                            displayName = room.name,
                            colorHex = room.accentColor,
                            size = 36.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = room.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${room.memberCount} أعضاء • حذف دائم",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_delete_room_button")
            ) {
                Text(stringResource(R.string.confirm_delete_room))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("cancel_delete_room_button")
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
internal fun ExportChatFormatDialog(
    room: ChatRoom,
    messageCount: Int,
    isExporting: Boolean,
    onExportTxt: () -> Unit,
    onExportPdf: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.FileDownload,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.export_chat_action)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("export_chat_dialog")
            ) {
                Text(
                    text = "الغرفة: ${room.name} ($messageCount رسالة)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(R.string.export_chat_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    onClick = onExportTxt,
                    enabled = !isExporting,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_format_txt_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.export_format_txt_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.export_format_txt_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Surface(
                    onClick = onExportPdf,
                    enabled = !isExporting,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_format_pdf_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.export_format_pdf_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.export_format_pdf_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (isExporting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = stringResource(R.string.exporting_chat_progress),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isExporting,
                modifier = Modifier.testTag("cancel_export_chat_button")
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageReactionsBottomSheet(
    message: ChatMessage,
    currentUserId: String,
    initialEmojiFilter: String? = null,
    senderProfiles: Map<String, UserAccount>,
    onToggleReaction: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedFilter by remember(message.id, initialEmojiFilter) {
        mutableStateOf(initialEmojiFilter)
    }

    val groupedReactions = remember(message.reactions) {
        message.reactions.entries
            .groupBy({ it.value }, { it.key })
            .entries
            .sortedByDescending { it.value.size }
    }

    val visibleEntries = remember(message.reactions, selectedFilter, currentUserId) {
        message.reactions.entries
            .filter { (_, emoji) -> selectedFilter == null || emoji == selectedFilter }
            .sortedWith(
                compareByDescending<Map.Entry<String, String>> { it.key == currentUserId }
                    .thenBy { it.value }
            )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .testTag("message_reactions_sheet")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.reactions_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                StatusPill(
                    label = "${message.reactions.size}",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            if (groupedReactions.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    val allSelected = selectedFilter == null
                    Surface(
                        color = if (allSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        },
                        border = BorderStroke(
                            width = if (allSelected) 1.5.dp else 1.dp,
                            color = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { selectedFilter = null }
                            .testTag("reaction_filter_chip_all")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${stringResource(R.string.reactions_all_filter)} (${message.reactions.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    groupedReactions.forEach { (emoji, uids) ->
                        val isSelected = selectedFilter == emoji
                        Surface(
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { selectedFilter = emoji }
                                .testTag("reaction_filter_chip_$emoji")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(text = emoji, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = uids.size.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            if (visibleEntries.isEmpty()) {
                Text(
                    text = stringResource(R.string.reactions_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    visibleEntries.forEach { (uid, emoji) ->
                        val isMe = uid == currentUserId
                        val profile = senderProfiles[uid]
                        val displayName = when {
                            isMe -> "أنت"
                            !profile?.displayName.isNullOrBlank() -> profile!!.displayName
                            !profile?.handle.isNullOrBlank() -> "@${profile!!.handle}"
                            else -> "عضو الغرفة"
                        }
                        val handle = profile?.handle?.takeIf { it.isNotBlank() }
                        val avatarColor = profile?.avatarColor ?: "#00BFA6"

                        Surface(
                            color = if (isMe) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .then(
                                    if (isMe) {
                                        Modifier.clickable {
                                            onToggleReaction(emoji)
                                            onDismiss()
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .testTag("reaction_member_row_$uid")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                UserAvatarBadge(
                                    displayName = displayName,
                                    colorHex = avatarColor,
                                    size = 38.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subText = when {
                                        isMe -> stringResource(R.string.reactions_tap_to_remove)
                                        handle != null -> "@$handle"
                                        else -> null
                                    }
                                    if (subText != null) {
                                        Text(
                                            text = subText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isMe) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = emoji,
                                    style = MaterialTheme.typography.headlineSmall
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

