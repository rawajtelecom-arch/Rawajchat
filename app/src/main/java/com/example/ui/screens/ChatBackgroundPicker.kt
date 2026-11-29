package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.preferences.ChatBackgroundMode
import com.example.data.preferences.ChatBackgroundPreferences
import com.example.data.preferences.ChatRoomBackground
import com.example.ui.components.ChatCoilImage
import com.example.ui.components.StatusPill
import com.example.ui.components.parseHexColorSafe
import java.io.File

@Composable
internal fun chatBackgroundModeLabel(background: ChatRoomBackground): String =
    when (background.mode) {
        ChatBackgroundMode.DEFAULT -> stringResource(R.string.chat_bg_default_label)
        ChatBackgroundMode.COLOR -> stringResource(R.string.chat_bg_color_label)
        ChatBackgroundMode.PRESET_IMAGE -> {
            val preset = ChatBackgroundPreferences.findPresetById(background.presetImageId)
            if (preset != null) {
                stringResource(preset.labelResId)
            } else {
                stringResource(R.string.chat_bg_preset_label)
            }
        }
        ChatBackgroundMode.IMAGE -> stringResource(R.string.chat_bg_image_label)
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatBackgroundPickerPanel(
    background: ChatRoomBackground,
    isUpdating: Boolean,
    tagPrefix: String,
    showPreview: Boolean,
    onSelectColor: (String) -> Unit,
    onSelectPresetImage: (String) -> Unit,
    onSelectCustomImage: (Uri) -> Unit,
    onReset: () -> Unit,
    onApplyToAllRooms: (() -> Unit)? = null
) {
    val bgImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSelectCustomImage(uri)
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (showPreview) {
            ChatBackgroundLivePreviewCard(
                background = background,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${tagPrefix}_bg_live_preview")
            )
            Spacer(Modifier.height(14.dp))
        } else if (background.mode == ChatBackgroundMode.IMAGE && background.imagePath.isNotBlank()) {
            ChatCoilImage(
                model = File(background.imagePath),
                contentDescription = stringResource(R.string.chat_bg_image_label),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .testTag("${tagPrefix}_bg_preview_thumbnail")
            )
            Spacer(Modifier.height(12.dp))
        }

        Text(
            text = stringResource(R.string.chat_bg_presets_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(ChatBackgroundPreferences.PREDEFINED_WALLPAPERS, key = { it.id }) { preset ->
                val isSelected = background.mode == ChatBackgroundMode.PRESET_IMAGE &&
                    background.presetImageId == preset.id
                Box(
                    modifier = Modifier
                        .width(92.dp)
                        .height(124.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable(enabled = !isUpdating) {
                            onSelectPresetImage(preset.id)
                        }
                        .testTag("${tagPrefix}_bg_preset_${preset.id}")
                ) {
                    Image(
                        painter = painterResource(id = preset.drawableResId),
                        contentDescription = stringResource(preset.labelResId),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.68f)
                                    )
                                )
                            )
                    )
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = stringResource(preset.labelResId),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Text(
                        text = stringResource(preset.labelResId),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 8.dp, vertical = 7.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.chat_bg_colors_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ChatBackgroundPreferences.PREDEFINED_COLORS.forEach { hex ->
                val swatchColor = parseHexColorSafe(hex, MaterialTheme.colorScheme.primary)
                val isSelected = background.mode == ChatBackgroundMode.COLOR &&
                    background.colorHex.equals(hex, ignoreCase = true)
                val checkTint = if (swatchColor.luminance() > 0.5f) Color.Black else Color.White
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = CircleShape
                        )
                        .clickable(enabled = !isUpdating) {
                            onSelectColor(hex)
                        }
                        .testTag("${tagPrefix}_bg_color_$hex"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = stringResource(R.string.chat_bg_color_label),
                            tint = checkTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = {
                    bgImagePickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                enabled = !isUpdating,
                modifier = Modifier
                    .weight(1f)
                    .testTag("${tagPrefix}_bg_pick_image_button")
            ) {
                if (isUpdating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.chat_bg_pick_image),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            OutlinedButton(
                onClick = onReset,
                enabled = background.mode != ChatBackgroundMode.DEFAULT && !isUpdating,
                modifier = Modifier.testTag("${tagPrefix}_bg_reset_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Restore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.chat_bg_reset),
                    maxLines = 1
                )
            }
        }

        if (onApplyToAllRooms != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onApplyToAllRooms,
                enabled = !isUpdating,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${tagPrefix}_bg_apply_all_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Wallpaper,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.chat_bg_apply_all_rooms),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun ChatBackgroundLivePreviewCard(
    background: ChatRoomBackground,
    modifier: Modifier = Modifier
) {
    val presetWallpaper = if (background.mode == ChatBackgroundMode.PRESET_IMAGE) {
        ChatBackgroundPreferences.findPresetById(background.presetImageId)
    } else {
        null
    }

    Box(
        modifier = modifier
            .height(148.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp)
            )
            .background(
                when (background.mode) {
                    ChatBackgroundMode.COLOR -> parseHexColorSafe(
                        background.colorHex,
                        MaterialTheme.colorScheme.surfaceVariant
                    )
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
            )
    ) {
        if (presetWallpaper != null) {
            Image(
                painter = painterResource(id = presetWallpaper.drawableResId),
                contentDescription = stringResource(presetWallpaper.labelResId),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.22f))
            )
        } else if (background.mode == ChatBackgroundMode.IMAGE && background.imagePath.isNotBlank()) {
            ChatCoilImage(
                model = File(background.imagePath),
                contentDescription = stringResource(R.string.chat_bg_image_label),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.25f))
            )
        } else if (background.mode == ChatBackgroundMode.DEFAULT) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surface,
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            )
                        )
                    )
            )
        }

        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            StatusPill(
                label = chatBackgroundModeLabel(background),
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                contentColor = MaterialTheme.colorScheme.onSurface
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.Start,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(14.dp, 14.dp, 14.dp, 4.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier.widthIn(max = 220.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.chat_bg_preview_incoming),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(14.dp, 14.dp, 4.dp, 14.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier.widthIn(max = 220.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.chat_bg_preview_outgoing),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
