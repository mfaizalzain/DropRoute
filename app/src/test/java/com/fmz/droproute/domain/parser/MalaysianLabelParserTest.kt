package com.fmz.droproute.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MalaysianLabelParserTest {

    @Test
    fun parsesStandardSpxSelangorLabelIgnoringSender() {
        val rawOcr = """
            SPX EXPRESS
            SPXMY041234567890
            From: Kedai Gadget KL
            019-9998888
            Lot 10, Jalan Bukit Bintang, 55100 Kuala Lumpur
            To: Ahmad Faizal bin Zain
            012-3456789
            Blok B-12-03, Residensi Vista Alam
            Jalan Ikhtisas 14/1, Seksyen 14
            40000 Shah Alam, Selangor
            Note: Leave at guardhouse
        """.trimIndent()

        val parsed = MalaysianLabelParser.parse(rawOcr)

        assertEquals("Ahmad Faizal bin Zain", parsed.recipientName)
        assertEquals("012-3456789", parsed.phoneNumber)
        assertEquals("40000", parsed.postcode)
        assertNotNull(parsed.unitOrBuilding)
        assertTrue(parsed.unitOrBuilding!!.contains("B-12-03", ignoreCase = true))
        assertTrue(parsed.fullAddress.contains("40000 Shah Alam, Selangor"))
        assertTrue(parsed.fullAddress.contains("Jalan Ikhtisas"))
        assertEquals("Leave at guardhouse", parsed.note)
    }

    @Test
    fun parsesElevenDigit011AndPlus60PhoneFormats() {
        val label011 = """
            J&T EXPRESS
            Receiver: Nurul Huda
            +60 11-2345 6789
            No. 28, Lorong Seri Damai 3
            Taman Seri Damai
            47500 Subang Jaya, Selangor
        """.trimIndent()

        val parsed = MalaysianLabelParser.parse(label011)

        assertEquals("Nurul Huda", parsed.recipientName)
        assertEquals("011-23456789", parsed.phoneNumber)
        assertEquals("47500", parsed.postcode)
        assertTrue(parsed.fullAddress.contains("Lorong Seri Damai 3"))
        assertTrue(parsed.fullAddress.contains("Subang Jaya"))
    }

    @Test
    fun parsesKualaLumpurCondoLabelWithoutExplicitHeader() {
        val rawOcr = """
            NINJA VAN
            COD RM45.00
            Tan Wei Ming
            60178889900
            Unit A-08-05, Kondominium Mutiara
            Jalan Kepong Baru, 52100 Kuala Lumpur
        """.trimIndent()

        val parsed = MalaysianLabelParser.parse(rawOcr)

        assertEquals("Tan Wei Ming", parsed.recipientName)
        assertEquals("017-8889900", parsed.phoneNumber)
        assertEquals("52100", parsed.postcode)
        assertNotNull(parsed.unitOrBuilding)
        assertTrue(parsed.unitOrBuilding!!.contains("A-08-05"))
        assertTrue(parsed.fullAddress.contains("52100 Kuala Lumpur"))
    }

    @Test
    fun parsesJohorAndEastMalaysiaPostcodesAndParcelCount() {
        val rawOcr = """
            Penerima: Dayangku Aisyah
            013 456 7890
            Lot 142, Jalan Tun Jugah
            93350 Kuching, Sarawak
            3 parcels
        """.trimIndent()

        val parsed = MalaysianLabelParser.parse(rawOcr)

        assertEquals("Dayangku Aisyah", parsed.recipientName)
        assertEquals("013-4567890", parsed.phoneNumber)
        assertEquals("93350", parsed.postcode)
        assertEquals(3, parsed.parcelCount)
        assertTrue(parsed.fullAddress.contains("Kuching, Sarawak"))
    }

    @Test
    fun parsesSharedGoogleMapsPinAndNote() {
        val shared = """
            Syafiq 019-7654321
            No. 5, Jalan USJ 10/1B, 47620 Subang Jaya, Selangor
            https://maps.google.com/?q=3.0472,101.5851
            Leave at guardhouse
        """.trimIndent()

        val parsed = MalaysianLabelParser.parse(shared)

        assertEquals("019-7654321", parsed.phoneNumber)
        assertEquals("47620", parsed.postcode)
        assertEquals(3.0472, parsed.extractedLatitude!!, 0.0001)
        assertEquals(101.5851, parsed.extractedLongitude!!, 0.0001)
        assertEquals("Leave at guardhouse", parsed.note)
    }
}
