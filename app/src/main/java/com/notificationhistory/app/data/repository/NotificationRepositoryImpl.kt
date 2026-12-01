package com.notificationhistory.app.data.repository

import com.notificationhistory.app.data.local.NotificationDao
import com.notificationhistory.app.data.mapper.toDomain
import com.notificationhistory.app.data.mapper.toEntity
import com.notificationhistory.app.domain.model.AppSummary
import com.notificationhistory.app.domain.model.EventTypeCount
import com.notificationhistory.app.domain.model.NotificationFilter
import com.notificationhistory.app.domain.model.NotificationRecord
import com.notificationhistory.app.domain.repository.NotificationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class NotificationRepositoryImpl(
    private val dao: NotificationDao
) : NotificationRepository {

    override fun observeHistory(filter: NotificationFilter): Flow<List<NotificationRecord>> {
        val ftsQuery = buildFtsPrefixQuery(filter.query)
        val (startMillis, endMillis) = filter.dateRange.resolveBounds()
        val hasEventTypes = filter.eventTypes.isNotEmpty()
        val eventTypeNames = if (hasEventTypes) {
            filter.eventTypes.map { it.name }
        } else {
            listOf("")
        }

        return dao.observeFiltered(
            hasFtsQuery = if (ftsQuery.isNotEmpty()) 1 else 0,
            ftsQuery = ftsQuery,
            packageName = filter.packageName,
            filterByEventTypes = if (hasEventTypes) 1 else 0,
            eventTypes = eventTypeNames,
            hideOngoing = if (filter.hideOngoing) 1 else 0,
            pinnedOnly = if (filter.pinnedOnly) 1 else 0,
            startMillis = startMillis,
            endMillis = endMillis,
            limit = filter.limit
        ).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeAppSummaries(): Flow<List<AppSummary>> =
        dao.observeAppSummaries().map { tuples ->
            tuples.map { it.toDomain() }
        }

    override fun observeRecordById(id: Long): Flow<NotificationRecord?> =
        dao.observeById(id).map { it?.toDomain() }

    override fun observeLifecycleByKey(notificationKey: String): Flow<List<NotificationRecord>> =
        dao.observeLifecycleByKey(notificationKey).map { entities ->
            entities.map { it.toDomain() }
        }

    override fun observeTotalCount(): Flow<Int> = dao.observeTotalCount()

    override fun observePinnedCount(): Flow<Int> = dao.observePinnedCount()

    override fun observeEventTypeCounts(): Flow<List<EventTypeCount>> =
        dao.observeEventTypeCounts().map { tuples ->
            tuples.map { it.toDomain() }
        }

    override fun observeEventTimestampsSince(sinceMillis: Long): Flow<List<Long>> =
        dao.observeEventTimestampsSince(sinceMillis)

    override suspend fun findLatestByKey(notificationKey: String): NotificationRecord? =
        dao.findLatestByKey(notificationKey)?.toDomain()

    override suspend fun insertRecord(record: NotificationRecord): Long =
        dao.insert(record.toEntity())

    override suspend fun togglePinned(id: Long) {
        dao.togglePinned(id)
    }

    override suspend fun deleteRecord(id: Long) {
        dao.deleteById(id)
    }

    override suspend fun deleteUnpinnedOlderThan(cutoffMillis: Long): Int =
        dao.deleteUnpinnedOlderThan(cutoffMillis)

    override suspend fun clearUnpinned() {
        dao.deleteAllUnpinned()
    }

    override suspend fun clearAll() {
        dao.deleteAll()
    }

    companion object {
        private val TOKEN_REGEX = Regex("[\\p{Alnum}_]+")

        fun buildFtsPrefixQuery(raw: String): String {
            val tokens = TOKEN_REGEX.findAll(raw.trim()).map { "${it.value}*" }.toList()
            return tokens.joinToString(" ")
        }
    }
}
