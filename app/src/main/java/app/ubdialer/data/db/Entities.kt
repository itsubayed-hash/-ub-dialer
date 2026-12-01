package app.ubdialer.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** One downloadable spam list and what we know about its last download. */
@Entity(tableName = "source")
data class SourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val license: String,
    val attributionUrl: String,
    val etag: String?,
    val lastModified: String?,
    val contentSha256: String?,
    val recordCount: Int,
    val importedAt: Long,
    val lastCheckAt: Long,
    val lastError: String?
)

/** A listed number (isPrefix = false) or number range (isPrefix = true), always E.164. */
@Entity(
    tableName = "spam_entry",
    primaryKeys = ["number", "isPrefix", "sourceId"],
    indices = [Index("number")]
)
data class SpamEntryEntity(
    val number: String,
    val isPrefix: Boolean,
    val sourceId: String,
    val severity: Int,
    val category: String
)

/** What the user told us on this device. Never uploaded. */
@Entity(tableName = "user_report", indices = [Index("number")])
data class UserReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val number: String,
    val type: String,
    val category: String?,
    val note: String?,
    val suggestedName: String?,
    val createdAt: Long
)

@Entity(tableName = "blocked_number")
data class BlockedNumberEntity(
    @PrimaryKey val number: String,
    val label: String?,
    val reason: String?,
    val createdAt: Long
)

/** A name the user typed for a number that is not in their contacts. */
@Entity(tableName = "user_label")
data class UserLabelEntity(
    @PrimaryKey val number: String,
    val name: String,
    val createdAt: Long
)

object ReportTypes {
    const val SPAM = "SPAM"
    const val NOT_SPAM = "NOT_SPAM"
    const val CORRECTION = "CORRECTION"
}

data class SpamMatchRow(
    val number: String,
    val isPrefix: Boolean,
    val severity: Int,
    val category: String,
    val sourceId: String,
    val sourceName: String
)
