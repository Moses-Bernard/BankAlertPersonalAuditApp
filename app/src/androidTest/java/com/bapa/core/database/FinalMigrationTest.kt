package com.bapa.core.database
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import net.sqlcipher.database.SQLiteDatabase
import net.sqlcipher.database.SupportFactory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class FinalMigrationTest {
    @Test fun migrate4To6() = verify(4)
    @Test fun migrate5To6() = verify(5)
    private inline fun withRoom(room: BapaDatabase, block: (BapaDatabase) -> Unit) { try { block(room) } finally { room.close() } }
    private fun verify(from: Int) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "bapa_migration_test_${UUID.randomUUID()}.db"
        SQLiteDatabase.loadLibs(context)
        val key = ByteArray(32) { 42 }
        fun open() = Room.databaseBuilder(context, BapaDatabase::class.java, name)
            .openHelperFactory(SupportFactory(key.copyOf())).addMigrations(MIGRATION_4_5, MIGRATION_5_6).build()
        try {
            withRoom(open()) { room ->
                val db = room.openHelper.writableDatabase
                db.execSQL("INSERT INTO banks VALUES ('GTBANK','Test bank',1,1,1)")
                db.execSQL("INSERT INTO bank_accounts VALUES ('acct','GTBANK','****1234','Test','NGN',1,1,1)")
                db.execSQL("INSERT INTO transactions (transactionId,accountId,amountKobo,direction,transactionType,description,occurredAt,recordedAt,sourceType,isReversed) VALUES ('tx','acct',500,'DEBIT','OTHER','Test',1,1,'SMS',0)")
                db.execSQL("INSERT INTO sms_evidence (evidenceId,originalBody,receivedAt,status,transactionId,balanceKind) VALUES ('ev','Synthetic alert',1,'IMPORTED','tx','AVAILABLE')")
                // Construct the historical table layout in a disposable encrypted fixture.
                db.execSQL("DROP TABLE notification_outbox")
                db.execSQL("DROP TABLE audit_history_events")
                db.execSQL("DROP TABLE audit_history")
                if (from == 5) {
                    MIGRATION_4_5.migrate(db)
                    db.execSQL("INSERT INTO audit_history VALUES ('finding','acct','UNEXPLAINED_MOVEMENT','Test',500,'OPEN',1)")
                    db.execSQL("INSERT INTO audit_history_events VALUES ('event','finding','OPEN',1)")
                }
                db.version = from
            }
            withRoom(open()) { room ->
                val db = room.openHelper.writableDatabase
                assertEquals(6,db.version)
                fun count(sql: String): Int = db.query(sql).use { it.moveToFirst(); it.getInt(0) }
                assertEquals(1,count("SELECT COUNT(*) FROM banks WHERE bankCode='GTBANK'"))
                assertEquals(1,count("SELECT COUNT(*) FROM bank_accounts WHERE accountId='acct'"))
                assertEquals(1,count("SELECT COUNT(*) FROM transactions WHERE transactionId='tx' AND amountKobo=500"))
                assertEquals(1,count("SELECT COUNT(*) FROM sms_evidence WHERE evidenceId='ev' AND transactionId='tx'"))
                assertEquals(if (from==5) 1 else 0,count("SELECT COUNT(*) FROM audit_history WHERE proof IS NULL"))
                assertEquals(if (from==5) 1 else 0,count("SELECT COUNT(*) FROM audit_history_events"))
                assertEquals(0,count("SELECT COUNT(*) FROM notification_outbox"))
            }
        } finally { context.deleteDatabase(name) }
    }
}
