package com.fmz.droproute.data.location

import android.annotation.SuppressLint
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

data class RiderLocation(
    val latitude: Double,
    val longitude: Double
)

interface LocationProvider {
    suspend fun getCurrentLocation(): RiderLocation?
}

@Singleton
class FusedLocationProvider @Inject constructor(
    private val fusedLocationClient: FusedLocationProviderClient
) : LocationProvider {

    @SuppressLint("MissingPermission")
    override suspend fun getCurrentLocation(): RiderLocation? {
        return runCatching {
            val fresh = withTimeoutOrNull(4500L) {
                val cts = CancellationTokenSource()
                try {
                    fusedLocationClient
                        .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                        .await()
                } finally {
                    cts.cancel()
                }
            }
            val location = fresh ?: fusedLocationClient.lastLocation.await()
            location?.let { RiderLocation(it.latitude, it.longitude) }
        }.getOrNull()
    }
}
