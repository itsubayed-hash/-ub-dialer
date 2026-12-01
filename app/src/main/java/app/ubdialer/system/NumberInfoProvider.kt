package app.ubdialer.system

import android.content.Context
import app.ubdialer.core.NumberMeta
import app.ubdialer.core.NumberUtils
import io.michaelrocks.libphonenumber.android.AsYouTypeFormatter
import io.michaelrocks.libphonenumber.android.NumberParseException
import io.michaelrocks.libphonenumber.android.PhoneNumberUtil
import java.util.Locale

data class RegionOption(val code: String, val name: String, val callingCode: Int)

/** Wraps Google's libphonenumber. It knows what a number looks like, never who owns it. */
class NumberInfoProvider(context: Context) {

    private val util: PhoneNumberUtil = PhoneNumberUtil.createInstance(context.applicationContext)

    fun analyze(raw: String, region: String): NumberMeta {
        val cleaned = NumberUtils.clean(raw)
        if (cleaned.isEmpty()) return empty(raw)
        return try {
            val number = util.parse(cleaned, region)
            val e164 = util.format(number, PhoneNumberUtil.PhoneNumberFormat.E164)
            val valid = util.isValidNumber(number)
            var regionCode: String? = util.getRegionCodeForNumber(number)
            if (regionCode == null || regionCode == "ZZ" || regionCode == "001") {
                regionCode = util.getRegionCodeForCountryCode(number.countryCode)
            }
            if (regionCode == "ZZ" || regionCode == "001") regionCode = null
            NumberMeta(
                input = raw,
                e164 = e164,
                valid = valid,
                possible = util.isPossibleNumber(number),
                regionCode = regionCode,
                countryName = regionCode?.let { countryName(it) },
                callingCode = number.countryCode,
                numberType = if (valid) typeLabel(util.getNumberType(number)) else null,
                international = util.format(number, PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL),
                national = util.format(number, PhoneNumberUtil.PhoneNumberFormat.NATIONAL)
            )
        } catch (e: NumberParseException) {
            empty(raw)
        }
    }

    fun newFormatter(region: String): AsYouTypeFormatter = util.getAsYouTypeFormatter(region)

    /** All regions libphonenumber knows, sorted by country name. */
    fun regions(): List<RegionOption> = util.supportedRegions
        .map { RegionOption(it, countryName(it), util.getCountryCodeForRegion(it)) }
        .sortedBy { it.name }

    fun callingCodeFor(region: String): Int = util.getCountryCodeForRegion(region)

    fun countryName(region: String): String {
        val name = try {
            Locale.Builder().setRegion(region).build().getDisplayCountry(Locale.getDefault())
        } catch (_: Exception) {
            ""
        }
        return name.ifBlank { region }
    }

    private fun empty(raw: String) = NumberMeta(raw, null, false, false, null, null, null, null, null, null)

    private fun typeLabel(type: PhoneNumberUtil.PhoneNumberType): String = when (type) {
        PhoneNumberUtil.PhoneNumberType.FIXED_LINE -> "Fixed line"
        PhoneNumberUtil.PhoneNumberType.MOBILE -> "Mobile"
        PhoneNumberUtil.PhoneNumberType.FIXED_LINE_OR_MOBILE -> "Fixed line or mobile"
        PhoneNumberUtil.PhoneNumberType.TOLL_FREE -> "Toll-free"
        PhoneNumberUtil.PhoneNumberType.PREMIUM_RATE -> "Premium rate"
        PhoneNumberUtil.PhoneNumberType.SHARED_COST -> "Shared cost"
        PhoneNumberUtil.PhoneNumberType.VOIP -> "VoIP"
        PhoneNumberUtil.PhoneNumberType.PERSONAL_NUMBER -> "Personal number"
        PhoneNumberUtil.PhoneNumberType.PAGER -> "Pager"
        PhoneNumberUtil.PhoneNumberType.UAN -> "Universal access number"
        PhoneNumberUtil.PhoneNumberType.VOICEMAIL -> "Voicemail"
        else -> "Unknown type"
    }
}
