package com.bapa.core.database
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE audit_history ADD COLUMN proof TEXT")
        db.execSQL("CREATE TABLE IF NOT EXISTS notification_outbox (channel TEXT NOT NULL PRIMARY KEY, token TEXT NOT NULL)")
    }
}
