package com.fmz.droproute.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.fmz.droproute.data.preferences.NavigationApp
import java.net.URLEncoder

object IntentUtils {

    /**
     * Normalizes Malaysian phone numbers to international digits without '+' for wa.me links.
     * Examples:
     *  - "012-345 6789"   -> "60123456789"
     *  - "+60 11-1234 5678" -> "601112345678"
     *  - "60198765432"    -> "60198765432"
     *  - "123456789"      -> "60123456789"
     */
    fun normalizeMalaysianPhoneForWhatsApp(rawPhone: String?): String? {
        if (rawPhone.isNullOrBlank()) return null
        val digits = rawPhone.filter { it.isDigit() }
        if (digits.length < 8) return null

        val normalized = when {
            digits.startsWith("60") -> digits
            digits.startsWith("0") -> "60" + digits.drop(1)
            digits.startsWith("1") && digits.length in 9..10 -> "60$digits"
            else -> digits
        }

        // Malaysian numbers with country code 60 are 10..13 digits
        return normalized.takeIf { it.length in 10..13 }
    }

    fun cleanPhoneForDialer(rawPhone: String?): String? {
        if (rawPhone.isNullOrBlank()) return null
        val cleaned = buildString {
            rawPhone.trim().forEachIndexed { index, ch ->
                if (ch.isDigit() || (index == 0 && ch == '+')) append(ch)
            }
        }
        return cleaned.takeIf { it.count { c -> c.isDigit() } >= 7 }
    }

    fun buildWhatsAppMessage(recipientName: String?): String {
        val name = recipientName?.trim().orEmpty()
        return if (name.isNotBlank()) {
            "Salam/Hi $name, your parcel is on the way."
        } else {
            "Salam/Hi, your parcel is on the way."
        }
    }

    fun buildWhatsAppUrl(rawPhone: String?, recipientName: String?): String? {
        val normalized = normalizeMalaysianPhoneForWhatsApp(rawPhone) ?: return null
        val encodedMsg = URLEncoder.encode(buildWhatsAppMessage(recipientName), Charsets.UTF_8.name())
            .replace("+", "%20")
        return "https://wa.me/$normalized?text=$encodedMsg"
    }

    fun buildWazeUrl(latitude: Double, longitude: Double, fallbackAddress: String?): String {
        return if (latitude != 0.0 || longitude != 0.0) {
            "https://waze.com/ul?ll=$latitude,$longitude&navigate=yes"
        } else {
            val encoded = URLEncoder.encode(fallbackAddress.orEmpty().trim(), Charsets.UTF_8.name())
                .replace("+", "%20")
            "https://waze.com/ul?q=$encoded&navigate=yes"
        }
    }

    fun buildGoogleMapsNavigationUriString(
        latitude: Double,
        longitude: Double,
        fallbackAddress: String?
    ): String {
        return if (latitude != 0.0 || longitude != 0.0) {
            "google.navigation:q=$latitude,$longitude"
        } else {
            val encoded = URLEncoder.encode(fallbackAddress.orEmpty().trim(), Charsets.UTF_8.name())
            "google.navigation:q=$encoded"
        }
    }

    fun buildGoogleMapsWebFallbackUrl(
        latitude: Double,
        longitude: Double,
        fallbackAddress: String?
    ): String {
        val destination = if (latitude != 0.0 || longitude != 0.0) {
            "$latitude,$longitude"
        } else {
            URLEncoder.encode(fallbackAddress.orEmpty().trim(), Charsets.UTF_8.name())
        }
        return "https://www.google.com/maps/dir/?api=1&destination=$destination"
    }

    fun openNavigation(
        context: Context,
        preferredApp: NavigationApp,
        latitude: Double,
        longitude: Double,
        fallbackAddress: String
    ): Boolean {
        return when (preferredApp) {
            NavigationApp.WAZE -> {
                val wazeIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(buildWazeUrl(latitude, longitude, fallbackAddress))
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchSafely(context, wazeIntent) || openGoogleMaps(context, latitude, longitude, fallbackAddress)
            }

            NavigationApp.GOOGLE_MAPS -> {
                openGoogleMaps(context, latitude, longitude, fallbackAddress)
            }
        }
    }

    private fun openGoogleMaps(
        context: Context,
        latitude: Double,
        longitude: Double,
        fallbackAddress: String
    ): Boolean {
        val mapsIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(buildGoogleMapsNavigationUriString(latitude, longitude, fallbackAddress))
        ).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (launchSafely(context, mapsIntent)) return true

        val webFallback = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(buildGoogleMapsWebFallbackUrl(latitude, longitude, fallbackAddress))
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSafely(context, webFallback)
    }

    fun openWhatsApp(
        context: Context,
        phoneNumber: String?,
        recipientName: String?
    ): Boolean {
        val url = buildWhatsAppUrl(phoneNumber, recipientName) ?: return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSafely(context, intent)
    }

    fun openDialer(
        context: Context,
        phoneNumber: String?
    ): Boolean {
        val cleaned = cleanPhoneForDialer(phoneNumber) ?: return false
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSafely(context, intent)
    }

    private fun launchSafely(context: Context, intent: Intent): Boolean {
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
