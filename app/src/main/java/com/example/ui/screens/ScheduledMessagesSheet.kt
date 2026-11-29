package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.data.model.MediaType
import com.example.data.model.ScheduledMessage
import com.example.data.model.ScheduledMessageStatus
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.OnlineEmerald
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale

private enum class ScheduledFilter {
    ALL,
    PENDING,
    SENT,
    CLOSED
}

private fun localizeScheduledFailureReason(code: String): String = when (code) {
    "ROOM_READ_ONLY" -> "تعذر الإرسال لأن الغرفة أصبحت في وضع القراءة فقط."
    "SENDER_NOT_MEMBER" -> "تعذر الإرسال لأنك لم تعد عضواً في هذه الغرفة."
    "ROOM_NOT_FOUND" -> "تعذر الإرسال لأن الغرفة لم تعد موجودة."
    else -> code
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ScheduledMessagesBottomSheet(
    scheduledMessages: List<ScheduledMessage>,
    isBusy: Boolean,
    title: String? = null,
    showRoomBadges: Boolean = false,
    canCreateNew: Boolean = false,
    onCreateNewSchedule: (() -> Unit)? = null,
    onOpenRoom: ((ScheduledMessage) -> Unit)? = null,
    onSendNow: (ScheduledMessage) -> Unit,
    onRescheduleClick: (ScheduledMessage) -> Unit,
    onCancelSchedule: (ScheduledMessage) -> Unit,
    onDeleteRecord: (ScheduledMessage) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateTimeFormatter = remember {
        SimpleDateFormat("EEE، d MMM • hh:mm a", Locale("ar"))
    }
    var selectedFilter by remember { mutableStateOf(ScheduledFilter.ALL) }
    var pendingCancelTarget by remember { mutableStateOf<ScheduledMessage?>(null) }

    val hasPending = remember(scheduledMessages) {
        scheduledMessages.any { it.parsedStatus == ScheduledMessageStatus.PENDING }
    }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(hasPending) {
        if (!hasPending) return@LaunchedEffect
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val pendingCount = remember(scheduledMessages) {
        scheduledMessages.count { it.parsedStatus == ScheduledMessageStatus.PENDING }
    }
    val sentCount = remember(scheduledMessages) {
        scheduledMessages.count { it.parsedStatus == ScheduledMessageStatus.SENT }
    }
    val closedCount = remember(scheduledMessages) {
        scheduledMessages.count {
            it.parsedStatus == ScheduledMessageStatus.CANCELLED ||
                it.parsedStatus == ScheduledMessageStatus.FAILED
        }
    }
    val filteredMessages = remember(scheduledMessages, selectedFilter) {
        when (selectedFilter) {
            ScheduledFilter.ALL -> scheduledMessages
            ScheduledFilter.PENDING -> scheduledMessages.filter {
                it.parsedStatus == ScheduledMessageStatus.PENDING
            }
            ScheduledFilter.SENT -> scheduledMessages.filter {
                it.parsedStatus == ScheduledMessageStatus.SENT
            }
            ScheduledFilter.CLOSED -> scheduledMessages.filter {
                it.parsedStatus == ScheduledMessageStatus.CANCELLED ||
                    it.parsedStatus == ScheduledMessageStatus.FAILED
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("scheduled_messages_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title ?: stringResource(R.string.scheduled_messages_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "محفوظة في Firestore وتُنفّذ تلقائياً عبر Cloud Functions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (canCreateNew && onCreateNewSchedule != null) {
                    FilledTonalButton(
                        onClick = onCreateNewSchedule,
                        enabled = !isBusy,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("add_scheduled_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("جديدة", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (scheduledMessages.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedFilter == ScheduledFilter.ALL,
                        onClick = { selectedFilter = ScheduledFilter.ALL },
                        label = {
                            Text(
                                text = "${stringResource(R.string.schedule_filter_all)} (${scheduledMessages.size})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                    if (pendingCount > 0) {
                        FilterChip(
                            selected = selectedFilter == ScheduledFilter.PENDING,
                            onClick = { selectedFilter = ScheduledFilter.PENDING },
                            label = {
                                Text(
                                    text = "${stringResource(R.string.scheduled_status_pending)} ($pendingCount)",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                    if (sentCount > 0) {
                        FilterChip(
                            selected = selectedFilter == ScheduledFilter.SENT,
                            onClick = { selectedFilter = ScheduledFilter.SENT },
                            label = {
                                Text(
                                    text = "${stringResource(R.string.scheduled_status_sent)} ($sentCount)",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                    if (closedCount > 0) {
                        FilterChip(
                            selected = selectedFilter == ScheduledFilter.CLOSED,
                            onClick = { selectedFilter = ScheduledFilter.CLOSED },
                            label = {
                                Text(
                                    text = "ملغاة/متعثرة ($closedCount)",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }

            HorizontalDivider()

            if (filteredMessages.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ScheduleSend,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = stringResource(R.string.scheduled_messages_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (canCreateNew && onCreateNewSchedule != null) {
                            Button(
                                onClick = onCreateNewSchedule,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("empty_schedule_new_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ScheduleSend,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.schedule_new_cta))
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(400.dp)
                ) {
                    items(filteredMessages, key = { "${it.roomId}_${it.id}" }) { item ->
                        val status = item.parsedStatus
                        val (statusLabel, statusColor, statusIcon) = when (status) {
                            ScheduledMessageStatus.PENDING -> Triple(
                                stringResource(R.string.scheduled_status_pending),
                                AmberGold,
                                Icons.Default.Schedule
                            )
                            ScheduledMessageStatus.SENT -> Triple(
                                stringResource(R.string.scheduled_status_sent),
                                OnlineEmerald,
                                Icons.Default.CheckCircle
                            )
                            ScheduledMessageStatus.CANCELLED -> Triple(
                                stringResource(R.string.scheduled_status_cancelled),
                                MaterialTheme.colorScheme.onSurfaceVariant,
                                Icons.Default.Cancel
                            )
                            ScheduledMessageStatus.FAILED -> Triple(
                                stringResource(R.string.scheduled_status_failed),
                                ErrorCrimson,
                                Icons.Default.ErrorOutline
                            )
                        }
                        val targetMs = item.scheduledAt?.toDate()?.time
                        val scheduledDateStr = targetMs?.let { dateTimeFormatter.format(it) } ?: "—"

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scheduled_item_${item.id}")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        StatusPill(
                                            label = statusLabel,
                                            containerColor = statusColor.copy(alpha = 0.16f),
                                            contentColor = statusColor,
                                            icon = statusIcon
                                        )
                                        if (status == ScheduledMessageStatus.PENDING && targetMs != null) {
                                            StatusPill(
                                                label = formatPendingCountdown(targetMs, nowMillis),
                                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                                contentColor = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Text(
                                        text = scheduledDateStr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (showRoomBadges && item.roomName.isNotBlank()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Forum,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = item.roomName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                if (item.replyTo != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Reply,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "رد على ${item.replyTo.senderDisplayName}: ${item.replyTo.text.ifBlank { "مرفق" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (item.text.isNotBlank()) {
                                    Text(
                                        text = item.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (item.parsedMediaType != MediaType.NONE) {
                                    Text(
                                        text = item.fileName.ifBlank { item.mediaSizeLabel.ifBlank { "مرفق وسائط" } },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                if (status == ScheduledMessageStatus.FAILED && item.failureReason.isNotBlank()) {
                                    Text(
                                        text = localizeScheduledFailureReason(item.failureReason),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ErrorCrimson
                                    )
                                }

                                if (status == ScheduledMessageStatus.SENT && item.dispatchedBy == "cloud_function") {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CloudDone,
                                            contentDescription = null,
                                            tint = OnlineEmerald,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.scheduled_via_cloud_functions),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = OnlineEmerald
                                        )
                                    }
                                }

                                if (status == ScheduledMessageStatus.PENDING) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        OutlinedButton(
                                            onClick = { onSendNow(item) },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("send_scheduled_now_${item.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Send,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = stringResource(R.string.scheduled_send_now),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1
                                            )
                                        }
                                        if (onOpenRoom != null) {
                                            IconButton(
                                                onClick = { onOpenRoom(item) },
                                                enabled = !isBusy,
                                                modifier = Modifier.testTag("open_scheduled_room_${item.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                    contentDescription = stringResource(R.string.schedule_open_room_action),
                                                    tint = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { onRescheduleClick(item) },
                                            enabled = !isBusy,
                                            modifier = Modifier.testTag("reschedule_button_${item.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.EditCalendar,
                                                contentDescription = stringResource(R.string.scheduled_reschedule),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(
                                            onClick = { pendingCancelTarget = item },
                                            enabled = !isBusy,
                                            modifier = Modifier.testTag("cancel_scheduled_${item.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Cancel,
                                                contentDescription = stringResource(R.string.scheduled_cancel),
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        if (onOpenRoom != null) {
                                            TextButton(
                                                onClick = { onOpenRoom(item) },
                                                modifier = Modifier.testTag("open_scheduled_room_${item.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(stringResource(R.string.schedule_open_room_action))
                                            }
                                            Spacer(Modifier.weight(1f))
                                        }
                                        TextButton(
                                            onClick = { onDeleteRecord(item) },
                                            colors = ButtonDefaults.textButtonColors(
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            ),
                                            modifier = Modifier.testTag("delete_scheduled_${item.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.scheduled_delete_record))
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

    val cancelTarget = pendingCancelTarget
    if (cancelTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingCancelTarget = null },
            modifier = Modifier.testTag("cancel_schedule_confirm_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Default.Cancel,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(stringResource(R.string.schedule_cancel_confirm_title)) },
            text = { Text(stringResource(R.string.schedule_cancel_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        onCancelSchedule(cancelTarget)
                        pendingCancelTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_cancel_schedule_button")
                ) {
                    Text(stringResource(R.string.schedule_confirm_cancel_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCancelTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
