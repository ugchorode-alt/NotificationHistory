package com.notificationhistory.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.notificationhistory.app.data.repository.NotificationRepositoryImpl
import com.notificationhistory.app.domain.model.NotificationEventType
import com.notificationhistory.app.domain.model.NotificationFilter
import com.notificationhistory.app.domain.model.NotificationRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationDaoInstrumentedTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: NotificationRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = NotificationRepositoryImpl(database.notificationDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun fts4SearchPinningRetentionAndLifecycleQueriesWorkEndToEnd() = runBlocking {
        val id1 = repository.insertRecord(
            sampleRecord(
                key = "k1",
                appName = "WhatsApp",
                title = "Alice",
                text = "Meeting at 4pm",
                conversation = "Product Sync",
                eventType = NotificationEventType.POSTED,
                eventAt = 1_000L
            )
        )
        repository.insertRecord(
            sampleRecord(
                key = "k1",
                appName = "WhatsApp",
                title = "Alice",
                text = "Meeting moved to 5pm",
                conversation = "Product Sync",
                eventType = NotificationEventType.UPDATED,
                eventAt = 2_000L
            )
        )
        val id3 = repository.insertRecord(
            sampleRecord(
                key = "k2",
                appName = "Bank",
                title = "OTP 998811",
                text = "Do not share",
                eventType = NotificationEventType.POSTED,
                eventAt = 3_000L
            )
        )

        // FTS4 search by conversationTitle & prefix
        val syncHits = repository.observeHistory(NotificationFilter(query = "Prod")).first()
        assertEquals(2, syncHits.size)

        val otpHits = repository.observeHistory(NotificationFilter(query = "9988")).first()
        assertEquals(1, otpHits.size)
        assertEquals(id3, otpHits.first().id)

        // Lifecycle chronological order
        val lifecycle = repository.observeLifecycleByKey("k1").first()
        assertEquals(
            listOf(NotificationEventType.POSTED, NotificationEventType.UPDATED),
            lifecycle.map { it.eventType }
        )

        // Pinning protects entry from retention & clearUnpinned
        repository.togglePinned(id3)
        val deletedOld = repository.deleteUnpinnedOlderThan(cutoffMillis = 2_500L)
        assertEquals(2, deletedOld)
        val remaining = repository.observeHistory(NotificationFilter()).first()
        assertEquals(1, remaining.size)
        assertEquals(id3, remaining.first().id)
        assertTrue(remaining.first().isPinned)

        // Clear unpinned leaves pinned intact, clearAll removes all
        repository.insertRecord(
            sampleRecord(
                key = "k3",
                appName = "News",
                title = "Breaking",
                text = "Headline",
                eventType = NotificationEventType.POSTED,
                eventAt = 4_000L
            )
        )
        repository.clearUnpinned()
        assertEquals(1, repository.observeTotalCount().first())
        assertEquals(id1.let { 1 }, repository.observePinnedCount().first())

        repository.clearAll()
        assertEquals(0, repository.observeTotalCount().first())
    }

    @Test
    fun migration1To2PreservesRowsAndRebuildsFts() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v1_v2.db"
        context.deleteDatabase(dbName)

        // Create v1 schema manually and insert 1 row
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `notifications` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `notificationKey` TEXT NOT NULL,
                            `packageName` TEXT NOT NULL,
                            `appName` TEXT NOT NULL,
                            `title` TEXT NOT NULL,
                            `text` TEXT NOT NULL,
                            `bigText` TEXT NOT NULL,
                            `subText` TEXT NOT NULL,
                            `channelId` TEXT,
                            `category` TEXT,
                            `groupKey` TEXT,
                            `isOngoing` INTEGER NOT NULL,
                            `isGroupSummary` INTEGER NOT NULL,
                            `eventType` TEXT NOT NULL,
                            `removalReason` TEXT,
                            `postedAt` INTEGER NOT NULL,
                            `eventAt` INTEGER NOT NULL,
                            `contentHash` TEXT NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_eventAt` ON `notifications` (`eventAt`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_packageName` ON `notifications` (`packageName`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_eventType` ON `notifications` (`eventType`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_notificationKey` ON `notifications` (`notificationKey`)")
                    db.execSQL(
                        """
                        INSERT INTO `notifications` (
                            notificationKey, packageName, appName, title, text, bigText, subText,
                            channelId, category, groupKey, isOngoing, isGroupSummary, eventType,
                            removalReason, postedAt, eventAt, contentHash
                        ) VALUES
                        (
                            'legacy|1', 'com.legacy', 'LegacyApp', 'Legacy Title', 'Legacy Body',
                            '', '', 'ch', null, null, 0, 0, 'POSTED', null, 1000, 1000, 'h1'
                        ),
                        (
                            'legacy|2', 'com.legacy', 'LegacyApp', 'Legacy Dismissed', 'Should be deleted',
                            '', '', 'ch', null, null, 0, 0, 'DISMISSED', 'SWIPED_OR_CLEARED', 1100, 1200, 'h2'
                        )
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            val migratedRepo = NotificationRepositoryImpl(migratedDb.notificationDao())
            val ftsHits = migratedRepo.observeHistory(NotificationFilter(query = "Legacy")).first()
            assertEquals(1, ftsHits.size)
            assertEquals("Legacy Title", ftsHits.first().title)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    private fun sampleRecord(
        key: String,
        appName: String,
        title: String,
        text: String,
        conversation: String? = null,
        eventType: NotificationEventType,
        eventAt: Long
    ) = NotificationRecord(
        notificationKey = key,
        packageName = "com.${appName.lowercase()}",
        appName = appName,
        title = title,
        text = text,
        bigText = "",
        subText = "",
        channelId = "default",
        category = null,
        groupKey = null,
        conversationTitle = conversation,
        actionTitles = listOf("Reply"),
        isOngoing = false,
        isGroupSummary = false,
        isPinned = false,
        eventType = eventType,
        postedAt = eventAt,
        eventAt = eventAt,
        contentHash = "$key|$text"
    )
}
