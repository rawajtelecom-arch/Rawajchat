package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MediaType
import com.example.data.model.ProcessedMedia
import com.example.data.model.ScheduledMessage
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberGold
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val MAX_SCHEDULE_HORIZON_MS = 365L * 24L * 60L * 60L * 1000L

private data class ScheduleQuickPreset(
    val id: Int,
    val label: String,
    val computeMillis: (Long) -> Long
)

internal fun formatRelativeScheduleDuration(targetMillis: Long, nowMillis: Long): String {
    val diffMs = targetMillis - nowMillis
    if (diffMs <= 0L) return "الآن"
    val totalMinutes = ((diffMs + 59_999L) / 60_000L).coerceAtLeast(1L)
    val days = totalMinutes / (24L * 60L)
    val hours = (totalMinutes % (24L * 60L)) / 60L
    val minutes = totalMinutes % 60L
    return when {
        days > 0L && hours > 0L -> "بعد $days يوم و$hours ساعة"
        days > 0L -> "بعد $days يوم"
        hours > 0L && minutes > 0L -> "بعد $hours س و$minutes د"
        hours > 0L -> "بعد $hours ساعة"
        else -> "بعد $minutes دقيقة"
    }
}

internal fun formatPendingCountdown(targetMillis: Long, nowMillis: Long): String {
    val diffMs = targetMillis - nowMillis
    if (diffMs <= 0L) return "جاري التنفيذ عبر Cloud Functions..."
    val totalSeconds = diffMs / 1000L
    val days = totalSeconds / 86_400L
    val hours = (totalSeconds % 86_400L) / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        days > 0L -> String.format(Locale.US, "متبقي %dي %02dس", days, hours)
        hours > 0L -> String.format(Locale.US, "متبقي %d:%02d:%02d", hours, minutes, seconds)
        else -> String.format(Locale.US, "متبقي %02d:%02d", minutes, seconds)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleMessageDialog(
    initialText: String,
    pendingMedia: ProcessedMedia?,
    replyToMessage: ChatMessage? = null,
    roomAutoDeleteSeconds: Long = 0L,
    existingSchedule: ScheduledMessage? = null,
    isBusy: Boolean,
    onConfirmSchedule: (scheduledAtMillis: Long, updatedText: String) -> Unit,
    onDismiss: () -> Unit
) {
    val isReschedule = existingSchedule != null
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialCal = remember(existingSchedule?.id) {
        Calendar.getInstance().apply {
            val baseMillis = existingSchedule?.scheduledAt?.toDate()?.time
            if (baseMillis != null && baseMillis > System.currentTimeMillis() + 60_000L) {
                timeInMillis = baseMillis
            } else {
                add(Calendar.MINUTE, 15)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        }
    }

    var selectedMillis by remember(existingSchedule?.id) {
        mutableLongStateOf(initialCal.timeInMillis)
    }
    var selectedPresetId by remember(existingSchedule?.id) {
        mutableStateOf<Int?>(if (existingSchedule == null) 15 else null)
    }
    var editableText by remember(existingSchedule?.id) {
        mutableStateOf(existingSchedule?.text ?: initialText)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(5_000L)
        }
    }

    val dateFormatter = remember { SimpleDateFormat("EEE، d MMM yyyy", Locale("ar")) }
    val shortDateFormatter = remember { SimpleDateFormat("EEE، d MMM", Locale("ar")) }
    val timeFormatter = remember { SimpleDateFormat("hh:mm a", Locale("ar")) }

    val isTooSoon = selectedMillis <= nowMillis + 20_000L
    val isTooFar = selectedMillis > nowMillis + MAX_SCHEDULE_HORIZON_MS
    val isFutureValid = !isTooSoon && !isTooFar
    val hasMedia = existingSchedule?.let { it.parsedMediaType != MediaType.NONE } ?: (pendingMedia != null)
    val canConfirm = !isBusy && isFutureValid && (editableText.trim().isNotEmpty() || hasMedia)

    val presets = remember {
        listOf(
            ScheduleQuickPreset(5, "بعد 5 دقائق") { now ->
                Calendar.getInstance().apply {
                    timeInMillis = now
                    add(Calendar.MINUTE, 5)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            },
            ScheduleQuickPreset(15, "بعد 15 دقيقة") { now ->
                Calendar.getInstance().apply {
                    timeInMillis = now
                    add(Calendar.MINUTE, 15)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            },
            ScheduleQuickPreset(60, "بعد ساعة") { now ->
                Calendar.getInstance().apply {
                    timeInMillis = now
                    add(Calendar.HOUR_OF_DAY, 1)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            },
            ScheduleQuickPreset(2000, "مساءً 8:00 م") { now ->
                Calendar.getInstance().apply {
                    timeInMillis = now
                    set(Calendar.HOUR_OF_DAY, 20)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= now + 60_000L) {
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                }.timeInMillis
            },
            ScheduleQuickPreset(-1, "غداً 9:00 ص") { now ->
                Calendar.getInstance().apply {
                    timeInMillis = now
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, 9)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            },
            ScheduleQuickPreset(10080, "الأسبوع القادم") { now ->
                Calendar.getInstance().apply {
                    timeInMillis = now
                    add(Calendar.DAY_OF_YEAR, 7)
                    set(Calendar.HOUR_OF_DAY, 9)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isBusy) onDismiss() },
        sheetState = sheetState,
        modifier = Modifier.testTag("schedule_message_dialog")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Icon(
                        imageVector = Icons.Default.ScheduleSend,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            if (isReschedule) R.string.scheduled_reschedule else R.string.schedule_message_title
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.schedule_cloud_functions_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }

            // Hero Scheduled Time Summary Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(
                    1.dp,
                    if (isFutureValid) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                    } else {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                                )
                            )
                        )
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StatusPill(
                                label = stringResource(
                                    R.string.schedule_relative_prefix,
                                    formatRelativeScheduleDuration(selectedMillis, nowMillis)
                                ),
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                contentColor = MaterialTheme.colorScheme.primary,
                                icon = Icons.Default.Schedule
                            )
                            Text(
                                text = timeFormatter.format(Date(selectedMillis)),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = dateFormatter.format(Date(selectedMillis)),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (roomAutoDeleteSeconds > 0L) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoDelete,
                                    contentDescription = null,
                                    tint = AmberGold,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(
                                        R.string.auto_delete_active_banner,
                                        ChatRoom.formatAutoDeleteDuration(roomAutoDeleteSeconds)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberGold
                                )
                            }
                        }
                    }
                }
            }

            // Reply Quote or Pending Media context
            val activeReplySender = existingSchedule?.replyTo?.senderDisplayName ?: replyToMessage?.senderDisplayName
            val activeReplySnippet = existingSchedule?.replyTo?.text ?: replyToMessage?.text
            if (!activeReplySender.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Reply,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "رد على $activeReplySender",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = activeReplySnippet.orEmpty().ifBlank { "مرفق وسائط" },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            val mediaBadgeText = when {
                existingSchedule != null && existingSchedule.parsedMediaType != MediaType.NONE ->
                    existingSchedule.fileName.ifBlank { existingSchedule.mediaSizeLabel.ifBlank { "مرفق وسائط" } }
                pendingMedia != null ->
                    pendingMedia.fileName.ifBlank { pendingMedia.sizeLabel.ifBlank { "مرفق وسائط جاهز" } }
                else -> ""
            }
            if (mediaBadgeText.isNotBlank()) {
                StatusPill(
                    label = mediaBadgeText,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    icon = Icons.Default.AttachFile
                )
            }

            // Editable Message Input
            OutlinedTextField(
                value = editableText,
                onValueChange = { editableText = it.take(2000) },
                label = { Text(stringResource(R.string.schedule_message_field_label)) },
                placeholder = { Text(stringResource(R.string.schedule_message_field_placeholder)) },
                supportingText = {
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("${editableText.length} / 2000")
                    }
                },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_message_text_input")
            )

            // Quick Presets
            Text(
                text = stringResource(R.string.schedule_quick_presets_label),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { preset ->
                    val isSelected = selectedPresetId == preset.id
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedMillis = preset.computeMillis(System.currentTimeMillis())
                            selectedPresetId = preset.id
                        },
                        leadingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else {
                            null
                        },
                        label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("schedule_preset_${preset.id}")
                    )
                }
            }

            // Interactive Date & Time Picker Cards
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(1.1f)
                        .heightIn(min = 66.dp)
                        .testTag("schedule_pick_date_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.schedule_pick_date),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = shortDateFormatter.format(Date(selectedMillis)),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Surface(
                    onClick = { showTimePicker = true },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(0.9f)
                        .heightIn(min = 66.dp)
                        .testTag("schedule_pick_time_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.schedule_pick_time),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = timeFormatter.format(Date(selectedMillis)),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Fine-tune adjustments
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.schedule_fine_tune_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                AssistChip(
                    onClick = {
                        selectedMillis -= 10L * 60_000L
                        selectedPresetId = null
                    },
                    enabled = selectedMillis - 10L * 60_000L > nowMillis + 25_000L,
                    label = { Text("-10 د", style = MaterialTheme.typography.labelSmall) }
                )
                AssistChip(
                    onClick = {
                        selectedMillis += 10L * 60_000L
                        selectedPresetId = null
                    },
                    label = { Text("+10 د", style = MaterialTheme.typography.labelSmall) }
                )
                AssistChip(
                    onClick = {
                        selectedMillis += 60L * 60_000L
                        selectedPresetId = null
                    },
                    label = { Text("+1 س", style = MaterialTheme.typography.labelSmall) }
                )
                AssistChip(
                    onClick = {
                        selectedMillis += 24L * 60L * 60_000L
                        selectedPresetId = null
                    },
                    label = { Text("+1 يوم", style = MaterialTheme.typography.labelSmall) }
                )
            }

            if (isTooSoon) {
                Text(
                    text = stringResource(R.string.schedule_future_time_error),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else if (isTooFar) {
                Text(
                    text = stringResource(R.string.schedule_too_far_error),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(0.4f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    onClick = { onConfirmSchedule(selectedMillis, editableText) },
                    enabled = canConfirm,
                    modifier = Modifier
                        .weight(0.6f)
                        .heightIn(min = 48.dp)
                        .testTag("confirm_schedule_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Default.ScheduleSend,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = stringResource(
                            if (isReschedule) R.string.schedule_update_button else R.string.schedule_confirm_button
                        )
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val todayUtcStart = remember {
            val cal = Calendar.getInstance()
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        val maxUtcEnd = remember(todayUtcStart) {
            todayUtcStart + MAX_SCHEDULE_HORIZON_MS
        }
        val selectedDateUtc = remember(selectedMillis) {
            val localCal = Calendar.getInstance().apply { timeInMillis = selectedMillis }
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(
                    localCal.get(Calendar.YEAR),
                    localCal.get(Calendar.MONTH),
                    localCal.get(Calendar.DAY_OF_MONTH),
                    0, 0, 0
                )
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedDateUtc,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis in todayUtcStart..maxUtcEnd
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = utcMillis
                            }
                            val currentLocal = Calendar.getInstance().apply {
                                timeInMillis = selectedMillis
                            }
                            currentLocal.set(
                                utcCal.get(Calendar.YEAR),
                                utcCal.get(Calendar.MONTH),
                                utcCal.get(Calendar.DAY_OF_MONTH)
                            )
                            selectedMillis = currentLocal.timeInMillis
                            selectedPresetId = null
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("موافق")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        var useKeyboardInput by remember { mutableStateOf(false) }
        val currentLocal = remember(selectedMillis) {
            Calendar.getInstance().apply { timeInMillis = selectedMillis }
        }
        val timePickerState = rememberTimePickerState(
            initialHour = currentLocal.get(Calendar.HOUR_OF_DAY),
            initialMinute = currentLocal.get(Calendar.MINUTE),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.schedule_pick_time))
                    IconButton(onClick = { useKeyboardInput = !useKeyboardInput }) {
                        Icon(
                            imageVector = if (useKeyboardInput) Icons.Default.Schedule else Icons.Default.Keyboard,
                            contentDescription = stringResource(R.string.schedule_switch_time_input)
                        )
                    }
                }
            },
            text = {
                if (useKeyboardInput) {
                    TimeInput(state = timePickerState)
                } else {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = Calendar.getInstance().apply {
                            timeInMillis = selectedMillis
                            set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                            set(Calendar.MINUTE, timePickerState.minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        selectedMillis = updated.timeInMillis
                        selectedPresetId = null
                        showTimePicker = false
                    }
                ) {
                    Text("موافق")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
