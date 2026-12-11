package com.bapa.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS sms_evidence (
            evidenceId TEXT NOT NULL PRIMARY KEY,
            sender TEXT,
            originalBody TEXT NOT NULL,
            receivedAt INTEGER NOT NULL,
            status TEXT NOT NULL,
            transactionId TEXT,
            reportedBalanceKobo INTEGER,
            balanceKind TEXT NOT NULL,
            reason TEXT
        )""")
    }
}
