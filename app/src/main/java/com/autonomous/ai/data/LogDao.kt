package com.autonomous.ai.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LogDao {
    @Query("SELECT * FROM autonomous_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<AutonomousLog>>

    @Query("SELECT * FROM autonomous_logs ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentLogs(limit: Int): Flow<List<AutonomousLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: AutonomousLog): Long

    @Query("DELETE FROM autonomous_logs")
    suspend fun clearAllLogs()

    @Query("DELETE FROM autonomous_logs WHERE id = :id")
    suspend fun deleteLogById(id: Long)
}
