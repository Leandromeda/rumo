package com.leandromeda.rumo.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TripEntity::class,
        ParticipantEntity::class,
        ExpenseEntity::class,
        ExpenseSplitEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class RumoDatabase : RoomDatabase() {
    abstract fun rumoDao(): RumoDao

    companion object {
        @Volatile
        private var INSTANCE: RumoDatabase? = null

        fun getInstance(context: Context): RumoDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RumoDatabase::class.java,
                    "rumo.db"
                ).build().also { INSTANCE = it }
            }
    }
}
