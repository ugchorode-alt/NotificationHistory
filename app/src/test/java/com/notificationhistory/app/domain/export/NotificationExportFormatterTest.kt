package com.notificationhistory.app.domain.export

import com.notificationhistory.app.domain.model.NotificationEventType
import com.notificationhistory.app.domain.model.NotificationRecord
import com.notificationhistory.app.domain.model.RemovalReason
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class NotificationExportFormatterTest {

    private val utc = ZoneId.of("UTC")

    @Test
    fun `toCsv properly escapes commas, quotes, and newlines`() {
        val record = sampleRecord(
            title = "Hello, \"World\"",
            text = "Line 1\nLine 2",
            actions = listOf("Reply", "Mark as read")
        )
        val csv = NotificationExportFormatter.toCsv(listOf(record), utc)

        assertTrue(csv.startsWith("id,eventType,removalReason,"))
        assertTrue(csv.contains("\"Hello, \"\"World\"\"\""))
        assertTrue(csv.contains("\"Line 1\nLine 2\""))
        assertTrue(csv.contains("Reply | Mark as read"))
    }

    @Test
    fun `toJson emits valid escaped strings, booleans, and nullables`() {
        val record = sampleRecord(
            title = "Quote \"here\" \\ path",
            text = "First\nSecond",
            actions = listOf("Reply")
        )
        val json = NotificationExportFormatter.toJson(listOf(record), utc)

        assertTrue(json.contains("\"title\": \"Quote \\\"here\\\" \\\\ path\""))
        assertTrue(json.contains("\"text\": \"First\\nSecond\""))
        assertTrue(json.contains("\"actionTitles\": [\"Reply\"]"))
        assertTrue(json.contains("\"isPinned\": true"))
        assertTrue(json.contains("\"removalReason\": \"CANCELLED_BY_APP\""))
    }

    private fun sampleRecord(
        title: String,
        text: String,
        actions: List<String>
    ) = NotificationRecord(
        id = 42L,
        notificationKey = "0|com.chat|1|null|1000",
        packageName = "com.chat",
        appName = "Chat",
        title = title,
        text = text,
        bigText = "",
        subText = "",
        channelId = "msg",
        category = "msg",
        groupKey = null,
        conversationTitle = "Team",
        actionTitles = actions,
        isOngoing = false,
        isGroupSummary = false,
        isPinned = true,
        eventType = NotificationEventType.DELETED,
        removalReason = RemovalReason.CANCELLED_BY_APP,
        postedAt = 1_700_000_000_000L,
        eventAt = 1_700_000_005_000L,
        contentHash = "abc"
    )
}
