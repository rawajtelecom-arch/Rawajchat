package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.UserAccount
import com.example.ui.components.Base64Image
import com.example.ui.components.ChatCoilImage
import com.example.ui.components.UserAvatarBadge
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private const val MIN_IMAGE_ZOOM = 1f
private const val MAX_IMAGE_ZOOM = 5f
private const val DOUBLE_TAP_IMAGE_ZOOM = 2.5f
private const val ZOOM_STEP = 0.75f

@Composable
internal fun FullscreenImageViewerDialog(
    images: List<ChatMessage>,
    initialMessageId: String,
    senderProfiles: Map<String, UserAccount> = emptyMap(),
    onDismiss: () -> Unit
) {
    if (images.isEmpty()) return

    val initialPage = remember(images, initialMessageId) {
        images.indexOfFirst { it.id == initialMessageId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialPage) { images.size }
    val coroutineScope = rememberCoroutineScope()
    val timeFormatter = remember { SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US) }

    var showControls by remember { mutableStateOf(true) }
    var currentPageScale by remember { mutableFloatStateOf(MIN_IMAGE_ZOOM) }
    var zoomResetTrigger by remember { mutableStateOf(0) }
    var zoomDeltaRequest by remember { mutableStateOf<Pair<Int, Float>?>(null) }

    LaunchedEffect(pagerState.currentPage) {
        currentPageScale = MIN_IMAGE_ZOOM
    }

    val activeMessage = images.getOrElse(pagerState.currentPage) { images.first() }
    val senderProfile = senderProfiles[activeMessage.senderId]
    val senderName = senderProfile?.displayName?.takeIf { it.isNotBlank() }
        ?: activeMessage.senderDisplayName.ifBlank { activeMessage.senderHandle }
    val senderHandle = senderProfile?.handle?.takeIf { it.isNotBlank() }
        ?: activeMessage.senderHandle
    val senderColor = senderProfile?.avatarColor?.takeIf { it.isNotBlank() }
        ?: activeMessage.senderAvatarColor
    val dateLabel = activeMessage.createdAt?.toDate()?.let { timeFormatter.format(it) }.orEmpty()
    val viewerCd = stringResource(R.string.fullscreen_image_viewer_cd)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .semantics { contentDescription = viewerCd }
                .testTag("fullscreen_image_viewer")
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = currentPageScale <= 1.02f,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("fullscreen_image_pager")
            ) { pageIndex ->
                val pageMessage = images[pageIndex]
                val isCurrentPage = pageIndex == pagerState.currentPage
                ZoomableMessageImageCanvas(
                    message = pageMessage,
                    isCurrentPage = isCurrentPage,
                    resetSignal = if (isCurrentPage) zoomResetTrigger else 0,
                    zoomCommand = if (isCurrentPage) zoomDeltaRequest else null,
                    onScaleChanged = { updatedScale ->
                        if (isCurrentPage) {
                            currentPageScale = updatedScale
                        }
                    },
                    onSingleTap = { showControls = !showControls }
                )
            }

            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.82f),
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Transparent
                                )
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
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
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .testTag("fullscreen_image_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.close_image_viewer),
                                    tint = Color.White
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            UserAvatarBadge(
                                displayName = senderName,
                                colorHex = senderColor,
                                size = 36.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = senderName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = buildString {
                                    if (senderHandle.isNotBlank()) {
                                        append("@$senderHandle")
                                    }
                                    if (dateLabel.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(dateLabel)
                                    }
                                }
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (images.size > 1) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.testTag("fullscreen_image_counter")
                            ) {
                                Text(
                                    text = "${pagerState.currentPage + 1} / ${images.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.52f),
                                    Color.Black.copy(alpha = 0.88f)
                                )
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    if (activeMessage.text.isNotBlank()) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .testTag("fullscreen_image_caption")
                        ) {
                            Text(
                                text = activeMessage.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (images.size > 1) {
                            IconButton(
                                onClick = {
                                    if (pagerState.currentPage > 0) {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                        }
                                    }
                                },
                                enabled = pagerState.currentPage > 0,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .testTag("fullscreen_image_prev_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.NavigateBefore,
                                    contentDescription = stringResource(R.string.previous_image_action),
                                    tint = if (pagerState.currentPage > 0) {
                                        Color.White
                                    } else {
                                        Color.White.copy(alpha = 0.35f)
                                    }
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                        }

                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        val nextId = (zoomDeltaRequest?.first ?: 0) + 1
                                        zoomDeltaRequest = nextId to (currentPageScale - ZOOM_STEP).coerceIn(MIN_IMAGE_ZOOM, MAX_IMAGE_ZOOM)
                                    },
                                    enabled = currentPageScale > MIN_IMAGE_ZOOM + 0.01f,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("fullscreen_image_zoom_out_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ZoomOut,
                                        contentDescription = stringResource(R.string.zoom_out_action),
                                        tint = if (currentPageScale > MIN_IMAGE_ZOOM + 0.01f) {
                                            Color.White
                                        } else {
                                            Color.White.copy(alpha = 0.35f)
                                        }
                                    )
                                }

                                val zoomPercent = (currentPageScale * 100f).roundToInt()
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .minimumInteractiveComponentSize()
                                        .clickable(enabled = currentPageScale > MIN_IMAGE_ZOOM + 0.01f) {
                                            zoomResetTrigger += 1
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("fullscreen_image_zoom_reset_button")
                                ) {
                                    if (currentPageScale > MIN_IMAGE_ZOOM + 0.05f) {
                                        Icon(
                                            imageVector = Icons.Default.RestartAlt,
                                            contentDescription = stringResource(R.string.reset_zoom_action),
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = "$zoomPercent%",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        modifier = Modifier.testTag("fullscreen_image_zoom_label")
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val nextId = (zoomDeltaRequest?.first ?: 0) + 1
                                        zoomDeltaRequest = nextId to (currentPageScale + ZOOM_STEP).coerceIn(MIN_IMAGE_ZOOM, MAX_IMAGE_ZOOM)
                                    },
                                    enabled = currentPageScale < MAX_IMAGE_ZOOM - 0.01f,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("fullscreen_image_zoom_in_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ZoomIn,
                                        contentDescription = stringResource(R.string.zoom_in_action),
                                        tint = if (currentPageScale < MAX_IMAGE_ZOOM - 0.01f) {
                                            Color.White
                                        } else {
                                            Color.White.copy(alpha = 0.35f)
                                        }
                                    )
                                }
                            }
                        }

                        if (images.size > 1) {
                            Spacer(Modifier.width(10.dp))
                            IconButton(
                                onClick = {
                                    if (pagerState.currentPage < images.lastIndex) {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    }
                                },
                                enabled = pagerState.currentPage < images.lastIndex,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .testTag("fullscreen_image_next_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                                    contentDescription = stringResource(R.string.next_image_action),
                                    tint = if (pagerState.currentPage < images.lastIndex) {
                                        Color.White
                                    } else {
                                        Color.White.copy(alpha = 0.35f)
                                    }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = buildString {
                            append(stringResource(R.string.double_tap_zoom_hint))
                            if (activeMessage.mediaSizeLabel.isNotBlank()) {
                                append(" • ")
                                append(activeMessage.mediaSizeLabel)
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.68f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomableMessageImageCanvas(
    message: ChatMessage,
    isCurrentPage: Boolean,
    resetSignal: Int,
    zoomCommand: Pair<Int, Float>?,
    onScaleChanged: (Float) -> Unit,
    onSingleTap: () -> Unit
) {
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var targetScale by remember(message.id) { mutableFloatStateOf(MIN_IMAGE_ZOOM) }
    var targetOffset by remember(message.id) { mutableStateOf(Offset.Zero) }
    var isGesturing by remember(message.id) { mutableStateOf(false) }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) {
            isGesturing = false
            targetScale = MIN_IMAGE_ZOOM
            targetOffset = Offset.Zero
        }
    }

    LaunchedEffect(resetSignal) {
        if (resetSignal > 0) {
            isGesturing = false
            targetScale = MIN_IMAGE_ZOOM
            targetOffset = Offset.Zero
            onScaleChanged(MIN_IMAGE_ZOOM)
        }
    }

    LaunchedEffect(zoomCommand?.first) {
        val cmd = zoomCommand ?: return@LaunchedEffect
        isGesturing = false
        val clampedScale = cmd.second.coerceIn(MIN_IMAGE_ZOOM, MAX_IMAGE_ZOOM)
        val scaleRatio = if (targetScale > 0f) clampedScale / targetScale else 1f
        targetScale = clampedScale
        targetOffset = if (clampedScale <= MIN_IMAGE_ZOOM + 0.01f) {
            Offset.Zero
        } else {
            clampImageOffset(
                offset = targetOffset * scaleRatio,
                scale = clampedScale,
                containerSize = containerSize
            )
        }
        onScaleChanged(clampedScale)
    }

    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (isGesturing) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "fullscreen_zoom_scale"
    )
    val animatedOffset by animateOffsetAsState(
        targetValue = targetOffset,
        animationSpec = if (isGesturing) snap() else spring(stiffness = Spring.StiffnessMediumLow),
        label = "fullscreen_zoom_offset"
    )

    val imageSource = message.mediaUrl.takeIf { it.isNotBlank() } ?: message.localMediaUri

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(message.id, containerSize) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { tapOffset ->
                        isGesturing = false
                        if (targetScale > MIN_IMAGE_ZOOM + 0.05f) {
                            targetScale = MIN_IMAGE_ZOOM
                            targetOffset = Offset.Zero
                        } else {
                            val newScale = DOUBLE_TAP_IMAGE_ZOOM
                            val center = Offset(
                                x = containerSize.width / 2f,
                                y = containerSize.height / 2f
                            )
                            val zoomRatio = newScale / targetScale
                            val focusedOffset = (tapOffset - center) * (1f - zoomRatio) +
                                targetOffset * zoomRatio
                            targetScale = newScale
                            targetOffset = clampImageOffset(
                                offset = focusedOffset,
                                scale = newScale,
                                containerSize = containerSize
                            )
                        }
                        onScaleChanged(targetScale)
                    }
                )
            }
            .pointerInput(message.id, containerSize) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val canceled = event.changes.any { it.isConsumed }
                        if (!canceled) {
                            val pressedCount = event.changes.count { it.pressed }
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = false)

                            if (pressedCount > 1 || targetScale > 1.01f) {
                                isGesturing = true
                                val oldScale = targetScale
                                val newScale = (oldScale * zoomChange).coerceIn(MIN_IMAGE_ZOOM, MAX_IMAGE_ZOOM)
                                val zoomRatio = if (oldScale > 0f) newScale / oldScale else 1f
                                val center = Offset(
                                    x = containerSize.width / 2f,
                                    y = containerSize.height / 2f
                                )
                                val nextOffset = if (newScale <= MIN_IMAGE_ZOOM + 0.01f) {
                                    Offset.Zero
                                } else {
                                    val focalShift = if (centroid != Offset.Unspecified) {
                                        (centroid - center) * (1f - zoomRatio)
                                    } else {
                                        Offset.Zero
                                    }
                                    clampImageOffset(
                                        offset = focalShift + targetOffset * zoomRatio + panChange,
                                        scale = newScale,
                                        containerSize = containerSize
                                    )
                                }
                                targetScale = newScale
                                targetOffset = nextOffset
                                onScaleChanged(newScale)

                                event.changes.forEach { change ->
                                    if (change.positionChanged()) {
                                        change.consume()
                                    }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    isGesturing = false
                    if (targetScale <= MIN_IMAGE_ZOOM + 0.02f) {
                        targetScale = MIN_IMAGE_ZOOM
                        targetOffset = Offset.Zero
                        onScaleChanged(MIN_IMAGE_ZOOM)
                    }
                }
            }
            .testTag("fullscreen_image_canvas_${message.id}")
    ) {
        val imageModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
                translationX = animatedOffset.x
                translationY = animatedOffset.y
            }

        if (!imageSource.isNullOrBlank()) {
            ChatCoilImage(
                model = imageSource,
                contentDescription = stringResource(R.string.fullscreen_image_viewer_cd),
                modifier = imageModifier,
                contentScale = ContentScale.Fit,
                loadingContainerColor = Color.Transparent
            )
        } else if (message.mediaPayload.isNotBlank()) {
            Base64Image(
                payload = message.mediaPayload,
                contentDescription = stringResource(R.string.fullscreen_image_viewer_cd),
                modifier = imageModifier,
                contentScale = ContentScale.Fit
            )
        }
    }
}

private fun clampImageOffset(
    offset: Offset,
    scale: Float,
    containerSize: IntSize
): Offset {
    if (scale <= MIN_IMAGE_ZOOM || containerSize.width <= 0 || containerSize.height <= 0) {
        return Offset.Zero
    }
    val maxX = ((containerSize.width * (scale - 1f)) / 2f).coerceAtLeast(0f)
    val maxY = ((containerSize.height * (scale - 1f)) / 2f).coerceAtLeast(0f)
    return Offset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY)
    )
}
