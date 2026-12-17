package com.fmz.droproute.domain.parser

data class ParsedLabel(
    val recipientName: String? = null,
    val phoneNumber: String? = null,
    val postcode: String? = null,
    val fullAddress: String = "",
    val unitOrBuilding: String? = null,
    val note: String? = null,
    val parcelCount: Int = 1,
    val extractedLatitude: Double? = null,
    val extractedLongitude: Double? = null
)

/**
 * Heuristic + Regex parser tailored for Malaysian courier shipping labels
 * (SPX, LEX, J&T Express, Ninja Van, Pos Laju, Flash, Lalamove) and pasted
 * WhatsApp/Google Maps delivery texts.
 */
object MalaysianLabelParser {

    // Malaysian mobile numbers: 010-019 (011 has 8 trailing digits, others 7-8) or +601X / 601X
    private val MOBILE_PHONE_REGEX = Regex(
        """(?<!\d)(?:\+?60[\s\-]?(?:1[0-9])|01[0-9])[\s\-]?\d{3,4}[\s\-]?\d{4}(?!\d)"""
    )

    // Malaysian landline fallback: 03, 04, 05, 06, 07, 08X, 09
    private val LANDLINE_PHONE_REGEX = Regex(
        """(?<!\d)(?:\+?60[\s\-]?[3-9]|0[3-9])[\s\-]?\d{3,4}[\s\-]?\d{4}(?!\d)"""
    )

    // 5-digit Malaysian postcode (01000 to 98999)
    private val POSTCODE_REGEX = Regex("""(?<!\d)([0-9]{5})(?!\d)""")

    // Coordinate extraction from Google Maps share links or raw coordinates
    private val COORD_REGEXES = listOf(
        Regex("""[?&](?:q|ll|query|destination)=([+-]?\d{1,2}\.\d{3,}),\s*([+-]?\d{1,3}\.\d{3,})"""),
        Regex("""@([+-]?\d{1,2}\.\d{3,}),\s*([+-]?\d{1,3}\.\d{3,})"""),
        Regex("""geo:([+-]?\d{1,2}\.\d{3,}),\s*([+-]?\d{1,3}\.\d{3,})"""),
        Regex("""\b([+-]?\d{1,2}\.\d{4,}),\s*([+-]?\d{1,3}\.\d{4,})\b""")
    )

    private val URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    private val RECIPIENT_HEADER_REGEX = Regex(
        """^(?:to|recipient|receiver|penerima|consignee|deliver\s*to|ship\s*to|attn|name)\s*[:\-]?\s*(.*)$""",
        RegexOption.IGNORE_CASE
    )

    private val SENDER_HEADER_REGEX = Regex(
        """^(?:from|sender|pengirim|shipper|return\s*to|seller)\s*[:\-]?.*$""",
        RegexOption.IGNORE_CASE
    )

    private val NOTE_LINE_REGEX = Regex(
        """^(?:note|notes|remark|remarks|catatan|instruction|msg)\s*[:\-]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )

    private val PARCEL_COUNT_REGEX = Regex(
        """(?i)(?:\b(\d{1,2})\s*(?:parcels?|pcs|boxes|pkgs?|bungkusan)\b|\bx\s*(\d{1,2})\b)"""
    )

    private val COURIER_NOISE_REGEX = Regex(
        """(?i)^(?:spx|shopee\s*express|lex|lazada\s*express|j&t|j\s*&\s*t|ninja\s*van|pos\s*laju|poslaju|dhl|flash\s*express|lalamove|gdex|city-?link|standard\s*delivery|economy\s*delivery|cod|cash\s*on\s*delivery|rm\s*\d+[\d.,]*|weight|berat|qty|order\s*id|tracking|awb|waybill|sort\s*code|hub|drop\s*off|pickup|paid|prepaid|\d{1,2}[/-]\d{1,2}[/-]\d{2,4}).*$"""
    )

    // Tracking codes like SPXMY041234567890, MY24981273912, NVMMY12345678, 62001234567890
    private val TRACKING_ID_REGEX = Regex(
        """^(?:[A-Z]{2,6}\d{7,}|[0-9]{10,}|[A-Z0-9]{12,})$"""
    )

    private val ADDRESS_KEYWORDS = listOf(
        "jalan", "jln", "lorong", "lrg", "persiaran", "lebuh", "lebuhraya", "lintang", "solok",
        "taman", "tmn", "kampung", "kg", "kg.", "seksyen", "sec", "bandar", "bdr", "desa",
        "bukit", "bkt", "puncak", "subang", "petaling", "shah alam", "puchong", "klang",
        "cheras", "ampang", "kajang", "bangi", "cyberjaya", "putrajaya", "damansara",
        "kepong", "setapak", "wangsa maju", "rawang", "serdang", "seri kembangan", "usj",
        "ss1", "ss2", "ss15", "ss18", "ttdi", "mont kiara", "bangsar", "sentul",
        "selangor", "kuala lumpur", "w.p.", "wp ", "wilayah persekutuan", "johor",
        "johor bahru", "penang", "pulau pinang", "georgetown", "butterworth", "bayan lepas",
        "perak", "ipoh", "kedah", "alor setar", "sungai petani", "kelantan", "kota bharu",
        "terengganu", "kuala terengganu", "pahang", "kuantan", "negeri sembilan", "seremban",
        "melaka", "malacca", "sabah", "kota kinabalu", "sarawak", "kuching", "miri", "sibu",
        "perlis", "kangar", "labuan", "malaysia",
        "no.", "no ", "lot ", "blok", "block", "blk", "unit", "tingkat", "tkt", "level", "lvl",
        "residensi", "residence", "residency", "kondo", "condo", "condominium", "kondominium",
        "apartment", "apt", "pangsapuri", "flat", "suite", "menara", "tower", "plaza", "mall"
    )

    private val UNIT_BUILDING_REGEX = Regex(
        """(?i)(?:\b(?:blok|block|blk)\s*[a-z0-9\-]+|\b(?:unit|suite|level|lvl|tingkat|tkt|floor|flr)\s*[#a-z0-9\-]+|\b[a-z]{1,2}-\d{1,3}-\d{1,3}[a-z]?\b|\b(?:residensi|residence|residency|condominium|kondominium|condo|apartment|pangsapuri|menara|tower|villa|heights|court|vista)\b[^,\n]*)"""
    )

    fun parse(rawText: String): ParsedLabel {
        if (rawText.isBlank()) return ParsedLabel()

        // Extract coordinates if shared from Google Maps / Waze
        val coords = extractCoordinates(rawText)

        // Isolate recipient section if both sender and recipient blocks appear on the label
        val focusedLines = isolateRecipientSection(rawText)

        // Extract parcel count hint if present
        val parcelCount = extractParcelCount(rawText)

        // Extract explicit delivery note lines
        var note: String? = null
        val contentLines = mutableListOf<String>()
        for (line in focusedLines) {
            val noteMatch = NOTE_LINE_REGEX.matchEntire(line)
            if (noteMatch != null) {
                val extracted = noteMatch.groupValues[1].trim()
                if (extracted.isNotBlank()) {
                    note = listOfNotNull(note, extracted).joinToString("; ")
                }
                continue
            }
            // Also detect inline guardhouse/drop-off notes
            if (
                line.contains("guardhouse", ignoreCase = true) ||
                line.contains("guard house", ignoreCase = true) ||
                line.contains("pondok pengawal", ignoreCase = true) ||
                line.contains("leave at", ignoreCase = true) ||
                line.contains("letak di", ignoreCase = true) ||
                line.contains("call before", ignoreCase = true)
            ) {
                if (!containsAddressKeyword(line) && !POSTCODE_REGEX.containsMatchIn(line)) {
                    note = listOfNotNull(note, line).joinToString("; ")
                    continue
                }
            }
            contentLines.add(line)
        }

        val joinedFocused = contentLines.joinToString("\n")

        // Extract Malaysian phone number (prefer mobile)
        val rawPhone = extractPhoneNumber(joinedFocused) ?: extractPhoneNumber(rawText)
        val formattedPhone = rawPhone?.let(::formatMalaysianPhone)

        // Remove phone and URLs from lines when hunting for postcode, address, and recipient name
        val linesWithoutUrlsAndPhones = contentLines.mapNotNull { line ->
            var cleaned = URL_REGEX.replace(line, " ")
            if (rawPhone != null) {
                cleaned = cleaned.replace(rawPhone, " ")
            }
            cleaned = MOBILE_PHONE_REGEX.replace(cleaned, " ")
            cleaned = LANDLINE_PHONE_REGEX.replace(cleaned, " ")
            cleaned = cleaned.replace(Regex("""(?i)\b(?:tel|hp|phone|mobile|no\.?\s*tel)\s*[:\-]?\s*"""), "")
            cleaned = cleaned.replace(Regex("""\s+"""), " ").trim().trim(',', '-', '|')
            cleaned.takeIf { it.isNotBlank() && !isNoiseLine(it) }
        }

        // Extract 5-digit Malaysian postcode
        val postcode = extractPostcode(linesWithoutUrlsAndPhones)

        // Find address lines around postcode and address keywords
        val addressIndices = findAddressLineIndices(linesWithoutUrlsAndPhones, postcode)

        val addressLines = addressIndices.map { linesWithoutUrlsAndPhones[it] }
        val fullAddress = addressLines
            .joinToString(", ")
            .replace(Regex(""",\s*,+"""), ",")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim(',')

        // Extract unit / condo / building line or fragment
        val unitOrBuilding = extractUnitOrBuilding(addressLines)

        // Extract recipient name (explicit header or clean name line before the address)
        val recipientName = extractRecipientName(
            originalFocusedLines = contentLines,
            cleanedLines = linesWithoutUrlsAndPhones,
            addressIndices = addressIndices
        )

        // Fallback address if heuristic found nothing (e.g. short freeform paste or Maps pin)
        val resolvedAddress = when {
            fullAddress.isNotBlank() -> fullAddress
            linesWithoutUrlsAndPhones.isNotEmpty() -> linesWithoutUrlsAndPhones.joinToString(", ")
            coords != null -> String.format("%.5f, %.5f", coords.first, coords.second)
            else -> rawText.trim()
        }

        return ParsedLabel(
            recipientName = recipientName,
            phoneNumber = formattedPhone,
            postcode = postcode,
            fullAddress = resolvedAddress,
            unitOrBuilding = unitOrBuilding,
            note = note,
            parcelCount = parcelCount,
            extractedLatitude = coords?.first,
            extractedLongitude = coords?.second
        )
    }

    private fun isolateRecipientSection(rawText: String): List<String> {
        val rawLines = rawText
            .replace("\r\n", "\n")
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val recipientStartIdx = rawLines.indexOfFirst { RECIPIENT_HEADER_REGEX.matches(it) }
        val senderStartIdx = rawLines.indexOfFirst { SENDER_HEADER_REGEX.matches(it) }

        val sliced = when {
            // Both headers exist: keep only the recipient block
            recipientStartIdx >= 0 && senderStartIdx >= 0 -> {
                if (recipientStartIdx < senderStartIdx) {
                    rawLines.subList(recipientStartIdx, senderStartIdx)
                } else {
                    rawLines.subList(recipientStartIdx, rawLines.size)
                }
            }
            // Only recipient header exists: start from it
            recipientStartIdx >= 0 -> rawLines.subList(recipientStartIdx, rawLines.size)
            // Only sender header at top: keep everything if no clear split, or drop first 3 sender lines if long
            senderStartIdx == 0 && rawLines.size > 5 -> rawLines.drop(3)
            else -> rawLines
        }

        return sliced.filterNot { SENDER_HEADER_REGEX.matches(it) }
    }

    private fun extractPhoneNumber(text: String): String? {
        MOBILE_PHONE_REGEX.find(text)?.value?.let { return it.trim() }
        LANDLINE_PHONE_REGEX.find(text)?.value?.let { return it.trim() }
        return null
    }

    internal fun formatMalaysianPhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        val local = when {
            digits.startsWith("60") && digits.length in 10..12 -> "0" + digits.removePrefix("60")
            digits.startsWith("0") -> digits
            else -> return raw.trim()
        }
        return when {
            local.startsWith("011") && local.length == 11 -> "${local.substring(0, 3)}-${local.substring(3)}"
            local.startsWith("01") && local.length in 10..11 -> "${local.substring(0, 3)}-${local.substring(3)}"
            local.startsWith("03") && local.length == 10 -> "${local.substring(0, 2)}-${local.substring(2)}"
            else -> local
        }
    }

    private fun extractPostcode(lines: List<String>): String? {
        // Search from bottom-up because postcodes usually appear near the end of Malaysian addresses
        for (line in lines.asReversed()) {
            val matches = POSTCODE_REGEX.findAll(line).map { it.groupValues[1] }.toList()
            val valid = matches.firstOrNull { code ->
                val num = code.toIntOrNull() ?: return@firstOrNull false
                num in 1000..98999
            }
            if (valid != null) return valid
        }
        return null
    }

    private fun findAddressLineIndices(lines: List<String>, postcode: String?): List<Int> {
        if (lines.isEmpty()) return emptyList()

        val postcodeIdx = if (postcode != null) {
            lines.indexOfLast { it.contains(postcode) }
        } else {
            -1
        }

        val keywordIndices = lines.indices.filter { idx ->
            val line = lines[idx]
            !RECIPIENT_HEADER_REGEX.matches(line) &&
                (containsAddressKeyword(line) || UNIT_BUILDING_REGEX.containsMatchIn(line) || looksLikeStreetOrNumber(line))
        }

        if (postcodeIdx == -1 && keywordIndices.isEmpty()) {
            return emptyList()
        }

        val minIdx = when {
            keywordIndices.isNotEmpty() && postcodeIdx >= 0 -> minOf(keywordIndices.first(), (postcodeIdx - 2).coerceAtLeast(0))
            keywordIndices.isNotEmpty() -> keywordIndices.first()
            else -> (postcodeIdx - 2).coerceAtLeast(0)
        }

        val maxIdx = when {
            postcodeIdx >= 0 && keywordIndices.isNotEmpty() -> maxOf(postcodeIdx, keywordIndices.last())
            postcodeIdx >= 0 -> postcodeIdx
            else -> keywordIndices.last()
        }

        val result = mutableListOf<Int>()
        for (i in minIdx..maxIdx) {
            val line = lines[i]
            // Avoid accidentally pulling a pure recipient name line above the first street keyword
            if (i == minIdx && postcodeIdx != i && !containsAddressKeyword(line) && !looksLikeStreetOrNumber(line) && !UNIT_BUILDING_REGEX.containsMatchIn(line)) {
                continue
            }
            // Strip leading "Address:" / "Alamat:" label if present
            if (!RECIPIENT_HEADER_REGEX.matches(line)) {
                result.add(i)
            }
        }
        return result
    }

    private fun extractUnitOrBuilding(addressLines: List<String>): String? {
        if (addressLines.isEmpty()) return null
        val firstLine = addressLines.first()
        val unitMatch = UNIT_BUILDING_REGEX.find(firstLine)
        if (unitMatch != null) {
            // Return the first segment (before street comma) if it looks like unit + condo name
            val firstClause = firstLine.split(",").take(2).joinToString(", ").trim()
            return if (firstClause.length <= 64) firstClause else unitMatch.value.trim()
        }

        for (line in addressLines.take(2)) {
            val match = UNIT_BUILDING_REGEX.find(line)
            if (match != null) {
                return match.value.trim()
            }
        }
        return null
    }

    private fun extractRecipientName(
        originalFocusedLines: List<String>,
        cleanedLines: List<String>,
        addressIndices: List<Int>
    ): String? {
        // 1. Explicit header like "To: Ahmad Faizal" or "Recipient: Siti Nurhaliza"
        for (i in originalFocusedLines.indices) {
            val line = originalFocusedLines[i]
            val match = RECIPIENT_HEADER_REGEX.matchEntire(line) ?: continue
            val inlineValue = cleanCandidateName(match.groupValues[1])
            if (inlineValue != null) return inlineValue

            // Otherwise check the very next line
            val nextLine = originalFocusedLines.getOrNull(i + 1)
            val nextCandidate = nextLine?.let(::cleanCandidateName)
            if (nextCandidate != null) return nextCandidate
        }

        // 2. Heuristic: first non-address line above the address block that looks like a person's name
        val firstAddressIdx = addressIndices.firstOrNull() ?: cleanedLines.size
        for (i in 0 until firstAddressIdx) {
            val candidate = cleanCandidateName(cleanedLines[i])
            if (candidate != null) return candidate
        }

        return null
    }

    private fun cleanCandidateName(raw: String): String? {
        var s = URL_REGEX.replace(raw, "")
        s = MOBILE_PHONE_REGEX.replace(s, "")
        s = LANDLINE_PHONE_REGEX.replace(s, "")
        s = s.replace(Regex("""[|/,]+$"""), "").trim()
        if (s.length !in 2..50) return null
        if (isNoiseLine(s)) return null
        if (containsAddressKeyword(s)) return null
        if (POSTCODE_REGEX.containsMatchIn(s)) return null
        // Names shouldn't be mostly digits
        val digitCount = s.count { it.isDigit() }
        if (digitCount > 2) return null
        val letterCount = s.count { it.isLetter() }
        if (letterCount < 2) return null
        return s
    }

    private fun extractParcelCount(rawText: String): Int {
        val match = PARCEL_COUNT_REGEX.find(rawText) ?: return 1
        val count = (match.groupValues[1].ifBlank { match.groupValues[2] }).toIntOrNull() ?: 1
        return count.coerceIn(1, 99)
    }

    private fun extractCoordinates(rawText: String): Pair<Double, Double>? {
        for (regex in COORD_REGEXES) {
            val match = regex.find(rawText) ?: continue
            val lat = match.groupValues[1].toDoubleOrNull() ?: continue
            val lng = match.groupValues[2].toDoubleOrNull() ?: continue
            if (lat in -90.0..90.0 && lng in -180.0..180.0 && !(lat == 0.0 && lng == 0.0)) {
                return lat to lng
            }
        }
        return null
    }

    private fun containsAddressKeyword(line: String): Boolean {
        val lower = line.lowercase()
        return ADDRESS_KEYWORDS.any { keyword ->
            val idx = lower.indexOf(keyword)
            if (idx < 0) return@any false
            val beforeOk = idx == 0 || !lower[idx - 1].isLetterOrDigit()
            beforeOk
        }
    }

    private fun looksLikeStreetOrNumber(line: String): Boolean {
        return Regex("""^(?:no\.?\s*)?\d+[a-z]?[\s,/-]""", RegexOption.IGNORE_CASE).containsMatchIn(line)
    }

    private fun isNoiseLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.length <= 1) return true
        if (TRACKING_ID_REGEX.matches(trimmed.replace(" ", ""))) return true
        if (COURIER_NOISE_REGEX.matches(trimmed)) return true
        return false
    }
}
