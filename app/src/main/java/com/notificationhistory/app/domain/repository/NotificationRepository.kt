package com.notificationhistory.app.domain.repository

import com.notificationhistory.app.domain.model.AppSummary
import com.notificationhistory.app.domain.model.EventTypeCount
import com.notificationhistory.app.domain.model.NotificationFilter
import com.notificationhistory.app.domain.model.NotificationRecord
import kotlinx.coroutines.flow.Flow

interface NotificationRepository {
    fun observeHistory(filter: NotificationFilter): Flow<List<NotificationRecord>>
    fun observeAppSummaries(): Flow<List<AppSummary>>
    fun observeRecordById(id: Long): Flow<NotificationRecord?>
    fun observeLifecycleByKey(notificationKey: String): Flow<List<NotificationRecord>>
    fun observeTotalCount(): Flow<Int>
    fun observePinnedCount(): Flow<Int>
    fun observeEventTypeCounts(): Flow<List<EventTypeCount>>
    fun observeEventTimestampsSince(sinceMillis: Long): Flow<List<Long>>
    suspend fun findLatestByKey(notificationKey: String): NotificationRecord?
    suspend fun insertRecord(record: NotificationRecord): Long
    suspend fun togglePinned(id: Long)
    suspend fun deleteRecord(id: Long)
    suspend fun deleteUnpinnedOlderThan(cutoffMillis: Long): Int
    suspend fun clearUnpinned()
    suspend fun clearAll()
}
