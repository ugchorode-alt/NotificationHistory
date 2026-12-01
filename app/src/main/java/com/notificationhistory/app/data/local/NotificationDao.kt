package com.notificationhistory.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {

    @Query(
        """
        SELECT n.* FROM notifications AS n
        WHERE n.eventType != 'DISMISSED'
          AND (:packageName IS NULL OR n.packageName = :packageName)
          AND (:filterByEventTypes = 0 OR n.eventType IN (:eventTypes))
          AND (:hideOngoing = 0 OR n.isOngoing = 0)
          AND (:pinnedOnly = 0 OR n.isPinned = 1)
          AND (:startMillis IS NULL OR n.eventAt >= :startMillis)
          AND (:endMillis IS NULL OR n.eventAt <= :endMillis)
          AND (
            :hasFtsQuery = 0
            OR n.id IN (SELECT rowid FROM notifications_fts WHERE notifications_fts MATCH :ftsQuery)
          )
        ORDER BY n.eventAt DESC, n.id DESC
        LIMIT :limit
        """
    )
    fun observeFiltered(
        hasFtsQuery: Int,
        ftsQuery: String,
        packageName: String?,
        filterByEventTypes: Int,
        eventTypes: List<String>,
        hideOngoing: Int,
        pinnedOnly: Int,
        startMillis: Long?,
        endMillis: Long?,
        limit: Int
    ): Flow<List<NotificationEntity>>

    @Query(
        """
        SELECT packageName, appName, COUNT(*) AS totalCount, MAX(eventAt) AS latestEventAt
        FROM notifications
        WHERE eventType != 'DISMISSED'
        GROUP BY packageName
        ORDER BY totalCount DESC, latestEventAt DESC
        """
    )
    fun observeAppSummaries(): Flow<List<AppSummaryTuple>>

    @Query("SELECT * FROM notifications WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<NotificationEntity?>

    @Query(
        """
        SELECT * FROM notifications
        WHERE notificationKey = :notificationKey
          AND eventType != 'DISMISSED'
        ORDER BY eventAt ASC, id ASC
        """
    )
    fun observeLifecycleByKey(notificationKey: String): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE eventType != 'DISMISSED'")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM notifications WHERE isPinned = 1 AND eventType != 'DISMISSED'")
    fun observePinnedCount(): Flow<Int>

    @Query(
        """
        SELECT eventType, COUNT(*) AS totalCount
        FROM notifications
        WHERE eventType != 'DISMISSED'
        GROUP BY eventType
        """
    )
    fun observeEventTypeCounts(): Flow<List<EventTypeCountTuple>>

    @Query("SELECT eventAt FROM notifications WHERE eventAt >= :sinceMillis AND eventType != 'DISMISSED' ORDER BY eventAt ASC")
    fun observeEventTimestampsSince(sinceMillis: Long): Flow<List<Long>>

    @Query(
        """
        SELECT * FROM notifications
        WHERE notificationKey = :notificationKey
        ORDER BY eventAt DESC, id DESC
        LIMIT 1
        """
    )
    suspend fun findLatestByKey(notificationKey: String): NotificationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: NotificationEntity): Long

    @Query("UPDATE notifications SET isPinned = NOT isPinned WHERE id = :id")
    suspend fun togglePinned(id: Long)

    @Query("DELETE FROM notifications WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM notifications WHERE isPinned = 0 AND eventAt < :cutoffMillis")
    suspend fun deleteUnpinnedOlderThan(cutoffMillis: Long): Int

    @Query("DELETE FROM notifications WHERE isPinned = 0")
    suspend fun deleteAllUnpinned()

    @Query("DELETE FROM notifications")
    suspend fun deleteAll()
}
