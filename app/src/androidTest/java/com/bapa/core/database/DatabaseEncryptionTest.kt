
package com.bapa.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.bapa.data.local.entity.BankEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.FileInputStream
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DatabaseEncryptionTest {

    @Test
    fun encryptedDatabaseCanSaveRetrieveAndPersistData() =
        runBlocking(Dispatchers.IO) {

            val context =
                InstrumentationRegistry.getInstrumentation().targetContext

            val testBank = BankEntity(
                bankCode = "TEST_${UUID.randomUUID()}",
                bankName = "BAPA Encryption Test"
            )

            try {
                // Open database and save a test record.
                val database = DatabaseProvider.getDatabase(context)

                database.bankDao().insert(testBank)

                val savedBank =
                    database.bankDao().getByCode(testBank.bankCode)

                assertEquals(testBank.bankName, savedBank?.bankName)

                // Close and reopen to verify persistence.
                DatabaseProvider.closeDatabase()

                val reopenedDatabase =
                    DatabaseProvider.getDatabase(context)

                val retrievedBank =
                    reopenedDatabase.bankDao().getByCode(testBank.bankCode)

                assertEquals(testBank.bankName, retrievedBank?.bankName)

                // Remove the test record.
                reopenedDatabase.bankDao().delete(testBank)

                DatabaseProvider.closeDatabase()

                // Verify the database does not have a normal SQLite header.
                val databaseFile =
                    context.getDatabasePath("bapa_secure.db")

                assertTrue("Database file was not created", databaseFile.exists())

                val header = ByteArray(16)

                FileInputStream(databaseFile).use { input ->
                    assertEquals(16, input.read(header))
                }

                val standardSQLiteHeader =
                    "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

                assertFalse(
                    "Database appears to have a plaintext SQLite header",
                    header.contentEquals(standardSQLiteHeader)
                )

            } finally {
                DatabaseProvider.closeDatabase()
            }
        }
}
