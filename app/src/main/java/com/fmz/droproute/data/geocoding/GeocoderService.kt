package com.fmz.droproute.data.geocoding

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class GeocodedPoint(
    val latitude: Double,
    val longitude: Double
)

interface GeocoderService {
    suspend fun geocode(address: String): GeocodedPoint?
    fun extractCoordinatesFromText(text: String): GeocodedPoint?
}

@Singleton
class DefaultGeocoderService @Inject constructor(
    @ApplicationContext private val context: Context
) : GeocoderService {

    private val nominatimMutex = Mutex()
    @Volatile
    private var lastNominatimRequestMs: Long = 0L

    override fun extractCoordinatesFromText(text: String): GeocodedPoint? {
        if (text.isBlank()) return null

        // Match Google Maps URLs (@lat,lng or q=lat,lng or ll=lat,lng), geo:lat,lng, or raw decimal pairs
        val patterns = listOf(
            Regex("""[?&](?:q|ll|query|destination)=([+-]?\d{1,2}\.\d{3,}),\s*([+-]?\d{1,3}\.\d{3,})"""),
            Regex("""@([+-]?\d{1,2}\.\d{3,}),\s*([+-]?\d{1,3}\.\d{3,})"""),
            Regex("""geo:([+-]?\d{1,2}\.\d{3,}),\s*([+-]?\d{1,3}\.\d{3,})"""),
            Regex("""\b([+-]?\d{1,2}\.\d{4,}),\s*([+-]?\d{1,3}\.\d{4,})\b""")
        )

        for (pattern in patterns) {
            val match = pattern.find(text) ?: continue
            val lat = match.groupValues[1].toDoubleOrNull() ?: continue
            val lng = match.groupValues[2].toDoubleOrNull() ?: continue
            if (isValidLatLng(lat, lng)) {
                return GeocodedPoint(lat, lng)
            }
        }
        return null
    }

    override suspend fun geocode(address: String): GeocodedPoint? {
        val cleaned = address.trim()
        if (cleaned.isBlank()) return null

        // 1. Instant offline extraction if coordinates are embedded in text or Maps URL
        extractCoordinatesFromText(cleaned)?.let { return it }

        val query = if (cleaned.contains("malaysia", ignoreCase = true)) {
            cleaned
        } else {
            "$cleaned, Malaysia"
        }

        // 2. Primary: Android built-in Geocoder (zero cost)
        geocodeWithAndroidGeocoder(query)?.let { return it }

        // 3. Fallback: OpenStreetMap Nominatim (with required User-Agent and >= 1.1s rate limit)
        return geocodeWithNominatim(cleaned)
    }

    private suspend fun geocodeWithAndroidGeocoder(query: String): GeocodedPoint? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.forLanguageTag("ms-MY"))

        return withTimeoutOrNull(4500L) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        geocoder.getFromLocationName(
                            query,
                            3,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<Address>) {
                                    if (cont.isActive) {
                                        cont.resume(pickBestMalaysiaAddress(addresses))
                                    }
                                }

                                override fun onError(errorMessage: String?) {
                                    if (cont.isActive) {
                                        cont.resume(null)
                                    }
                                }
                            }
                        )
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            } else {
                withContext(Dispatchers.IO) {
                    runCatching {
                        @Suppress("DEPRECATION")
                        val results = geocoder.getFromLocationName(query, 3).orEmpty()
                        pickBestMalaysiaAddress(results)
                    }.getOrNull()
                }
            }
        }
    }

    private fun pickBestMalaysiaAddress(addresses: List<Address>): GeocodedPoint? {
        if (addresses.isEmpty()) return null
        val inMalaysia = addresses.firstOrNull { addr ->
            isInsideMalaysiaBounds(addr.latitude, addr.longitude)
        }
        val chosen = inMalaysia ?: addresses.first()
        return if (isValidLatLng(chosen.latitude, chosen.longitude)) {
            GeocodedPoint(chosen.latitude, chosen.longitude)
        } else {
            null
        }
    }

    private suspend fun geocodeWithNominatim(query: String): GeocodedPoint? {
        return nominatimMutex.withLock {
            val now = System.currentTimeMillis()
            val waitMs = MIN_NOMINATIM_INTERVAL_MS - (now - lastNominatimRequestMs)
            if (waitMs > 0L) {
                delay(waitMs)
            }
            lastNominatimRequestMs = System.currentTimeMillis()

            withContext(Dispatchers.IO) {
                runCatching {
                    val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
                    val endpoint =
                        "https://nominatim.openstreetmap.org/search?format=json&limit=1&countrycodes=my&q=$encoded"
                    val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 4500
                        readTimeout = 4500
                        setRequestProperty(
                            "User-Agent",
                            "DropRouteAndroid/1.0 (com.fmz.droproute)"
                        )
                        setRequestProperty("Accept", "application/json")
                    }
                    try {
                        if (connection.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                        val body = connection.inputStream.bufferedReader().use { it.readText() }
                        val jsonArray = JSONArray(body)
                        if (jsonArray.length() == 0) return@runCatching null
                        val item = jsonArray.getJSONObject(0)
                        val lat = item.optString("lat").toDoubleOrNull() ?: return@runCatching null
                        val lon = item.optString("lon").toDoubleOrNull() ?: return@runCatching null
                        if (isValidLatLng(lat, lon)) GeocodedPoint(lat, lon) else null
                    } finally {
                        connection.disconnect()
                    }
                }.getOrNull()
            }
        }
    }

    private fun isValidLatLng(lat: Double, lng: Double): Boolean {
        return lat in -90.0..90.0 && lng in -180.0..180.0 && !(lat == 0.0 && lng == 0.0)
    }

    private fun isInsideMalaysiaBounds(lat: Double, lng: Double): Boolean {
        return lat in 0.8..7.5 && lng in 99.5..119.5
    }

    companion object {
        private const val MIN_NOMINATIM_INTERVAL_MS = 1100L
    }
}
