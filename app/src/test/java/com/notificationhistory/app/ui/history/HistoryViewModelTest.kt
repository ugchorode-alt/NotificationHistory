package com.notificationhistory.app.ui.history

import com.notificationhistory.app.domain.model.AppFilterMode
import com.notificationhistory.app.domain.model.AppSummary
import com.notificationhistory.app.domain.model.DateRangePreset
import com.notificationhistory.app.domain.model.EventTypeCount
import com.notificationhistory.app.domain.model.NotificationEventType
import com.notificationhistory.app.domain.model.NotificationFilter
import com.notificationhistory.app.domain.model.NotificationRecord
import com.notificationhistory.app.domain.model.RetentionPolicy
import com.notificationhistory.app.domain.model.TrackingSettings
import com.notificationhistory.app.domain.repository.NotificationRepository
import com.notificationhistory.app.domain.repository.SettingsRepository
import com.notificationhistory.app.domain.usecase.ClearNotificationHistoryUseCase
import com.notificationhistory.app.domain.usecase.ClearUnpinnedHistoryUseCase
import com.notificationhistory.app.domain.usecase.DeleteNotificationRecordUseCase
import com.notificationhistory.app.domain.usecase.ObserveAppSummariesUseCase
import com.notificationhistory.app.domain.usecase.ObserveNotificationDetailUseCase
import com.notificationhistory.app.domain.usecase.ObserveNotificationHistoryUseCase
import com.notificationhistory.app.domain.usecase.ObserveNotificationLifecycleUseCase
import com.notificationhistory.app.domain.usecase.TogglePinNotificationUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val utc = ZoneId.of("UTC")
    private val todayNoon = LocalDate.of(2026, 12, 10).atTime(12, 0).atZone(utc).toInstant().toEpochMilli()
    private val yesterdayNoon = LocalDate.of(2026, 12, 9).atTime(12, 0).atZone(utc).toInstant().toEpochMilli()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `search, app filter, and event type filter narrow visible sections`() = runTest(testDispatcher) {
        val repo = FakeHistoryRepository(
            listOf(
                record(1L, "com.whatsapp", "WhatsApp", "Alice", "Lunch?", NotificationEventType.POSTED, todayNoon),
                record(2L, "com.whatsapp", "WhatsApp", "Alice", "Lunch?", NotificationEventType.DELETED, todayNoon + 1000L),
                record(3L, "com.gmail", "Gmail", "Flight Ticket", "Confirmed", NotificationEventType.POSTED, yesterdayNoon)
            )
        )
        val viewModel = createViewModel(repo)

        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.totalVisibleCount)
        assertEquals(listOf("Today", "Yesterday"), viewModel.uiState.value.sections.map { it.title })
        // Today has 2 notifications under heading "Alice" grouped into 1 HeadingGroup
        val todayGroups = viewModel.uiState.value.sections.first().groups
        assertEquals(1, todayGroups.size)
        assertEquals("Alice", todayGroups.first().heading)
        assertEquals(2, todayGroups.first().records.size)

        viewModel.onEvent(HistoryEvent.ToggleHeadingGroup(todayGroups.first().groupId))
        advanceUntilIdle()
        assertTrue(todayGroups.first().groupId in viewModel.uiState.value.expandedGroupIds)

        viewModel.onEvent(HistoryEvent.SearchQueryChanged("Flight"))
        advanceTimeBy(300)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.totalVisibleCount)
        assertEquals("Gmail", viewModel.uiState.value.sections.first().groups.first().appName)

        viewModel.onEvent(HistoryEvent.ResetFilters)
        advanceTimeBy(300)
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.totalVisibleCount)

        viewModel.onEvent(HistoryEvent.EventTypeToggled(NotificationEventType.DELETED))
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.totalVisibleCount)
        assertEquals(
            NotificationEventType.DELETED,
            viewModel.uiState.value.sections.first().groups.first().latestRecord.eventType
        )

        viewModel.onEvent(HistoryEvent.DatePresetSelected(DateRangePreset.TODAY))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.hasActiveFilters)

        collectJob.cancel()
    }

    @Test
    fun `hide ongoing toggle and mute app update settings and visible records`() = runTest(testDispatcher) {
        val repo = FakeHistoryRepository(
            listOf(
                record(1L, "com.whatsapp", "WhatsApp", "Alice", "Hi", NotificationEventType.POSTED, todayNoon, isOngoing = false),
                record(2L, "com.spotify", "Spotify", "Now Playing", "Track", NotificationEventType.POSTED, todayNoon, isOngoing = true)
            )
        )
        val settingsRepo = FakeSettingsRepository()
        val viewModel = createViewModel(repo, settingsRepo)
        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.totalVisibleCount)
        assertFalse(viewModel.uiState.value.hideOngoing)

        viewModel.onEvent(HistoryEvent.HideOngoingToggled)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.hideOngoing)
        assertEquals(1, viewModel.uiState.value.totalVisibleCount)
        assertEquals("com.whatsapp", viewModel.uiState.value.sections.first().groups.first().packageName)

        viewModel.onEvent(HistoryEvent.ToggleAppMute("com.spotify"))
        advanceUntilIdle()
        assertTrue("com.spotify" in viewModel.uiState.value.filteredPackages)

        collectJob.cancel()
    }

    @Test
    fun `pin, clear unpinned, lifecycle selection, and export work cleanly`() = runTest(testDispatcher) {
        val sharedKey = "0|com.whatsapp|1|null|1000"
        val first = record(1L, "com.whatsapp", "WhatsApp", "OTP", "Code 1234", NotificationEventType.POSTED, todayNoon, key = sharedKey)
        val second = record(2L, "com.whatsapp", "WhatsApp", "OTP", "Code 1234", NotificationEventType.DELETED, todayNoon + 5000L, key = sharedKey)
        val other = record(3L, "com.gmail", "Gmail", "Promo", "Sale", NotificationEventType.POSTED, todayNoon + 1000L)
        val repo = FakeHistoryRepository(listOf(first, second, other))
        val viewModel = createViewModel(repo)
        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onEvent(HistoryEvent.RecordSelected(first))
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.selectedLifecycle.size)

        viewModel.onEvent(HistoryEvent.TogglePin(1L))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.selectedRecord?.isPinned == true)

        viewModel.onEvent(HistoryEvent.PinnedOnlyToggled)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.totalVisibleCount)

        viewModel.onEvent(HistoryEvent.PinnedOnlyToggled)
        viewModel.onEvent(HistoryEvent.ClearUnpinnedHistory)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.totalVisibleCount)
        assertEquals(1L, viewModel.uiState.value.sections.first().groups.first().latestRecord.id)

        val csv = viewModel.buildExportContent(ExportFormat.CSV)
        val json = viewModel.buildExportContent(ExportFormat.JSON)
        assertTrue(csv.contains("Code 1234"))
        assertTrue(json.contains("\"title\": \"OTP\""))

        viewModel.onEvent(HistoryEvent.ClearAllHistory)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.totalVisibleCount)

        collectJob.cancel()
    }

    private fun createViewModel(
        repo: NotificationRepository,
        settingsRepo: SettingsRepository = FakeSettingsRepository()
    ): HistoryViewModel =
        HistoryViewModel(
            observeHistory = ObserveNotificationHistoryUseCase(repo),
            observeAppSummaries = ObserveAppSummariesUseCase(repo),
            observeDetail = ObserveNotificationDetailUseCase(repo),
            observeLifecycle = ObserveNotificationLifecycleUseCase(repo),
            togglePinUseCase = TogglePinNotificationUseCase(repo),
            deleteRecordUseCase = DeleteNotificationRecordUseCase(repo),
            clearUnpinnedUseCase = ClearUnpinnedHistoryUseCase(repo),
            clearHistoryUseCase = ClearNotificationHistoryUseCase(repo),
            settingsRepository = settingsRepo,
            zoneId = utc,
            nowProvider = { todayNoon }
        )

    private fun record(
        id: Long,
        pkg: String,
        app: String,
        title: String,
        text: String,
        eventType: NotificationEventType,
        eventAt: Long,
        isOngoing: Boolean = false,
        key: String = "$id|$pkg"
    ) = NotificationRecord(
        id = id,
        notificationKey = key,
        packageName = pkg,
        appName = app,
        title = title,
        text = text,
        bigText = "",
        subText = "",
        channelId = null,
        category = null,
        groupKey = null,
        isOngoing = isOngoing,
        isGroupSummary = false,
        isPinned = false,
        eventType = eventType,
        postedAt = eventAt,
        eventAt = eventAt,
        contentHash = "$id"
    )

    private class FakeSettingsRepository : SettingsRepository {
        private val _settings = MutableStateFlow(TrackingSettings())
        override val settings: StateFlow<TrackingSettings> = _settings

        override fun setAppFilterMode(mode: AppFilterMode) {
            _settings.update { it.copy(appFilterMode = mode) }
        }

        override fun toggleFilteredPackage(packageName: String) {
            _settings.update {
                val updated = if (packageName in it.filteredPackages) {
                    it.filteredPackages - packageName
                } else {
                    it.filteredPackages + packageName
                }
                it.copy(filteredPackages = updated)
            }
        }

        override fun setFilteredPackages(packages: Set<String>) {
            _settings.update { it.copy(filteredPackages = packages) }
        }

        override fun setIgnoreOngoingNotifications(enabled: Boolean) {
            _settings.update { it.copy(ignoreOngoingNotifications = enabled) }
        }

        override fun setHideOngoingInFeed(enabled: Boolean) {
            _settings.update { it.copy(hideOngoingInFeed = enabled) }
        }

        override fun setBiometricLockEnabled(enabled: Boolean) {
            _settings.update { it.copy(biometricLockEnabled = enabled) }
        }

        override fun setScreenPrivacyEnabled(enabled: Boolean) {
            _settings.update { it.copy(screenPrivacyEnabled = enabled) }
        }

        override fun setRetentionPolicy(policy: RetentionPolicy) {
            _settings.update { it.copy(retentionPolicy = policy) }
        }
    }

    private class FakeHistoryRepository(initial: List<NotificationRecord>) : NotificationRepository {
        private val items = MutableStateFlow(initial)

        override fun observeHistory(filter: NotificationFilter): Flow<List<NotificationRecord>> =
            items.map { list ->
                val q = filter.query.trim().lowercase()
                list.filter { record ->
                    val matchesPkg = filter.packageName == null || record.packageName == filter.packageName
                    val matchesType = filter.eventTypes.isEmpty() || record.eventType in filter.eventTypes
                    val matchesOngoing = !filter.hideOngoing || !record.isOngoing
                    val matchesPinned = !filter.pinnedOnly || record.isPinned
                    val matchesQuery = q.isEmpty() ||
                        record.appName.lowercase().contains(q) ||
                        record.title.lowercase().contains(q) ||
                        record.text.lowercase().contains(q)
                    matchesPkg && matchesType && matchesOngoing && matchesPinned && matchesQuery
                }.sortedByDescending { it.eventAt }.take(filter.limit)
            }

        override fun observeAppSummaries(): Flow<List<AppSummary>> =
            items.map { list ->
                list.groupBy { it.packageName }.map { (pkg, group) ->
                    AppSummary(
                        packageName = pkg,
                        appName = group.first().appName,
                        totalCount = group.size,
                        latestEventAt = group.maxOf { it.eventAt }
                    )
                }
            }

        override fun observeRecordById(id: Long): Flow<NotificationRecord?> =
            items.map { list -> list.firstOrNull { it.id == id } }

        override fun observeLifecycleByKey(notificationKey: String): Flow<List<NotificationRecord>> =
            items.map { list ->
                list.filter { it.notificationKey == notificationKey }.sortedBy { it.eventAt }
            }

        override fun observeTotalCount(): Flow<Int> = items.map { it.size }

        override fun observePinnedCount(): Flow<Int> = items.map { list -> list.count { it.isPinned } }

        override fun observeEventTypeCounts(): Flow<List<EventTypeCount>> = items.map { emptyList() }

        override fun observeEventTimestampsSince(sinceMillis: Long): Flow<List<Long>> =
            items.map { list -> list.map { it.eventAt }.filter { it >= sinceMillis } }

        override suspend fun findLatestByKey(notificationKey: String): NotificationRecord? =
            items.value.lastOrNull { it.notificationKey == notificationKey }

        override suspend fun insertRecord(record: NotificationRecord): Long {
            items.value = items.value + record
            return record.id
        }

        override suspend fun togglePinned(id: Long) {
            items.update { list ->
                list.map { if (it.id == id) it.copy(isPinned = !it.isPinned) else it }
            }
        }

        override suspend fun deleteRecord(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun deleteUnpinnedOlderThan(cutoffMillis: Long): Int {
            val before = items.value.size
            items.update { list -> list.filter { it.isPinned || it.eventAt >= cutoffMillis } }
            return before - items.value.size
        }

        override suspend fun clearUnpinned() {
            items.update { list -> list.filter { it.isPinned } }
        }

        override suspend fun clearAll() {
            items.value = emptyList()
        }
    }
}
