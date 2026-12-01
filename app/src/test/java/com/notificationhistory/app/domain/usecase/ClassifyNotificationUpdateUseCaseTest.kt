package com.notificationhistory.app.domain.usecase

import com.notificationhistory.app.domain.model.AppSummary
import com.notificationhistory.app.domain.model.EventTypeCount
import com.notificationhistory.app.domain.model.NotificationEventType
import com.notificationhistory.app.domain.model.NotificationFilter
import com.notificationhistory.app.domain.model.NotificationRecord
import com.notificationhistory.app.domain.model.RemovalReason
import com.notificationhistory.app.domain.repository.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassifyNotificationUpdateUseCaseTest {

    private val classifier = ClassifyNotificationUpdateUseCase()

    @Test
    fun `first notification for key is classified as POSTED`() {
        val payload = samplePayload(title = "Alice", text = "Hey there")
        val result = classifier(payload, latestForKey = null)
        assertEquals(NotificationClassification.RecordAs(NotificationEventType.POSTED), result)
    }

    @Test
    fun `identical content for active key is skipped`() {
        val payload = samplePayload(title = "Alice", text = "Hey there")
        val existing = NotificationRecord(
            id = 1L,
            notificationKey = payload.notificationKey,
            packageName = payload.packageName,
            appName = payload.appName,
            title = "Alice",
            text = "Hey there",
            bigText = "",
            subText = "",
            channelId = "chat",
            category = null,
            groupKey = null,
            isOngoing = false,
            isGroupSummary = false,
            eventType = NotificationEventType.POSTED,
            postedAt = 1000L,
            eventAt = 1000L,
            contentHash = classifier.computeContentHash("Alice", "Hey there", "", "")
        )

        val result = classifier(payload, latestForKey = existing)
        assertEquals(NotificationClassification.Skip, result)
    }

    @Test
    fun `changed content for active key is classified as UPDATED`() {
        val payload = samplePayload(title = "Alice", text = "Hey there\nAre you free?")
        val existing = NotificationRecord(
            id = 1L,
            notificationKey = payload.notificationKey,
            packageName = payload.packageName,
            appName = payload.appName,
            title = "Alice",
            text = "Hey there",
            bigText = "",
            subText = "",
            channelId = "chat",
            category = null,
            groupKey = null,
            isOngoing = false,
            isGroupSummary = false,
            eventType = NotificationEventType.POSTED,
            postedAt = 1000L,
            eventAt = 1000L,
            contentHash = classifier.computeContentHash("Alice", "Hey there", "", "")
        )

        val result = classifier(payload, latestForKey = existing)
        assertEquals(NotificationClassification.RecordAs(NotificationEventType.UPDATED), result)
    }

    @Test
    fun `notification with new postedAt for same key is classified as POSTED`() {
        val payload = samplePayload(title = "Alice", text = "Hey there", postedAt = 2000L, eventAt = 2000L)
        val previous = NotificationRecord(
            id = 2L,
            notificationKey = payload.notificationKey,
            packageName = payload.packageName,
            appName = payload.appName,
            title = "Alice",
            text = "Hey there",
            bigText = "",
            subText = "",
            channelId = "chat",
            category = null,
            groupKey = null,
            isOngoing = false,
            isGroupSummary = false,
            eventType = NotificationEventType.POSTED,
            postedAt = 1000L,
            eventAt = 1000L,
            contentHash = classifier.computeContentHash("Alice", "Hey there", "", "")
        )

        val result = classifier(payload, latestForKey = previous)
        assertEquals(NotificationClassification.RecordAs(NotificationEventType.POSTED), result)
    }

    @Test
    fun `empty notification is skipped`() {
        val payload = samplePayload(title = "", text = "", bigText = "", isOngoing = true)
        assertEquals(NotificationClassification.Skip, classifier(payload, latestForKey = null))
    }

    @Test
    fun `removal maps app cancel to DELETED and ignores user swipe dismissal`() = runTest {
        val repo = InMemoryNotificationRepository()
        val recordPosted = RecordNotificationPostedUseCase(repo, classifier)
        val recordRemoved = RecordNotificationRemovedUseCase(repo, classifier)

        val posted = samplePayload(title = "Bob", text = "Secret message", postedAt = 100L, eventAt = 100L)
        assertTrue(recordPosted(posted))

        // User swipe / click dismissal is ignored (no clutter)
        val swiped = samplePayload(title = "Bob", text = "Secret message", postedAt = 100L, eventAt = 150L)
        assertFalse(recordRemoved(swiped, RemovalReason.SWIPED_OR_CLEARED))
        assertFalse(recordRemoved(swiped, RemovalReason.CLICKED))
        assertEquals(1, repo.allRecords().size)

        // App recall / cancellation is tracked as DELETED
        val appCancelled = samplePayload(title = "", text = "", postedAt = 100L, eventAt = 200L)
        assertTrue(recordRemoved(appCancelled, RemovalReason.CANCELLED_BY_APP))

        val records = repo.allRecords()
        assertEquals(2, records.size)
        assertEquals(NotificationEventType.DELETED, records[1].eventType)
        assertEquals("Bob", records[1].title)
        assertEquals("Secret message", records[1].text)

        // Duplicate deletion for same postedAt is ignored
        assertFalse(recordRemoved(appCancelled, RemovalReason.CANCELLED_BY_APP))
    }

    private fun samplePayload(
        key: String = "0|com.chat|1|null|1000",
        title: String = "Title",
        text: String = "Body",
        bigText: String = "",
        isOngoing: Boolean = false,
        postedAt: Long = 1000L,
        eventAt: Long = 1000L
    ) = IncomingNotificationPayload(
        notificationKey = key,
        packageName = "com.chat",
        appName = "Chat",
        title = title,
        text = text,
        bigText = bigText,
        subText = "",
        channelId = "messages",
        category = "msg",
        groupKey = null,
        isOngoing = isOngoing,
        isGroupSummary = false,
        postedAt = postedAt,
        eventAt = eventAt
    )

    private class InMemoryNotificationRepository : NotificationRepository {
        private val items = MutableStateFlow<List<NotificationRecord>>(emptyList())
        private var nextId = 1L

        fun allRecords(): List<NotificationRecord> = items.value

        override fun observeHistory(filter: NotificationFilter): Flow<List<NotificationRecord>> = items

        override fun observeAppSummaries(): Flow<List<AppSummary>> = items.map { emptyList() }

        override fun observeRecordById(id: Long): Flow<NotificationRecord?> =
            items.map { list -> list.firstOrNull { it.id == id } }

        override fun observeLifecycleByKey(notificationKey: String): Flow<List<NotificationRecord>> =
            items.map { list -> list.filter { it.notificationKey == notificationKey } }

        override fun observeTotalCount(): Flow<Int> = items.map { it.size }

        override fun observePinnedCount(): Flow<Int> = items.map { 0 }

        override fun observeEventTypeCounts(): Flow<List<EventTypeCount>> = items.map { emptyList() }

        override fun observeEventTimestampsSince(sinceMillis: Long): Flow<List<Long>> = items.map { emptyList() }

        override suspend fun findLatestByKey(notificationKey: String): NotificationRecord? =
            items.value.lastOrNull { it.notificationKey == notificationKey }

        override suspend fun insertRecord(record: NotificationRecord): Long {
            val id = nextId++
            items.value = items.value + record.copy(id = id)
            return id
        }

        override suspend fun togglePinned(id: Long) {}

        override suspend fun deleteRecord(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun deleteUnpinnedOlderThan(cutoffMillis: Long): Int = 0

        override suspend fun clearUnpinned() {}

        override suspend fun clearAll() {
            items.value = emptyList()
        }
    }
}
