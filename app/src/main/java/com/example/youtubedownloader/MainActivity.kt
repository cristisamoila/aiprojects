package com.example.youtubedownloader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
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
    private var lastDownloadedFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        handleIntent(intent)

        binding.btnOpenFile.setOnClickListener {
            lastDownloadedFile?.let { file ->
                openVideoFile(file)
            } ?: Toast.makeText(this, "Niciun fișier descărcat recent", Toast.LENGTH_SHORT).show()
        }

        binding.btnShareFile.setOnClickListener {
            val videoName = binding.etFileName.text.toString().trim()
            lastDownloadedFile?.let { file ->
                shareVideo(file, videoName)
            } ?: Toast.makeText(this, "Niciun fișier descărcat recent", Toast.LENGTH_SHORT).show()
        }

        binding.btnDownload.setOnClickListener {
            hideKeyboard()

            val rawUrl = binding.etUrl.text.toString().trim()
            val startTime = binding.etStartTime.text.toString().trim()
            val endTime = binding.etEndTime.text.toString().trim()
            val videoName = binding.etFileName.text.toString().trim()

            val url = extractUrl(rawUrl)

            Log.d("MainActivity", "Download clicked. Raw: $rawUrl, Extracted: $url, Start: $startTime, End: $endTime, Name: $videoName")

            if (url.isEmpty() || !url.startsWith("http")) {
                Log.w("MainActivity", "Invalid URL: $url")
                Toast.makeText(this, "Vă rugăm să introduceți un URL valid de YouTube", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Reset action buttons and error details
            binding.layoutActionButtons.visibility = View.GONE
            binding.tvErrorDetails.visibility = View.GONE
            binding.tvErrorDetails.text = ""

            lifecycleScope.launch {
                try {
                    binding.btnDownload.isEnabled = false
                    binding.tvStatus.text = "Se verifică motorul de descărcare..."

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

                    downloadAndProcess(url, startTime, endTime, videoName)
                } catch (e: Exception) {
                    Log.e("MainActivity", "Process failed", e)
                    showErrorDetails("Eroare la inițializare", e.localizedMessage ?: e.toString(), null)
                }
            }
        }
    }

    private fun downloadAndProcess(url: String, startTime: String, endTime: String, videoName: String) {
        lifecycleScope.launch {
            Log.i("MainActivity", "--- START PROCESS ---")
            binding.progressBar.visibility = View.VISIBLE
            binding.progressBar.isIndeterminate = true
            binding.btnDownload.isEnabled = false
            binding.layoutActionButtons.visibility = View.GONE
            binding.tvErrorDetails.visibility = View.GONE

            val logs = mutableListOf<String>()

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

                binding.tvStatus.text = "Se inițiază descărcarea..."

                val isTrimming = startTime.isNotEmpty() && endTime.isNotEmpty()

                withContext(Dispatchers.IO) {
                    val request = YoutubeDLRequest(url)

                    request.addOption("--no-check-certificate")
                    request.addOption("--no-playlist")
                    request.addOption("--socket-timeout", "20")
                    request.addOption("--no-warnings")
                    request.addOption("--geo-bypass")
                    request.addOption("--force-ipv4")
                    request.addOption("--no-part")
                    request.addOption("--user-agent", "Mozilla/5.0 (Linux; Android 10; SM-G960U) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/88.0.4324.181 Mobile Safari/537.36")
                    request.addOption("--extractor-args", "youtube:player_client=android,web")

                    request.addOption("-o", outputFile.absolutePath)
                    request.addOption("-f", "best[ext=mp4]/best")

                    request.addOption("--postprocessor-args", "ffmpeg:-loglevel error")
                    request.addOption("--downloader-args", "ffmpeg:-loglevel error")

                    if (isTrimming) {
                        Log.d("MainActivity", "Adding download sections: $startTime to $endTime")
                        request.addOption("--download-sections", "*$startTime-$endTime")
                        request.addOption("--force-keyframes-at-cuts")
                    }

                    Log.i("MainActivity", "Executing YoutubeDL...")
                    YoutubeDL.getInstance().execute(request) { progress, etaInSeconds, line ->
                        Log.v("YoutubeDL", "Line: $line")
                        if (line.isNotBlank()) {
                            synchronized(logs) {
                                if (logs.size < 50) logs.add(line)
                            }
                        }
                        lifecycleScope.launch(Dispatchers.Main) {
                            val p = progress.toInt()
                            if (p < 0) {
                                binding.progressBar.isIndeterminate = true
                                binding.tvStatus.text = "Se descarcă..."
                            } else {
                                binding.progressBar.isIndeterminate = false
                                binding.progressBar.progress = p
                                val etaText = if (etaInSeconds > 0) " (ETA: ${etaInSeconds}s)" else ""
                                binding.tvStatus.text = "Descărcare: $p%$etaText"
                            }
                        }
                    }
                }

                if (outputFile.exists() && outputFile.length() > 0) {
                    Log.i("MainActivity", "Download Success")

                    android.media.MediaScannerConnection.scanFile(
                        this@MainActivity,
                        arrayOf(outputFile.absolutePath),
                        arrayOf("video/mp4"),
                        null
                    )

                    lastDownloadedFile = outputFile
                    binding.tvStatus.text = "Succes! Salvat în Movies/SoundEmoticons/${outputFile.name}"
                    binding.layoutActionButtons.visibility = View.VISIBLE
                } else {
                    throw Exception("Fișierul nu a fost creat sau are dimensiune 0. Verificați intervalul de timp sau link-ul YouTube.")
                }

            } catch (e: Exception) {
                Log.e("MainActivity", "Error during process", e)

                val moviesDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES)
                val soundEmoticonsDir = File(moviesDir, "SoundEmoticons")
                val safeName = if (videoName.isNotEmpty()) videoName.replace(Regex("[^a-zA-Z0-9.\\-_]"), "_") else "downloaded_video"
                val outputFile = File(soundEmoticonsDir, "$safeName.mp4")

                if (outputFile.exists() && outputFile.length() > 0) {
                    Log.i("MainActivity", "File exists despite exception. Treating as success.")
                    lastDownloadedFile = outputFile
                    binding.tvStatus.text = "Succes! Salvat în Movies/SoundEmoticons/${outputFile.name}"
                    binding.layoutActionButtons.visibility = View.VISIBLE
                } else {
                    val isTrimming = startTime.isNotEmpty() && endTime.isNotEmpty()
                    val title = if (isTrimming) {
                        "Eroare la tăierea/descărcarea bucății din piesa YouTube"
                    } else {
                        "Eroare la descărcarea piesei YouTube"
                    }
                    showErrorDetails(title, e.localizedMessage ?: e.toString(), logs)
                }
            } finally {
                binding.progressBar.visibility = View.GONE
                binding.btnDownload.isEnabled = true
            }
        }
    }

    private fun showErrorDetails(title: String, message: String, logs: List<String>?) {
        binding.tvStatus.text = "❌ $title"

        val sb = StringBuilder()
        sb.append("📋 Detalii eroare:\n")
        sb.append(message)

        if (!logs.isNullOrEmpty()) {
            sb.append("\n\n📄 Ultimele jurnale (logs):\n")
            sb.append(logs.takeLast(10).joinToString("\n"))
        }

        sb.append("\n\n💡 Sugestii de rezolvare:\n")
        sb.append("• Verificați dacă timestamps (Start / End) sunt în formatul corect (ex: 00:00:05 - 00:00:30).\n")
        sb.append("• Asigurați-vă că timpul de sfârșit este mai mare decât timpul de început.\n")
        sb.append("• Verificați dacă videoclipul este accesibil public pe YouTube.")

        binding.tvErrorDetails.text = sb.toString()
        binding.tvErrorDetails.visibility = View.VISIBLE
    }

    private fun openVideoFile(file: File) {
        if (!file.exists()) {
            Toast.makeText(this, "Fișierul nu mai există pe disc.", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val uri: Uri = FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                file
            )

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "video/mp4")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(intent, "Deschide fișierul cu")
                startActivity(chooser)
        } catch (e: Exception) {
            Log.e("MainActivity", "Eroare la deschiderea fișierului", e)
            Toast.makeText(this, "Nu s-a putut deschide fișierul: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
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

    private fun hideKeyboard() {
        val view = currentFocus ?: binding.root
        val imm = getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun extractUrl(input: String): String {
        val urlRegex = "(https?://[\\w\\d:#@%/$()~_?+-=\\\\.&]+)".toRegex()
        return urlRegex.find(input)?.value ?: input
    }
}
