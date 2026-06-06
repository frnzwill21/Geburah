package com.example.geburah.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val sourceUrl: String,
    val downloadUrl: String,
    val title: String,
    val filePath: String,
    val fileSize: Long,
    val status: String, // "PENDING", "DOWNLOADING", "COMPLETED", "FAILED"
    val progress: Int, // 0-100
    val mimeType: String,
    val timestamp: Long = System.currentTimeMillis(),
    val platform: String, // "youtube", "instagram", "tiktok", "other"
    val thumbnailUrl: String? = null
)
