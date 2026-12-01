package app.ubdialer.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class SpamDao {

    @Query(
        "SELECT s.number AS number, s.isPrefix AS isPrefix, s.severity AS severity, " +
            "s.category AS category, s.sourceId AS sourceId, src.name AS sourceName " +
            "FROM spam_entry s INNER JOIN source src ON src.id = s.sourceId " +
            "WHERE (s.isPrefix = 0 AND s.number = :e164) OR (s.isPrefix = 1 AND s.number IN (:prefixes))"
    )
    abstract suspend fun matches(e164: String, prefixes: List<String>): List<SpamMatchRow>

    @Query("SELECT * FROM source ORDER BY name")
    abstract fun observeSources(): Flow<List<SourceEntity>>

    @Query("SELECT * FROM source WHERE id = :id")
    abstract suspend fun getSource(id: String): SourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertSource(source: SourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertEntries(entries: List<SpamEntryEntity>)

    @Query("DELETE FROM spam_entry WHERE sourceId = :sourceId")
    abstract suspend fun deleteEntries(sourceId: String)

    @Query("SELECT COUNT(*) FROM spam_entry")
    abstract fun observeEntryCount(): Flow<Int>

    /** Replaces one list in a single transaction so a failed import never leaves half a list. */
    @Transaction
    open suspend fun replaceSource(source: SourceEntity, entries: List<SpamEntryEntity>) {
        deleteEntries(source.id)
        upsertSource(source)
        insertEntries(entries)
    }
}

@Dao
interface UserDao {
    @Insert
    suspend fun insertReport(report: UserReportEntity): Long

    @Query("SELECT * FROM user_report ORDER BY createdAt DESC")
    fun observeReports(): Flow<List<UserReportEntity>>

    @Query("SELECT type FROM user_report WHERE number = :number AND type IN ('SPAM','NOT_SPAM') ORDER BY createdAt DESC, id DESC LIMIT 1")
    suspend fun latestSpamVote(number: String): String?

    @Query("DELETE FROM user_report WHERE id = :id")
    suspend fun deleteReport(id: Long)

    @Query("DELETE FROM user_report")
    suspend fun clearReports()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLabel(label: UserLabelEntity)

    @Query("SELECT name FROM user_label WHERE number = :number")
    suspend fun labelFor(number: String): String?

    @Query("DELETE FROM user_label")
    suspend fun clearLabels()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun block(entry: BlockedNumberEntity)

    @Query("DELETE FROM blocked_number WHERE number = :number")
    suspend fun unblock(number: String)

    @Query("SELECT COUNT(*) FROM blocked_number WHERE number IN (:numbers)")
    suspend fun blockedCount(numbers: List<String>): Int

    @Query("SELECT * FROM blocked_number ORDER BY createdAt DESC")
    fun observeBlocked(): Flow<List<BlockedNumberEntity>>

    @Query("DELETE FROM blocked_number")
    suspend fun clearBlocked()
}
