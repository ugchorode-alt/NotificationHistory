package com.notificationhistory.app.domain.model

data class EventTypeCount(
    val eventType: NotificationEventType,
    val count: Int
)

data class DailyCount(
    val dateLabel: String,
    val count: Int
)

data class NotificationAnalytics(
    val totalStored: Int = 0,
    val pinnedCount: Int = 0,
    val activeAppsCount: Int = 0,
    val eventCounts: List<EventTypeCount> = emptyList(),
    val topApps: List<AppSummary> = emptyList(),
    val dailyCounts: List<DailyCount> = emptyList()
)
