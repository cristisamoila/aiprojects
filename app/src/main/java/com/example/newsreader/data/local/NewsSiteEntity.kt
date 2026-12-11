package com.example.newsreader.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "news_sites")
data class NewsSiteEntity(
    @PrimaryKey val url: String,
    val name: String,
    val timestamp: Long = System.currentTimeMillis()
)
