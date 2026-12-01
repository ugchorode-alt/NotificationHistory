package com.notificationhistory.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class NotificationEventType {
    POSTED,
    UPDATED,
    DISMISSED,
    DELETED
}

enum class RemovalReason {
    CLICKED,
    SWIPED_OR_CLEARED,
    CANCELLED_BY_APP,
    GROUP_SUMMARY,
    CHANNEL_OR_APP_DISABLED,
    TIMEOUT,
    LISTENER_CANCEL,
    OTHER
}

data class NotificationRecord(
    val id: Long = 0L,
    val notificationKey: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val bigText: String,
    val subText: String,
    val channelId: String?,
    val category: String?,
    val groupKey: String?,
    val conversationTitle: String? = null,
    val actionTitles: List<String> = emptyList(),
    val isOngoing: Boolean,
    val isGroupSummary: Boolean,
    val isPinned: Boolean = false,
    val eventType: NotificationEventType,
    val removalReason: RemovalReason? = null,
    val postedAt: Long,
    val eventAt: Long,
    val contentHash: String
) {
    val displayBody: String
        get() = bigText.ifBlank { text }
}

data class AppSummary(
    val packageName: String,
    val appName: String,
    val totalCount: Int,
    val latestEventAt: Long
)

enum class DateRangePreset {
    ALL,
    TODAY,
    LAST_7_DAYS,
    LAST_30_DAYS,
    CUSTOM
}

data class DateRangeFilter(
    val preset: DateRangePreset = DateRangePreset.ALL,
    val customStartMillis: Long? = null,
    val customEndMillis: Long? = null
) {
    /**
     * Resolves inclusive [startMillis, endMillis] bounds for filtering.
     * Null bounds mean unbounded on that side.
     */
    fun resolveBounds(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long?, Long?> {
        val today: LocalDate = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return when (preset) {
            DateRangePreset.ALL -> null to null
            DateRangePreset.TODAY -> {
                val start = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
                start to nowMillis
            }
            DateRangePreset.LAST_7_DAYS -> {
                val start = today.minusDays(6).atStartOfDay(zoneId).toInstant().toEpochMilli()
                start to nowMillis
            }
            DateRangePreset.LAST_30_DAYS -> {
                val start = today.minusDays(29).atStartOfDay(zoneId).toInstant().toEpochMilli()
                start to nowMillis
            }
            DateRangePreset.CUSTOM -> {
                val start = customStartMillis?.let {
                    Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                        .atStartOfDay(zoneId).toInstant().toEpochMilli()
                }
                val end = customEndMillis?.let {
                    Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()
                        .plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
                }
                start to end
            }
        }
    }
}

data class NotificationFilter(
    val query: String = "",
    val packageName: String? = null,
    val eventTypes: Set<NotificationEventType> = emptySet(),
    val dateRange: DateRangeFilter = DateRangeFilter(),
    val hideOngoing: Boolean = false,
    val pinnedOnly: Boolean = false,
    val limit: Int = DEFAULT_PAGE_SIZE
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() ||
            packageName != null ||
            eventTypes.isNotEmpty() ||
            dateRange.preset != DateRangePreset.ALL ||
            hideOngoing ||
            pinnedOnly

    companion object {
        const val DEFAULT_PAGE_SIZE = 200
    }
}
