package com.bapa.core.database
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS audit_history (findingId TEXT NOT NULL PRIMARY KEY, accountId TEXT NOT NULL, type TEXT NOT NULL, explanation TEXT NOT NULL, differenceKobo INTEGER, status TEXT NOT NULL, updatedAt INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_audit_history_accountId ON audit_history(accountId)")
        db.execSQL("CREATE TABLE IF NOT EXISTS audit_history_events (eventId TEXT NOT NULL PRIMARY KEY, findingId TEXT NOT NULL, status TEXT NOT NULL, occurredAt INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_audit_history_events_findingId ON audit_history_events(findingId)")
    }
}
