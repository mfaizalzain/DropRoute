package com.fmz.droproute.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stops")
data class StopEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val recipientName: String? = null,
    val phoneNumber: String? = null,
    val fullAddress: String,
    val unitOrBuilding: String? = null,
    val note: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val sequenceOrder: Int = 0,
    val parcelCount: Int = 1,
    val status: DeliveryStatus = DeliveryStatus.PENDING,
    val createdAt: Long = System.currentTimeMillis()
)

val StopEntity.needsPin: Boolean
    get() = latitude == 0.0 && longitude == 0.0
