package com.notificationhistory.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        NotificationEntity::class,
        NotificationFtsEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notificationDao(): NotificationDao

    companion object {
        private const val DB_NAME = "notification_history.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `conversationTitle` TEXT")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `actionTitles` TEXT")
                db.execSQL("ALTER TABLE `notifications` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notifications_isPinned` ON `notifications` (`isPinned`)")
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `notifications_fts` USING FTS4(" +
                        "`appName` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`bigText` TEXT NOT NULL, " +
                        "`conversationTitle` TEXT, " +
                        "`packageName` TEXT NOT NULL, " +
                        "content=`notifications`)"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_notifications_fts_BEFORE_UPDATE` " +
                        "BEFORE UPDATE ON `notifications` BEGIN DELETE FROM `notifications_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_notifications_fts_BEFORE_DELETE` " +
                        "BEFORE DELETE ON `notifications` BEGIN DELETE FROM `notifications_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_notifications_fts_AFTER_UPDATE` " +
                        "AFTER UPDATE ON `notifications` BEGIN INSERT INTO `notifications_fts`(`docid`, `appName`, `title`, `text`, `bigText`, `conversationTitle`, `packageName`) " +
                        "VALUES (NEW.`rowid`, NEW.`appName`, NEW.`title`, NEW.`text`, NEW.`bigText`, NEW.`conversationTitle`, NEW.`packageName`); END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_notifications_fts_AFTER_INSERT` " +
                        "AFTER INSERT ON `notifications` BEGIN INSERT INTO `notifications_fts`(`docid`, `appName`, `title`, `text`, `bigText`, `conversationTitle`, `packageName`) " +
                        "VALUES (NEW.`rowid`, NEW.`appName`, NEW.`title`, NEW.`text`, NEW.`bigText`, NEW.`conversationTitle`, NEW.`packageName`); END"
                )
                db.execSQL("INSERT INTO `notifications_fts`(`notifications_fts`) VALUES('rebuild')")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DELETE FROM `notifications` WHERE `eventType` = 'DISMISSED'")
                db.execSQL("INSERT INTO `notifications_fts`(`notifications_fts`) VALUES('rebuild')")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
    }
}
