package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scanned_folders")
data class ScannedFolderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val uriString: String,
    val displayName: String,
    val dateAdded: Long = System.currentTimeMillis(),
    val lastScanTimestamp: Long = 0L,
    val pdfCountFound: Int = 0
)
