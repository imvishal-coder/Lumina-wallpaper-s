package com.example.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "wallpapers")
data class WallpaperEntity(
    @PrimaryKey val id: String,
    val url: String,
    val thumbnailUrl: String,
    val title: String,
    val author: String,
    val category: String,
    val isFavorite: Boolean = false,
    val isCached: Boolean = false,
    val localPath: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val description: String = ""
)
