package com.openstyle.mobile.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TranscriptionEntity::class,
        TranscriptSegmentEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class OpenstyleDatabase : RoomDatabase() {
    abstract fun transcriptionDao(): TranscriptionDao

    companion object {
        fun build(context: Context): OpenstyleDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                OpenstyleDatabase::class.java,
                "openstyle_mobile.db",
            )
                .fallbackToDestructiveMigration()
                .build()
    }
}
