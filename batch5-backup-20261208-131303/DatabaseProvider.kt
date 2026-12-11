
package com.bapa.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.bapa.core.security.DatabaseKeyManager
import net.sqlcipher.database.SQLiteDatabase
import net.sqlcipher.database.SupportFactory

object DatabaseProvider {

    private const val DATABASE_NAME = "bapa_secure.db"

    // Version 1 -> 2: Add bank accounts.
    private val MIGRATION_1_2 = object : Migration(1, 2) {

        override fun migrate(database: SupportSQLiteDatabase) {

            database.execSQL(
                """
                CREATE TABLE IF NOT EXISTS bank_accounts (
                    accountId TEXT NOT NULL,
                    bankCode TEXT NOT NULL,
                    accountNumberMasked TEXT NOT NULL,
                    accountName TEXT,
                    currencyCode TEXT NOT NULL,
                    isActive INTEGER NOT NULL,
                    createdAt INTEGER NOT NULL,
                    updatedAt INTEGER NOT NULL,
                    PRIMARY KEY(accountId),
                    FOREIGN KEY(bankCode)
                        REFERENCES banks(bankCode)
                        ON UPDATE NO ACTION
                        ON DELETE NO ACTION
                )
                """.trimIndent()
            )

            database.execSQL(
                """
                CREATE INDEX IF NOT EXISTS
                index_bank_accounts_bankCode
                ON bank_accounts(bankCode)
                """.trimIndent()
            )

            database.execSQL(
                """
                CREATE INDEX IF NOT EXISTS
                index_bank_accounts_isActive
                ON bank_accounts(isActive)
                """.trimIndent()
            )
        }
    }

    // Version 2 -> 3: Add transactions.
    private val MIGRATION_2_3 = object : Migration(2, 3) {

        override fun migrate(database: SupportSQLiteDatabase) {

            database.execSQL(
                """
                CREATE TABLE IF NOT EXISTS transactions (
                    transactionId TEXT NOT NULL,
                    accountId TEXT NOT NULL,
                    amountKobo INTEGER NOT NULL,
                    direction TEXT NOT NULL,
                    transactionType TEXT NOT NULL,
                    description TEXT NOT NULL,
                    counterparty TEXT,
                    transactionReference TEXT,
                    occurredAt INTEGER NOT NULL,
                    recordedAt INTEGER NOT NULL,
                    openingBalanceKobo INTEGER,
                    closingBalanceKobo INTEGER,
                    sourceType TEXT NOT NULL,
                    category TEXT,
                    isReversed INTEGER NOT NULL,
                    reversalOfTransactionId TEXT,
                    notes TEXT,
                    PRIMARY KEY(transactionId),
                    FOREIGN KEY(accountId)
                        REFERENCES bank_accounts(accountId)
                        ON UPDATE NO ACTION
                        ON DELETE RESTRICT
                )
                """.trimIndent()
            )

            database.execSQL(
                """
                CREATE INDEX IF NOT EXISTS
                index_transactions_accountId
                ON transactions(accountId)
                """.trimIndent()
            )

            database.execSQL(
                """
                CREATE INDEX IF NOT EXISTS
                index_transactions_occurredAt
                ON transactions(occurredAt)
                """.trimIndent()
            )

            database.execSQL(
                """
                CREATE INDEX IF NOT EXISTS
                index_transactions_transactionReference
                ON transactions(transactionReference)
                """.trimIndent()
            )

            database.execSQL(
                """
                CREATE INDEX IF NOT EXISTS
                index_transactions_direction
                ON transactions(direction)
                """.trimIndent()
            )

            database.execSQL(
                """
                CREATE INDEX IF NOT EXISTS
                index_transactions_transactionType
                ON transactions(transactionType)
                """.trimIndent()
            )
        }
    }

    @Volatile
    private var INSTANCE: BapaDatabase? = null

    fun getDatabase(context: Context): BapaDatabase {
        return INSTANCE ?: synchronized(this) {
            INSTANCE ?: buildDatabase(context.applicationContext)
                .also { database ->
                    INSTANCE = database
                }
        }
    }

    private fun buildDatabase(context: Context): BapaDatabase {

        SQLiteDatabase.loadLibs(context)

        val passphrase =
            DatabaseKeyManager(context).getOrCreatePassphrase()

        val factory = SupportFactory(passphrase)

        return Room.databaseBuilder(
            context,
            BapaDatabase::class.java,
            DATABASE_NAME
        )
            .openHelperFactory(factory)
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3
            )
            .build()
    }

    @Synchronized
    fun closeDatabase() {
        INSTANCE?.close()
        INSTANCE = null
    }
}
