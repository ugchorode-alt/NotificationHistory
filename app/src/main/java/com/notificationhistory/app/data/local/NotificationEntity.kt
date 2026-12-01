package com.notificationhistory.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notifications",
    indices = [
        Index(value = ["eventAt"]),
        Index(value = ["packageName"]),
        Index(value = ["eventType"]),
        Index(value = ["notificationKey"]),
        Index(value = ["isPinned"])
    ]
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true)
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
    val actionTitles: String? = null,
    val isOngoing: Boolean,
    val isGroupSummary: Boolean,
    @ColumnInfo(defaultValue = "0")
    val isPinned: Boolean = false,
    val eventType: String,
    val removalReason: String?,
    val postedAt: Long,
    val eventAt: Long,
    val contentHash: String
)

@Fts4(contentEntity = NotificationEntity::class)
@Entity(tableName = "notifications_fts")
data class NotificationFtsEntity(
    val appName: String,
    val title: String,
    val text: String,
    val bigText: String,
    val conversationTitle: String?,
    val packageName: String
)

data class AppSummaryTuple(
    val packageName: String,
    val appName: String,
    val totalCount: Int,
    val latestEventAt: Long
)

data class EventTypeCountTuple(
    val eventType: String,
    val totalCount: Int
)
