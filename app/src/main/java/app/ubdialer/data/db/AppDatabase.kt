package app.ubdialer.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SourceEntity::class,
        SpamEntryEntity::class,
        UserReportEntity::class,
        BlockedNumberEntity::class,
        UserLabelEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun spamDao(): SpamDao
    abstract fun userDao(): UserDao

    companion object {
        // Future versions must add a Migration here. We never use destructive fallback,
        // because the block list and the user's reports must survive app updates.
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "ubdialer.db")
                .build()
    }
}
