package com.shiftcal.app.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ShiftCalDao {
    // Shift Presets
    @Query("SELECT * FROM shift_presets ORDER BY sortOrder ASC, id ASC")
    fun observePresets(): Flow<List<ShiftPresetEntity>>

    @Query("SELECT * FROM shift_presets ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllPresets(): List<ShiftPresetEntity>

    @Query("SELECT * FROM shift_presets WHERE id = :id")
    suspend fun getPresetById(id: Long): ShiftPresetEntity?

    @Upsert
    suspend fun upsertPreset(preset: ShiftPresetEntity): Long

    @Query("DELETE FROM shift_presets WHERE id = :id")
    suspend fun deletePreset(id: Long)

    // Shift Assignments
    @Query("SELECT * FROM shift_assignments WHERE dateEpochDay BETWEEN :startEpochDay AND :endEpochDay ORDER BY dateEpochDay ASC")
    fun observeAssignmentsInRange(startEpochDay: Long, endEpochDay: Long): Flow<List<ShiftAssignmentEntity>>

    @Query("SELECT * FROM shift_assignments WHERE dateEpochDay BETWEEN :startEpochDay AND :endEpochDay ORDER BY dateEpochDay ASC")
    suspend fun getAssignmentsInRange(startEpochDay: Long, endEpochDay: Long): List<ShiftAssignmentEntity>

    @Query("SELECT * FROM shift_assignments WHERE dateEpochDay = :epochDay")
    suspend fun getAssignmentForDate(epochDay: Long): ShiftAssignmentEntity?

    @Upsert
    suspend fun upsertAssignment(assignment: ShiftAssignmentEntity)

    @Query("DELETE FROM shift_assignments WHERE dateEpochDay = :epochDay")
    suspend fun deleteAssignmentForDate(epochDay: Long)

    @Query("UPDATE shift_assignments SET presetId = NULL WHERE presetId = :presetId")
    suspend fun detachPresetFromAssignments(presetId: Long)

    // Secondary Tags
    @Query("SELECT * FROM secondary_tags ORDER BY id ASC")
    fun observeSecondaryTags(): Flow<List<SecondaryTagEntity>>

    @Query("SELECT * FROM secondary_tags ORDER BY id ASC")
    suspend fun getAllSecondaryTags(): List<SecondaryTagEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSecondaryTag(tag: SecondaryTagEntity): Long

    @Delete
    suspend fun deleteSecondaryTag(tag: SecondaryTagEntity)
}

@Database(
    entities = [
        ShiftPresetEntity::class,
        ShiftAssignmentEntity::class,
        SecondaryTagEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ShiftCalDatabase : RoomDatabase() {
    abstract fun dao(): ShiftCalDao

    companion object {
        @Volatile
        private var INSTANCE: ShiftCalDatabase? = null

        fun getInstance(context: Context): ShiftCalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ShiftCalDatabase::class.java,
                    "shiftcal.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
