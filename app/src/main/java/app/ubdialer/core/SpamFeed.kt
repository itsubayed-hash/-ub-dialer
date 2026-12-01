package app.ubdialer.core

/** One row from a spam list. [number] is E.164, or an E.164 prefix when [isPrefix] is true. */
data class SpamRecord(
    val number: String,
    val isPrefix: Boolean,
    val severity: Int,
    val category: String
)

data class ParseResult(
    val records: List<SpamRecord>,
    val invalidLines: Int,
    val totalLines: Int
)

object SpamFeedParser {

    val KNOWN_CATEGORIES = setOf("spam", "scam", "telemarketing", "robocall")

    /**
     * Teleph0ne list format (CSV with header `number,severity,category`):
     * `+33162*,2,telemarketing` for a range, `+12025550123,3,robocall` for one number.
     */
    fun parseTeleph0neCsv(lines: Sequence<String>): ParseResult {
        val out = ArrayList<SpamRecord>()
        var invalid = 0
        var total = 0
        var first = true
        for (rawLine in lines) {
            val line = rawLine.trim().removePrefix("﻿")
            if (line.isEmpty() || line.startsWith("#")) continue
            if (first) {
                first = false
                if (line.lowercase().startsWith("number")) continue // header
            }
            total++
            val parts = line.split(',')
            if (parts.size < 3) {
                invalid++
                continue
            }
            val numberField = parts[0].trim()
            val isPrefix = numberField.endsWith("*")
            val number = numberField.removeSuffix("*")
            val valid = if (isPrefix) NumberUtils.isE164Prefix(number) else NumberUtils.isE164(number)
            val severity = parts[1].trim().toIntOrNull()
            val category = parts[2].trim().lowercase()
            if (!valid || severity == null || severity !in 1..5 || category !in KNOWN_CATEGORIES) {
                invalid++
                continue
            }
            out.add(SpamRecord(number, isPrefix, severity, category))
        }
        return ParseResult(out, invalid, total)
    }

    /**
     * A JSON array of E.164 strings, as published by PH Scam DB's blocklist feed.
     * Only entries the source itself marks as "block" are in that file, so they get severity 3.
     */
    fun parseJsonNumberArray(text: String, category: String = "scam", severity: Int = 3): ParseResult {
        val trimmed = text.trim().removePrefix("﻿")
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
            return ParseResult(emptyList(), 1, 1)
        }
        val out = ArrayList<SpamRecord>()
        var invalid = 0
        var total = 0
        for (m in STRING_TOKEN.findAll(trimmed)) {
            total++
            val value = m.groupValues[1].trim()
            if (NumberUtils.isE164(value)) {
                out.add(SpamRecord(value, false, severity, category))
            } else {
                invalid++
            }
        }
        return ParseResult(out, invalid, total)
    }

    private val STRING_TOKEN = Regex("\"([^\"]*)\"")
}

object FeedValidator {
    /**
     * Returns an error message when a downloaded list should NOT replace the data on the phone,
     * or null when it looks sane.
     */
    fun check(result: ParseResult, previousCount: Int, maxInvalidRatio: Double = 0.05): String? {
        if (result.records.isEmpty()) return "The list contained no valid numbers."
        val ratio = result.invalidLines.toDouble() / maxOf(1, result.totalLines)
        if (ratio > maxInvalidRatio) return "Too many unreadable lines (${result.invalidLines} of ${result.totalLines})."
        if (previousCount >= 100 && result.records.size < previousCount / 2) {
            return "The new list is less than half the size of the installed one, so it was not applied."
        }
        return null
    }
}
