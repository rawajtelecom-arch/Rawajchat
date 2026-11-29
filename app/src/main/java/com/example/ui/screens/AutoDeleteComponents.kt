package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberGold

@Composable
internal fun AutoDeleteSettingsCard(
    currentRoomSeconds: Long,
    composerOverrideSeconds: Long?,
    canEditRoomSetting: Boolean,
    isUpdating: Boolean,
    onOpenConfig: () -> Unit
) {
    val activeSeconds = if (canEditRoomSetting) {
        currentRoomSeconds
    } else {
        composerOverrideSeconds ?: currentRoomSeconds
    }
    val isActive = activeSeconds > 0L

    Surface(
        color = if (isActive) {
            AmberGold.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
        },
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("room_auto_delete_section")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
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
                        imageVector = if (isActive) Icons.Default.AutoDelete else Icons.Default.TimerOff,
                        contentDescription = null,
                        tint = if (isActive) AmberGold else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.auto_delete_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.auto_delete_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    label = ChatRoom.formatAutoDeleteDuration(activeSeconds),
                    containerColor = if (isActive) {
                        AmberGold.copy(alpha = 0.24f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    contentColor = if (isActive) {
                        AmberGold
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = stringResource(
                            if (canEditRoomSetting) {
                                R.string.auto_delete_room_scope_note
                            } else {
                                R.string.auto_delete_composer_scope_note
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(10.dp))
                OutlinedButton(
                    onClick = onOpenConfig,
                    enabled = !isUpdating,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("room_auto_delete_change_button")
                ) {
                    if (isUpdating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(stringResource(R.string.auto_delete_change_action))
                    }
                }
            }
        }
    }
}

@Composable
internal fun AutoDeleteRoomBanner(
    roomSeconds: Long,
    composerOverrideSeconds: Long?,
    onClick: () -> Unit
) {
    val effectiveComposer = composerOverrideSeconds ?: roomSeconds
    if (roomSeconds <= 0L && effectiveComposer <= 0L) return

    val isCustomOverride = composerOverrideSeconds != null && composerOverrideSeconds != roomSeconds
    val displaySeconds = if (isCustomOverride) effectiveComposer else roomSeconds
    val bannerText = if (isCustomOverride) {
        stringResource(R.string.auto_delete_composer_banner, ChatRoom.formatAutoDeleteDuration(displaySeconds))
    } else {
        stringResource(R.string.auto_delete_active_banner, ChatRoom.formatAutoDeleteDuration(displaySeconds))
    }

    Surface(
        onClick = onClick,
        color = AmberGold.copy(alpha = 0.14f),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .testTag("auto_delete_active_banner")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Icon(
                imageVector = Icons.Default.AutoDelete,
                contentDescription = null,
                tint = AmberGold,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = bannerText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            StatusPill(
                label = stringResource(R.string.auto_delete_cloud_badge),
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                contentColor = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
internal fun AutoDeleteTimerDialog(
    initialSeconds: Long,
    canEditRoomSetting: Boolean,
    isUpdating: Boolean,
    onSelectDuration: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSeconds by remember(initialSeconds) {
        mutableLongStateOf(initialSeconds.coerceIn(0L, ChatRoom.MAX_AUTO_DELETE_SECONDS))
    }

    AlertDialog(
        onDismissRequest = { if (!isUpdating) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.AutoDelete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.auto_delete_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("auto_delete_timer_dialog")
            ) {
                Text(
                    text = stringResource(
                        if (canEditRoomSetting) {
                            R.string.auto_delete_room_scope_note
                        } else {
                            R.string.auto_delete_composer_scope_note
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(2.dp))

                ChatRoom.AUTO_DELETE_PRESET_SECONDS.forEach { presetSeconds ->
                    val isSelected = selectedSeconds == presetSeconds
                    val isRecommendedFiveMinutes = presetSeconds == 300L
                    Surface(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = !isUpdating) { selectedSeconds = presetSeconds }
                            .testTag("auto_delete_option_$presetSeconds")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { selectedSeconds = presetSeconds },
                                enabled = !isUpdating
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = if (presetSeconds == 0L) Icons.Default.TimerOff else Icons.Default.Timer,
                                contentDescription = null,
                                tint = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (presetSeconds == 0L) {
                                        stringResource(R.string.auto_delete_off_label)
                                    } else {
                                        ChatRoom.formatAutoDeleteDuration(presetSeconds)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                                if (presetSeconds == 0L) {
                                    Text(
                                        text = stringResource(R.string.auto_delete_off_desc),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (isRecommendedFiveMinutes) {
                                StatusPill(
                                    label = stringResource(R.string.auto_delete_recommended_badge),
                                    containerColor = AmberGold.copy(alpha = 0.22f),
                                    contentColor = AmberGold
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelectDuration(selectedSeconds) },
                enabled = !isUpdating,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_auto_delete_button")
            ) {
                if (isUpdating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("حفظ")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isUpdating,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("cancel_auto_delete_button")
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
