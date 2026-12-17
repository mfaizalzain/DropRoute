package com.fmz.droproute.di

import android.content.Context
import com.fmz.droproute.data.geocoding.DefaultGeocoderService
import com.fmz.droproute.data.geocoding.GeocoderService
import com.fmz.droproute.data.location.FusedLocationProvider
import com.fmz.droproute.data.location.LocationProvider
import com.fmz.droproute.data.repository.StopRepository
import com.fmz.droproute.data.repository.StopRepositoryImpl
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppBindingsModule {

    @Binds
    @Singleton
    abstract fun bindStopRepository(impl: StopRepositoryImpl): StopRepository

    @Binds
    @Singleton
    abstract fun bindGeocoderService(impl: DefaultGeocoderService): GeocoderService

    @Binds
    @Singleton
    abstract fun bindLocationProvider(impl: FusedLocationProvider): LocationProvider
}

@Module
@InstallIn(SingletonComponent::class)
object LocationModule {

    @Provides
    @Singleton
    fun provideFusedLocationProviderClient(
        @ApplicationContext context: Context
    ): FusedLocationProviderClient {
        return LocationServices.getFusedLocationProviderClient(context)
    }
}
