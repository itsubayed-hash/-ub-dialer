package app.ubdialer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberUtilsTest {
    @Test fun cleanKeepsDigitsAndLeadingPlus() {
        assertEquals("+8801712345678", NumberUtils.clean(" +880 1712-345 678 "))
        assertEquals("0171", NumberUtils.clean("(0171)"))
    }

    @Test fun cleanConvertsBengaliDigits() {
        assertEquals("01712345678", NumberUtils.clean("০১৭১২৩৪৫৬৭৮"))
    }

    @Test fun plusOnlyAllowedFirst() {
        assertEquals("12", NumberUtils.clean("1+2"))
    }

    @Test fun dialCodesKeepStarAndHash() {
        assertEquals("*123#", NumberUtils.cleanDialString("*123#"))
        assertTrue(NumberUtils.isDialCode("*123#"))
        assertFalse(NumberUtils.isDialCode("0171"))
    }

    @Test fun prefixCandidatesAreLongestFirstAndNeverTooShort() {
        val c = NumberUtils.prefixCandidates("+33162123456")
        assertEquals("+3316212345", c.first())
        assertEquals("+3316", c.last())
        assertTrue(c.all { it.length >= NumberUtils.MIN_PREFIX_LENGTH })
        assertTrue(NumberUtils.prefixCandidates("0171").isEmpty())
    }

    @Test fun e164Validation() {
        assertTrue(NumberUtils.isE164("+12025550123"))
        assertFalse(NumberUtils.isE164("12025550123"))
        assertFalse(NumberUtils.isE164("+0123456"))
        assertTrue(NumberUtils.isE164Prefix("+33162"))
        assertFalse(NumberUtils.isE164Prefix("+33"))
    }

    @Test fun emergencyFallback() {
        assertTrue(NumberUtils.isLikelyEmergency("999"))
        assertTrue(NumberUtils.isLikelyEmergency("112"))
        assertFalse(NumberUtils.isLikelyEmergency("+999"))
        assertFalse(NumberUtils.isLikelyEmergency("01712345678"))
    }
}

class T9Test {
    @Test fun matchesNameStartAndWordStart() {
        assertTrue(T9.matchesName("Alice Brown", "25423")) // alice
        assertTrue(T9.matchesName("Alice Brown", "27696")) // brown (second word)
        assertFalse(T9.matchesName("Alice Brown", "999"))
        assertFalse(T9.matchesName("Alice", ""))
    }
}

class SpamFeedTest {
    @Test fun parsesTeleph0neCsv() {
        val csv = """
            number,severity,category
            +33162*,2,telemarketing
            +12025550123,3,robocall
            bad line
            +12025550124,9,spam
            +12025550125,3,unknowncat
        """.trimIndent().lineSequence()
        val r = SpamFeedParser.parseTeleph0neCsv(csv)
        assertEquals(2, r.records.size)
        assertEquals(3, r.invalidLines)
        val range = r.records.first { it.isPrefix }
        assertEquals("+33162", range.number)
        assertEquals(2, range.severity)
        assertEquals("robocall", r.records.first { !it.isPrefix }.category)
    }

    @Test fun parsesJsonArray() {
        val r = SpamFeedParser.parseJsonNumberArray("[\"+639171234567\", \"+63281234567\", \"nope\"]")
        assertEquals(2, r.records.size)
        assertEquals(1, r.invalidLines)
        assertTrue(r.records.all { it.severity == 3 && it.category == "scam" })
    }

    @Test fun rejectsNonArrayJson() {
        val r = SpamFeedParser.parseJsonNumberArray("<html>error</html>")
        assertTrue(r.records.isEmpty())
        assertNotNull(FeedValidator.check(r, 0))
    }

    @Test fun validatorBlocksSuspiciousUpdates() {
        val ok = ParseResult(List(200) { SpamRecord("+1202555" + (1000 + it), false, 3, "spam") }, 0, 200)
        assertNull(FeedValidator.check(ok, 150))
        val shrunk = ParseResult(ok.records.take(50), 0, 50)
        assertNotNull(FeedValidator.check(shrunk, 200))
        val messy = ParseResult(ok.records, 40, 240)
        assertNotNull(FeedValidator.check(messy, 0))
    }
}

class IdentityResolverTest {
    private val meta = NumberMeta(
        input = "+12025550123", e164 = "+12025550123", valid = true, possible = true,
        regionCode = "US", countryName = "United States", callingCode = 1,
        numberType = "Fixed line or mobile", international = "+1 202-555-0123", national = "(202) 555-0123"
    )

    private fun input(
        contact: String? = null, label: String? = null, matches: List<SpamMatch> = emptyList(),
        spam: Boolean = false, notSpam: Boolean = false, blocked: Boolean = false
    ) = ResolveInput(meta, contact, label, matches, spam, notSpam, blocked)

    private fun match(sev: Int, prefix: Boolean = false, id: String = "a") =
        SpamMatch("+12025550123", prefix, sev, "robocall", id, "Source $id")

    @Test fun unknownWhenNothingKnown() {
        val r = IdentityResolver.resolve(input())
        assertEquals(IdentityTier.UNKNOWN, r.tier)
        assertNull(r.displayName)
        assertEquals("Unknown Number", r.title)
        assertEquals(SpamLevel.NONE, r.spamLevel)
    }

    @Test fun contactBeatsLabel() {
        val r = IdentityResolver.resolve(input(contact = "Mum", label = "Someone"))
        assertEquals("Mum", r.displayName)
        assertEquals(IdentityTier.KNOWN_CONTACT, r.tier)
        assertEquals(Confidence.HIGH, r.confidence)
    }

    @Test fun userLabelIsLowConfidenceCommunity() {
        val r = IdentityResolver.resolve(input(label = "Plumber"))
        assertEquals(IdentityTier.COMMUNITY, r.tier)
        assertEquals(Confidence.LOW, r.confidence)
    }

    @Test fun countryAloneNeverCreatesAName() {
        val r = IdentityResolver.resolve(input())
        assertNull(r.displayName)
        assertEquals("United States", r.meta.countryName)
    }

    @Test fun severityDecidesLevel() {
        assertEquals(SpamLevel.LOW, IdentityResolver.resolve(input(matches = listOf(match(2)))).spamLevel)
        assertEquals(SpamLevel.HIGH, IdentityResolver.resolve(input(matches = listOf(match(3)))).spamLevel)
    }

    @Test fun rangeMatchHasLowConfidenceAndSaysRange() {
        val r = IdentityResolver.resolve(input(matches = listOf(match(2, prefix = true))))
        assertEquals(Confidence.LOW, r.spamConfidence)
        assertTrue(r.spamSummary!!.contains("range"))
    }

    @Test fun notSpamOverridesLists() {
        val r = IdentityResolver.resolve(input(matches = listOf(match(5)), notSpam = true))
        assertEquals(SpamLevel.NONE, r.spamLevel)
    }

    @Test fun userSpamReportAloneIsLowLevel() {
        val r = IdentityResolver.resolve(input(spam = true))
        assertEquals(SpamLevel.LOW, r.spamLevel)
        assertEquals(Confidence.LOW, r.spamConfidence)
    }

    @Test fun autoBlockRules() {
        val high = IdentityResolver.resolve(input(matches = listOf(match(3))))
        val low = IdentityResolver.resolve(input(matches = listOf(match(2))))
        val blocked = IdentityResolver.resolve(input(blocked = true))
        assertFalse(IdentityResolver.shouldReject(high, AutoBlockMode.OFF, false))
        assertTrue(IdentityResolver.shouldReject(high, AutoBlockMode.HIGH_SEVERITY, false))
        assertFalse(IdentityResolver.shouldReject(low, AutoBlockMode.HIGH_SEVERITY, false))
        assertTrue(IdentityResolver.shouldReject(blocked, AutoBlockMode.OFF, false))
    }

    @Test fun emergencyIsNeverRejected() {
        val blocked = IdentityResolver.resolve(input(blocked = true, matches = listOf(match(5))))
        assertFalse(IdentityResolver.shouldReject(blocked, AutoBlockMode.HIGH_SEVERITY, true))
    }
}
