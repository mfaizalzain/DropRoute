package com.fmz.droproute.data.repository

import com.fmz.droproute.data.local.DeliveryStatus
import com.fmz.droproute.data.local.StopEntity
import kotlinx.coroutines.flow.Flow

interface StopRepository {
    fun observeAllStops(): Flow<List<StopEntity>>
    fun observePendingStops(): Flow<List<StopEntity>>
    suspend fun getPendingStopsOnce(): List<StopEntity>
    suspend fun getStopById(id: Long): StopEntity?
    suspend fun addStop(
        fullAddress: String,
        recipientName: String? = null,
        phoneNumber: String? = null,
        unitOrBuilding: String? = null,
        note: String? = null,
        parcelCount: Int = 1,
        presetLatitude: Double? = null,
        presetLongitude: Double? = null
    ): StopEntity

    suspend fun updateStop(stop: StopEntity, regeocodeIfNeeded: Boolean = false): StopEntity
    suspend fun saveOptimizedOrder(stops: List<StopEntity>)
    suspend fun updateStopStatus(id: Long, status: DeliveryStatus, note: String?)
    suspend fun retryGeocode(stopId: Long): StopEntity?
    suspend fun deleteStop(id: Long)
    suspend fun clearCompletedStops()
    suspend fun clearAllStops()
}
