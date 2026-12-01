package com.notificationhistory.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.notificationhistory.app.domain.export.NotificationExportFormatter
import com.notificationhistory.app.domain.model.AppFilterMode
import com.notificationhistory.app.domain.model.AppSummary
import com.notificationhistory.app.domain.model.DateRangeFilter
import com.notificationhistory.app.domain.model.DateRangePreset
import com.notificationhistory.app.domain.model.NotificationEventType
import com.notificationhistory.app.domain.model.NotificationFilter
import com.notificationhistory.app.domain.model.NotificationRecord
import com.notificationhistory.app.domain.model.TrackingSettings
import com.notificationhistory.app.domain.repository.SettingsRepository
import com.notificationhistory.app.domain.usecase.ClearNotificationHistoryUseCase
import com.notificationhistory.app.domain.usecase.ClearUnpinnedHistoryUseCase
import com.notificationhistory.app.domain.usecase.DeleteNotificationRecordUseCase
import com.notificationhistory.app.domain.usecase.ObserveAppSummariesUseCase
import com.notificationhistory.app.domain.usecase.ObserveNotificationDetailUseCase
import com.notificationhistory.app.domain.usecase.ObserveNotificationHistoryUseCase
import com.notificationhistory.app.domain.usecase.ObserveNotificationLifecycleUseCase
import com.notificationhistory.app.domain.usecase.TogglePinNotificationUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class ExportFormat {
    CSV,
    JSON
}

data class HeadingGroup(
    val groupId: String,
    val packageName: String,
    val appName: String,
    val heading: String,
    val latestRecord: NotificationRecord,
    val records: List<NotificationRecord>
) {
    val hasPinned: Boolean
        get() = records.any { it.isPinned }
}

data class DaySection(
    val title: String,
    val groups: List<HeadingGroup>
) {
    val totalCount: Int
        get() = groups.sumOf { it.records.size }
}

data class HistoryUiState(
    val searchQuery: String = "",
    val selectedPackageName: String? = null,
    val selectedEventTypes: Set<NotificationEventType> = emptySet(),
    val dateRange: DateRangeFilter = DateRangeFilter(),
    val hideOngoing: Boolean = false,
    val pinnedOnly: Boolean = false,
    val canLoadMore: Boolean = false,
    val appFilterMode: AppFilterMode = AppFilterMode.BLOCKLIST,
    val filteredPackages: Set<String> = emptySet(),
    val sections: List<DaySection> = emptyList(),
    val expandedGroupIds: Set<String> = emptySet(),
    val apps: List<AppSummary> = emptyList(),
    val selectedRecord: NotificationRecord? = null,
    val selectedLifecycle: List<NotificationRecord> = emptyList(),
    val hasNotificationAccess: Boolean = false,
    val isLoading: Boolean = true,
    val totalVisibleCount: Int = 0
) {
    val hasActiveFilters: Boolean
        get() = searchQuery.isNotBlank() ||
            selectedPackageName != null ||
            selectedEventTypes.isNotEmpty() ||
            dateRange.preset != DateRangePreset.ALL ||
            pinnedOnly ||
            hideOngoing
}

sealed interface HistoryEvent {
    data class SearchQueryChanged(val query: String) : HistoryEvent
    data class AppFilterSelected(val packageName: String?) : HistoryEvent
    data class EventTypeToggled(val eventType: NotificationEventType?) : HistoryEvent
    data class DatePresetSelected(val preset: DateRangePreset) : HistoryEvent
    data class CustomDateRangeSelected(val startMillis: Long, val endMillis: Long) : HistoryEvent
    data object HideOngoingToggled : HistoryEvent
    data object PinnedOnlyToggled : HistoryEvent
    data class ToggleHeadingGroup(val groupId: String) : HistoryEvent
    data object LoadMore : HistoryEvent
    data class TogglePin(val id: Long) : HistoryEvent
    data class ToggleAppMute(val packageName: String) : HistoryEvent
    data object ResetFilters : HistoryEvent
    data class RecordSelected(val record: NotificationRecord?) : HistoryEvent
    data class DeleteRecord(val id: Long) : HistoryEvent
    data object ClearUnpinnedHistory : HistoryEvent
    data object ClearAllHistory : HistoryEvent
    data class NotificationAccessUpdated(val enabled: Boolean) : HistoryEvent
}

private data class FilterInputs(
    val rawQuery: String,
    val packageName: String?,
    val eventTypes: Set<NotificationEventType>,
    val dateRange: DateRangeFilter,
    val pinnedOnly: Boolean
)

private data class MetaSnapshot(
    val detail: NotificationRecord?,
    val lifecycle: List<NotificationRecord>,
    val accessEnabled: Boolean,
    val settings: TrackingSettings,
    val limit: Int,
    val expandedGroupIds: Set<String>
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val observeHistory: ObserveNotificationHistoryUseCase,
    observeAppSummaries: ObserveAppSummariesUseCase,
    private val observeDetail: ObserveNotificationDetailUseCase,
    private val observeLifecycle: ObserveNotificationLifecycleUseCase,
    private val togglePinUseCase: TogglePinNotificationUseCase,
    private val deleteRecordUseCase: DeleteNotificationRecordUseCase,
    private val clearUnpinnedUseCase: ClearUnpinnedHistoryUseCase,
    private val clearHistoryUseCase: ClearNotificationHistoryUseCase,
    private val settingsRepository: SettingsRepository,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val nowProvider: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedPackageName = MutableStateFlow<String?>(null)
    private val selectedEventTypes = MutableStateFlow<Set<NotificationEventType>>(emptySet())
    private val dateRange = MutableStateFlow(DateRangeFilter())
    private val pinnedOnly = MutableStateFlow(false)
    private val pageLimit = MutableStateFlow(NotificationFilter.DEFAULT_PAGE_SIZE)
    private val expandedGroupIds = MutableStateFlow<Set<String>>(emptySet())
    private val selectedRecordAnchor = MutableStateFlow<NotificationRecord?>(null)
    private val hasNotificationAccess = MutableStateFlow(false)

    private val debouncedQuery = searchQuery
        .debounce(200)
        .distinctUntilChanged()

    private val queryCriteria = combine(
        debouncedQuery,
        selectedPackageName,
        selectedEventTypes,
        dateRange,
        pinnedOnly
    ) { query, pkg, types, range, pinned ->
        FilterInputs(query, pkg, types, range, pinned)
    }

    private val activeFilter = combine(
        queryCriteria,
        settingsRepository.settings,
        pageLimit
    ) { criteria, settings, limit ->
        NotificationFilter(
            query = criteria.rawQuery,
            packageName = criteria.packageName,
            eventTypes = criteria.eventTypes,
            dateRange = criteria.dateRange,
            hideOngoing = settings.hideOngoingInFeed,
            pinnedOnly = criteria.pinnedOnly,
            limit = limit
        )
    }

    private val recordsFlow = activeFilter
        .flatMapLatest { filter -> observeHistory(filter) }

    private val selectedRecordFlow = selectedRecordAnchor
        .flatMapLatest { anchor ->
            if (anchor == null) flowOf(null) else observeDetail(anchor.id)
        }

    private val selectedLifecycleFlow = selectedRecordAnchor
        .flatMapLatest { anchor ->
            if (anchor == null) flowOf(emptyList()) else observeLifecycle(anchor.notificationKey)
        }

    private val filterInputsFlow = combine(
        searchQuery,
        selectedPackageName,
        selectedEventTypes,
        dateRange,
        pinnedOnly
    ) { query, pkg, types, range, pinned ->
        FilterInputs(query, pkg, types, range, pinned)
    }

    private val selectionMetaFlow = combine(
        selectedRecordFlow,
        selectedLifecycleFlow,
        hasNotificationAccess,
        settingsRepository.settings
    ) { detail, lifecycle, accessEnabled, settings ->
        listOf(detail, lifecycle, accessEnabled, settings)
    }

    private val metaFlow = combine(
        selectionMetaFlow,
        pageLimit,
        expandedGroupIds
    ) { base, limit, expanded ->
        @Suppress("UNCHECKED_CAST")
        MetaSnapshot(
            detail = base[0] as NotificationRecord?,
            lifecycle = base[1] as List<NotificationRecord>,
            accessEnabled = base[2] as Boolean,
            settings = base[3] as TrackingSettings,
            limit = limit,
            expandedGroupIds = expanded
        )
    }

    val uiState: StateFlow<HistoryUiState> = combine(
        filterInputsFlow,
        recordsFlow,
        observeAppSummaries(),
        metaFlow
    ) { inputs, records, apps, meta ->
        HistoryUiState(
            searchQuery = inputs.rawQuery,
            selectedPackageName = inputs.packageName,
            selectedEventTypes = inputs.eventTypes,
            dateRange = inputs.dateRange,
            hideOngoing = meta.settings.hideOngoingInFeed,
            pinnedOnly = inputs.pinnedOnly,
            canLoadMore = records.size >= meta.limit,
            appFilterMode = meta.settings.appFilterMode,
            filteredPackages = meta.settings.filteredPackages,
            sections = groupRecordsByDayAndHeading(records),
            expandedGroupIds = meta.expandedGroupIds,
            apps = apps,
            selectedRecord = meta.detail,
            selectedLifecycle = meta.lifecycle,
            hasNotificationAccess = meta.accessEnabled,
            isLoading = false,
            totalVisibleCount = records.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState()
    )

    fun buildExportContent(format: ExportFormat): String {
        val records = uiState.value.sections.flatMap { section ->
            section.groups.flatMap { it.records }
        }
        return when (format) {
            ExportFormat.CSV -> NotificationExportFormatter.toCsv(records, zoneId)
            ExportFormat.JSON -> NotificationExportFormatter.toJson(records, zoneId)
        }
    }

    fun onEvent(event: HistoryEvent) {
        when (event) {
            is HistoryEvent.SearchQueryChanged -> {
                searchQuery.value = event.query
                pageLimit.value = NotificationFilter.DEFAULT_PAGE_SIZE
            }
            is HistoryEvent.AppFilterSelected -> {
                selectedPackageName.value = event.packageName
                pageLimit.value = NotificationFilter.DEFAULT_PAGE_SIZE
            }
            is HistoryEvent.EventTypeToggled -> {
                if (event.eventType == null) {
                    selectedEventTypes.value = emptySet()
                } else {
                    selectedEventTypes.update { current ->
                        if (event.eventType in current) current - event.eventType else current + event.eventType
                    }
                }
                pageLimit.value = NotificationFilter.DEFAULT_PAGE_SIZE
            }
            is HistoryEvent.DatePresetSelected -> {
                if (event.preset != DateRangePreset.CUSTOM) {
                    dateRange.value = DateRangeFilter(preset = event.preset)
                    pageLimit.value = NotificationFilter.DEFAULT_PAGE_SIZE
                }
            }
            is HistoryEvent.CustomDateRangeSelected -> {
                dateRange.value = DateRangeFilter(
                    preset = DateRangePreset.CUSTOM,
                    customStartMillis = event.startMillis,
                    customEndMillis = event.endMillis
                )
                pageLimit.value = NotificationFilter.DEFAULT_PAGE_SIZE
            }
            HistoryEvent.HideOngoingToggled -> {
                val current = settingsRepository.settings.value.hideOngoingInFeed
                settingsRepository.setHideOngoingInFeed(!current)
            }
            HistoryEvent.PinnedOnlyToggled -> {
                pinnedOnly.update { !it }
                pageLimit.value = NotificationFilter.DEFAULT_PAGE_SIZE
            }
            is HistoryEvent.ToggleHeadingGroup -> {
                expandedGroupIds.update { current ->
                    if (event.groupId in current) current - event.groupId else current + event.groupId
                }
            }
            HistoryEvent.LoadMore -> {
                pageLimit.update { it + NotificationFilter.DEFAULT_PAGE_SIZE }
            }
            is HistoryEvent.TogglePin -> {
                viewModelScope.launch {
                    togglePinUseCase(event.id)
                }
            }
            is HistoryEvent.ToggleAppMute -> {
                settingsRepository.toggleFilteredPackage(event.packageName)
            }
            HistoryEvent.ResetFilters -> {
                searchQuery.value = ""
                selectedPackageName.value = null
                selectedEventTypes.value = emptySet()
                dateRange.value = DateRangeFilter()
                pinnedOnly.value = false
                settingsRepository.setHideOngoingInFeed(false)
                pageLimit.value = NotificationFilter.DEFAULT_PAGE_SIZE
            }
            is HistoryEvent.RecordSelected -> {
                selectedRecordAnchor.value = event.record
            }
            is HistoryEvent.DeleteRecord -> {
                viewModelScope.launch {
                    deleteRecordUseCase(event.id)
                    if (selectedRecordAnchor.value?.id == event.id) {
                        selectedRecordAnchor.value = null
                    }
                }
            }
            HistoryEvent.ClearUnpinnedHistory -> {
                viewModelScope.launch {
                    clearUnpinnedUseCase()
                    if (uiState.value.selectedRecord?.isPinned != true) {
                        selectedRecordAnchor.value = null
                    }
                }
            }
            HistoryEvent.ClearAllHistory -> {
                viewModelScope.launch {
                    clearHistoryUseCase()
                    selectedRecordAnchor.value = null
                }
            }
            is HistoryEvent.NotificationAccessUpdated -> {
                hasNotificationAccess.value = event.enabled
            }
        }
    }

    private fun groupRecordsByDayAndHeading(records: List<NotificationRecord>): List<DaySection> {
        if (records.isEmpty()) return emptyList()
        val today = Instant.ofEpochMilli(nowProvider()).atZone(zoneId).toLocalDate()
        val yesterday = today.minusDays(1)
        val formatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())

        return records
            .groupBy { record ->
                Instant.ofEpochMilli(record.eventAt).atZone(zoneId).toLocalDate()
            }
            .entries
            .sortedByDescending { it.key }
            .map { (date, dayItems) ->
                val dayTitle = when (date) {
                    today -> "Today"
                    yesterday -> "Yesterday"
                    else -> date.format(formatter)
                }
                val groups = dayItems
                    .groupBy { item -> item.packageName to resolveHeading(item) }
                    .entries
                    .map { (keyPair, groupedItems) ->
                        val sortedItems = groupedItems.sortedByDescending { it.eventAt }
                        val latest = sortedItems.first()
                        HeadingGroup(
                            groupId = "$date|${keyPair.first}|${keyPair.second}",
                            packageName = keyPair.first,
                            appName = latest.appName,
                            heading = keyPair.second,
                            latestRecord = latest,
                            records = sortedItems
                        )
                    }
                    .sortedByDescending { it.latestRecord.eventAt }

                DaySection(title = dayTitle, groups = groups)
            }
    }

    private fun resolveHeading(record: NotificationRecord): String =
        record.title.trim()
            .ifBlank { record.conversationTitle?.trim().orEmpty() }
            .ifBlank { record.appName }

    class Factory(
        private val observeHistory: ObserveNotificationHistoryUseCase,
        private val observeAppSummaries: ObserveAppSummariesUseCase,
        private val observeDetail: ObserveNotificationDetailUseCase,
        private val observeLifecycle: ObserveNotificationLifecycleUseCase,
        private val togglePinUseCase: TogglePinNotificationUseCase,
        private val deleteRecordUseCase: DeleteNotificationRecordUseCase,
        private val clearUnpinnedUseCase: ClearUnpinnedHistoryUseCase,
        private val clearHistoryUseCase: ClearNotificationHistoryUseCase,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HistoryViewModel(
                observeHistory = observeHistory,
                observeAppSummaries = observeAppSummaries,
                observeDetail = observeDetail,
                observeLifecycle = observeLifecycle,
                togglePinUseCase = togglePinUseCase,
                deleteRecordUseCase = deleteRecordUseCase,
                clearUnpinnedUseCase = clearUnpinnedUseCase,
                clearHistoryUseCase = clearHistoryUseCase,
                settingsRepository = settingsRepository
            ) as T
        }
    }
}
