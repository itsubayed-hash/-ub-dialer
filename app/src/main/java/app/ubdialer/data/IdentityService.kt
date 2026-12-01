package app.ubdialer.data

import app.ubdialer.core.CallerInfo
import app.ubdialer.core.IdentityResolver
import app.ubdialer.core.NumberUtils
import app.ubdialer.core.ResolveInput
import app.ubdialer.core.SpamMatch
import app.ubdialer.data.db.BlockedNumberEntity
import app.ubdialer.data.db.ReportTypes
import app.ubdialer.data.db.SpamDao
import app.ubdialer.data.db.UserDao
import app.ubdialer.data.db.UserLabelEntity
import app.ubdialer.data.db.UserReportEntity
import app.ubdialer.system.ContactsRepository
import app.ubdialer.system.NumberInfoProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Looks a number up using only data stored on this phone. Works offline. */
class IdentityService(
    private val numbers: NumberInfoProvider,
    private val contacts: ContactsRepository,
    private val spam: SpamDao,
    private val user: UserDao
) {

    suspend fun identify(raw: String, region: String): CallerInfo = withContext(Dispatchers.IO) {
        val meta = numbers.analyze(raw, region)
        val keys = keysFor(raw, meta.e164)
        val key = keys.firstOrNull().orEmpty()

        val contactName = contacts.lookupName(raw)
        val label = keys.firstNotNullOfOrNull { user.labelFor(it) }
        val matches = meta.e164?.let { e164 ->
            spam.matches(e164, NumberUtils.prefixCandidates(e164)).map {
                SpamMatch(it.number, it.isPrefix, it.severity, it.category, it.sourceId, it.sourceName)
            }
        }.orEmpty()
        val vote = if (key.isNotEmpty()) user.latestSpamVote(key) else null
        val blocked = keys.isNotEmpty() && user.blockedCount(keys) > 0

        IdentityResolver.resolve(
            ResolveInput(
                meta = meta,
                contactName = contactName,
                userLabel = label,
                spamMatches = matches,
                userMarkedSpam = vote == ReportTypes.SPAM,
                userMarkedNotSpam = vote == ReportTypes.NOT_SPAM,
                blocked = blocked
            )
        )
    }

    /** Storage keys for a number: E.164 when it could be parsed, plus the digits as typed. */
    private fun keysFor(raw: String, e164: String?): List<String> {
        val cleaned = NumberUtils.clean(raw)
        return listOfNotNull(e164, cleaned.takeIf { it.isNotEmpty() && it != e164 })
    }

    fun primaryKey(raw: String, region: String): String =
        numbers.analyze(raw, region).e164 ?: NumberUtils.clean(raw)

    suspend fun block(raw: String, region: String, label: String? = null, reason: String? = null) {
        val key = primaryKey(raw, region)
        if (key.isNotEmpty()) user.block(BlockedNumberEntity(key, label, reason, System.currentTimeMillis()))
    }

    suspend fun unblock(raw: String, region: String) {
        val meta = numbers.analyze(raw, region)
        keysFor(raw, meta.e164).forEach { user.unblock(it) }
    }

    /** Stores a report on this device only. There is no server to send it to. */
    suspend fun report(
        raw: String, region: String, type: String, category: String?, note: String?, suggestedName: String?
    ) {
        val key = primaryKey(raw, region)
        if (key.isEmpty()) return
        val now = System.currentTimeMillis()
        user.insertReport(UserReportEntity(0, key, type, category, note?.takeIf { it.isNotBlank() }, suggestedName?.takeIf { it.isNotBlank() }, now))
        if (!suggestedName.isNullOrBlank()) user.upsertLabel(UserLabelEntity(key, suggestedName.trim(), now))
    }

    suspend fun saveLabel(raw: String, region: String, name: String) {
        val key = primaryKey(raw, region)
        if (key.isNotEmpty() && name.isNotBlank()) user.upsertLabel(UserLabelEntity(key, name.trim(), System.currentTimeMillis()))
    }
}
