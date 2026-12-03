package com.example.youtubedownloader

import android.app.Application
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL

class YoutubeDownloaderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Log.d("YoutubeDownloaderApp", "onCreate: Initializing libraries")
        try {
            Log.d("YoutubeDownloaderApp", "Initializing libraries...")
            YoutubeDL.getInstance().init(this)
            FFmpeg.getInstance().init(this)
            Log.d("YoutubeDownloaderApp", "Libraries initialized successfully")
        } catch (e: Exception) {
            Log.e("YoutubeDownloaderApp", "Failed to initialize libraries", e)
        }
    }
}
