package com.example.youtubedownloader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.example.youtubedownloader.databinding.ActivityMainBinding
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        handleIntent(intent)

        binding.btnDownload.setOnClickListener {
            val rawUrl = binding.etUrl.text.toString().trim()
            val startTime = binding.etStartTime.text.toString().trim()
            val endTime = binding.etEndTime.text.toString().trim()
            val videoName = binding.etFileName.text.toString().trim()

            val url = extractUrl(rawUrl)

            Log.d("MainActivity", "Download clicked. Raw: $rawUrl, Extracted: $url, Start: $startTime, End: $endTime, Name: $videoName")

            if (url.isEmpty() || !url.startsWith("http")) {
                Log.w("MainActivity", "Invalid URL: $url")
                Toast.makeText(this, "Please enter a valid YouTube URL", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            lifecycleScope.launch {
                try {
                    binding.btnDownload.isEnabled = false
                    binding.tvStatus.text = "Ensuring engine is ready..."
                    
                    // 0. Update check - the handshake often hangs if the binary is old
                    withContext(Dispatchers.IO) {
                        try {
                            kotlinx.coroutines.withTimeout(15000) {
                                Log.d("MainActivity", "Updating YoutubeDL binaries...")
                                YoutubeDL.getInstance().updateYoutubeDL(this@MainActivity)
                                Log.i("MainActivity", "Update check complete.")
                            }
                        } catch (e: Exception) {
                            Log.w("MainActivity", "Update check failed or timed out: ${e.message}")
                        }
                    }

                    // 1. Try to get direct URL with a timeout
                    downloadAndProcess(url, startTime, endTime, videoName)
                } catch (e: Exception) {
                    Log.e("MainActivity", "Process failed", e)
                    binding.tvStatus.text = "Failed: ${e.message}"
                }
            }
        }
    }

    private fun downloadAndProcess(url: String, startTime: String, endTime: String, videoName: String) {
        lifecycleScope.launch {
            Log.i("MainActivity", "--- START PROCESS ---")
            binding.progressBar.visibility = View.VISIBLE
            binding.progressBar.progress = 0
            binding.progressBar.isIndeterminate = false
            binding.btnDownload.isEnabled = false

            try {
                val moviesDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES)
                val soundEmoticonsDir = File(moviesDir, "SoundEmoticons")
                if (!soundEmoticonsDir.exists()) soundEmoticonsDir.mkdirs()
                
                val safeName = if (videoName.isNotEmpty()) {
                    videoName.replace(Regex("[^a-zA-Z0-9.\\-_]"), "_")
                } else {
                    "downloaded_video"
                }
                
                val outputFile = File(soundEmoticonsDir, "$safeName.mp4")
                if (outputFile.exists()) outputFile.delete()

                binding.tvStatus.text = "Starting download..."
                
                withContext(Dispatchers.IO) {
                    val request = YoutubeDLRequest(url)
                    
                    // Basic options
                    request.addOption("--no-check-certificate")
                    request.addOption("--no-playlist")
                    request.addOption("--socket-timeout", "20")
                    request.addOption("--no-warnings")
                    request.addOption("--geo-bypass")
                    request.addOption("--force-ipv4")
                    request.addOption("--no-part")
                    request.addOption("--user-agent", "Mozilla/5.0 (Linux; Android 10; SM-G960U) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/88.0.4324.181 Mobile Safari/537.36")
                    request.addOption("--extractor-args", "youtube:player_client=android,web")

                    // Output path
                    request.addOption("-o", outputFile.absolutePath)
                    
                    // Simplified format to reduce merging issues
                    request.addOption("-f", "best[ext=mp4]/best")
                    
                    // Suppress FFmpeg noise which causes false positive errors in some versions of the library
                    request.addOption("--postprocessor-args", "ffmpeg:-loglevel error")
                    request.addOption("--downloader-args", "ffmpeg:-loglevel error")

                    // Section download (cutting)
                    if (startTime.isNotEmpty() && endTime.isNotEmpty()) {
                        Log.d("MainActivity", "Adding download sections: $startTime to $endTime")
                        request.addOption("--download-sections", "*$startTime-$endTime")
                        // Required for sections to work reliably
                        request.addOption("--force-keyframes-at-cuts")
                    }

                    Log.i("MainActivity", "Executing YoutubeDL...")
                    YoutubeDL.getInstance().execute(request) { progress, etaInSeconds, line ->
                        Log.v("YoutubeDL", "Line: $line")
                        lifecycleScope.launch(Dispatchers.Main) {
                            binding.progressBar.progress = progress.toInt()
                            binding.tvStatus.text = "Downloading: ${progress.toInt()}% (ETA: ${etaInSeconds}s)"
                        }
                    }
                }

                if (outputFile.exists() && outputFile.length() > 0) {
                    Log.i("MainActivity", "Download Success")
                    
                    // Trigger MediaScanner so the video shows up in Gallery/Photos
                    android.media.MediaScannerConnection.scanFile(
                        this@MainActivity,
                        arrayOf(outputFile.absolutePath),
                        arrayOf("video/mp4"),
                        null
                    )
                    
                    binding.tvStatus.text = "Success! Saved to Movies/SoundEmoticons"
                    shareVideo(outputFile, videoName)
                } else {
                    throw Exception("File was not created or is empty. Please check if the video is too short or try a different link.")
                }

            } catch (e: Exception) {
                Log.e("MainActivity", "Error during process", e)
                
                // Safety check: sometimes the library throws an error even if the file was saved successfully
                val moviesDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES)
                val soundEmoticonsDir = File(moviesDir, "SoundEmoticons")
                val safeName = if (videoName.isNotEmpty()) videoName.replace(Regex("[^a-zA-Z0-9.\\-_]"), "_") else "downloaded_video"
                val outputFile = File(soundEmoticonsDir, "$safeName.mp4")

                if (outputFile.exists() && outputFile.length() > 0) {
                    Log.i("MainActivity", "File exists despite exception. Treating as success.")
                    binding.tvStatus.text = "Success! Saved to Movies/SoundEmoticons"
                    shareVideo(outputFile, videoName)
                } else {
                    binding.tvStatus.text = "Error: ${e.message}"
                }
            } finally {
                binding.progressBar.visibility = View.GONE
                binding.btnDownload.isEnabled = true
            }
        }
    }

    private fun shareVideo(file: File, videoName: String) {
        val uri: Uri = FileProvider.getUriForFile(
            this,
            "$packageName.fileprovider",
            file
        )

        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "video/mp4"
        intent.putExtra(Intent.EXTRA_STREAM, uri)
        
        val subject = if (videoName.isNotEmpty()) "Video: $videoName" else "Downloaded Video"
        val content = if (videoName.isNotEmpty()) "Here is the video: $videoName" else "Here is your downloaded video."
        
        intent.putExtra(Intent.EXTRA_SUBJECT, subject)
        intent.putExtra(Intent.EXTRA_TEXT, content)
        
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        
        // Remove WhatsApp hardcoding to allow email and other apps to receive subject/text
        // intent.setPackage("com.whatsapp")

        try {
            startActivity(Intent.createChooser(intent, "Share video"))
        } catch (e: Exception) {
            Log.e("MainActivity", "Sharing failed", e)
            Toast.makeText(this, "Failed to share video", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: ""
            if (sharedText.isNotEmpty()) {
                val url = extractUrl(sharedText)
                binding.etUrl.setText(url)
            }
        }
    }

    private fun extractUrl(input: String): String {
        val urlRegex = "(https?://[\\w\\d:#@%/$()~_?+-=\\\\.&]+)".toRegex()
        return urlRegex.find(input)?.value ?: input
    }
}
