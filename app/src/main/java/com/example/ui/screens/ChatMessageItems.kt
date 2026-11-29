package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GifBox
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.LinkPreview
import com.example.data.model.MediaType
import com.example.data.model.ProcessedMedia
import com.example.data.model.UserAccount
import com.example.media.AudioPlaybackState
import com.example.media.LinkPreviewFetcher
import com.example.media.MediaProcessor
import com.example.media.SpeechRecognitionLanguage
import com.example.media.SpeechRecognitionState
import com.example.media.VoiceRecordingState
import com.example.ui.components.Base64Image
import com.example.ui.components.ChatCoilImage
import com.example.ui.components.UserAvatarBadge
import com.example.ui.theme.AmberGold
import com.example.ui.theme.OnlineEmerald
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
internal fun SpeechListeningBanner(
    speechState: SpeechRecognitionState,
    onToggleLanguage: (SpeechRecognitionLanguage) -> Unit,
    onStopAndSend: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .testTag("speech_listening_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        if (speechState.isFinalizing) R.string.speech_finalizing_status
                        else R.string.speech_listening_status
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val factors = listOf(0.45f, 0.85f, 1.0f, 0.7f, 0.5f)
                        factors.forEach { factor ->
                            val barHeight = (6f + 14f * speechState.rmsDb.coerceAtLeast(0.15f) * factor).dp
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.secondary)
                            )
                        }
                    }
                    if (speechState.partialText.isNotBlank()) {
                        Text(
                            text = speechState.partialText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("speech_partial_transcript")
                        )
                    }
                }
            }
            val nextLang = if (speechState.language == SpeechRecognitionLanguage.ARABIC) {
                SpeechRecognitionLanguage.ENGLISH
            } else {
                SpeechRecognitionLanguage.ARABIC
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onToggleLanguage(nextLang) }
                    .testTag("speech_language_toggle")
            ) {
                Text(
                    text = speechState.language.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            IconButton(
                onClick = onCancel,
                modifier = Modifier.testTag("speech_cancel_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.speech_cancel),
                    tint = MaterialTheme.colorScheme.error
                )
            }
            IconButton(
                onClick = onStopAndSend,
                enabled = !speechState.isFinalizing,
                modifier = Modifier.testTag("speech_stop_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.speech_stop_send),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
internal fun VoiceRecordingBanner(
    recordingState: VoiceRecordingState,
    onCancel: () -> Unit,
    onStopAttach: () -> Unit,
    onSendNow: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .testTag("voice_recording_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.recording_voice_status),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = MediaProcessor.formatDuration(recordingState.elapsedMs),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("voice_recording_timer")
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val factors = listOf(0.45f, 0.85f, 1.0f, 0.7f, 0.5f)
                        factors.forEach { factor ->
                            val barHeight = (6f + 14f * recordingState.amplitudeRatio * factor).dp
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
            }
            IconButton(
                onClick = onCancel,
                modifier = Modifier.testTag("cancel_voice_recording_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.cancel_voice_recording),
                    tint = MaterialTheme.colorScheme.error
                )
            }
            IconButton(
                onClick = onStopAttach,
                modifier = Modifier.testTag("stop_voice_recording_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = stringResource(R.string.stop_voice_recording),
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
            IconButton(
                onClick = onSendNow,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .testTag("send_voice_immediately_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.send_message),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun PendingMediaBanner(
    isCompressing: Boolean,
    media: ProcessedMedia?,
    uploadProgress: Float? = null,
    isPreviewAudioPlaying: Boolean = false,
    onPreviewAudioToggle: (() -> Unit)? = null,
    onRemove: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .testTag("pending_media_banner")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCompressing) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("جاري تجهيز المرفق ومعاينته...", style = MaterialTheme.typography.bodySmall)
                } else if (media != null) {
                    if (media.mediaType == MediaType.DOCUMENT) {
                        val docSpec = resolveDocumentVisualSpec(
                            fileName = media.fileName,
                            mimeType = media.mimeType,
                            sizeLabel = media.sizeLabel
                        )
                        Surface(
                            color = docSpec.accentColor.copy(alpha = 0.14f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = docSpec.icon,
                                    contentDescription = docSpec.typeLabel,
                                    tint = docSpec.accentColor,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    } else if (media.mediaType == MediaType.AUDIO) {
                        IconButton(
                            onClick = { onPreviewAudioToggle?.invoke() },
                            enabled = onPreviewAudioToggle != null && uploadProgress == null,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .testTag("pending_audio_preview_button")
                        ) {
                            Icon(
                                imageVector = if (isPreviewAudioPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = stringResource(
                                    if (isPreviewAudioPlaying) R.string.pause_voice_note else R.string.play_voice_note
                                ),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else if (media.mediaType == MediaType.GIF && media.remoteMediaUrl.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(MaterialTheme.shapes.small)
                        ) {
                            ChatCoilImage(
                                model = media.remoteMediaUrl,
                                contentDescription = media.fileName.ifBlank { stringResource(R.string.gif_ready) },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else if (media.mediaType == MediaType.IMAGE && !media.localMediaUri.isNullOrBlank()) {
                        ChatCoilImage(
                            model = media.localMediaUri,
                            contentDescription = "معاينة الصورة المختارة",
                            modifier = Modifier
                                .size(54.dp)
                                .clip(MaterialTheme.shapes.small)
                        )
                    } else if (media.payloadBase64.isNotBlank()) {
                        Base64Image(
                            payload = media.payloadBase64,
                            contentDescription = "معاينة الوسائط",
                            modifier = Modifier
                                .size(54.dp)
                                .clip(MaterialTheme.shapes.small)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                uploadProgress != null && media.mediaType == MediaType.AUDIO ->
                                    stringResource(R.string.uploading_voice_note)
                                uploadProgress != null && media.mediaType == MediaType.DOCUMENT ->
                                    stringResource(R.string.uploading_document)
                                uploadProgress != null -> stringResource(R.string.uploading_image)
                                media.mediaType == MediaType.AUDIO -> stringResource(R.string.voice_note_ready)
                                media.mediaType == MediaType.DOCUMENT ->
                                    media.fileName.ifBlank { stringResource(R.string.document_ready) }
                                media.mediaType == MediaType.GIF ->
                                    media.fileName.ifBlank { stringResource(R.string.gif_ready) }
                                media.mediaType == MediaType.VIDEO -> "مقطع فيديو جاهز"
                                else -> "صورة جاهزة للإرسال"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = media.sizeLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (uploadProgress == null) {
                        IconButton(onClick = onRemove) {
                            Icon(Icons.Default.Close, contentDescription = "إزالة المرفق")
                        }
                    }
                }
            }
            if (uploadProgress != null) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { uploadProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .testTag("image_upload_progress")
                )
            }
        }
    }
}

@Composable
internal fun ComposerLinkPreviewBanner(
    isLoading: Boolean,
    preview: LinkPreview?,
    onDismiss: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .testTag("composer_link_preview_banner")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLoading && preview == null) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.loading_link_preview),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
            } else if (preview != null) {
                if (preview.imageUrl.isNotBlank()) {
                    ChatCoilImage(
                        model = preview.imageUrl,
                        contentDescription = preview.title,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(MaterialTheme.shapes.small)
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = preview.title.ifBlank { preview.domain },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = preview.domain,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_link_preview_button")
            ) {
                Icon(Icons.Default.Close, contentDescription = "إزالة معاينة الرابط")
            }
        }
    }
}

@Composable
internal fun ComposerReplyBanner(
    message: ChatMessage,
    senderDisplayName: String,
    onQuoteClick: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val snippet = when {
        message.text.isNotBlank() -> message.text.trim()
        message.parsedMediaType == MediaType.IMAGE -> stringResource(R.string.quoted_photo_label)
        message.parsedMediaType == MediaType.VIDEO -> stringResource(R.string.quoted_video_label)
        message.parsedMediaType == MediaType.AUDIO -> stringResource(R.string.quoted_audio_label)
        message.parsedMediaType == MediaType.DOCUMENT ->
            message.fileName.ifBlank { stringResource(R.string.quoted_document_label) }
        message.parsedMediaType == MediaType.GIF -> stringResource(R.string.quoted_gif_label)
        else -> "رسالة"
    }
    val visualModel = when (message.parsedMediaType) {
        MediaType.IMAGE, MediaType.GIF ->
            message.mediaUrl.takeIf { it.isNotBlank() }
                ?: message.localMediaUri?.takeIf { it.isNotBlank() }
        else -> null
    }
    val hasVisualPreview = !visualModel.isNullOrBlank() ||
        ((message.parsedMediaType == MediaType.IMAGE || message.parsedMediaType == MediaType.VIDEO) &&
            message.mediaPayload.isNotBlank())

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        tonalElevation = 2.dp,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onQuoteClick)
            .testTag("composer_reply_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(Modifier.width(10.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Reply,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
            ) {
                Text(
                    text = "${stringResource(R.string.replying_to_label)} $senderDisplayName",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("composer_reply_sender")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    when (message.parsedMediaType) {
                        MediaType.IMAGE -> Icon(
                            imageVector = Icons.Default.Photo,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        MediaType.VIDEO -> Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        MediaType.AUDIO -> Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        MediaType.GIF -> Icon(
                            imageVector = Icons.Default.GifBox,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        MediaType.DOCUMENT -> {
                            val docSpec = resolveDocumentVisualSpec(
                                fileName = message.fileName,
                                mimeType = message.fileMimeType,
                                sizeLabel = message.mediaSizeLabel
                            )
                            Icon(
                                imageVector = docSpec.icon,
                                contentDescription = null,
                                tint = docSpec.accentColor,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        MediaType.NONE -> Unit
                    }
                    Text(
                        text = snippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("composer_reply_snippet")
                    )
                }
            }
            if (hasVisualPreview) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .testTag("composer_reply_thumbnail")
                ) {
                    if (!visualModel.isNullOrBlank()) {
                        ChatCoilImage(
                            model = visualModel,
                            contentDescription = snippet,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Base64Image(
                            payload = message.mediaPayload,
                            contentDescription = snippet,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("cancel_reply_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cancel_reply)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MessageBubbleItem(
    message: ChatMessage,
    currentUserId: String,
    senderProfile: UserAccount? = null,
    isOwnMessage: Boolean,
    isSenderOnline: Boolean = false,
    senderRoleLabel: String? = null,
    canReply: Boolean = true,
    canModerateDelete: Boolean = false,
    canPinMessages: Boolean = true,
    currentTimeMillis: Long = System.currentTimeMillis(),
    isHighlighted: Boolean = false,
    isReactionPickerOpen: Boolean = false,
    isLongPressActionsOpen: Boolean = false,
    onToggleReactionPicker: () -> Unit = {},
    onToggleLongPressActions: () -> Unit = {},
    onDismissActionBar: () -> Unit = {},
    onImageClick: () -> Unit,
    onVideoClick: () -> Unit,
    onDocumentClick: () -> Unit = {},
    audioPlaybackState: AudioPlaybackState = AudioPlaybackState(),
    onAudioTogglePlay: () -> Unit = {},
    onAudioSeekTo: (Long) -> Unit = {},
    onToggleReaction: (String) -> Unit,
    onReactionDetailsClick: (String) -> Unit = {},
    onReplyClick: () -> Unit = {},
    onPinClick: () -> Unit = {},
    onQuotedMessageClick: (String) -> Unit = {},
    onSenderProfileClick: () -> Unit = {},
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onDetailsClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val uriHandler = LocalUriHandler.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val dragOffsetPx = remember(message.id) { Animatable(0f) }
    val maxSwipePx = remember(density) { with(density) { 88.dp.toPx() } }
    val triggerThresholdPx = remember(density) { with(density) { 52.dp.toPx() } }

    var menuExpanded by remember { mutableStateOf(false) }
    val openLongPressMenu: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        menuExpanded = false
        onToggleLongPressActions()
    }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val timeLabel = message.createdAt?.toDate()?.let { timeFormat.format(it) } ?: "الآن"

    val effectiveLinkPreview by produceState(
        initialValue = message.linkPreview,
        key1 = message.id,
        key2 = message.linkPreview,
        key3 = message.text
    ) {
        if (message.linkPreview != null) {
            value = message.linkPreview
        } else {
            val url = LinkPreviewFetcher.extractFirstUrl(message.text)
            value = if (url != null) LinkPreviewFetcher.fetchPreview(url) else null
        }
    }

    val resolvedDisplayName = senderProfile?.displayName?.takeIf { it.isNotBlank() } ?: message.senderDisplayName
    val resolvedHandle = senderProfile?.handle?.takeIf { it.isNotBlank() } ?: message.senderHandle
    val resolvedAvatarColor = senderProfile?.avatarColor?.takeIf { it.isNotBlank() } ?: message.senderAvatarColor
    val userReaction = message.reactions[currentUserId]

    val groupedReactions = remember(message.reactions) {
        message.reactions.entries
            .groupBy({ it.value }, { it.key })
            .entries
            .sortedByDescending { it.value.size }
    }

    val bubbleColor = if (isOwnMessage) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val bubbleContentColor = if (isOwnMessage) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    val swipeProgress = (dragOffsetPx.value / triggerThresholdPx).coerceIn(0f, 1f)
    val swipeReady = dragOffsetPx.value >= triggerThresholdPx

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(message.id) {
                var hasTriggeredHaptic = false
                detectHorizontalDragGestures(
                    onDragStart = {
                        hasTriggeredHaptic = false
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        val next = (dragOffsetPx.value + dragAmount).coerceIn(0f, maxSwipePx)
                        if (dragOffsetPx.value > 0f || dragAmount > 0f) {
                            change.consume()
                        }
                        coroutineScope.launch {
                            dragOffsetPx.snapTo(next)
                        }
                        if (!hasTriggeredHaptic && next >= triggerThresholdPx) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            hasTriggeredHaptic = true
                        } else if (next < triggerThresholdPx) {
                            hasTriggeredHaptic = false
                        }
                    },
                    onDragEnd = {
                        if (dragOffsetPx.value >= triggerThresholdPx) {
                            onReplyClick()
                        }
                        coroutineScope.launch {
                            dragOffsetPx.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                    },
                    onDragCancel = {
                        coroutineScope.launch {
                            dragOffsetPx.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                    }
                )
            }
            .testTag("swipeable_message_${message.id}")
    ) {
        if (dragOffsetPx.value > 2f) {
            Surface(
                color = if (swipeReady) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                shape = CircleShape,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .align(AbsoluteAlignment.CenterLeft)
                    .padding(start = 10.dp)
                    .size(36.dp)
                    .alpha(swipeProgress)
                    .scale(0.75f + (0.25f * swipeProgress))
                    .testTag("swipe_reply_indicator_${message.id}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = stringResource(R.string.reply_action),
                        tint = if (swipeReady) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .absoluteOffset { IntOffset(dragOffsetPx.value.roundToInt(), 0) },
            horizontalArrangement = if (isOwnMessage) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom
        ) {
            if (!isOwnMessage) {
                UserAvatarBadge(
                    displayName = resolvedDisplayName,
                    colorHex = resolvedAvatarColor,
                    size = 34.dp,
                    isOnline = isSenderOnline,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onSenderProfileClick() }
                        .testTag("sender_avatar_${message.id}")
                )
                Spacer(Modifier.width(8.dp))
            }

            Column(
                horizontalAlignment = if (isOwnMessage) Alignment.End else Alignment.Start,
                modifier = Modifier.widthIn(max = 300.dp)
            ) {
                AnimatedVisibility(visible = isReactionPickerOpen || isLongPressActionsOpen) {
                    EmojiReactionPickerBar(
                        messageId = message.id,
                        selectedEmoji = userReaction,
                        onSelectEmoji = { emoji ->
                            onDismissActionBar()
                            onToggleReaction(emoji)
                        },
                        showLongPressActions = isLongPressActionsOpen,
                        isOwnMessage = isOwnMessage,
                        canReply = canReply,
                        canDelete = isOwnMessage || canModerateDelete,
                        canEdit = isOwnMessage,
                        isPinned = message.pinned,
                        canPin = canPinMessages,
                        onReplyClick = {
                            onDismissActionBar()
                            onReplyClick()
                        },
                        onPinClick = {
                            onDismissActionBar()
                            onPinClick()
                        },
                        onEditClick = {
                            onDismissActionBar()
                            onEditClick()
                        },
                        onDeleteClick = {
                            onDismissActionBar()
                            onDeleteClick()
                        },
                        onDetailsClick = {
                            onDismissActionBar()
                            onDetailsClick()
                        }
                    )
                }

            Surface(
                color = bubbleColor,
                contentColor = bubbleContentColor,
                border = when {
                    isHighlighted -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                    message.pinned -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                    else -> null
                },
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = if (isOwnMessage) 18.dp else 4.dp,
                    bottomEnd = if (isOwnMessage) 4.dp else 18.dp
                ),
                tonalElevation = if (isOwnMessage) 0.dp else 2.dp,
                modifier = Modifier
                    .combinedClickable(
                        onClick = {
                            if (isReactionPickerOpen || isLongPressActionsOpen) {
                                onDismissActionBar()
                            }
                        },
                        onLongClick = openLongPressMenu
                    )
                    .testTag("message_bubble_${message.id}")
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = if (isOwnMessage) "أنت (@$resolvedHandle)" else "$resolvedDisplayName • @$resolvedHandle",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isOwnMessage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .combinedClickable(
                                        onClick = {
                                            if (!isOwnMessage) onSenderProfileClick()
                                        },
                                        onLongClick = openLongPressMenu
                                    )
                            )
                            if (!senderRoleLabel.isNullOrBlank()) {
                                val isOwnerBadge = senderRoleLabel == stringResource(R.string.role_owner)
                                Surface(
                                    color = if (isOwnerBadge) {
                                        AmberGold.copy(alpha = 0.22f)
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.testTag("sender_role_${message.id}")
                                ) {
                                    Text(
                                        text = senderRoleLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOwnerBadge) AmberGold else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.testTag("sender_presence_${message.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSenderOnline) OnlineEmerald
                                            else MaterialTheme.colorScheme.outline
                                        )
                                )
                                Text(
                                    text = stringResource(if (isSenderOnline) R.string.status_online else R.string.status_offline),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSenderOnline) OnlineEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onToggleReactionPicker,
                                modifier = Modifier
                                    .size(26.dp)
                                    .testTag("open_reaction_picker_${message.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddReaction,
                                    contentDescription = "تفاعل برمز تعبيري",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(2.dp))
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = "خيارات الرسالة",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    if (canReply) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.reply_action)) },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null) },
                                            onClick = {
                                                menuExpanded = false
                                                onDismissActionBar()
                                                onReplyClick()
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("تفاعل برمز تعبيري") },
                                        leadingIcon = { Icon(Icons.Default.AddReaction, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onToggleReactionPicker()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("تفاصيل التسليم والقراءة") },
                                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onDetailsClick()
                                        }
                                    )
                                    if (canPinMessages) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    stringResource(
                                                        if (message.pinned) R.string.unpin_message_action
                                                        else R.string.pin_message_action
                                                    )
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.PushPin,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            },
                                            modifier = Modifier.testTag("menu_pin_${message.id}"),
                                            onClick = {
                                                menuExpanded = false
                                                onPinClick()
                                            }
                                        )
                                    }
                                    if (!isOwnMessage) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.view_user_profile)) },
                                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                            modifier = Modifier.testTag("menu_user_profile_${message.id}"),
                                            onClick = {
                                                menuExpanded = false
                                                onSenderProfileClick()
                                            }
                                        )
                                    }
                            if (isOwnMessage) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.edit_message_action)) },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    modifier = Modifier.testTag("menu_edit_${message.id}"),
                                    onClick = {
                                        menuExpanded = false
                                        onEditClick()
                                    }
                                )
                            }
                            if (isOwnMessage || canModerateDelete) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.delete_message), color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    modifier = Modifier.testTag("menu_delete_${message.id}"),
                                    onClick = {
                                        menuExpanded = false
                                        onDeleteClick()
                                    }
                                )
                            }
                        }
                    }
                }
            }

                message.replyTo?.let { quoted ->
                    Spacer(Modifier.height(6.dp))
                    QuotedReplyBlock(
                        replyTo = quoted,
                        messageId = message.id,
                        onClick = { onQuotedMessageClick(quoted.messageId) },
                        onLongClick = openLongPressMenu
                    )
                }

                when (message.parsedMediaType) {
                    MediaType.IMAGE -> {
                        val imageModel = message.mediaUrl.takeIf { it.isNotBlank() }
                            ?: message.localMediaUri?.takeIf { it.isNotBlank() }
                        if (!imageModel.isNullOrBlank() || message.mediaPayload.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .combinedClickable(
                                        onClick = onImageClick,
                                        onLongClick = openLongPressMenu
                                    )
                                    .testTag("chat_image_${message.id}")
                            ) {
                                if (!imageModel.isNullOrBlank()) {
                                    ChatCoilImage(
                                        model = imageModel,
                                        contentDescription = "صورة مرفقة",
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Base64Image(
                                        payload = message.mediaPayload,
                                        contentDescription = "صورة مرفقة",
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Surface(
                                    color = Color.Black.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                ) {
                                    Text(
                                        text = message.mediaSizeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    MediaType.GIF -> {
                        val gifModel = message.mediaUrl.takeIf { it.isNotBlank() }
                        if (!gifModel.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 160.dp, max = 230.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .combinedClickable(
                                        onClick = onImageClick,
                                        onLongClick = openLongPressMenu
                                    )
                                    .testTag("chat_gif_${message.id}")
                            ) {
                                ChatCoilImage(
                                    model = gifModel,
                                    contentDescription = message.fileName.ifBlank { stringResource(R.string.quoted_gif_label) },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(195.dp)
                                )
                                Surface(
                                    color = Color.Black.copy(alpha = 0.64f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.gif_badge_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                if (message.mediaSizeLabel.isNotBlank()) {
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.55f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp)
                                    ) {
                                        Text(
                                            text = message.mediaSizeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    MediaType.VIDEO -> {
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(Color.Black.copy(alpha = 0.75f))
                                .combinedClickable(
                                    onClick = onVideoClick,
                                    onLongClick = openLongPressMenu
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (message.mediaPayload.isNotBlank()) {
                                Base64Image(
                                    payload = message.mediaPayload,
                                    contentDescription = "معاينة الفيديو",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Surface(
                                color = Color.Black.copy(alpha = 0.62f),
                                shape = CircleShape,
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = "تشغيل الفيديو",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                            Surface(
                                color = Color.Black.copy(alpha = 0.62f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Videocam,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = message.mediaSizeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    MediaType.AUDIO -> {
                        Spacer(Modifier.height(6.dp))
                        VoiceNoteMessagePlayer(
                            message = message,
                            playbackState = audioPlaybackState,
                            isOwnMessage = isOwnMessage,
                            onTogglePlay = onAudioTogglePlay,
                            onSeekTo = onAudioSeekTo,
                            onLongClick = openLongPressMenu
                        )
                    }

                    MediaType.DOCUMENT -> {
                        Spacer(Modifier.height(6.dp))
                        DocumentMessageCard(
                            message = message,
                            isOwnMessage = isOwnMessage,
                            onClick = onDocumentClick,
                            onLongClick = openLongPressMenu
                        )
                    }

                    MediaType.NONE -> Unit
                }

                if (message.text.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                effectiveLinkPreview?.let { preview ->
                    Spacer(Modifier.height(8.dp))
                    MessageLinkPreviewCard(
                        preview = preview,
                        messageId = message.id,
                        onOpenUrl = { rawUrl ->
                            if (LinkPreviewFetcher.hasValidHttpSyntax(rawUrl)) {
                                runCatching { uriHandler.openUri(rawUrl) }
                            }
                        },
                        onLongClick = openLongPressMenu
                    )
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (message.pinned) {
                        PinnedMessageBadge(messageId = message.id)
                    }
                    if (message.edited) {
                        EditedMessageBadge(messageId = message.id)
                    }
                    if (message.hasAutoDeleteTimer) {
                        AutoDeleteMessageBadge(
                            autoDeleteAfterReadSeconds = message.autoDeleteAfterReadSeconds,
                            autoDeleteAt = message.autoDeleteAt,
                            currentTimeMillis = currentTimeMillis,
                            messageId = message.id
                        )
                    }
                    MessageTimestampBadge(
                        timeLabel = timeLabel,
                        messageId = message.id
                    )
                    if (isOwnMessage) {
                        MessageStatusIndicator(
                            status = message.parsedDeliveryStatus,
                            messageId = message.id,
                            seenCount = message.seenByUids.size,
                            onClick = onDetailsClick
                        )
                    }
                }
            }
        }

            if (groupedReactions.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                MessageReactionsRow(
                    messageId = message.id,
                    currentUserId = currentUserId,
                    groupedReactions = groupedReactions,
                    onToggleReaction = onToggleReaction,
                    onReactionLongPress = onReactionDetailsClick,
                    onAddReactionClick = onToggleReactionPicker
                )
            }
        }

        if (isOwnMessage) {
            Spacer(Modifier.width(8.dp))
            UserAvatarBadge(
                displayName = resolvedDisplayName,
                colorHex = resolvedAvatarColor,
                size = 34.dp,
                isOnline = isSenderOnline,
                modifier = Modifier.testTag("sender_avatar_${message.id}")
            )
        }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VoiceNoteMessagePlayer(
    message: ChatMessage,
    playbackState: AudioPlaybackState,
    isOwnMessage: Boolean,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val isCurrent = playbackState.activeMessageId == message.id
    val isPlaying = isCurrent && playbackState.isPlaying
    val isPreparing = isCurrent && playbackState.isPreparing
    val totalDurationMs = if (isCurrent && playbackState.durationMs > 0L) {
        playbackState.durationMs
    } else {
        message.mediaDurationMs.coerceAtLeast(1000L)
    }
    val currentPosMs = if (isCurrent) playbackState.positionMs.coerceIn(0L, totalDurationMs) else 0L
    val progress = (currentPosMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)

    val containerBg = if (isOwnMessage) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    }

    Surface(
        color = containerBg,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = {},
                onLongClick = onLongClick
            )
            .testTag("voice_note_player_${message.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            IconButton(
                onClick = onTogglePlay,
                enabled = !isPreparing,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .testTag("voice_play_button_${message.id}")
            ) {
                if (isPreparing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.pause_voice_note else R.string.play_voice_note
                        ),
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Slider(
                    value = progress,
                    onValueChange = { fraction ->
                        if (isCurrent && !isPreparing) {
                            onSeekTo((fraction * totalDurationMs).toLong())
                        }
                    },
                    enabled = isCurrent && !isPreparing,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .testTag("voice_slider_${message.id}")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.voice_note_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (isCurrent && (isPlaying || currentPosMs > 0L)) {
                            "${MediaProcessor.formatDuration(currentPosMs)} / ${MediaProcessor.formatDuration(totalDurationMs)}"
                        } else {
                            MediaProcessor.formatDuration(totalDurationMs)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DocumentMessageCard(
    message: ChatMessage,
    isOwnMessage: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val docSpec = resolveDocumentVisualSpec(
        fileName = message.fileName,
        mimeType = message.fileMimeType,
        sizeLabel = message.mediaSizeLabel
    )
    val displayTitle = message.fileName.ifBlank { docSpec.typeLabel }
    val openCd = stringResource(R.string.open_document)
    val containerBg = if (isOwnMessage) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    }

    Surface(
        color = containerBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, docSpec.accentColor.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "${docSpec.typeLabel}: $displayTitle - $openCd"
            }
            .testTag("chat_document_${message.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Surface(
                color = docSpec.accentColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = docSpec.icon,
                        contentDescription = docSpec.typeLabel,
                        tint = docSpec.accentColor,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.ContentOrLtr),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = docSpec.accentColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = docSpec.badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = docSpec.accentColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = message.mediaSizeLabel.ifBlank { docSpec.typeLabel },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                color = docSpec.accentColor.copy(alpha = 0.12f),
                shape = CircleShape,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = openCd,
                        tint = docSpec.accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

