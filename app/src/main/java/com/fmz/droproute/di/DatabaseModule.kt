package com.fmz.droproute.di

import android.content.Context
import androidx.room.Room
import com.fmz.droproute.data.local.DropRouteDatabase
import com.fmz.droproute.data.local.StopDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDropRouteDatabase(
        @ApplicationContext context: Context
    ): DropRouteDatabase {
        return Room.databaseBuilder(
            context,
            DropRouteDatabase::class.java,
            "droproute.db"
        ).fallbackToDestructiveMigration(dropAllTables = false)
            .build()
    }

    @Provides
    fun provideStopDao(database: DropRouteDatabase): StopDao = database.stopDao()
}
