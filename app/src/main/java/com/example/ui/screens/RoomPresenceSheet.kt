package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firebase.PresenceConnectionStatus
import com.example.data.model.ChatRoom
import com.example.data.model.UserAccount
import com.example.data.model.UserPresence
import com.example.ui.components.PresenceStatusChip
import com.example.ui.components.StatusPill
import com.example.ui.components.UserAvatarBadge
import com.example.ui.theme.AmberGold
import com.example.ui.theme.OnlineEmerald

private data class RoomPresenceRowItem(
    val userId: String,
    val account: UserAccount,
    val isOnline: Boolean,
    val inRoomNow: Boolean,
    val lastSeenMillis: Long,
    val isOwner: Boolean,
    val isModerator: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoomPresenceBottomSheet(
    room: ChatRoom,
    currentUserId: String,
    memberProfiles: Map<String, UserAccount>,
    presenceMap: Map<String, UserPresence>,
    roomPresenceMap: Map<String, UserPresence>,
    connectionStatus: PresenceConnectionStatus,
    onMemberProfileClick: (UserAccount) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val allMembers = remember(room, memberProfiles, presenceMap, roomPresenceMap) {
        val uids = (listOf(room.ownerId) + room.moderatorUids + room.memberUids + roomPresenceMap.keys)
            .filter { it.isNotBlank() }
            .distinct()

        uids.map { uid ->
            val profile = memberProfiles[uid]
            val globalPresence = presenceMap[uid]
            val roomPresence = roomPresenceMap[uid]
            val isOwner = uid == room.ownerId
            val isMod = uid in room.moderatorUids
            val inRoomNow = roomPresence != null ||
                (globalPresence?.online == true && globalPresence.activeRoomId == room.id)
            val isOnline = inRoomNow || globalPresence?.online == true
            val lastSeen = maxOf(roomPresence?.lastSeenMillis ?: 0L, globalPresence?.lastSeenMillis ?: 0L)

            val resolvedName = profile?.displayName?.takeIf { it.isNotBlank() }
                ?: if (isOwner) "@${room.ownerHandle}" else "عضو"
            val resolvedHandle = profile?.handle?.takeIf { it.isNotBlank() }
                ?: if (isOwner) room.ownerHandle else uid.take(8)
            val resolvedColor = profile?.avatarColor?.takeIf { it.isNotBlank() } ?: room.accentColor

            val account = profile ?: UserAccount(
                id = uid,
                userId = uid,
                handle = resolvedHandle,
                displayName = resolvedName,
                avatarColor = resolvedColor
            )
            RoomPresenceRowItem(
                userId = uid,
                account = account,
                isOnline = isOnline,
                inRoomNow = inRoomNow,
                lastSeenMillis = lastSeen,
                isOwner = isOwner,
                isModerator = isMod
            )
        }.sortedWith(
            compareByDescending<RoomPresenceRowItem> { it.inRoomNow }
                .thenByDescending { it.isOnline }
                .thenByDescending { it.userId == currentUserId }
                .thenByDescending { it.isOwner }
                .thenByDescending { it.isModerator }
                .thenByDescending { it.lastSeenMillis }
                .thenBy { it.account.displayName }
        )
    }

    val onlineMembers = remember(allMembers) { allMembers.filter { it.isOnline } }
    val offlineMembers = remember(allMembers) { allMembers.filterNot { it.isOnline } }
    val inRoomNowCount = remember(allMembers) { allMembers.count { it.inRoomNow } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .testTag("room_presence_sheet")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(OnlineEmerald.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sensors,
                            contentDescription = null,
                            tint = OnlineEmerald
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.room_presence_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.room_presence_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            val (statusLabel, statusColor, statusIcon) = when (connectionStatus) {
                PresenceConnectionStatus.CONNECTED -> Triple(
                    stringResource(R.string.presence_rtdb_live),
                    OnlineEmerald,
                    Icons.Default.Sensors
                )
                PresenceConnectionStatus.CONNECTING -> Triple(
                    stringResource(R.string.presence_rtdb_connecting),
                    AmberGold,
                    Icons.Default.Sync
                )
                PresenceConnectionStatus.DISCONNECTED,
                PresenceConnectionStatus.UNAVAILABLE -> Triple(
                    stringResource(R.string.presence_rtdb_unavailable),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    Icons.Default.CloudOff
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                StatusPill(
                    label = statusLabel,
                    containerColor = statusColor.copy(alpha = 0.14f),
                    contentColor = statusColor,
                    icon = statusIcon,
                    modifier = Modifier.testTag("rtdb_connection_badge")
                )
                StatusPill(
                    label = "${onlineMembers.size} متصل",
                    containerColor = OnlineEmerald.copy(alpha = 0.14f),
                    contentColor = OnlineEmerald
                )
                StatusPill(
                    label = "$inRoomNowCount داخل الغرفة",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(Modifier.height(14.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
            ) {
                item {
                    Text(
                        text = "${stringResource(R.string.presence_online_section)} (${onlineMembers.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = OnlineEmerald
                    )
                }

                if (onlineMembers.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Group,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.presence_no_online_members),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(onlineMembers, key = { "online_${it.userId}" }) { item ->
                        RoomPresenceMemberCard(
                            item = item,
                            isCurrentUser = item.userId == currentUserId,
                            onClick = { onMemberProfileClick(item.account) }
                        )
                    }
                }

                if (offlineMembers.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${stringResource(R.string.presence_offline_section)} (${offlineMembers.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(offlineMembers, key = { "offline_${it.userId}" }) { item ->
                        RoomPresenceMemberCard(
                            item = item,
                            isCurrentUser = item.userId == currentUserId,
                            onClick = { onMemberProfileClick(item.account) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomPresenceMemberCard(
    item: RoomPresenceRowItem,
    isCurrentUser: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (item.inRoomNow) {
            OnlineEmerald.copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.46f)
        },
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = if (item.inRoomNow) {
                OnlineEmerald.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .then(if (!isCurrentUser) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("room_presence_member_${item.userId}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            UserAvatarBadge(
                displayName = item.account.displayName,
                colorHex = item.account.avatarColor,
                size = 40.dp,
                isOnline = item.isOnline
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isCurrentUser) "${item.account.displayName} (أنت)" else item.account.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    when {
                        item.isOwner -> StatusPill(
                            label = stringResource(R.string.role_owner),
                            containerColor = AmberGold.copy(alpha = 0.22f),
                            contentColor = AmberGold
                        )
                        item.isModerator -> StatusPill(
                            label = stringResource(R.string.role_moderator),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = "@${item.account.handle}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            PresenceStatusChip(
                isOnline = item.isOnline,
                lastSeenMillis = item.lastSeenMillis,
                inCurrentRoom = item.inRoomNow,
                modifier = Modifier.testTag("room_presence_chip_${item.userId}")
            )
        }
    }
}
