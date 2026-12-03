package com.example.soundemoticongenerator

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class VideoEmoticonActivity : AppCompatActivity() {

    private var imageUri: Uri? = null
    private var soundUri: Uri? = null

    private lateinit var ivPreview: ImageView
    private lateinit var tvSoundStatus: TextView
    private lateinit var etFileName: android.widget.EditText
    private lateinit var etOverlayText: android.widget.EditText
    private lateinit var etStartTime: android.widget.EditText
    private lateinit var etEndTime: android.widget.EditText
    private lateinit var etAiPrompt: android.widget.EditText
    private lateinit var btnGenerateAiImage: Button
    private lateinit var pbAiImage: ProgressBar
    private lateinit var progressBar: ProgressBar
    private lateinit var btnGenerate: Button

    private val apiKey = "AIzaSyCgmBCez7OaKNeUSYq3JjMRb74ZAso2wS0" // Pune cheia ta Gemini aici

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            imageUri = it
            ivPreview.setImageURI(it)
        }
    }

    private val pickSound = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            soundUri = it
            tvSoundStatus.text = getString(R.string.sound_selected)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_video_emoticon)

        ivPreview = findViewById(R.id.iv_video_preview)
        tvSoundStatus = findViewById(R.id.tv_video_sound_status)
        etFileName = findViewById(R.id.et_file_name)
        etOverlayText = findViewById(R.id.et_overlay_text)
        etStartTime = findViewById(R.id.et_start_time)
        etEndTime = findViewById(R.id.et_end_time)
        etAiPrompt = findViewById(R.id.et_ai_prompt)
        btnGenerateAiImage = findViewById(R.id.btn_generate_ai_image)
        pbAiImage = findViewById(R.id.pb_ai_image)
        progressBar = findViewById(R.id.pb_generating)
        btnGenerate = findViewById(R.id.btn_generate_video)

        btnGenerateAiImage.setOnClickListener {
            val prompt = etAiPrompt.text.toString().trim()
            if (prompt.isNotEmpty()) {
                generateAiImage(prompt)
            } else {
                Toast.makeText(this, "Te rugăm să descrii imaginea", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btn_video_select_image).setOnClickListener {
            pickImage.launch("image/*")
        }

        findViewById<Button>(R.id.btn_video_select_sound).setOnClickListener {
            pickSound.launch("*/*")
        }

        btnGenerate.setOnClickListener {
            if (imageUri != null && soundUri != null) {
                generateVideoEmoticon()
            } else {
                Toast.makeText(this, getString(R.string.msg_select_both), Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<Button>(R.id.btn_go_to_main).setOnClickListener {
            val intent = android.content.Intent(this, MainActivity::class.java)
            startActivity(intent)
        }
    }

    private fun generateAiImage(prompt: String) {
        if (apiKey == "YOUR_GEMINI_API_KEY_HERE") {
            Toast.makeText(this, "Te rugăm să introduci cheia API Gemini în cod!", Toast.LENGTH_LONG).show()
            return
        }

        pbAiImage.visibility = View.VISIBLE
        btnGenerateAiImage.isEnabled = false

        lifecycleScope.launch {
            try {
                // Manually listing models via REST API since the Android SDK doesn't have listModels()
                withContext(Dispatchers.IO) {
                    try {
                        val url = java.net.URL("https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey")
                        val connection = url.openConnection() as java.net.HttpURLConnection
                        connection.requestMethod = "GET"
                        val responseCode = connection.responseCode
                        if (responseCode == 200) {
                            val result = connection.inputStream.bufferedReader().use { it.readText() }
                            android.util.Log.d("VideoGen", "Available Models: $result")
                        } else {
                            android.util.Log.e("VideoGen", "Failed to list models, code: $responseCode")
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("VideoGen", "Error listing models via REST: ${e.message}")
                    }
                }

                val generativeModel = GenerativeModel(
                    modelName = "gemini-1.5-flash",
                    apiKey = apiKey
                )

                val response = withContext(Dispatchers.IO) {
                    generativeModel.generateContent(content {
                        text("Extract exactly 3 keywords in English, separated by comma, for this image prompt: $prompt. Return ONLY the 3 keywords, no other text.")
                    })
                }

                val rawText = response.text?.trim() ?: "nature,cool,beauty"
                val keywords = rawText.filter { it.isLetter() || it == ',' }.replace(" ", "")
                
                android.util.Log.d("VideoGen", "Prompt: $prompt -> Keywords: $keywords")
                
                val imageUrl = "https://loremflickr.com/1080/1350/$keywords"

                downloadAndDisplayImage(imageUrl)

            } catch (e: Exception) {
                android.util.Log.e("VideoGen", "AI API error", e)
                withContext(Dispatchers.Main) {
                    pbAiImage.visibility = View.GONE
                    btnGenerateAiImage.isEnabled = true
                    Toast.makeText(this@VideoEmoticonActivity, "Eroare Gemini: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun downloadAndDisplayImage(imageUrl: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val url = java.net.URL(imageUrl)
                val connection = url.openConnection() as java.net.HttpURLConnection
                connection.apply {
                    connectTimeout = 15000
                    readTimeout = 15000
                    instanceFollowRedirects = true
                    doInput = true
                    connect()
                }
                
                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    throw Exception("Server HTTP Error: $responseCode")
                }
                
                val inputStream = connection.inputStream
                val bitmap = android.graphics.BitmapFactory.decodeStream(inputStream)
                
                withContext(Dispatchers.Main) {
                    pbAiImage.visibility = View.GONE
                    btnGenerateAiImage.isEnabled = true
                    if (bitmap != null) {
                        imageUri = saveBitmapToLocalFile(bitmap)
                        ivPreview.setImageBitmap(bitmap)
                        Toast.makeText(this@VideoEmoticonActivity, "Imagine AI generată cu succes!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this@VideoEmoticonActivity, "Eroare la procesarea datelor imaginii", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("VideoGen", "Download error", e)
                withContext(Dispatchers.Main) {
                    pbAiImage.visibility = View.GONE
                    btnGenerateAiImage.isEnabled = true
                    Toast.makeText(this@VideoEmoticonActivity, "Eroare descărcare: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun saveBitmapToLocalFile(bitmap: Bitmap): Uri? {
        val outputDir = File(cacheDir, "ai_images")
        if (!outputDir.exists()) outputDir.mkdirs()
        val file = File(outputDir, "generated_${System.currentTimeMillis()}.png")
        return try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            Uri.fromFile(file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    @OptIn(UnstableApi::class)
    private fun generateVideoEmoticon() {
        progressBar.visibility = View.VISIBLE
        btnGenerate.isEnabled = false
        Toast.makeText(this, getString(R.string.msg_generating_video), Toast.LENGTH_SHORT).show()

        val outputDir = File(cacheDir, "video_gen")
        if (!outputDir.exists()) outputDir.mkdirs()
        val outputFile = File(outputDir, "output_emoticon.mp4")
        if (outputFile.exists()) outputFile.delete()

        val tempImageFile = copyUriToLocalFile(imageUri!!, "temp_image.png", outputDir)
        val soundExt = if (isMp4(soundUri!!)) "mp4" else "mp3"
        val tempSoundFile = copyUriToLocalFile(soundUri!!, "temp_sound.$soundExt", outputDir)

        if (tempImageFile == null || tempSoundFile == null) {
            progressBar.visibility = View.GONE
            btnGenerate.isEnabled = true
            Toast.makeText(this, "Failed to prepare local files", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(tempImageFile.absolutePath, options)
            val imageWidth = if (options.outWidth > 0) options.outWidth else 1080
            val imageHeight = if (options.outHeight > 0) options.outHeight else 1350

            val totalAudioDurationMs = getAudioDuration(Uri.fromFile(tempSoundFile))
            val startTimeSec = etStartTime.text.toString().toDoubleOrNull() ?: 0.0
            val endTimeSec = etEndTime.text.toString().toDoubleOrNull() ?: (totalAudioDurationMs / 1000.0)
            
            val startTimeMs = (startTimeSec * 1000).toLong()
            val endTimeMs = (endTimeSec * 1000).toLong().coerceAtMost(totalAudioDurationMs)
            val clippedDurationMs = (endTimeMs - startTimeMs).coerceAtLeast(100)
            val durationUs = clippedDurationMs * 1000
            
            val imageMediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(tempImageFile))
                .setImageDurationMs(clippedDurationMs)
                .setMimeType(MimeTypes.IMAGE_JPEG)
                .build()
            
            val effects = mutableListOf<Effect>()
            val overlayText = etOverlayText.text.toString().trim()
            if (overlayText.isNotEmpty()) {
                if (overlayText.contains(",")) {
                    val parts = overlayText.split(",", limit = 2)
                    val firstBitmap = createWrappedTextBitmap(parts[0].trim(), imageWidth, imageHeight)
                    val secondBitmap = createWrappedTextBitmap(parts[1].trim(), imageWidth, imageHeight)
                    if (firstBitmap != null && secondBitmap != null) {
                        val timedOverlay = object : BitmapOverlay() {
                            override fun getBitmap(presentationTimeUs: Long): Bitmap {
                                return if (presentationTimeUs < durationUs / 2) firstBitmap else secondBitmap
                            }
                        }
                        effects.add(OverlayEffect(ImmutableList.of(timedOverlay)))
                    }
                } else {
                    val textBitmap = createWrappedTextBitmap(overlayText, imageWidth, imageHeight)
                    if (textBitmap != null) {
                        effects.add(OverlayEffect(ImmutableList.of(BitmapOverlay.createStaticBitmapOverlay(textBitmap))))
                    }
                }
            }

            val videoEditedItem = EditedMediaItem.Builder(imageMediaItem)
                .setDurationUs(durationUs)
                .setFrameRate(24)
                .setEffects(Effects(ImmutableList.of(), ImmutableList.copyOf(effects)))
                .build()
            
            val audioMediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(tempSoundFile))
                .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startTimeMs)
                    .setEndPositionMs(endTimeMs)
                    .build())
                .build()
            
            val audioEditedItem = EditedMediaItem.Builder(audioMediaItem).setDurationUs(durationUs).build()
            val composition = Composition.Builder(EditedMediaItemSequence(videoEditedItem), EditedMediaItemSequence(audioEditedItem)).build()

            val transformer = Transformer.Builder(this)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        runOnUiThread {
                            progressBar.visibility = View.GONE
                            btnGenerate.isEnabled = true
                            saveVideoToDownloads(outputFile)
                        }
                    }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        runOnUiThread {
                            progressBar.visibility = View.GONE
                            btnGenerate.isEnabled = true
                            Toast.makeText(this@VideoEmoticonActivity, "Eroare Export: ${exportException.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }).build()

            transformer.start(composition, outputFile.absolutePath)
        } catch (e: Exception) {
            progressBar.visibility = View.GONE
            btnGenerate.isEnabled = true
            Toast.makeText(this, "Eroare: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun copyUriToLocalFile(uri: Uri, fileName: String, outputDir: File): File? {
        return try {
            val destFile = File(outputDir, fileName)
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            destFile
        } catch (e: Exception) {
            null
        }
    }

    private fun createWrappedTextBitmap(text: String, imageWidth: Int, imageHeight: Int): Bitmap? {
        return try {
            // Text size is ~8% of image width, but at least 40px
            val calculatedTextSize = (imageWidth * 0.08f).coerceAtLeast(40f)
            
            val paint = TextPaint().apply {
                color = Color.WHITE
                isAntiAlias = true
                textSize = calculatedTextSize
                setShadowLayer(calculatedTextSize * 0.06f, 2f, 2f, Color.BLACK)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            
            // Allow text to take up to 90% of image width
            val wrapWidth = (imageWidth * 0.9f).toInt()
            
            val staticLayout = StaticLayout.Builder.obtain(text, 0, text.length, paint, wrapWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
                
            // Create a transparent bitmap that matches image dimensions
            val bitmap = Bitmap.createBitmap(imageWidth, imageHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            
            // Position text at the bottom with 5% padding
            val xTranslate = (imageWidth - wrapWidth) / 2f
            val yTranslate = imageHeight - staticLayout.height - (imageHeight * 0.05f)
            
            canvas.save()
            canvas.translate(xTranslate, yTranslate)
            staticLayout.draw(canvas)
            canvas.restore()

            bitmap
        } catch (e: Exception) {
            null
        }
    }

    private fun getAudioDuration(uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(this, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 5000L
        } catch (e: Exception) {
            5000L
        } finally {
            retriever.release()
        }
    }

    private fun isMp4(uri: Uri): Boolean {
        return contentResolver.getType(uri)?.contains("video/mp4") == true || uri.toString().endsWith(".mp4", ignoreCase = true)
    }

    private fun saveVideoToDownloads(videoFile: File) {
        try {
            val userFileName = etFileName.text.toString().trim()
            val fileName = if (userFileName.isNotEmpty()) "$userFileName.mp4" else "VideoEmoticon_${System.currentTimeMillis() / 1000}.mp4"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/SoundEmoticons")
                }
                val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)
                uri?.let {
                    contentResolver.openOutputStream(it)?.use { outputStream ->
                        videoFile.inputStream().use { inputStream -> inputStream.copyTo(outputStream) }
                    }
                    Toast.makeText(this, "Video salvat: $fileName", Toast.LENGTH_LONG).show()
                }
            } else {
                val destFile = File(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "SoundEmoticons").apply { if (!exists()) mkdirs() }, fileName)
                videoFile.inputStream().use { inputStream -> FileOutputStream(destFile).use { outputStream -> inputStream.copyTo(outputStream) } }
                Toast.makeText(this, "Video salvat: $fileName", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Eroare salvare: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
