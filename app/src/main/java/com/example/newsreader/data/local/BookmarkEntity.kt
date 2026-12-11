package com.example.newsreader.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val url: String,
    val title: String,
    val fullText: String,
    val summaryText: String,
    val timestamp: Long = System.currentTimeMillis()
)
