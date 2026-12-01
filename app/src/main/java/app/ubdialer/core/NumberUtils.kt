package app.ubdialer.core

/** Small, Android-free helpers for phone number strings. */
object NumberUtils {

    /**
     * Keeps digits (including non-Latin digits such as Bengali or Arabic-Indic, converted to 0-9)
     * and one leading plus sign. Everything else is dropped.
     */
    fun clean(raw: String): String {
        val sb = StringBuilder()
        for (c in raw.trim()) {
            val d = Character.digit(c, 10)
            if (d >= 0) {
                sb.append('0' + d)
            } else if (c == '+' && sb.isEmpty()) {
                sb.append('+')
            }
        }
        return sb.toString()
    }

    /** Like [clean] but also keeps * and # so dial codes such as *123# survive. */
    fun cleanDialString(raw: String): String {
        val sb = StringBuilder()
        for (c in raw.trim()) {
            val d = Character.digit(c, 10)
            if (d >= 0) sb.append('0' + d)
            else if (c == '+' || c == '*' || c == '#') sb.append(c)
        }
        return sb.toString()
    }

    fun isDialCode(dial: String): Boolean = dial.contains('*') || dial.contains('#')

    /**
     * Prefixes of an E.164 number that could be listed as a range, longest first.
     * Never shorter than a plus sign and four digits, so a whole country is never matched.
     */
    fun prefixCandidates(e164: String): List<String> {
        if (!e164.startsWith("+")) return emptyList()
        val out = ArrayList<String>()
        var len = e164.length - 1
        while (len >= MIN_PREFIX_LENGTH) {
            out.add(e164.substring(0, len))
            len--
        }
        return out
    }

    const val MIN_PREFIX_LENGTH = 5 // "+" and four digits

    private val E164 = Regex("^\\+[1-9][0-9]{4,14}$")
    private val E164_PREFIX = Regex("^\\+[1-9][0-9]{3,13}$")

    fun isE164(value: String): Boolean = E164.matches(value)
    fun isE164Prefix(value: String): Boolean = E164_PREFIX.matches(value)

    /**
     * Fallback list used only to make sure we are MORE careful, never to stop a call.
     * The real check on a phone is TelephonyManager.isEmergencyNumber.
     */
    private val EMERGENCY_FALLBACK = setOf(
        "112", "911", "999", "000", "110", "119", "100", "101", "102", "108", "122", "123", "190", "191", "192", "193"
    )

    fun isLikelyEmergency(raw: String): Boolean = clean(raw).removePrefix("+") in EMERGENCY_FALLBACK && !raw.trim().startsWith("+")
}
