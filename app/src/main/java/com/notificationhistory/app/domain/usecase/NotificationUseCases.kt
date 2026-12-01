package com.notificationhistory.app.domain.usecase

import com.notificationhistory.app.domain.model.AppFilterMode
import com.notificationhistory.app.domain.model.AppSummary
import com.notificationhistory.app.domain.model.DailyCount
import com.notificationhistory.app.domain.model.NotificationAnalytics
import com.notificationhistory.app.domain.model.NotificationEventType
import com.notificationhistory.app.domain.model.NotificationFilter
import com.notificationhistory.app.domain.model.NotificationRecord
import com.notificationhistory.app.domain.model.RemovalReason
import com.notificationhistory.app.domain.model.TrackingSettings
import com.notificationhistory.app.domain.repository.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class ObserveNotificationHistoryUseCase(
    private val repository: NotificationRepository
) {
    operator fun invoke(filter: NotificationFilter): Flow<List<NotificationRecord>> =
        repository.observeHistory(filter)
}

class ObserveAppSummariesUseCase(
    private val repository: NotificationRepository
) {
    operator fun invoke(): Flow<List<AppSummary>> =
        repository.observeAppSummaries()
}

class ObserveNotificationDetailUseCase(
    private val repository: NotificationRepository
) {
    operator fun invoke(id: Long): Flow<NotificationRecord?> =
        repository.observeRecordById(id)
}

class DeleteNotificationRecordUseCase(
    private val repository: NotificationRepository
) {
    suspend operator fun invoke(id: Long) = repository.deleteRecord(id)
}

class ClearNotificationHistoryUseCase(
    private val repository: NotificationRepository
) {
    suspend operator fun invoke() = repository.clearAll()
}

class ClearUnpinnedHistoryUseCase(
    private val repository: NotificationRepository
) {
    suspend operator fun invoke() = repository.clearUnpinned()
}

class TogglePinNotificationUseCase(
    private val repository: NotificationRepository
) {
    suspend operator fun invoke(id: Long) = repository.togglePinned(id)
}

class ObserveNotificationLifecycleUseCase(
    private val repository: NotificationRepository
) {
    operator fun invoke(notificationKey: String): Flow<List<NotificationRecord>> =
        repository.observeLifecycleByKey(notificationKey)
}

class ObserveNotificationAnalyticsUseCase(
    private val repository: NotificationRepository,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val nowProvider: () -> Long = System::currentTimeMillis
) {
    operator fun invoke(): Flow<NotificationAnalytics> {
        val today = Instant.ofEpochMilli(nowProvider()).atZone(zoneId).toLocalDate()
        val startDate = today.minusDays(6)
        val sinceMillis = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val labelFormatter = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())

        return combine(
            repository.observeTotalCount(),
            repository.observePinnedCount(),
            repository.observeEventTypeCounts(),
            repository.observeAppSummaries(),
            repository.observeEventTimestampsSince(sinceMillis)
        ) { total, pinned, eventCounts, apps, timestamps ->
            val countsByDay = timestamps.groupingBy { ts ->
                Instant.ofEpochMilli(ts).atZone(zoneId).toLocalDate()
            }.eachCount()

            val dailyCounts = (0L..6L).map { offset ->
                val day = startDate.plusDays(offset)
                DailyCount(
                    dateLabel = day.format(labelFormatter),
                    count = countsByDay[day] ?: 0
                )
            }

            NotificationAnalytics(
                totalStored = total,
                pinnedCount = pinned,
                activeAppsCount = apps.size,
                eventCounts = eventCounts,
                topApps = apps.take(8),
                dailyCounts = dailyCounts
            )
        }
    }
}

sealed interface NotificationClassification {
    data class RecordAs(val eventType: NotificationEventType) : NotificationClassification
    data object Skip : NotificationClassification
}

data class IncomingNotificationPayload(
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
    val postedAt: Long,
    val eventAt: Long
)

class ClassifyNotificationUpdateUseCase {

    fun computeContentHash(
        title: String,
        text: String,
        bigText: String,
        subText: String
    ): String {
        val raw = listOf(title.trim(), text.trim(), bigText.trim(), subText.trim()).joinToString("\u0000")
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    operator fun invoke(
        payload: IncomingNotificationPayload,
        latestForKey: NotificationRecord?
    ): NotificationClassification {
        val hasContent = payload.title.isNotBlank() ||
            payload.text.isNotBlank() ||
            payload.bigText.isNotBlank() ||
            payload.subText.isNotBlank()

        // Skip empty ongoing/silent system placeholders and redundant group-summary shells without text
        if (!hasContent && (payload.isOngoing || payload.isGroupSummary)) {
            return NotificationClassification.Skip
        }
        if (!hasContent) {
            return NotificationClassification.Skip
        }

        val incomingHash = computeContentHash(
            title = payload.title,
            text = payload.text,
            bigText = payload.bigText,
            subText = payload.subText
        )

        if (latestForKey == null) {
            return NotificationClassification.RecordAs(NotificationEventType.POSTED)
        }

        val isPreviouslyActive = latestForKey.eventType == NotificationEventType.POSTED ||
            latestForKey.eventType == NotificationEventType.UPDATED

        return when {
            !isPreviouslyActive -> NotificationClassification.RecordAs(NotificationEventType.POSTED)
            latestForKey.contentHash == incomingHash -> NotificationClassification.Skip
            else -> NotificationClassification.RecordAs(NotificationEventType.UPDATED)
        }
    }
}

class ShouldTrackNotificationUseCase {
    operator fun invoke(
        packageName: String,
        isOngoing: Boolean,
        settings: TrackingSettings
    ): Boolean {
        if (settings.ignoreOngoingNotifications && isOngoing) {
            return false
        }
        return when (settings.appFilterMode) {
            AppFilterMode.BLOCKLIST -> packageName !in settings.filteredPackages
            AppFilterMode.ALLOWLIST -> packageName in settings.filteredPackages
        }
    }
}

class RecordNotificationPostedUseCase(
    private val repository: NotificationRepository,
    private val classifier: ClassifyNotificationUpdateUseCase = ClassifyNotificationUpdateUseCase(),
    private val settingsProvider: () -> TrackingSettings = { TrackingSettings() },
    private val shouldTrack: ShouldTrackNotificationUseCase = ShouldTrackNotificationUseCase()
) {
    suspend operator fun invoke(payload: IncomingNotificationPayload): Boolean {
        if (!shouldTrack(payload.packageName, payload.isOngoing, settingsProvider())) {
            return false
        }
        val latest = repository.findLatestByKey(payload.notificationKey)
        val classification = classifier(payload, latest)
        if (classification !is NotificationClassification.RecordAs) {
            return false
        }
        val hash = classifier.computeContentHash(
            title = payload.title,
            text = payload.text,
            bigText = payload.bigText,
            subText = payload.subText
        )
        repository.insertRecord(
            NotificationRecord(
                notificationKey = payload.notificationKey,
                packageName = payload.packageName,
                appName = payload.appName,
                title = payload.title,
                text = payload.text,
                bigText = payload.bigText,
                subText = payload.subText,
                channelId = payload.channelId,
                category = payload.category,
                groupKey = payload.groupKey,
                conversationTitle = payload.conversationTitle,
                actionTitles = payload.actionTitles,
                isOngoing = payload.isOngoing,
                isGroupSummary = payload.isGroupSummary,
                isPinned = false,
                eventType = classification.eventType,
                removalReason = null,
                postedAt = payload.postedAt,
                eventAt = payload.eventAt,
                contentHash = hash
            )
        )
        return true
    }
}

class RecordNotificationRemovedUseCase(
    private val repository: NotificationRepository,
    private val classifier: ClassifyNotificationUpdateUseCase = ClassifyNotificationUpdateUseCase(),
    private val settingsProvider: () -> TrackingSettings = { TrackingSettings() },
    private val shouldTrack: ShouldTrackNotificationUseCase = ShouldTrackNotificationUseCase()
) {
    suspend operator fun invoke(
        payload: IncomingNotificationPayload,
        removalReason: RemovalReason
    ): Boolean {
        if (!shouldTrack(payload.packageName, payload.isOngoing, settingsProvider())) {
            return false
        }
        val latest = repository.findLatestByKey(payload.notificationKey)
        val resolvedTitle = payload.title.ifBlank { latest?.title.orEmpty() }
        val resolvedText = payload.text.ifBlank { latest?.text.orEmpty() }
        val resolvedBigText = payload.bigText.ifBlank { latest?.bigText.orEmpty() }
        val resolvedSubText = payload.subText.ifBlank { latest?.subText.orEmpty() }

        val hasAnyContent = resolvedTitle.isNotBlank() ||
            resolvedText.isNotBlank() ||
            resolvedBigText.isNotBlank() ||
            resolvedSubText.isNotBlank()
        if (!hasAnyContent) {
            return false
        }

        // Avoid recording duplicate removal for the same key if already marked dismissed/deleted
        if (latest != null &&
            (latest.eventType == NotificationEventType.DISMISSED ||
                latest.eventType == NotificationEventType.DELETED) &&
            latest.postedAt == payload.postedAt
        ) {
            return false
        }

        val eventType = when (removalReason) {
            RemovalReason.CANCELLED_BY_APP,
            RemovalReason.GROUP_SUMMARY,
            RemovalReason.CHANNEL_OR_APP_DISABLED,
            RemovalReason.TIMEOUT -> NotificationEventType.DELETED
            RemovalReason.CLICKED,
            RemovalReason.SWIPED_OR_CLEARED,
            RemovalReason.LISTENER_CANCEL,
            RemovalReason.OTHER -> NotificationEventType.DISMISSED
        }

        val hash = classifier.computeContentHash(
            title = resolvedTitle,
            text = resolvedText,
            bigText = resolvedBigText,
            subText = resolvedSubText
        )

        repository.insertRecord(
            NotificationRecord(
                notificationKey = payload.notificationKey,
                packageName = payload.packageName,
                appName = payload.appName.ifBlank { latest?.appName ?: payload.packageName },
                title = resolvedTitle,
                text = resolvedText,
                bigText = resolvedBigText,
                subText = resolvedSubText,
                channelId = payload.channelId ?: latest?.channelId,
                category = payload.category ?: latest?.category,
                groupKey = payload.groupKey ?: latest?.groupKey,
                conversationTitle = payload.conversationTitle ?: latest?.conversationTitle,
                actionTitles = payload.actionTitles.ifEmpty { latest?.actionTitles.orEmpty() },
                isOngoing = payload.isOngoing,
                isGroupSummary = payload.isGroupSummary,
                isPinned = false,
                eventType = eventType,
                removalReason = removalReason,
                postedAt = payload.postedAt,
                eventAt = payload.eventAt,
                contentHash = hash
            )
        )
        return true
    }
}
