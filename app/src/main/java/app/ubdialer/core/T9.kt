package app.ubdialer.core

/** Matches typed dial pad digits against contact names (Latin letters only). */
object T9 {
    private const val MAP = "22233344455566677778889999"

    fun toDigits(name: String): String {
        val sb = StringBuilder(name.length)
        for (c in name.lowercase()) {
            when {
                c in 'a'..'z' -> sb.append(MAP[c - 'a'])
                Character.digit(c, 10) >= 0 -> sb.append('0' + Character.digit(c, 10))
                else -> sb.append(' ')
            }
        }
        return sb.toString()
    }

    /** True when [digits] matches the start of the name or the start of any word in it. */
    fun matchesName(name: String, digits: String): Boolean {
        if (digits.isEmpty()) return false
        val t9 = toDigits(name)
        if (t9.startsWith(digits)) return true
        var i = 0
        while (i < t9.length) {
            if (t9[i] == ' ') {
                val start = i + 1
                if (start < t9.length && t9.startsWith(digits, start)) return true
            }
            i++
        }
        return false
    }
}
