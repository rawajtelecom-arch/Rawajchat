package com.example

import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.LinkPreview
import com.example.data.model.MediaType
import com.example.data.model.ReplyQuote
import com.example.data.model.UserAccount
import com.example.media.ChatHistoryExporter
import com.example.media.ExportFormat
import com.google.firebase.Timestamp
import java.util.Date
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatHistoryExporterTest {

    private fun sampleRoom(): ChatRoom = ChatRoom(
        id = "room_1",
        ownerId = "u1",
        ownerHandle = "saad",
        name = "غرفة التقنية",
        topic = "مناقشات البرمجة والأندرويد",
        visibility = "public",
        accentColor = "#00796B",
        memberUids = listOf("u1", "u2"),
        memberCount = 2
    )

    private fun sampleMessages(): List<ChatMessage> {
        val now = Date()
        return (1..3).map { index ->
            ChatMessage(
                id = "m_$index",
                roomId = "room_1",
                senderId = if (index % 2 == 0) "u2" else "u1",
                senderHandle = if (index % 2 == 0) "noura" else "saad",
                senderDisplayName = if (index % 2 == 0) "نورة" else "سعد",
                text = "رسالة تجريبية رقم $index باللغة العربية مع رابط https://developer.android.com",
                mediaType = if (index == 2) MediaType.IMAGE.wireValue else MediaType.NONE.wireValue,
                mediaSizeLabel = if (index == 2) "120 KB" else "",
                mediaUrl = if (index == 2) "https://example.com/photo.jpg" else "",
                reactions = if (index == 1) mapOf("u2" to "❤️") else emptyMap(),
                replyTo = if (index == 3) {
                    ReplyQuote(
                        messageId = "m_1",
                        senderId = "u1",
                        senderHandle = "saad",
                        senderDisplayName = "سعد",
                        text = "رسالة تجريبية رقم 1"
                    )
                } else null,
                linkPreview = if (index == 1) {
                    LinkPreview(
                        url = "https://developer.android.com",
                        title = "Android Developers"
                    )
                } else null,
                edited = index == 1,
                createdAt = Timestamp(Date(now.time + index * 60_000L))
            )
        }
    }

    @Test
    fun `buildPlainTextHistory formats Arabic chat history with metadata and attachments`() {
        val room = sampleRoom()
        val messages = sampleMessages()
        val profiles = mapOf(
            "u1" to UserAccount(userId = "u1", handle = "saad", displayName = "سعد المحمد")
        )

        val content = ChatHistoryExporter.buildPlainTextHistory(
            room = room,
            messages = messages,
            senderProfiles = profiles
        )

        assertTrue(content.contains("غرفة التقنية"))
        assertTrue(content.contains("سعد المحمد (@saad) (معدلة)"))
        assertTrue(content.contains("↪ رد على سعد"))
        assertTrue(content.contains("Android Developers"))
        assertTrue(content.contains("[التفاعلات]: ❤️ 1"))
        assertTrue(content.contains("https://example.com/photo.jpg"))
    }

    @Test
    fun `suggestFileName produces sanitized filename with requested extension`() {
        val txtName = ChatHistoryExporter.suggestFileName("غرفة: التقنية / 1", ExportFormat.TXT)
        val pdfName = ChatHistoryExporter.suggestFileName("غرفة: التقنية / 1", ExportFormat.PDF)

        assertTrue(txtName.startsWith("RawjChat_"))
        assertTrue(txtName.endsWith(".txt"))
        assertTrue(!txtName.contains("/"))
        assertTrue(pdfName.endsWith(".pdf"))
    }
}
