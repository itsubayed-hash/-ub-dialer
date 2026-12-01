package app.ubdialer.core

enum class IdentityTier(val label: String) {
    /** Reserved: no free dataset provides verified identities, so nothing produces this today. */
    VERIFIED("Verified identity"),
    /** Reserved for future business directories. */
    BUSINESS("Business identity"),
    /** A name or note that is not verified, such as one the user saved for a number. */
    COMMUNITY("Community-reported identity"),
    KNOWN_CONTACT("Known contact"),
    UNKNOWN("Unknown number")
}

enum class Confidence(val label: String) {
    HIGH("High"), MEDIUM("Medium"), LOW("Low"), NONE("None")
}

enum class SpamLevel { NONE, LOW, HIGH }

enum class ThemeMode { SYSTEM, DARK, LIGHT }

/** Blocking behaviour for numbers found in downloaded lists. User-blocked numbers are always blocked. */
enum class AutoBlockMode { OFF, HIGH_SEVERITY }

/** What libphonenumber can tell about a number. None of this is the owner's identity. */
data class NumberMeta(
    val input: String,
    val e164: String?,
    val valid: Boolean,
    val possible: Boolean,
    val regionCode: String?,
    val countryName: String?,
    val callingCode: Int?,
    val numberType: String?,
    val international: String?,
    val national: String?
)

data class SpamMatch(
    val number: String,
    val isPrefix: Boolean,
    val severity: Int,
    val category: String,
    val sourceId: String,
    val sourceName: String
)

data class ResolveInput(
    val meta: NumberMeta,
    val contactName: String?,
    val userLabel: String?,
    val spamMatches: List<SpamMatch>,
    val userMarkedSpam: Boolean,
    val userMarkedNotSpam: Boolean,
    val blocked: Boolean
)

data class CallerInfo(
    val displayName: String?,
    val tier: IdentityTier,
    val confidence: Confidence,
    val identitySource: String?,
    val spamLevel: SpamLevel,
    val spamConfidence: Confidence,
    val spamCategories: List<String>,
    val spamSources: List<String>,
    val spamSummary: String?,
    val blocked: Boolean,
    val meta: NumberMeta
) {
    val title: String get() = displayName ?: "Unknown Number"
    val isHighSeverityListed: Boolean get() = spamLevel == SpamLevel.HIGH

    /** The same result with spam warnings hidden, for when the user turned warnings off. */
    fun withoutSpam(): CallerInfo = copy(
        spamLevel = SpamLevel.NONE, spamConfidence = Confidence.NONE,
        spamCategories = emptyList(), spamSources = emptyList(), spamSummary = null
    )
}

/**
 * Combines everything known about a number. Rules:
 * - A name is only ever shown when it comes from the user's contacts or the user's own saved note.
 * - Country and number type are shown as facts about the number, never as an identity.
 * - Spam is only reported when a list or the user's own report says so, and never as "confirmed".
 */
object IdentityResolver {

    fun resolve(input: ResolveInput): CallerInfo {
        val name: String?
        val tier: IdentityTier
        val confidence: Confidence
        val source: String?
        when {
            !input.contactName.isNullOrBlank() -> {
                name = input.contactName; tier = IdentityTier.KNOWN_CONTACT
                confidence = Confidence.HIGH; source = "Your contacts"
            }
            !input.userLabel.isNullOrBlank() -> {
                name = input.userLabel; tier = IdentityTier.COMMUNITY
                confidence = Confidence.LOW; source = "Added by you on this device (not verified)"
            }
            else -> {
                name = null; tier = IdentityTier.UNKNOWN
                confidence = Confidence.NONE; source = null
            }
        }

        var level = SpamLevel.NONE
        var spamConf = Confidence.NONE
        var summary: String? = null
        val categories = LinkedHashSet<String>()
        val sources = LinkedHashSet<String>()

        if (input.userMarkedNotSpam) {
            summary = "You marked this number as not spam, so list warnings are hidden."
        } else {
            val exact = input.spamMatches.filter { !it.isPrefix }
            val ranges = input.spamMatches.filter { it.isPrefix }
            val all = exact + ranges
            all.forEach { categories.add(it.category); sources.add(it.sourceName) }
            val maxSeverity = all.maxOfOrNull { it.severity } ?: 0
            if (all.isNotEmpty()) {
                level = if (maxSeverity >= 3) SpamLevel.HIGH else SpamLevel.LOW
                val distinctSources = exact.map { it.sourceId }.toSet().size
                spamConf = when {
                    exact.isEmpty() -> Confidence.LOW
                    distinctSources >= 2 -> Confidence.MEDIUM
                    else -> Confidence.MEDIUM
                }
                val cats = categories.joinToString(", ")
                summary = if (exact.isNotEmpty()) {
                    "Listed by ${sources.joinToString(", ")} as $cats. Community data, not verified."
                } else {
                    "Falls inside a number range that ${sources.joinToString(", ")} lists as $cats. " +
                        "This is a range, not this exact number."
                }
            }
            if (input.userMarkedSpam) {
                if (level == SpamLevel.NONE) {
                    level = SpamLevel.LOW
                    spamConf = Confidence.LOW
                    summary = "You reported this number as spam on this device."
                } else {
                    summary += " You also reported it."
                }
                sources.add("Your report")
            }
        }

        return CallerInfo(
            displayName = name,
            tier = tier,
            confidence = confidence,
            identitySource = source,
            spamLevel = level,
            spamConfidence = spamConf,
            spamCategories = categories.toList(),
            spamSources = sources.toList(),
            spamSummary = summary,
            blocked = input.blocked,
            meta = input.meta
        )
    }

    /** Should a call from this number be rejected automatically? User-blocked numbers always are. */
    fun shouldReject(info: CallerInfo, mode: AutoBlockMode, isEmergency: Boolean): Boolean {
        if (isEmergency) return false
        if (info.blocked) return true
        return mode == AutoBlockMode.HIGH_SEVERITY && info.spamLevel == SpamLevel.HIGH
    }
}
