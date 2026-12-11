
package com.bapa.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.bapa.data.local.dao.BankAccountDao
import com.bapa.data.local.dao.BankDao
import com.bapa.data.local.dao.TransactionDao
import com.bapa.data.local.entity.BankAccountEntity
import com.bapa.data.local.entity.BankEntity
import com.bapa.data.local.entity.TransactionEntity

@Database(
    entities = [
        BankEntity::class,
        BankAccountEntity::class,
        TransactionEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class BapaDatabase : RoomDatabase() {

    abstract fun bankDao(): BankDao

    abstract fun bankAccountDao(): BankAccountDao

    abstract fun transactionDao(): TransactionDao
}
