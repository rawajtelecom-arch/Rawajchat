package com.example.media

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MediaType
import com.example.data.model.RoomVisibility
import com.example.data.model.UserAccount
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportFormat(
    val extension: String,
    val mimeType: String,
    val displayLabel: String
) {
    TXT(extension = "txt", mimeType = "text/plain", displayLabel = "TXT"),
    PDF(extension = "pdf", mimeType = "application/pdf", displayLabel = "PDF")
}

object ChatHistoryExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_HORIZONTAL = 34f
    private const val MARGIN_TOP = 38f
    private const val MARGIN_BOTTOM = 42f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_HORIZONTAL * 2f)

    fun suggestFileName(roomName: String, format: ExportFormat): String {
        val cleaned = roomName
            .trim()
            .replace(Regex("[^\\p{L}\\p{N}_\\- ]"), "")
            .replace(Regex("\\s+"), "_")
            .take(36)
            .ifBlank { "chat_room" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "RawjChat_${cleaned}_$stamp.${format.extension}"
    }

    fun writeExportToUri(
        context: Context,
        outputUri: Uri,
        format: ExportFormat,
        room: ChatRoom,
        messages: List<ChatMessage>,
        senderProfiles: Map<String, UserAccount>
    ): Result<Int> {
        return runCatching {
            val stream = context.contentResolver.openOutputStream(outputUri)
                ?: throw IllegalStateException("تعذر فتح مسار الحفظ المحدد على الجهاز")
            stream.use { output ->
                when (format) {
                    ExportFormat.TXT -> {
                        val content = buildPlainTextHistory(room, messages, senderProfiles)
                        output.write(content.toByteArray(Charsets.UTF_8))
                        output.flush()
                    }
                    ExportFormat.PDF -> {
                        writePdfHistory(output, room, messages, senderProfiles)
                    }
                }
            }
            messages.size
        }
    }

    fun buildPlainTextHistory(
        room: ChatRoom,
        messages: List<ChatMessage>,
        senderProfiles: Map<String, UserAccount>
    ): String {
        val dateFormatter = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
        val exportedAt = dateFormatter.format(Date())
        val visibilityLabel = if (room.roomVisibility == RoomVisibility.PRIVATE) "خاصة" else "عامة"

        return buildString {
            appendLine("==================================================")
            appendLine("روج شات - تصدير سجل المحادثة")
            appendLine("الغرفة: ${room.name}")
            if (room.topic.isNotBlank()) {
                appendLine("الموضوع: ${room.topic}")
            }
            appendLine("النوع: $visibilityLabel | المالك: @${room.ownerHandle} | الأعضاء: ${room.memberCount}")
            appendLine("تاريخ التصدير: $exportedAt")
            appendLine("إجمالي الرسائل: ${messages.size}")
            appendLine("==================================================")
            appendLine()

            if (messages.isEmpty()) {
                appendLine("لا توجد رسائل في سجل هذه الغرفة.")
                return@buildString
            }

            messages.forEach { msg ->
                val senderProfile = senderProfiles[msg.senderId]
                val senderName = senderProfile?.displayName?.takeIf { it.isNotBlank() }
                    ?: msg.senderDisplayName.ifBlank { "@${msg.senderHandle}" }
                val senderHandle = senderProfile?.handle?.takeIf { it.isNotBlank() }
                    ?: msg.senderHandle
                val timestamp = msg.createdAt?.toDate()?.let { dateFormatter.format(it) } ?: "--/--/-- --:--"
                val editedTag = if (msg.edited) " (معدلة)" else ""

                appendLine("[$timestamp] $senderName (@$senderHandle)$editedTag:")

                msg.replyTo?.let { rq ->
                    val quoteAuthor = rq.senderDisplayName.ifBlank { "@${rq.senderHandle}" }
                    val quoteBody = rq.text.ifBlank {
                        when (rq.mediaType) {
                            MediaType.IMAGE.wireValue -> "[صورة مرفقة]"
                            MediaType.VIDEO.wireValue -> "[مقطع فيديو]"
                            MediaType.AUDIO.wireValue -> "[رسالة صوتية]"
                            MediaType.DOCUMENT.wireValue -> "[مستند مرفق]"
                            MediaType.GIF.wireValue -> "[صورة متحركة GIF]"
                            else -> "[رسالة]"
                        }
                    }
                    appendLine("  ↪ رد على $quoteAuthor: $quoteBody")
                }

                if (msg.text.isNotBlank()) {
                    msg.text.lines().forEach { line ->
                        appendLine("  $line")
                    }
                }

                when (msg.parsedMediaType) {
                    MediaType.IMAGE -> {
                        val sizePart = msg.mediaSizeLabel.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                        val urlPart = msg.mediaUrl.takeIf { it.isNotBlank() }?.let { " - $it" } ?: ""
                        appendLine("  [صورة مرفقة$sizePart]$urlPart")
                    }
                    MediaType.VIDEO -> {
                        val sizePart = msg.mediaSizeLabel.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                        appendLine("  [مقطع فيديو$sizePart]")
                    }
                    MediaType.AUDIO -> {
                        val sizePart = msg.mediaSizeLabel.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                        val urlPart = msg.mediaUrl.takeIf { it.isNotBlank() }?.let { " - $it" } ?: ""
                        appendLine("  [رسالة صوتية$sizePart]$urlPart")
                    }
                    MediaType.DOCUMENT -> {
                        val namePart = msg.fileName.ifBlank { "مستند مرفق" }
                        val sizePart = msg.mediaSizeLabel.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                        val urlPart = msg.mediaUrl.takeIf { it.isNotBlank() }?.let { " - $it" } ?: ""
                        appendLine("  [مستند: $namePart$sizePart]$urlPart")
                    }
                    MediaType.GIF -> {
                        val sizePart = msg.mediaSizeLabel.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                        val urlPart = msg.mediaUrl.takeIf { it.isNotBlank() }?.let { " - $it" } ?: ""
                        appendLine("  [صورة متحركة GIF$sizePart]$urlPart")
                    }
                    MediaType.NONE -> Unit
                }

                msg.linkPreview?.takeIf { it.url.isNotBlank() }?.let { lp ->
                    val titlePart = lp.title.takeIf { it.isNotBlank() }?.let { "$it - " } ?: ""
                    appendLine("  [معاينة رابط]: $titlePart${lp.url}")
                }

                if (msg.reactions.isNotEmpty()) {
                    val grouped = msg.reactions.values
                        .groupingBy { it }
                        .eachCount()
                        .entries
                        .joinToString("  ") { (emoji, count) -> "$emoji $count" }
                    appendLine("  [التفاعلات]: $grouped")
                }

                appendLine()
            }
        }
    }

    private fun writePdfHistory(
        outputStream: java.io.OutputStream,
        room: ChatRoom,
        messages: List<ChatMessage>,
        senderProfiles: Map<String, UserAccount>
    ) {
        val dateFormatter = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
        val exportedAt = dateFormatter.format(Date())
        val visibilityLabel = if (room.roomVisibility == RoomVisibility.PRIVATE) "خاصة" else "عامة"

        val accentColor = runCatching {
            Color.parseColor(room.accentColor.ifBlank { "#00796B" })
        }.getOrDefault(Color.parseColor("#00796B"))

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 255, 255, 255)
            textSize = 10.5f
        }
        val senderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 9.5f
        }
        val replyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
            textSize = 9.5f
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 11f
        }
        val attachmentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0369A1")
            textSize = 9.5f
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 9f
            textAlign = Paint.Align.CENTER
        }
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.FILL
        }

        val document = PdfDocument()
        var pageNumber = 1
        var currentPage = document.startPage(
            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        )
        var canvas = currentPage.canvas
        var cursorY = MARGIN_TOP
        val maxContentY = PAGE_HEIGHT - MARGIN_BOTTOM

        fun drawFooter(targetCanvas: Canvas, number: Int) {
            targetCanvas.drawText(
                "صفحة $number  •  روج شات",
                PAGE_WIDTH / 2f,
                PAGE_HEIGHT - 18f,
                footerPaint
            )
        }

        fun startNextPage() {
            drawFooter(canvas, pageNumber)
            document.finishPage(currentPage)
            pageNumber += 1
            currentPage = document.startPage(
                PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            )
            canvas = currentPage.canvas
            cursorY = MARGIN_TOP
        }

        try {
            // Document Header Card
            val headerTitleLayout = createRtlLayout(
                text = "سجل محادثة: ${room.name}",
                paint = titlePaint,
                width = (CONTENT_WIDTH - 24f).toInt(),
                forceRtl = true
            )
            val metaLine = buildString {
                append("النوع: $visibilityLabel  •  المالك: @${room.ownerHandle}  •  الأعضاء: ${room.memberCount}")
                if (room.topic.isNotBlank()) {
                    append("\nالموضوع: ${room.topic}")
                }
                append("\nتاريخ التصدير: $exportedAt  •  إجمالي الرسائل: ${messages.size}")
            }
            val headerMetaLayout = createRtlLayout(
                text = metaLine,
                paint = subtitlePaint,
                width = (CONTENT_WIDTH - 24f).toInt(),
                forceRtl = true
            )
            val headerHeight = 20f + headerTitleLayout.height + 6f + headerMetaLayout.height + 16f
            val headerRect = RectF(MARGIN_HORIZONTAL, cursorY, PAGE_WIDTH - MARGIN_HORIZONTAL, cursorY + headerHeight)
            canvas.drawRoundRect(headerRect, 12f, 12f, headerBgPaint)

            var headerY = cursorY + 14f
            drawLayoutAt(canvas, headerTitleLayout, MARGIN_HORIZONTAL + 12f, headerY)
            headerY += headerTitleLayout.height + 6f
            drawLayoutAt(canvas, headerMetaLayout, MARGIN_HORIZONTAL + 12f, headerY)
            cursorY += headerHeight + 14f

            if (messages.isEmpty()) {
                val emptyLayout = createRtlLayout(
                    text = "لا توجد رسائل في سجل هذه الغرفة.",
                    paint = metaPaint,
                    width = CONTENT_WIDTH.toInt(),
                    forceRtl = true
                )
                drawLayoutAt(canvas, emptyLayout, MARGIN_HORIZONTAL, cursorY)
            } else {
                val innerWidth = (CONTENT_WIDTH - 20f).toInt()
                messages.forEach { msg ->
                    val senderProfile = senderProfiles[msg.senderId]
                    val senderName = senderProfile?.displayName?.takeIf { it.isNotBlank() }
                        ?: msg.senderDisplayName.ifBlank { "@${msg.senderHandle}" }
                    val senderHandle = senderProfile?.handle?.takeIf { it.isNotBlank() }
                        ?: msg.senderHandle
                    val timestamp = msg.createdAt?.toDate()?.let { dateFormatter.format(it) } ?: "--/--/-- --:--"
                    val editedSuffix = if (msg.edited) "  •  معدلة" else ""

                    val senderLayout = createRtlLayout(
                        text = "$senderName (@$senderHandle)",
                        paint = senderPaint,
                        width = innerWidth,
                        forceRtl = true
                    )
                    val timeLayout = createRtlLayout(
                        text = "$timestamp$editedSuffix",
                        paint = metaPaint,
                        width = innerWidth,
                        forceRtl = true
                    )
                    val replyLayout = msg.replyTo?.let { rq ->
                        val quoteAuthor = rq.senderDisplayName.ifBlank { "@${rq.senderHandle}" }
                        val quoteBody = rq.text.ifBlank {
                            when (rq.mediaType) {
                                MediaType.IMAGE.wireValue -> "[صورة مرفقة]"
                                MediaType.VIDEO.wireValue -> "[مقطع فيديو]"
                                MediaType.AUDIO.wireValue -> "[رسالة صوتية]"
                                MediaType.DOCUMENT.wireValue -> "[مستند مرفق]"
                                MediaType.GIF.wireValue -> "[صورة متحركة GIF]"
                                else -> "[رسالة]"
                            }
                        }
                        createRtlLayout(
                            text = "↪ رد على $quoteAuthor: $quoteBody",
                            paint = replyPaint,
                            width = innerWidth,
                            forceRtl = true
                        )
                    }
                    val bodyLayout = msg.text.takeIf { it.isNotBlank() }?.let { text ->
                        createRtlLayout(
                            text = text,
                            paint = bodyPaint,
                            width = innerWidth,
                            forceRtl = false
                        )
                    }

                    val extraLines = buildList {
                        when (msg.parsedMediaType) {
                            MediaType.IMAGE -> {
                                val sizePart = msg.mediaSizeLabel.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                                val urlPart = msg.mediaUrl.takeIf { it.isNotBlank() }?.let { "\n$it" } ?: ""
                                add("صورة مرفقة$sizePart$urlPart")
                            }
                            MediaType.VIDEO -> {
                                val sizePart = msg.mediaSizeLabel.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                                add("مقطع فيديو$sizePart")
                            }
                            MediaType.AUDIO -> {
                                val sizePart = msg.mediaSizeLabel.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                                val urlPart = msg.mediaUrl.takeIf { it.isNotBlank() }?.let { "\n$it" } ?: ""
                                add("رسالة صوتية$sizePart$urlPart")
                            }
                            MediaType.DOCUMENT -> {
                                val namePart = msg.fileName.ifBlank { "مستند مرفق" }
                                val sizePart = msg.mediaSizeLabel.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                                val urlPart = msg.mediaUrl.takeIf { it.isNotBlank() }?.let { "\n$it" } ?: ""
                                add("مستند: $namePart$sizePart$urlPart")
                            }
                            MediaType.GIF -> {
                                val sizePart = msg.mediaSizeLabel.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                                val urlPart = msg.mediaUrl.takeIf { it.isNotBlank() }?.let { "\n$it" } ?: ""
                                add("صورة متحركة GIF$sizePart$urlPart")
                            }
                            MediaType.NONE -> Unit
                        }
                        msg.linkPreview?.takeIf { it.url.isNotBlank() }?.let { lp ->
                            val titlePart = lp.title.takeIf { it.isNotBlank() }?.let { "$it — " } ?: ""
                            add("رابط: $titlePart${lp.url}")
                        }
                        if (msg.reactions.isNotEmpty()) {
                            val grouped = msg.reactions.values
                                .groupingBy { it }
                                .eachCount()
                                .entries
                                .joinToString("  ") { (emoji, count) -> "$emoji $count" }
                            add("التفاعلات: $grouped")
                        }
                    }
                    val extraLayout = if (extraLines.isNotEmpty()) {
                        createRtlLayout(
                            text = extraLines.joinToString("\n"),
                            paint = attachmentPaint,
                            width = innerWidth,
                            forceRtl = true
                        )
                    } else {
                        null
                    }

                    val blockPaddingV = 10f
                    var totalBlockHeight = blockPaddingV * 2f + senderLayout.height + 2f + timeLayout.height
                    if (replyLayout != null) totalBlockHeight += 4f + replyLayout.height
                    if (bodyLayout != null) totalBlockHeight += 5f + bodyLayout.height
                    if (extraLayout != null) totalBlockHeight += 5f + extraLayout.height

                    val maxSinglePageHeight = maxContentY - MARGIN_TOP
                    if (totalBlockHeight <= maxSinglePageHeight) {
                        if (cursorY + totalBlockHeight > maxContentY) {
                            startNextPage()
                        }
                        val cardRect = RectF(
                            MARGIN_HORIZONTAL,
                            cursorY,
                            PAGE_WIDTH - MARGIN_HORIZONTAL,
                            cursorY + totalBlockHeight
                        )
                        canvas.drawRoundRect(cardRect, 8f, 8f, cardPaint)
                        canvas.drawRoundRect(cardRect, 8f, 8f, cardBorderPaint)

                        var y = cursorY + blockPaddingV
                        val x = MARGIN_HORIZONTAL + 10f
                        drawLayoutAt(canvas, senderLayout, x, y)
                        y += senderLayout.height + 2f
                        drawLayoutAt(canvas, timeLayout, x, y)
                        y += timeLayout.height
                        if (replyLayout != null) {
                            y += 4f
                            drawLayoutAt(canvas, replyLayout, x, y)
                            y += replyLayout.height
                        }
                        if (bodyLayout != null) {
                            y += 5f
                            drawLayoutAt(canvas, bodyLayout, x, y)
                            y += bodyLayout.height
                        }
                        if (extraLayout != null) {
                            y += 5f
                            drawLayoutAt(canvas, extraLayout, x, y)
                        }
                        cursorY += totalBlockHeight + 8f
                    } else {
                        // Paginate very long messages line-by-line so nothing is clipped
                        val headerSegmentHeight = 16f + senderLayout.height + timeLayout.height +
                            (replyLayout?.height ?: 0)
                        if (cursorY + headerSegmentHeight > maxContentY) {
                            startNextPage()
                        }
                        val x = MARGIN_HORIZONTAL + 10f
                        drawLayoutAt(canvas, senderLayout, x, cursorY)
                        cursorY += senderLayout.height + 2f
                        drawLayoutAt(canvas, timeLayout, x, cursorY)
                        cursorY += timeLayout.height + 4f
                        if (replyLayout != null) {
                            drawLayoutAt(canvas, replyLayout, x, cursorY)
                            cursorY += replyLayout.height + 4f
                        }
                        if (bodyLayout != null) {
                            val textSource = bodyLayout.text
                            for (lineIdx in 0 until bodyLayout.lineCount) {
                                val lineHeight = (bodyLayout.getLineBottom(lineIdx) - bodyLayout.getLineTop(lineIdx)).toFloat()
                                if (cursorY + lineHeight > maxContentY) {
                                    startNextPage()
                                }
                                val start = bodyLayout.getLineStart(lineIdx)
                                val end = bodyLayout.getLineEnd(lineIdx)
                                val lineText = textSource.subSequence(start, end)
                                val singleLineLayout = createRtlLayout(
                                    text = lineText,
                                    paint = bodyPaint,
                                    width = innerWidth,
                                    forceRtl = false
                                )
                                drawLayoutAt(canvas, singleLineLayout, x, cursorY)
                                cursorY += lineHeight
                            }
                            cursorY += 4f
                        }
                        if (extraLayout != null) {
                            if (cursorY + extraLayout.height > maxContentY) {
                                startNextPage()
                            }
                            drawLayoutAt(canvas, extraLayout, x, cursorY)
                            cursorY += extraLayout.height
                        }
                        cursorY += 10f
                    }
                }
            }

            drawFooter(canvas, pageNumber)
            document.finishPage(currentPage)
            document.writeTo(outputStream)
            outputStream.flush()
        } finally {
            document.close()
        }
    }

    private fun createRtlLayout(
        text: CharSequence,
        paint: TextPaint,
        width: Int,
        forceRtl: Boolean
    ): StaticLayout {
        val safeWidth = width.coerceAtLeast(60)
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(
                if (forceRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.FIRSTSTRONG_RTL
            )
            .setLineSpacing(2f, 1.08f)
            .setIncludePad(false)
            .build()
    }

    private fun drawLayoutAt(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
