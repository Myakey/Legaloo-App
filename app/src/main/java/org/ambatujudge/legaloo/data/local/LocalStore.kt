package org.ambatujudge.legaloo.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The `/content` bundle as received (one row). [etag] is sent back as `If-None-Match`. */
@Entity(tableName = "content_bundle")
data class ContentBundleEntity(
    @PrimaryKey val id: Int = 0,
    val version: String,
    val etag: String?,
    val json: String,
    val savedAt: Long,
)

/** Last known server copy of a response, by key ("courses", "progress"). */
@Entity(tableName = "cache")
data class CacheEntity(@PrimaryKey val key: String, val json: String, val savedAt: Long)

/**
 * A result played offline (or whose request failed), waiting for `POST /sync`.
 * [json] is the event body exactly as sent. [courseId]/[levelId]/[stars] are kept for the offline lock state.
 */
@Entity(tableName = "pending_event")
data class PendingEventEntity(
    @PrimaryKey val clientId: String,
    val type: String,
    val playedAt: String,
    val json: String,
    val courseId: Int? = null,
    val levelId: Int? = null,
    val stars: Int = 0,
    val createdAt: Long,
)

@Dao
interface LocalDao {
    @Query("SELECT * FROM content_bundle WHERE id = 0")
    suspend fun bundle(): ContentBundleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveBundle(bundle: ContentBundleEntity)

    @Query("SELECT * FROM cache WHERE `key` = :key")
    suspend fun cache(key: String): CacheEntity?

    /** The same row, emitted again whenever it changes. The screens read courses and progress through this. */
    @Query("SELECT * FROM cache WHERE `key` = :key")
    fun observeCache(key: String): Flow<CacheEntity?>

    @Query("DELETE FROM cache WHERE `key` = :key")
    suspend fun removeCache(key: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCache(entry: CacheEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(event: PendingEventEntity)

    /** Oldest first, by when it was played (the server applies them in that order too). */
    @Query("SELECT * FROM pending_event ORDER BY playedAt, createdAt")
    suspend fun pending(): List<PendingEventEntity>

    /** The queue, emitted again whenever an event is added or sent. Drives the offline map and the sync status. */
    @Query("SELECT * FROM pending_event ORDER BY playedAt, createdAt")
    fun observePending(): Flow<List<PendingEventEntity>>

    @Query("SELECT COUNT(*) FROM pending_event")
    suspend fun pendingCount(): Int

    @Query("DELETE FROM pending_event WHERE clientId IN (:ids)")
    suspend fun remove(ids: List<String>)

    @Query("DELETE FROM pending_event")
    suspend fun clearQueue()

    @Query("DELETE FROM cache")
    suspend fun clearCache()

    @Query("DELETE FROM content_bundle")
    suspend fun clearBundle()
}

@Database(entities = [ContentBundleEntity::class, CacheEntity::class, PendingEventEntity::class], version = 1, exportSchema = false)
abstract class LegalooDatabase : RoomDatabase() {
    abstract fun dao(): LocalDao
}

/** The app's Room database. Initialised by the activity and by the sync worker; null in unit tests. */
object LocalStore {
    @Volatile var dao: LocalDao? = null
        private set

    private val _ready = MutableStateFlow<LocalDao?>(null)
    /** [dao] as a flow, so the repository can start observing Room as soon as it is opened. */
    val ready: StateFlow<LocalDao?> = _ready.asStateFlow()

    fun init(context: Context) {
        if (dao != null) return
        synchronized(this) {
            if (dao == null) {
                dao = Room.databaseBuilder(context.applicationContext, LegalooDatabase::class.java, "legaloo.db")
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .dao()
                _ready.value = dao
            }
        }
    }
}
