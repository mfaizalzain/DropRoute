package com.fmz.droproute.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StopDao {

    @Query(
        """
        SELECT * FROM stops
        ORDER BY
            CASE status
                WHEN 'PENDING' THEN 0
                WHEN 'FAILED' THEN 1
                ELSE 2
            END ASC,
            sequenceOrder ASC,
            createdAt ASC
        """
    )
    fun observeAllStops(): Flow<List<StopEntity>>

    @Query(
        """
        SELECT * FROM stops
        WHERE status = 'PENDING'
        ORDER BY sequenceOrder ASC, createdAt ASC
        """
    )
    fun observePendingStops(): Flow<List<StopEntity>>

    @Query(
        """
        SELECT * FROM stops
        WHERE status = 'PENDING'
        ORDER BY sequenceOrder ASC, createdAt ASC
        """
    )
    suspend fun getPendingStopsOnce(): List<StopEntity>

    @Query("SELECT * FROM stops WHERE id = :id")
    suspend fun getStopById(id: Long): StopEntity?

    @Query("SELECT COALESCE(MAX(sequenceOrder), 0) FROM stops")
    suspend fun getMaxSequenceOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStop(stop: StopEntity): Long

    @Update
    suspend fun updateStop(stop: StopEntity)

    @Update
    suspend fun updateStops(stops: List<StopEntity>)

    @Transaction
    suspend fun replaceOptimizedOrder(stops: List<StopEntity>) {
        updateStops(stops)
    }

    @Query("UPDATE stops SET status = :status, note = :note WHERE id = :id")
    suspend fun updateStopStatus(id: Long, status: DeliveryStatus, note: String?)

    @Query("DELETE FROM stops WHERE id = :id")
    suspend fun deleteStopById(id: Long)

    @Query("DELETE FROM stops WHERE status = 'DELIVERED'")
    suspend fun deleteCompletedStops()

    @Query("DELETE FROM stops")
    suspend fun deleteAllStops()
}
