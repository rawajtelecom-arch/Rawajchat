package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.MediaType
import com.example.data.model.UserAccount
import com.example.ui.components.StatusPill
import com.example.ui.components.UserAvatarBadge
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
internal fun PinnedMessageBadge(messageId: String) {
    val label = stringResource(R.string.pinned_badge)
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
        shape = RoundedCornerShape(50),
        modifier = Modifier
            .semantics(mergeDescendants = true) {
                contentDescription = label
            }
            .testTag("pinned_badge_$messageId")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = Icons.Default.PushPin,
                contentDescription = null,
                modifier = Modifier.size(11.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
internal fun PinnedMessagesTopBanner(
    pinnedMessages: List<ChatMessage>,
    senderProfiles: Map<String, UserAccount>,
    canUnpin: Boolean,
    isBusy: Boolean,
    onJumpToMessage: (ChatMessage) -> Unit,
    onUnpinMessage: (ChatMessage) -> Unit,
    onOpenAllPinned: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestPinned = pinnedMessages.firstOrNull() ?: return
    val senderName = senderProfiles[latestPinned.senderId]?.displayName?.takeIf { it.isNotBlank() }
        ?: latestPinned.senderDisplayName.ifBlank { "@${latestPinned.senderHandle}" }

    val snippet = buildPinnedPreviewSnippet(
        message = latestPinned,
        quotedPhotoLabel = stringResource(R.string.quoted_photo_label),
        quotedVideoLabel = stringResource(R.string.quoted_video_label),
        quotedAudioLabel = stringResource(R.string.quoted_audio_label),
        quotedDocLabel = stringResource(R.string.quoted_document_label),
        quotedGifLabel = stringResource(R.string.quoted_gif_label)
    )

    Surface(
        onClick = { onJumpToMessage(latestPinned) },
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 4.dp,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("pinned_messages_top_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = stringResource(R.string.pinned_message_header),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (pinnedMessages.size > 1) {
                            "${stringResource(R.string.pinned_message_header)} (${pinnedMessages.size})"
                        } else {
                            stringResource(R.string.pinned_message_header)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                    Text(
                        text = "• $senderName",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onOpenAllPinned,
                modifier = Modifier.testTag("view_all_pinned_button")
            ) {
                Text(
                    text = if (pinnedMessages.size > 1) {
                        "${stringResource(R.string.pinned_view_all)} (${pinnedMessages.size})"
                    } else {
                        stringResource(R.string.pinned_view_all)
                    },
                    style = MaterialTheme.typography.labelMedium
                )
            }
            if (canUnpin) {
                IconButton(
                    onClick = { onUnpinMessage(latestPinned) },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("unpin_top_banner_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.unpin_message_action),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PinnedMessagesBottomSheet(
    pinnedMessages: List<ChatMessage>,
    senderProfiles: Map<String, UserAccount>,
    canUnpin: Boolean,
    isBusy: Boolean,
    onJumpToMessage: (ChatMessage) -> Unit,
    onUnpinMessage: (ChatMessage) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeFormatter = remember { SimpleDateFormat("d MMM • HH:mm", Locale("ar")) }
    val quotedPhotoLabel = stringResource(R.string.quoted_photo_label)
    val quotedVideoLabel = stringResource(R.string.quoted_video_label)
    val quotedAudioLabel = stringResource(R.string.quoted_audio_label)
    val quotedDocLabel = stringResource(R.string.quoted_document_label)
    val quotedGifLabel = stringResource(R.string.quoted_gif_label)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .testTag("pinned_messages_sheet")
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
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.pinned_messages_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.pinned_messages_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    label = "${pinnedMessages.size}",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(Modifier.height(14.dp))

            if (pinnedMessages.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.pinned_messages_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                ) {
                    items(pinnedMessages, key = { it.id }) { msg ->
                        val senderProfile = senderProfiles[msg.senderId]
                        val displayName = senderProfile?.displayName?.takeIf { it.isNotBlank() }
                            ?: msg.senderDisplayName.ifBlank { "@${msg.senderHandle}" }
                        val handle = senderProfile?.handle?.takeIf { it.isNotBlank() } ?: msg.senderHandle
                        val avatarColor = senderProfile?.avatarColor?.takeIf { it.isNotBlank() } ?: msg.senderAvatarColor
                        val pinnerName = msg.pinnedByDisplayName.ifBlank {
                            if (msg.pinnedByHandle.isNotBlank()) "@${msg.pinnedByHandle}" else displayName
                        }
                        val pinnedTimeText = (msg.pinnedAt ?: msg.createdAt)?.toDate()?.let {
                            timeFormatter.format(it)
                        } ?: ""
                        val snippet = buildPinnedPreviewSnippet(
                            message = msg,
                            quotedPhotoLabel = quotedPhotoLabel,
                            quotedVideoLabel = quotedVideoLabel,
                            quotedAudioLabel = quotedAudioLabel,
                            quotedDocLabel = quotedDocLabel,
                            quotedGifLabel = quotedGifLabel
                        )

                        Surface(
                            onClick = { onJumpToMessage(msg) },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pinned_sheet_item_${msg.id}")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    UserAvatarBadge(
                                        displayName = displayName,
                                        colorHex = avatarColor,
                                        size = 36.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "@$handle",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    PinnedMessageBadge(messageId = "sheet_${msg.id}")
                                }

                                Text(
                                    text = snippet,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = buildString {
                                            append("${stringResource(R.string.pinned_by_prefix)} $pinnerName")
                                            if (pinnedTimeText.isNotBlank()) {
                                                append(" • $pinnedTimeText")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    TextButton(
                                        onClick = { onJumpToMessage(msg) },
                                        modifier = Modifier.testTag("jump_pinned_${msg.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.pinned_jump_to_message))
                                    }
                                    Spacer(Modifier.weight(1f))
                                    if (canUnpin) {
                                        OutlinedButton(
                                            onClick = { onUnpinMessage(msg) },
                                            enabled = !isBusy,
                                            modifier = Modifier.testTag("unpin_sheet_button_${msg.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.unpin_short_label))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildPinnedPreviewSnippet(
    message: ChatMessage,
    quotedPhotoLabel: String,
    quotedVideoLabel: String,
    quotedAudioLabel: String,
    quotedDocLabel: String,
    quotedGifLabel: String
): String {
    val trimmed = message.text.trim()
    if (trimmed.isNotEmpty()) return trimmed
    return when (message.parsedMediaType) {
        MediaType.IMAGE -> "📷 $quotedPhotoLabel"
        MediaType.GIF -> "🎞️ $quotedGifLabel"
        MediaType.VIDEO -> "🎬 $quotedVideoLabel"
        MediaType.AUDIO -> "🎤 $quotedAudioLabel"
        MediaType.DOCUMENT -> "📄 ${message.fileName.ifBlank { quotedDocLabel }}"
        MediaType.NONE -> "رسالة"
    }
}
