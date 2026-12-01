package com.notificationhistory.app.data.mapper

import com.notificationhistory.app.data.local.AppSummaryTuple
import com.notificationhistory.app.data.local.EventTypeCountTuple
import com.notificationhistory.app.data.local.NotificationEntity
import com.notificationhistory.app.domain.model.AppSummary
import com.notificationhistory.app.domain.model.EventTypeCount
import com.notificationhistory.app.domain.model.NotificationEventType
import com.notificationhistory.app.domain.model.NotificationRecord
import com.notificationhistory.app.domain.model.RemovalReason

private const val ACTION_DELIMITER = "\u001F"

fun NotificationEntity.toDomain(): NotificationRecord = NotificationRecord(
    id = id,
    notificationKey = notificationKey,
    packageName = packageName,
    appName = appName,
    title = title,
    text = text,
    bigText = bigText,
    subText = subText,
    channelId = channelId,
    category = category,
    groupKey = groupKey,
    conversationTitle = conversationTitle,
    actionTitles = actionTitles
        ?.split(ACTION_DELIMITER)
        ?.filter { it.isNotBlank() }
        .orEmpty(),
    isOngoing = isOngoing,
    isGroupSummary = isGroupSummary,
    isPinned = isPinned,
    eventType = runCatching { NotificationEventType.valueOf(eventType) }
        .getOrDefault(NotificationEventType.POSTED),
    removalReason = removalReason?.let { raw ->
        runCatching { RemovalReason.valueOf(raw) }.getOrNull()
    },
    postedAt = postedAt,
    eventAt = eventAt,
    contentHash = contentHash
)

fun NotificationRecord.toEntity(): NotificationEntity = NotificationEntity(
    id = id,
    notificationKey = notificationKey,
    packageName = packageName,
    appName = appName,
    title = title,
    text = text,
    bigText = bigText,
    subText = subText,
    channelId = channelId,
    category = category,
    groupKey = groupKey,
    conversationTitle = conversationTitle,
    actionTitles = actionTitles
        .filter { it.isNotBlank() }
        .takeIf { it.isNotEmpty() }
        ?.joinToString(ACTION_DELIMITER),
    isOngoing = isOngoing,
    isGroupSummary = isGroupSummary,
    isPinned = isPinned,
    eventType = eventType.name,
    removalReason = removalReason?.name,
    postedAt = postedAt,
    eventAt = eventAt,
    contentHash = contentHash
)

fun AppSummaryTuple.toDomain(): AppSummary = AppSummary(
    packageName = packageName,
    appName = appName,
    totalCount = totalCount,
    latestEventAt = latestEventAt
)

fun EventTypeCountTuple.toDomain(): EventTypeCount = EventTypeCount(
    eventType = runCatching { NotificationEventType.valueOf(eventType) }
        .getOrDefault(NotificationEventType.POSTED),
    count = totalCount
)
