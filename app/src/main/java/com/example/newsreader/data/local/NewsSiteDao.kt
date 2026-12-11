package com.example.newsreader.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface NewsSiteDao {
    @Query("SELECT * FROM news_sites ORDER BY timestamp ASC")
    fun getAllNewsSites(): Flow<List<NewsSiteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNewsSite(site: NewsSiteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sites: List<NewsSiteEntity>)

    @Query("DELETE FROM news_sites WHERE url = :url")
    suspend fun deleteNewsSiteByUrl(url: String)
}
