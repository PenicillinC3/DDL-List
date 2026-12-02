package com.gammac3.ddlapp.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [DdlEntity::class, DdlCompletion::class], version = 4, exportSchema = false)
@TypeConverters(LeadsConverter::class)
abstract class DdlDatabase : RoomDatabase() {
    abstract fun dao(): DdlDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `completion_events` " +
                        "(`ddlId` INTEGER NOT NULL, `completedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`ddlId`))",
                )
            }
        }

        /** v4：完成事件补标题快照，统计页的「最近完成」在 DDL 删除后仍可读。 */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `completion_events` ADD COLUMN `title` TEXT NOT NULL DEFAULT ''",
                )
            }
        }

        fun build(context: Context): DdlDatabase =
            Room.databaseBuilder(context, DdlDatabase::class.java, "ddl.db")
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                .fallbackToDestructiveMigration(true)
                .build()
    }
}
