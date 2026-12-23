package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CurrencyEntity::class,
        SpendOptionEntity::class,
        TransactionEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class PastelitoDatabase : RoomDatabase() {
    abstract fun pastelitoDao(): PastelitoDao

    companion object {
        @Volatile
        private var INSTANCE: PastelitoDatabase? = null

        fun getInstance(context: Context): PastelitoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PastelitoDatabase::class.java,
                    "pastelito_db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
