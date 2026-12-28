package com.leandromeda.rumo.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TripEntity::class,
        ParticipantEntity::class,
        ExpenseEntity::class,
        ExpenseSplitEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class RumoDatabase : RoomDatabase() {
    abstract fun rumoDao(): RumoDao

    companion object {
        @Volatile
        private var INSTANCE: RumoDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE expenses ADD COLUMN receiptImagePath TEXT")
                db.execSQL("ALTER TABLE expenses ADD COLUMN receiptItemsJson TEXT NOT NULL DEFAULT '[]'")
            }
        }

        fun getInstance(context: Context): RumoDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RumoDatabase::class.java,
                    "rumo.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
