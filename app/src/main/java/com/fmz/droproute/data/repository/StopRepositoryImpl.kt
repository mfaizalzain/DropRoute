package com.fmz.droproute.data.repository

import com.fmz.droproute.data.geocoding.GeocoderService
import com.fmz.droproute.data.local.DeliveryStatus
import com.fmz.droproute.data.local.StopDao
import com.fmz.droproute.data.local.StopEntity
import com.fmz.droproute.data.local.needsPin
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StopRepositoryImpl @Inject constructor(
    private val stopDao: StopDao,
    private val geocoderService: GeocoderService
) : StopRepository {

    override fun observeAllStops(): Flow<List<StopEntity>> = stopDao.observeAllStops()

    override fun observePendingStops(): Flow<List<StopEntity>> = stopDao.observePendingStops()

    override suspend fun getPendingStopsOnce(): List<StopEntity> = stopDao.getPendingStopsOnce()

    override suspend fun getStopById(id: Long): StopEntity? = stopDao.getStopById(id)

    override suspend fun addStop(
        fullAddress: String,
        recipientName: String?,
        phoneNumber: String?,
        unitOrBuilding: String?,
        note: String?,
        parcelCount: Int,
        presetLatitude: Double?,
        presetLongitude: Double?
    ): StopEntity {
        val cleanAddress = fullAddress.trim()
        val geocoded = if (
            presetLatitude != null && presetLongitude != null &&
            !(presetLatitude == 0.0 && presetLongitude == 0.0)
        ) {
            null
        } else {
            val query = listOfNotNull(
                unitOrBuilding?.takeIf { it.isNotBlank() },
                cleanAddress
            ).joinToString(", ")
            geocoderService.geocode(cleanAddress) ?: geocoderService.geocode(query)
        }

        val lat = presetLatitude ?: geocoded?.latitude ?: 0.0
        val lng = presetLongitude ?: geocoded?.longitude ?: 0.0
        val nextSeq = stopDao.getMaxSequenceOrder() + 1

        val entity = StopEntity(
            recipientName = recipientName?.trim()?.takeIf { it.isNotBlank() },
            phoneNumber = phoneNumber?.trim()?.takeIf { it.isNotBlank() },
            fullAddress = cleanAddress,
            unitOrBuilding = unitOrBuilding?.trim()?.takeIf { it.isNotBlank() },
            note = note?.trim()?.takeIf { it.isNotBlank() },
            latitude = lat,
            longitude = lng,
            sequenceOrder = nextSeq,
            parcelCount = parcelCount.coerceAtLeast(1),
            status = DeliveryStatus.PENDING,
            createdAt = System.currentTimeMillis()
        )
        val generatedId = stopDao.insertStop(entity)
        return entity.copy(id = generatedId)
    }

    override suspend fun updateStop(stop: StopEntity, regeocodeIfNeeded: Boolean): StopEntity {
        val updated = if (regeocodeIfNeeded || stop.needsPin) {
            val point = geocoderService.geocode(stop.fullAddress)
            if (point != null) {
                stop.copy(latitude = point.latitude, longitude = point.longitude)
            } else {
                stop
            }
        } else {
            stop
        }
        stopDao.updateStop(updated)
        return updated
    }

    override suspend fun saveOptimizedOrder(stops: List<StopEntity>) {
        stopDao.replaceOptimizedOrder(stops)
    }

    override suspend fun updateStopStatus(id: Long, status: DeliveryStatus, note: String?) {
        stopDao.updateStopStatus(id = id, status = status, note = note)
    }

    override suspend fun retryGeocode(stopId: Long): StopEntity? {
        val existing = stopDao.getStopById(stopId) ?: return null
        val point = geocoderService.geocode(existing.fullAddress) ?: return existing
        val updated = existing.copy(latitude = point.latitude, longitude = point.longitude)
        stopDao.updateStop(updated)
        return updated
    }

    override suspend fun deleteStop(id: Long) {
        stopDao.deleteStopById(id)
    }

    override suspend fun clearCompletedStops() {
        stopDao.deleteCompletedStops()
    }

    override suspend fun clearAllStops() {
        stopDao.deleteAllStops()
    }
}
