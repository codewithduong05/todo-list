package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.EntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryDao {
    @Query(
        """
        SELECT * FROM entries
        WHERE isDeleted = 0 AND isArchived = 0
        ORDER BY isPinned DESC, isCompleted ASC, updatedAt DESC
        """
    )
    fun observeActiveEntries(): Flow<List<EntryEntity>>

    @Query(
        """
        SELECT * FROM entries
        WHERE isDeleted = 0 AND isArchived = 1
        ORDER BY updatedAt DESC
        """
    )
    fun observeArchivedEntries(): Flow<List<EntryEntity>>

    @Query(
        """
        SELECT * FROM entries
        WHERE isDeleted = 1
        ORDER BY updatedAt DESC
        """
    )
    fun observeDeletedEntries(): Flow<List<EntryEntity>>

    @Query(
        """
        SELECT * FROM entries
        WHERE type = 'product' AND isDeleted = 0 AND isArchived = 0
        ORDER BY isPinned DESC, updatedAt DESC
        """
    )
    fun observeActiveProducts(): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<EntryEntity?>

    @Query(
        """
        SELECT price FROM entries
        WHERE price IS NOT NULL AND price > 0 AND isDeleted = 0
        ORDER BY updatedAt DESC
        LIMIT 30
        """
    )
    fun observeRecentPrices(): Flow<List<Double>>

    @Query("SELECT * FROM entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): EntryEntity?

    @Query("SELECT * FROM entries")
    suspend fun getAllSnapshot(): List<EntryEntity>

    @Query("SELECT * FROM entries WHERE syncStatus != 'synced'")
    suspend fun getPendingEntries(): List<EntryEntity>

    @Query("SELECT COUNT(*) FROM entries WHERE syncStatus != 'synced'")
    fun observePendingEntryCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM entries WHERE categoryId = :categoryId AND isDeleted = 0")
    suspend fun countActiveByCategory(categoryId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: EntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<EntryEntity>)

    @Update
    suspend fun update(entry: EntryEntity)

    @Query("UPDATE entries SET categoryId = NULL, updatedAt = :updatedAt WHERE categoryId = :categoryId")
    suspend fun clearCategoryFromEntries(categoryId: String, updatedAt: Long)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun hardDeleteById(id: String)

    @Query("DELETE FROM entries")
    suspend fun deleteAll()
}
