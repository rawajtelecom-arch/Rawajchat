package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Security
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChatRequest
import com.example.data.model.ChatRequestStatus
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.model.UserPresence
import com.example.ui.components.PresenceStatusChip
import com.example.ui.components.StatusPill
import com.example.ui.components.UserAvatarBadge
import com.example.ui.theme.OnlineEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OtherUserProfileBottomSheet(
    targetUser: UserAccount,
    isOnline: Boolean,
    lastSeenMillis: Long = 0L,
    inCurrentRoom: Boolean = false,
    isBlocked: Boolean,
    isFriend: Boolean = false,
    email: String = "",
    roleLabel: String? = null,
    isBusy: Boolean = false,
    onDismiss: () -> Unit,
    onSendChatRequest: (note: String) -> Unit,
    onStartDirectChat: (() -> Unit)? = null,
    onAddFriend: (() -> Unit)? = null,
    onRemoveFriend: (() -> Unit)? = null,
    onBlockUser: () -> Unit,
    onUnblockUser: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var requestNote by remember(targetUser.userId) { mutableStateOf("") }
    var showBlockConfirmDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .testTag("other_user_profile_sheet")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatarBadge(
                    displayName = targetUser.displayName,
                    colorHex = targetUser.avatarColor,
                    size = 58.dp,
                    isOnline = isOnline
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = targetUser.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isBlocked) {
                            StatusPill(
                                label = stringResource(R.string.blocked_status_pill),
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("user_blocked_pill")
                            )
                        } else if (isFriend) {
                            StatusPill(
                                label = stringResource(R.string.friend_badge),
                                containerColor = OnlineEmerald.copy(alpha = 0.16f),
                                contentColor = OnlineEmerald,
                                modifier = Modifier.testTag("user_friend_pill")
                            )
                        } else if (!roleLabel.isNullOrBlank()) {
                            StatusPill(
                                label = roleLabel,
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
                            text = "@${targetUser.handle}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        PresenceStatusChip(
                            isOnline = isOnline,
                            lastSeenMillis = lastSeenMillis,
                            inCurrentRoom = inCurrentRoom
                        )
                    }
                    if (email.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Email,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = email,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (targetUser.bio.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = targetUser.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("other_user_profile_settings_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.user_profile_settings_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    if (isBlocked) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "هذا المستخدم محظور حالياً؛ رسائله مخفية عنك ولا يمكنه إرسال طلبات دردشة جديدة إليك.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onUnblockUser,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("unblock_user_button")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.unblock_user_action))
                        }
                    } else {
                        if (onStartDirectChat != null || onAddFriend != null || onRemoveFriend != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (onStartDirectChat != null) {
                                    Button(
                                        onClick = onStartDirectChat,
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("profile_start_direct_chat_button")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Chat,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.start_new_chat_action), maxLines = 1)
                                    }
                                }
                                val friendClick = if (isFriend) onRemoveFriend else onAddFriend
                                if (friendClick != null) {
                                    OutlinedButton(
                                        onClick = friendClick,
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("profile_toggle_friend_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isFriend) Icons.Default.PersonRemove else Icons.Default.PersonAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(
                                                if (isFriend) R.string.remove_friend_action else R.string.add_friend_action
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        OutlinedTextField(
                            value = requestNote,
                            onValueChange = { requestNote = it.take(200) },
                            label = { Text(stringResource(R.string.chat_request_note_hint)) },
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chat_request_note_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onSendChatRequest(requestNote) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("send_chat_request_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.send_chat_request))
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { showBlockConfirmDialog = true },
                            enabled = !isBusy,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("block_user_button")
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.block_user_action))
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }

    if (showBlockConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showBlockConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Block,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(stringResource(R.string.block_user_confirm_title)) },
            text = {
                Text(
                    text = "@${targetUser.handle}: ${stringResource(R.string.block_user_confirm_body)}",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBlockConfirmDialog = false
                        onBlockUser()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_block_user_button")
                ) {
                    Text(stringResource(R.string.confirm_block))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showBlockConfirmDialog = false },
                    modifier = Modifier.testTag("cancel_block_user_button")
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatRequestsAndLookupBottomSheet(
    currentAccount: UserAccount,
    incomingState: UiState<List<ChatRequest>>,
    outgoingState: UiState<List<ChatRequest>>,
    blockedUserIds: Set<String>,
    presenceMap: Map<String, UserPresence>,
    isBusy: Boolean,
    onLookupUser: (handle: String, onFound: (UserAccount) -> Unit) -> Unit,
    onSendRequestByHandle: (handle: String, note: String, onSuccess: () -> Unit) -> Unit,
    onAcceptRequest: (ChatRequest) -> Unit,
    onDeclineRequest: (ChatRequest) -> Unit,
    onCancelOutgoingRequest: (String) -> Unit,
    onOpenAcceptedRoom: (inviteCode: String, roomId: String) -> Unit,
    onOpenSenderProfile: (ChatRequest) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var handleInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .testTag("chat_requests_sheet")
        ) {
            Text(
                text = stringResource(R.string.chat_requests_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(14.dp))

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "إرسال طلب دردشة أو فتح ملف مستخدم",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = handleInput,
                        onValueChange = { raw ->
                            handleInput = raw.trim().lowercase().take(25)
                        },
                        placeholder = { Text("معرّف المستخدم (@handle)") },
                        leadingIcon = {
                            Icon(Icons.Default.AlternateEmail, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("request_handle_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it.take(200) },
                        placeholder = { Text(stringResource(R.string.chat_request_note_hint)) },
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("request_note_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    val validHandle = handleInput.removePrefix("@").length >= 3 &&
                        handleInput.removePrefix("@") != currentAccount.handle
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                onSendRequestByHandle(handleInput, noteInput) {
                                    handleInput = ""
                                    noteInput = ""
                                }
                            },
                            enabled = !isBusy && validHandle,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("send_request_by_handle_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("إرسال طلب", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                onLookupUser(handleInput) { found ->
                                    if (found.userId != currentAccount.userId) {
                                        handleInput = ""
                                    }
                                }
                            },
                            enabled = !isBusy && validHandle,
                            modifier = Modifier.testTag("open_user_profile_by_handle_button")
                        ) {
                            Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("الملف الشخصي", maxLines = 1)
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "الطلبات الواردة",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            when (incomingState) {
                is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(22.dp))
                is UiState.Error -> Text(incomingState.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    val visibleIncoming = incomingState.data.filter { req ->
                        req.senderId !in blockedUserIds && req.parsedStatus == ChatRequestStatus.PENDING
                    }
                    if (visibleIncoming.isEmpty()) {
                        Text(
                            text = "لا توجد طلبات دردشة واردة حالياً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        visibleIncoming.forEach { req ->
                            val isOnline = presenceMap[req.senderId]?.online == true
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                shape = MaterialTheme.shapes.medium,
                                onClick = { onOpenSenderProfile(req) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .testTag("incoming_request_${req.id}")
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        UserAvatarBadge(
                                            displayName = req.senderDisplayName,
                                            colorHex = req.senderAvatarColor,
                                            size = 38.dp,
                                            isOnline = isOnline
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = req.senderDisplayName,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "@${req.senderHandle}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        TextButton(onClick = { onOpenSenderProfile(req) }) {
                                            Text("الملف")
                                        }
                                    }
                                    if (req.message.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = req.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onAcceptRequest(req) },
                                            enabled = !isBusy,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.accept_request), maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { onDeclineRequest(req) },
                                            enabled = !isBusy,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.error
                                            )
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.decline_request))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            HorizontalDivider()
            Spacer(Modifier.height(14.dp))
            Text(
                text = "الطلبات الصادرة",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            when (outgoingState) {
                is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.size(22.dp))
                is UiState.Error -> Text(outgoingState.message, color = MaterialTheme.colorScheme.error)
                is UiState.Success -> {
                    val outgoing = outgoingState.data
                    if (outgoing.isEmpty()) {
                        Text(
                            text = "لم ترسل طلبات دردشة بعد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        outgoing.forEach { req ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${req.receiverDisplayName} (@${req.receiverHandle})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        val statusLabel = when (req.parsedStatus) {
                                            ChatRequestStatus.PENDING -> "قيد الانتظار"
                                            ChatRequestStatus.ACCEPTED -> "تم القبول"
                                            ChatRequestStatus.DECLINED -> "مرفوض"
                                        }
                                        val statusColor = when (req.parsedStatus) {
                                            ChatRequestStatus.PENDING -> MaterialTheme.colorScheme.primary
                                            ChatRequestStatus.ACCEPTED -> OnlineEmerald
                                            ChatRequestStatus.DECLINED -> MaterialTheme.colorScheme.error
                                        }
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = statusColor
                                        )
                                    }
                                    when (req.parsedStatus) {
                                        ChatRequestStatus.ACCEPTED -> {
                                            Button(
                                                onClick = { onOpenAcceptedRoom(req.inviteCode, req.roomId) }
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("فتح")
                                            }
                                        }
                                        ChatRequestStatus.PENDING -> {
                                            IconButton(onClick = { onCancelOutgoingRequest(req.id) }) {
                                                Icon(Icons.Default.Close, contentDescription = "إلغاء الطلب")
                                            }
                                        }
                                        ChatRequestStatus.DECLINED -> {
                                            IconButton(onClick = { onCancelOutgoingRequest(req.id) }) {
                                                Icon(Icons.Default.Close, contentDescription = "حذف")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
