package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GifBox
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.DeliveryStatus
import com.example.data.model.LinkPreview
import com.example.data.model.MediaType
import com.example.data.model.ReplyQuote
import com.example.ui.components.ChatCoilImage
import com.example.ui.theme.AmberGold
import com.example.ui.theme.DocumentWordBlue
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ReadBlueDark
import com.example.ui.theme.ReadBlueLight
import com.google.firebase.Timestamp

internal data class DocumentVisualSpec(
    val icon: ImageVector,
    val badge: String,
    val typeLabel: String,
    val accentColor: Color
)

internal fun resolveDocumentVisualSpec(
    fileName: String,
    mimeType: String,
    sizeLabel: String
): DocumentVisualSpec {
    val lowerName = fileName.lowercase()
    val lowerMime = mimeType.lowercase()
    val lowerSize = sizeLabel.lowercase()
    return when {
        lowerMime.contains("pdf") || lowerName.endsWith(".pdf") || lowerSize.startsWith("pdf") ->
            DocumentVisualSpec(
                icon = Icons.Default.PictureAsPdf,
                badge = "PDF",
                typeLabel = "مستند PDF",
                accentColor = ErrorCrimson
            )
        lowerMime.contains("wordprocessingml") || lowerName.endsWith(".docx") || lowerSize.startsWith("docx") ->
            DocumentVisualSpec(
                icon = Icons.Default.Description,
                badge = "DOCX",
                typeLabel = "مستند Word",
                accentColor = DocumentWordBlue
            )
        lowerMime.contains("msword") || lowerName.endsWith(".doc") || lowerSize.startsWith("doc") ->
            DocumentVisualSpec(
                icon = Icons.Default.Description,
                badge = "DOC",
                typeLabel = "مستند Word",
                accentColor = DocumentWordBlue
            )
        else ->
            DocumentVisualSpec(
                icon = Icons.Default.InsertDriveFile,
                badge = "DOC",
                typeLabel = "ملف مستند",
                accentColor = DocumentWordBlue
            )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun MessageReactionsRow(
    messageId: String,
    currentUserId: String,
    groupedReactions: List<Map.Entry<String, List<String>>>,
    onToggleReaction: (String) -> Unit,
    onReactionLongPress: (String) -> Unit = {},
    onAddReactionClick: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.testTag("message_reactions_$messageId")
    ) {
        groupedReactions.forEach { (emoji, uids) ->
            val isReactedByMe = currentUserId in uids
            Surface(
                color = if (isReactedByMe) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f)
                },
                border = BorderStroke(
                    width = if (isReactedByMe) 1.5.dp else 1.dp,
                    color = if (isReactedByMe) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                tonalElevation = if (isReactedByMe) 2.dp else 1.dp,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .clip(RoundedCornerShape(50))
                    .combinedClickable(
                        onClick = { onToggleReaction(emoji) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onReactionLongPress(emoji)
                        }
                    )
                    .semantics(mergeDescendants = true) {
                        contentDescription = "$emoji ${uids.size}"
                    }
                    .testTag("reaction_chip_${messageId}_$emoji")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(text = emoji, style = MaterialTheme.typography.bodyMedium)
                    AnimatedContent(
                        targetState = uids.size,
                        label = "reaction_count_$emoji"
                    ) { count ->
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isReactedByMe) FontWeight.Bold else FontWeight.Medium,
                            color = if (isReactedByMe) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
        if (onAddReactionClick != null) {
            val addCd = stringResource(R.string.add_reaction_cd)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAddReactionClick)
                    .semantics { contentDescription = addCd }
                    .testTag("add_reaction_chip_$messageId")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddReaction,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EmojiReactionPickerBar(
    messageId: String,
    selectedEmoji: String?,
    onSelectEmoji: (String) -> Unit,
    showLongPressActions: Boolean = false,
    isOwnMessage: Boolean = false,
    canReply: Boolean = true,
    canDelete: Boolean = isOwnMessage,
    canEdit: Boolean = false,
    isPinned: Boolean = false,
    canPin: Boolean = false,
    onReplyClick: () -> Unit = {},
    onPinClick: () -> Unit = {},
    onEditClick: () -> Unit = {},
    onDeleteClick: () -> Unit = {},
    onDetailsClick: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .padding(bottom = 6.dp)
            .testTag("reaction_picker_$messageId")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                ChatMessage.REACTION_EMOJIS.forEach { emoji ->
                    val isSelected = emoji == selectedEmoji
                    Surface(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectEmoji(emoji)
                            }
                            .semantics { contentDescription = emoji }
                            .testTag("reaction_btn_${messageId}_$emoji")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = emoji, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }

            if (showLongPressActions) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (canReply) {
                        LongPressActionChip(
                            icon = Icons.AutoMirrored.Filled.Reply,
                            label = stringResource(R.string.reply_action),
                            tint = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            testTag = "long_press_reply_$messageId",
                            onClick = onReplyClick
                        )
                    }
                    if (canDelete) {
                        LongPressActionChip(
                            icon = Icons.Default.Delete,
                            label = stringResource(R.string.delete_message),
                            tint = MaterialTheme.colorScheme.error,
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            testTag = "long_press_delete_$messageId",
                            onClick = onDeleteClick
                        )
                    }
                    if (canPin) {
                        LongPressActionChip(
                            icon = Icons.Default.PushPin,
                            label = stringResource(
                                if (isPinned) R.string.unpin_short_label else R.string.pin_short_label
                            ),
                            tint = MaterialTheme.colorScheme.secondary,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            testTag = "long_press_pin_$messageId",
                            onClick = onPinClick
                        )
                    }
                    if (isOwnMessage && canEdit) {
                        LongPressActionChip(
                            icon = Icons.Default.Edit,
                            label = "تعديل",
                            tint = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            testTag = "long_press_edit_$messageId",
                            onClick = onEditClick
                        )
                    }
                    LongPressActionChip(
                        icon = Icons.Default.Info,
                        label = "التفاصيل",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        testTag = "long_press_details_$messageId",
                        onClick = onDetailsClick
                    )
                }
            }
        }
    }
}

@Composable
internal fun EditedMessageBadge(messageId: String) {
    val editedLabel = stringResource(R.string.edited_badge)
    val editedCd = stringResource(R.string.edited_message_cd)
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
        shape = RoundedCornerShape(50),
        modifier = Modifier
            .semantics(mergeDescendants = true) {
                contentDescription = editedCd
            }
            .testTag("edited_badge_$messageId")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                modifier = Modifier.size(11.dp),
                tint = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Text(
                text = editedLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}

@Composable
private fun LongPressActionChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    containerColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint
            )
        }
    }
}

@Composable
internal fun MessageStatusIndicator(
    status: DeliveryStatus,
    messageId: String,
    seenCount: Int = 0,
    onClick: (() -> Unit)? = null
) {
    val baseLabel = when (status) {
        DeliveryStatus.SENT -> stringResource(R.string.status_sent)
        DeliveryStatus.DELIVERED -> stringResource(R.string.status_delivered)
        DeliveryStatus.READ -> stringResource(R.string.status_read)
    }
    val label = if (status == DeliveryStatus.READ && seenCount > 1) {
        "$baseLabel ($seenCount)"
    } else {
        baseLabel
    }
    val icon = when (status) {
        DeliveryStatus.SENT -> Icons.Default.Check
        DeliveryStatus.DELIVERED, DeliveryStatus.READ -> Icons.Default.DoneAll
    }
    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val readBlue = if (isDarkSurface) ReadBlueDark else ReadBlueLight
    val tint = when (status) {
        DeliveryStatus.SENT -> MaterialTheme.colorScheme.onSurfaceVariant
        DeliveryStatus.DELIVERED -> MaterialTheme.colorScheme.onSurfaceVariant
        DeliveryStatus.READ -> readBlue
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 3.dp, vertical = 1.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = label
            }
            .testTag("message_status_$messageId")
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = tint
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (status == DeliveryStatus.READ) FontWeight.SemiBold else FontWeight.Normal,
            color = tint
        )
    }
}

@Composable
internal fun MessageTimestampBadge(
    timeLabel: String,
    messageId: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .semantics(mergeDescendants = true) {
                contentDescription = "وقت الإرسال $timeLabel"
            }
            .testTag("message_timestamp_$messageId")
    ) {
        Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = timeLabel,
            style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MessageLinkPreviewCard(
    preview: LinkPreview,
    messageId: String,
    onOpenUrl: (String) -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = { onOpenUrl(preview.url) },
                onLongClick = onLongClick
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "${preview.title} - ${preview.domain}"
            }
            .testTag("link_preview_card_$messageId")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (preview.imageUrl.isNotBlank()) {
                ChatCoilImage(
                    model = preview.imageUrl,
                    contentDescription = "صورة معاينة ${preview.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = preview.domain.ifBlank { preview.url },
                        style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.open_link),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = preview.title.ifBlank { preview.domain },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (preview.description.isNotBlank()) {
                    Text(
                        text = preview.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QuotedReplyBlock(
    replyTo: ReplyQuote,
    messageId: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val quotedSnippet = when {
        replyTo.text.isNotBlank() -> replyTo.text
        replyTo.parsedMediaType == MediaType.IMAGE -> stringResource(R.string.quoted_photo_label)
        replyTo.parsedMediaType == MediaType.VIDEO -> stringResource(R.string.quoted_video_label)
        replyTo.parsedMediaType == MediaType.AUDIO -> stringResource(R.string.quoted_audio_label)
        replyTo.parsedMediaType == MediaType.DOCUMENT -> stringResource(R.string.quoted_document_label)
        replyTo.parsedMediaType == MediaType.GIF -> stringResource(R.string.quoted_gif_label)
        else -> ""
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "${replyTo.senderDisplayName}: $quotedSnippet"
            }
            .testTag("quoted_reply_$messageId")
    ) {
        Row(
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
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = replyTo.senderDisplayName.ifBlank { "@${replyTo.senderHandle}" },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (replyTo.parsedMediaType == MediaType.IMAGE) {
                        Icon(
                            imageVector = Icons.Default.Photo,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    } else if (replyTo.parsedMediaType == MediaType.VIDEO) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    } else if (replyTo.parsedMediaType == MediaType.AUDIO) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    } else if (replyTo.parsedMediaType == MediaType.DOCUMENT) {
                        val docSpec = resolveDocumentVisualSpec(replyTo.text, "", "")
                        Icon(
                            imageVector = docSpec.icon,
                            contentDescription = null,
                            tint = docSpec.accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                    } else if (replyTo.parsedMediaType == MediaType.GIF) {
                        Icon(
                            imageVector = Icons.Default.GifBox,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = quotedSnippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun AutoDeleteMessageBadge(
    autoDeleteAfterReadSeconds: Long,
    autoDeleteAt: Timestamp?,
    currentTimeMillis: Long,
    messageId: String
) {
    if (autoDeleteAfterReadSeconds <= 0L && autoDeleteAt == null) return

    val isCountingDown = autoDeleteAt != null
    val remainingMs = autoDeleteAt?.let { (it.toDate().time - currentTimeMillis).coerceAtLeast(0L) } ?: 0L
    val isUrgent = isCountingDown && remainingMs <= 60_000L

    val label = if (isCountingDown) {
        stringResource(R.string.auto_delete_countdown_badge, ChatRoom.formatRemainingCountdown(remainingMs))
    } else {
        stringResource(
            R.string.auto_delete_waiting_read_badge,
            ChatRoom.formatShortDurationBadge(autoDeleteAfterReadSeconds)
        )
    }

    val tint = when {
        isUrgent -> ErrorCrimson
        isCountingDown -> AmberGold
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .semantics(mergeDescendants = true) {
                contentDescription = label
            }
            .testTag("message_auto_delete_badge_$messageId")
    ) {
        Icon(
            imageVector = if (isCountingDown) Icons.Default.AutoDelete else Icons.Default.Timer,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = tint
        )
        Text(
            text = label,
            style = if (isCountingDown) {
                MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr)
            } else {
                MaterialTheme.typography.labelSmall
            },
            fontWeight = if (isCountingDown) FontWeight.SemiBold else FontWeight.Normal,
            color = tint
        )
    }
}
