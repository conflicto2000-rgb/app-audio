package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.ScannedFolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScannedFolderDao {

    @Query("SELECT * FROM scanned_folders ORDER BY dateAdded DESC")
    fun getAllFoldersFlow(): Flow<List<ScannedFolderEntity>>

    @Query("SELECT * FROM scanned_folders ORDER BY dateAdded DESC")
    suspend fun getAllFoldersSync(): List<ScannedFolderEntity>

    @Query("SELECT * FROM scanned_folders WHERE uriString = :uriString LIMIT 1")
    suspend fun getFolderByUri(uriString: String): ScannedFolderEntity?

    @Query("SELECT * FROM scanned_folders WHERE id = :id LIMIT 1")
    suspend fun getFolderById(id: Long): ScannedFolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: ScannedFolderEntity): Long

    @Update
    suspend fun updateFolder(folder: ScannedFolderEntity)

    @Delete
    suspend fun deleteFolder(folder: ScannedFolderEntity)

    @Query("UPDATE scanned_folders SET lastScanTimestamp = :timestamp, pdfCountFound = :count WHERE id = :id")
    suspend fun updateScanStats(id: Long, timestamp: Long, count: Int)

    @Query("SELECT COUNT(*) FROM scanned_folders")
    suspend fun getFolderCount(): Int
}
