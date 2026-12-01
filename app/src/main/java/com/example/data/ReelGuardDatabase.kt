package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "daily_usage")
data class DailyUsageEntity(
    @androidx.room.PrimaryKey val dayKey: String,
    val totalReels: Int,
    val totalSeconds: Int,
    val extensionsUsed: Int,
    val chatPassesUsed: Int,
    val limitSnapshotReels: Int,
    val limitSnapshotMinutes: Int,
    val updatedAtMillis: Long,
)

@Entity(
    tableName = "app_daily_usage",
    primaryKeys = ["dayKey", "packageName"],
)
data class AppDailyUsageEntity(
    val dayKey: String,
    val packageName: String,
    val reelsCount: Int,
    val secondsSpent: Int,
)

@Dao
interface UsageDao {

    @Query("SELECT * FROM daily_usage ORDER BY dayKey DESC LIMIT 90")
    fun observeLast90Days(): Flow<List<DailyUsageEntity>>

    @Query("SELECT * FROM daily_usage ORDER BY dayKey DESC LIMIT 90")
    suspend fun getLast90DaysOnce(): List<DailyUsageEntity>

    @Query("SELECT * FROM daily_usage WHERE dayKey = :dayKey LIMIT 1")
    suspend fun getDailyUsage(dayKey: String): DailyUsageEntity?

    @Query("SELECT * FROM app_daily_usage WHERE dayKey = :dayKey")
    suspend fun getAppUsageForDay(dayKey: String): List<AppDailyUsageEntity>

    @Query("SELECT * FROM app_daily_usage ORDER BY dayKey DESC")
    suspend fun getAllAppUsageOnce(): List<AppDailyUsageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyUsage(entity: DailyUsageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppDailyUsages(entities: List<AppDailyUsageEntity>)

    @Query("DELETE FROM daily_usage WHERE dayKey < :cutoffDayKey")
    suspend fun pruneDailyOlderThan(cutoffDayKey: String)

    @Query("DELETE FROM app_daily_usage WHERE dayKey < :cutoffDayKey")
    suspend fun pruneAppDailyOlderThan(cutoffDayKey: String)

    @Query("DELETE FROM daily_usage")
    suspend fun clearAllDaily()

    @Query("DELETE FROM app_daily_usage")
    suspend fun clearAllAppDaily()
}

@Database(
    entities = [DailyUsageEntity::class, AppDailyUsageEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class ReelGuardDatabase : RoomDatabase() {
    abstract fun usageDao(): UsageDao

    companion object {
        @Volatile
        private var INSTANCE: ReelGuardDatabase? = null

        fun getInstance(context: Context): ReelGuardDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ReelGuardDatabase::class.java,
                    "reelguard.db",
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
