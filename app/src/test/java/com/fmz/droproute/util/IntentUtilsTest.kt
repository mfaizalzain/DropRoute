package com.fmz.droproute.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntentUtilsTest {

    @Test
    fun normalizesMalaysianPhonesForWhatsApp() {
        assertEquals("60123456789", IntentUtils.normalizeMalaysianPhoneForWhatsApp("012-345 6789"))
        assertEquals("601112345678", IntentUtils.normalizeMalaysianPhoneForWhatsApp("+60 11-1234 5678"))
        assertEquals("60198765432", IntentUtils.normalizeMalaysianPhoneForWhatsApp("60198765432"))
        assertEquals("60172223333", IntentUtils.normalizeMalaysianPhoneForWhatsApp("17-222 3333"))
        assertNull(IntentUtils.normalizeMalaysianPhoneForWhatsApp("123"))
        assertNull(IntentUtils.normalizeMalaysianPhoneForWhatsApp(null))
    }

    @Test
    fun buildsExpectedWhatsAppUrlAndGreeting() {
        val url = IntentUtils.buildWhatsAppUrl("012-3456789", "Aina")
        assertEquals(
            "https://wa.me/60123456789?text=Salam%2FHi%20Aina%2C%20your%20parcel%20is%20on%20the%20way.",
            url
        )

        val noNameUrl = IntentUtils.buildWhatsAppUrl("012-3456789", null)
        assertTrue(noNameUrl!!.startsWith("https://wa.me/60123456789?text=Salam%2FHi%2C"))
    }

    @Test
    fun buildsWazeAndGoogleMapsNavigationUrls() {
        assertEquals(
            "https://waze.com/ul?ll=3.139,101.6869&navigate=yes",
            IntentUtils.buildWazeUrl(3.139, 101.6869, "KL")
        )
        assertEquals(
            "google.navigation:q=3.139,101.6869",
            IntentUtils.buildGoogleMapsNavigationUriString(3.139, 101.6869, "KL")
        )
        // Fallback to address when Pin needed (0.0, 0.0)
        assertTrue(
            IntentUtils.buildWazeUrl(0.0, 0.0, "Subang Jaya").contains("q=Subang%20Jaya")
        )
    }
}
