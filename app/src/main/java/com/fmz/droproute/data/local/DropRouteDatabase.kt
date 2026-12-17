package com.fmz.droproute.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [StopEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class DropRouteDatabase : RoomDatabase() {
    abstract fun stopDao(): StopDao
}
