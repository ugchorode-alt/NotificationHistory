package com.notificationhistory.app.domain.usecase

import com.notificationhistory.app.domain.model.AppFilterMode
import com.notificationhistory.app.domain.model.AppSummary
import com.notificationhistory.app.domain.model.EventTypeCount
import com.notificationhistory.app.domain.model.NotificationFilter
import com.notificationhistory.app.domain.model.NotificationRecord
import com.notificationhistory.app.domain.model.RemovalReason
import com.notificationhistory.app.domain.model.TrackingSettings
import com.notificationhistory.app.domain.repository.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShouldTrackNotificationUseCaseTest {

    private val shouldTrack = ShouldTrackNotificationUseCase()

    @Test
    fun `blocklist allows unlisted packages and rejects blocked packages`() {
        val settings = TrackingSettings(
            appFilterMode = AppFilterMode.BLOCKLIST,
            filteredPackages = setOf("com.noisy.app")
        )

        assertTrue(shouldTrack("com.chat.app", isOngoing = false, settings = settings))
        assertFalse(shouldTrack("com.noisy.app", isOngoing = false, settings = settings))
    }

    @Test
    fun `allowlist only allows explicitly selected packages`() {
        val settings = TrackingSettings(
            appFilterMode = AppFilterMode.ALLOWLIST,
            filteredPackages = setOf("com.chat.app")
        )

        assertTrue(shouldTrack("com.chat.app", isOngoing = false, settings = settings))
        assertFalse(shouldTrack("com.other.app", isOngoing = false, settings = settings))
    }

    @Test
    fun `ignoreOngoingNotifications rejects ongoing notifications even for allowed apps`() {
        val settings = TrackingSettings(
            appFilterMode = AppFilterMode.BLOCKLIST,
            filteredPackages = emptySet(),
            ignoreOngoingNotifications = true
        )

        assertFalse(shouldTrack("com.music.player", isOngoing = true, settings = settings))
        assertTrue(shouldTrack("com.music.player", isOngoing = false, settings = settings))
    }

    @Test
    fun `posted and removed use cases skip blocked or ignored ongoing notifications`() = runTest {
        val repo = RecordingRepo()
        var currentSettings = TrackingSettings(
            appFilterMode = AppFilterMode.BLOCKLIST,
            filteredPackages = setOf("com.blocked"),
            ignoreOngoingNotifications = true
        )

        val recordPosted = RecordNotificationPostedUseCase(
            repository = repo,
            settingsProvider = { currentSettings }
        )
        val recordRemoved = RecordNotificationRemovedUseCase(
            repository = repo,
            settingsProvider = { currentSettings }
        )

        assertFalse(recordPosted(payload(pkg = "com.blocked", isOngoing = false)))
        assertFalse(recordPosted(payload(pkg = "com.allowed", isOngoing = true)))
        assertFalse(recordRemoved(payload(pkg = "com.blocked", isOngoing = false), RemovalReason.SWIPED_OR_CLEARED))

        assertTrue(recordPosted(payload(pkg = "com.allowed", isOngoing = false)))
        assertEquals(1, repo.count)
    }

    private fun payload(pkg: String, isOngoing: Boolean) = IncomingNotificationPayload(
        notificationKey = "0|$pkg|1|null|1000",
        packageName = pkg,
        appName = pkg,
        title = "Title",
        text = "Body",
        bigText = "",
        subText = "",
        channelId = "default",
        category = null,
        groupKey = null,
        isOngoing = isOngoing,
        isGroupSummary = false,
        postedAt = 1000L,
        eventAt = 1000L
    )

    private class RecordingRepo : NotificationRepository {
        private val list = MutableStateFlow<List<NotificationRecord>>(emptyList())
        val count: Int get() = list.value.size

        override fun observeHistory(filter: NotificationFilter): Flow<List<NotificationRecord>> = list
        override fun observeAppSummaries(): Flow<List<AppSummary>> = list.map { emptyList() }
        override fun observeRecordById(id: Long): Flow<NotificationRecord?> = list.map { null }
        override fun observeLifecycleByKey(notificationKey: String): Flow<List<NotificationRecord>> = list.map { emptyList() }
        override fun observeTotalCount(): Flow<Int> = list.map { it.size }
        override fun observePinnedCount(): Flow<Int> = list.map { 0 }
        override fun observeEventTypeCounts(): Flow<List<EventTypeCount>> = list.map { emptyList() }
        override fun observeEventTimestampsSince(sinceMillis: Long): Flow<List<Long>> = list.map { emptyList() }
        override suspend fun findLatestByKey(notificationKey: String): NotificationRecord? =
            list.value.lastOrNull { it.notificationKey == notificationKey }
        override suspend fun insertRecord(record: NotificationRecord): Long {
            list.value = list.value + record.copy(id = list.value.size + 1L)
            return list.value.size.toLong()
        }
        override suspend fun togglePinned(id: Long) {}
        override suspend fun deleteRecord(id: Long) {}
        override suspend fun deleteUnpinnedOlderThan(cutoffMillis: Long): Int = 0
        override suspend fun clearUnpinned() {}
        override suspend fun clearAll() { list.value = emptyList() }
    }
}
