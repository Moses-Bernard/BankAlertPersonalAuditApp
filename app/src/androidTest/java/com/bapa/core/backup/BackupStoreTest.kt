package com.bapa.core.backup
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bapa.core.database.BapaDatabase
import com.bapa.data.local.entity.BankEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupStoreTest {
    @Test fun rejectsInvalidAmountAndReferences() {
        val root = org.json.JSONObject("""{"schema":6,"banks":[],"bank_accounts":[],"transactions":[["t","missing",-1,"DEBIT","OTHER","test",null,null,1,1,null,null,"MANUAL",null,0,null,null]],"sms_evidence":[],"audit_history":[],"audit_history_events":[]}""")
        assertTrue(runCatching { BackupStore.validate(root.toString().toByteArray()) }.isFailure)
    }
    @Test fun rejectsInvalidSettings() {
        val root = org.json.JSONObject("""{"schema":6,"banks":[],"bank_accounts":[],"transactions":[],"sms_evidence":[],"audit_history":[],"audit_history_events":[],"settings":{"theme":"Invalid","interval":7,"budgets":{}}}""")
        assertTrue(runCatching { BackupStore.validate(root.toString().toByteArray()) }.isFailure)
    }
    @Test fun roundTripAndRollback() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Room.inMemoryDatabaseBuilder(context,BapaDatabase::class.java).build()
        val target = Room.inMemoryDatabaseBuilder(context,BapaDatabase::class.java).build()
        try {
            source.bankDao().insert(BankEntity("TEST","Synthetic bank"))
            target.bankDao().insert(BankEntity("OLD","Old bank"))
            val root = BackupStore.validate(BackupStore.snapshot(source))
            BackupStore.restore(context,target,root)
            assertEquals("Synthetic bank",target.bankDao().getByCode("TEST")?.bankName)
            assertNull(target.bankDao().getByCode("OLD"))
            val rows = root.getJSONArray("banks")
            rows.put(rows.getJSONArray(0))
            var rejected = false
            try { BackupStore.restore(context,target,root) } catch(e: Exception) { rejected = true }
            assertTrue(rejected)
            assertEquals(1,target.bankDao().count())
            assertNotNull(target.bankDao().getByCode("TEST"))
        } finally { source.close(); target.close() }
    }
}
