package com.invi.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ScannedInvitationEntity::class],
    version = 1,
    exportSchema = true
)
abstract class InviDatabase : RoomDatabase() {
    abstract fun scannedInvitationDao(): ScannedInvitationDao

    companion object {
        private const val DB_NAME = "invi_invitations.db"

        @Volatile
        private var INSTANCE: InviDatabase? = null

        fun getInstance(context: Context): InviDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    InviDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
