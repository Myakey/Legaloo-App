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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
 * Something done offline, waiting to be sent: a result for `POST /sync` (LEVEL_COMPLETE, JUDGE_VERDICT) or a profile
 * change for `PATCH /me/profile` (PROFILE_UPDATE). [json] is the body exactly as it will be sent.
 * [courseId]/[levelId]/[stars] are kept for the offline lock state.
 * [ownerId] is the account it belongs to: a queue survives logout and is sent when that account logs in again,
 * while another account on the same phone never sees or sends it.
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
    val ownerId: String? = null,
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

    /** One account's queue, oldest first by when it was played (the server applies them in that order too). */
    @Query("SELECT * FROM pending_event WHERE ownerId = :owner ORDER BY playedAt, createdAt")
    suspend fun pending(owner: String): List<PendingEventEntity>

    /** One account's queue, emitted again whenever it changes. Drives the offline map and the sync status. */
    @Query("SELECT * FROM pending_event WHERE ownerId = :owner ORDER BY playedAt, createdAt")
    fun observePending(owner: String): Flow<List<PendingEventEntity>>

    @Query("SELECT COUNT(*) FROM pending_event WHERE ownerId = :owner")
    suspend fun pendingCount(owner: String): Int

    @Query("DELETE FROM pending_event WHERE clientId IN (:ids)")
    suspend fun remove(ids: List<String>)

    /** Removes a profile change only if it wasn't replaced by a newer one while it was being sent. */
    @Query("DELETE FROM pending_event WHERE clientId = :id AND json = :json")
    suspend fun removeIfUnchanged(id: String, json: String)

    /** Account deleted: its queue goes with it (on purpose). */
    @Query("DELETE FROM pending_event WHERE ownerId = :owner")
    suspend fun clearQueue(owner: String)

    /** Rows queued before accounts were recorded belong to the next account that logs in. */
    @Query("UPDATE pending_event SET ownerId = :owner WHERE ownerId IS NULL")
    suspend fun adoptUnowned(owner: String)

    @Query("DELETE FROM cache")
    suspend fun clearCache()

    @Query("DELETE FROM content_bundle")
    suspend fun clearBundle()
}

/**
 * Version history (each version's schema is exported to `app/schemas/`; commit those files):
 * 1. content_bundle, cache, pending_event.
 * 2. pending_event.ownerId ([MIGRATION_1_2]).
 *
 * Every schema change bumps [version] and ships a [Migration]: the sync queue must survive app updates.
 */
@Database(entities = [ContentBundleEntity::class, CacheEntity::class, PendingEventEntity::class], version = 2, exportSchema = true)
abstract class LegalooDatabase : RoomDatabase() {
    abstract fun dao(): LocalDao
}

/** v2: queued items remember their account. Rows already queued belong to the account that was logged in. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `pending_event` ADD COLUMN `ownerId` TEXT")
        db.execSQL("UPDATE `pending_event` SET `ownerId` = (SELECT `json` FROM `cache` WHERE `key` = 'owner')")
    }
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
                    .addMigrations(MIGRATION_1_2)
                    // Upgrades always migrate (a missing Migration fails loudly in testing instead of silently
                    // dropping the queue). Only installing an older build over a newer one may start empty.
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .dao()
                _ready.value = dao
            }
        }
    }
}
