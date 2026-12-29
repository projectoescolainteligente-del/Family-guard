package com.example.data.local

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

@Entity(tableName = "cached_children")
data class CachedChildEntity(
    @PrimaryKey val id: String,
    val name: String,
    val deviceModel: String,
    val online: Boolean,
    val batteryPercent: Int,
    val charging: Boolean,
    val dailyScreenTimeMinutes: Int,
    val dailyLimitMinutes: Int,
    val lastSyncMs: Long,
    val lastLocationLabel: String?
)

@Entity(tableName = "pending_sync_events")
data class PendingSyncEntity(
    @PrimaryKey val dedupKey: String,
    val eventType: String,
    val payloadJson: String,
    val targetOwnerUid: String,
    val createdAtMs: Long,
    val retryCount: Int = 0
)

@Entity(tableName = "cached_audit_logs")
data class CachedAuditEntity(
    @PrimaryKey val id: String,
    val actorName: String,
    val action: String,
    val details: String,
    val timestampMs: Long
)

@Dao
interface FamilyGuardDao {
    @Query("SELECT * FROM cached_children ORDER BY name ASC")
    fun observeChildren(): Flow<List<CachedChildEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChildren(items: List<CachedChildEntity>)

    @Query("DELETE FROM cached_children WHERE id = :childId")
    suspend fun deleteChildById(childId: String)

    @Query("DELETE FROM cached_children")
    suspend fun clearChildren()

    @Query("SELECT * FROM pending_sync_events ORDER BY retryCount ASC, createdAtMs DESC LIMIT 100")
    suspend fun getPendingSyncEvents(): List<PendingSyncEntity>

    @Query("SELECT * FROM pending_sync_events ORDER BY retryCount ASC, createdAtMs DESC LIMIT :limit")
    suspend fun getPendingSyncBatch(limit: Int): List<PendingSyncEntity>

    @Query("SELECT COUNT(*) FROM pending_sync_events")
    suspend fun countPendingSyncEvents(): Int

    @Query("SELECT COUNT(*) FROM pending_sync_events")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueueSyncEvent(event: PendingSyncEntity)

    @Query("DELETE FROM pending_sync_events WHERE dedupKey = :dedupKey")
    suspend fun markSynced(dedupKey: String)

    @Query("UPDATE pending_sync_events SET retryCount = retryCount + 1 WHERE dedupKey = :dedupKey")
    suspend fun incrementRetry(dedupKey: String)

    // Keep offline queue generously bounded (5000 events ≈ 1.5 MB) so multi-day offline history is preserved
    @Query("DELETE FROM pending_sync_events WHERE dedupKey NOT IN (SELECT dedupKey FROM pending_sync_events ORDER BY createdAtMs DESC LIMIT 5000)")
    suspend fun pruneSyncQueue()

    @Query("SELECT * FROM cached_audit_logs ORDER BY timestampMs DESC LIMIT 100")
    fun observeAuditLogs(): Flow<List<CachedAuditEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLogs(items: List<CachedAuditEntity>)

    @Query("DELETE FROM cached_audit_logs WHERE id NOT IN (SELECT id FROM cached_audit_logs ORDER BY timestampMs DESC LIMIT 150)")
    suspend fun pruneAuditLogs()

    @Query("DELETE FROM cached_audit_logs")
    suspend fun clearAuditLogs()
}

@Database(
    entities = [
        CachedChildEntity::class,
        PendingSyncEntity::class,
        CachedAuditEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FamilyGuardDatabase : RoomDatabase() {
    abstract fun familyGuardDao(): FamilyGuardDao

    companion object {
        @Volatile
        private var INSTANCE: FamilyGuardDatabase? = null

        fun getInstance(context: Context): FamilyGuardDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FamilyGuardDatabase::class.java,
                    "family_guard_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
