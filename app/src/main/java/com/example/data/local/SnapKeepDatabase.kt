package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.AppSettingDao
import com.example.data.local.dao.CategoryDao
import com.example.data.local.dao.EntryDao
import com.example.data.local.dao.SyncQueueDao
import com.example.data.local.entity.AppSettingEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.EntryEntity
import com.example.data.local.entity.SyncQueueEntity

@Database(
    entities = [
        EntryEntity::class,
        CategoryEntity::class,
        SyncQueueEntity::class,
        AppSettingEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class SnapKeepDatabase : RoomDatabase() {
    abstract fun entryDao(): EntryDao
    abstract fun categoryDao(): CategoryDao
    abstract fun syncQueueDao(): SyncQueueDao
    abstract fun appSettingDao(): AppSettingDao

    companion object {
        const val DATABASE_NAME = "snapkeep_offline.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN thumbnailPath TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_queue_entityId ON sync_queue(entityId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_queue_createdAt ON sync_queue(createdAt)")
            }
        }

        @Volatile
        private var INSTANCE: SnapKeepDatabase? = null

        fun getInstance(context: Context): SnapKeepDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SnapKeepDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
