package app.ubdialer.data.update

import app.ubdialer.core.FeedValidator
import app.ubdialer.core.ParseResult
import app.ubdialer.core.SpamFeedParser
import app.ubdialer.data.db.SourceEntity
import app.ubdialer.data.db.SpamDao
import app.ubdialer.data.db.SpamEntryEntity
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface SourceUpdate {
    val sourceId: String

    data class Updated(override val sourceId: String, val count: Int) : SourceUpdate
    data class NotModified(override val sourceId: String) : SourceUpdate
    data class Unchanged(override val sourceId: String) : SourceUpdate
    data class Failed(override val sourceId: String, val message: String) : SourceUpdate
}

class SpamUpdater(
    private val dao: SpamDao,
    private val http: HttpsFetcher = HttpsFetcher(),
    private val clock: () -> Long = System::currentTimeMillis
) {

    suspend fun updateAll(sources: List<SpamSourceDef> = SpamSources.all): List<SourceUpdate> =
        withContext(Dispatchers.IO) { sources.map { updateOne(it) } }

    private suspend fun updateOne(def: SpamSourceDef): SourceUpdate {
        val now = clock()
        val previous = dao.getSource(def.id)
        try {
            val response = http.get(def.url, previous?.etag, previous?.lastModified)
            if (response.status == 304 || response.body == null) {
                dao.upsertSource(base(def, previous).copy(lastCheckAt = now, lastError = null))
                return SourceUpdate.NotModified(def.id)
            }

            val sha = sha256(response.body)
            if (previous != null && previous.contentSha256 == sha) {
                dao.upsertSource(
                    previous.copy(
                        etag = response.etag ?: previous.etag,
                        lastModified = response.lastModified ?: previous.lastModified,
                        lastCheckAt = now,
                        lastError = null
                    )
                )
                return SourceUpdate.Unchanged(def.id)
            }

            val text = String(response.body, Charsets.UTF_8)
            val parsed: ParseResult = when (def.format) {
                FeedFormat.TELEPH0NE_CSV -> SpamFeedParser.parseTeleph0neCsv(text.lineSequence())
                FeedFormat.JSON_NUMBER_ARRAY -> SpamFeedParser.parseJsonNumberArray(text)
            }

            val problem = FeedValidator.check(parsed, previous?.recordCount ?: 0)
            if (problem != null) {
                dao.upsertSource(base(def, previous).copy(lastCheckAt = now, lastError = problem))
                return SourceUpdate.Failed(def.id, problem)
            }

            // If a number appears twice, keep the most severe entry.
            val entries = parsed.records
                .groupBy { it.number to it.isPrefix }
                .map { (_, rows) ->
                    val best = rows.maxByOrNull { it.severity }!!
                    SpamEntryEntity(best.number, best.isPrefix, def.id, best.severity, best.category)
                }

            val source = SourceEntity(
                id = def.id,
                name = def.name,
                license = def.license,
                attributionUrl = def.attributionUrl,
                etag = response.etag,
                lastModified = response.lastModified,
                contentSha256 = sha,
                recordCount = entries.size,
                importedAt = now,
                lastCheckAt = now,
                lastError = null
            )
            dao.replaceSource(source, entries)
            return SourceUpdate.Updated(def.id, entries.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = e.message ?: e.javaClass.simpleName
            runCatching { dao.upsertSource(base(def, previous).copy(lastCheckAt = now, lastError = message)) }
            return SourceUpdate.Failed(def.id, message)
        }
    }

    private fun base(def: SpamSourceDef, previous: SourceEntity?): SourceEntity = previous ?: SourceEntity(
        id = def.id, name = def.name, license = def.license, attributionUrl = def.attributionUrl,
        etag = null, lastModified = null, contentSha256 = null, recordCount = 0,
        importedAt = 0L, lastCheckAt = 0L, lastError = null
    )

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
