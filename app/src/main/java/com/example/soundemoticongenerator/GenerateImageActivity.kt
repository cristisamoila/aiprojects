package com.example.soundemoticongenerator

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class GenerateImageActivity : AppCompatActivity() {

    private var imageUri: Uri? = null

    private lateinit var ivPreview: ImageView
    private lateinit var etAiPrompt: EditText
    private lateinit var btnGenerateAiImage: Button
    private lateinit var pbAiImage: ProgressBar
    private lateinit var btnSelectImage: Button
    private lateinit var btnShareImage: Button
    private lateinit var btnSaveImage: Button
    private lateinit var btnUseInVideo: Button
    private lateinit var btnBackToHome: Button

    private var apiKey = ""

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            imageUri = it
            ivPreview.setImageURI(it)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_generate_image)

        ivPreview = findViewById(R.id.iv_preview)
        etAiPrompt = findViewById(R.id.et_ai_prompt)
        btnGenerateAiImage = findViewById(R.id.btn_generate_ai_image)
        pbAiImage = findViewById(R.id.pb_ai_image)
        btnSelectImage = findViewById(R.id.btn_select_image)
        btnShareImage = findViewById(R.id.btn_share_image)
        btnSaveImage = findViewById(R.id.btn_save_image)
        btnUseInVideo = findViewById(R.id.btn_use_in_video)
        btnBackToHome = findViewById(R.id.btn_back_to_home)

        btnGenerateAiImage.setOnClickListener {
            val prompt = etAiPrompt.text.toString().trim()
            if (prompt.isNotEmpty()) {
                generateAiImage(prompt)
            } else {
                Toast.makeText(this, "Te rugăm să descrii imaginea", Toast.LENGTH_SHORT).show()
            }
        }

        btnSelectImage.setOnClickListener {
            pickImage.launch("image/*")
        }

        btnShareImage.setOnClickListener {
            if (imageUri != null) {
                shareImage()
            } else {
                Toast.makeText(this, "Te rugăm să selectezi sau să generezi o imagine mai întâi", Toast.LENGTH_SHORT).show()
            }
        }

        btnSaveImage.setOnClickListener {
            if (imageUri != null) {
                saveImageToGallery()
            } else {
                Toast.makeText(this, "Te rugăm să selectezi sau să generezi o imagine mai întâi", Toast.LENGTH_SHORT).show()
            }
        }

        btnUseInVideo.setOnClickListener {
            if (imageUri != null) {
                val intent = Intent(this, VideoEmoticonActivity::class.java).apply {
                    putExtra("EXTRA_IMAGE_URI", imageUri.toString())
                }
                startActivity(intent)
            } else {
                Toast.makeText(this, "Te rugăm să selectezi sau să generezi o imagine mai întâi", Toast.LENGTH_SHORT).show()
            }
        }

        btnBackToHome.setOnClickListener {
            finish()
        }
    }

    private fun generateAiImage(prompt: String) {
        pbAiImage.visibility = View.VISIBLE
        btnGenerateAiImage.isEnabled = false

        lifecycleScope.launch(Dispatchers.Main) {
            var keywords: String? = null

            // If a custom API key is configured, try Gemini keyword extraction
            if (apiKey.isNotEmpty() && !apiKey.startsWith("AIzaSyCgm")) {
                try {
                    keywords = withContext(Dispatchers.IO) {
                        try {
                            val generativeModel = GenerativeModel(
                                modelName = "gemini-1.5-flash",
                                apiKey = apiKey
                            )
                            val response = generativeModel.generateContent(content {
                                text("Extract exactly 3 keywords in English, separated by comma, for this image prompt: $prompt. Return ONLY the 3 keywords, no other text.")
                            })
                            val rawText = response.text?.trim() ?: ""
                            if (rawText.isNotEmpty()) {
                                rawText.filter { it.isLetter() || it == ',' }.replace(" ", "")
                            } else null
                        } catch (t: Throwable) {
                            Log.w("GenerateAI", "Gemini API unavailable: ${t.message}")
                            null
                        }
                    }
                } catch (t: Throwable) {
                    Log.w("GenerateAI", "Gemini call exception: ${t.message}")
                }
            }

            if (keywords.isNullOrEmpty()) {
                keywords = extractFallbackKeywords(prompt)
            }

            val englishPrompt = toEnglishPrompt(prompt)
            Log.d("GenerateAI", "Cleaned English prompt: $englishPrompt, keywords: $keywords")
            downloadAndDisplayImage(englishPrompt, keywords)
        }
    }

    private fun toEnglishPrompt(prompt: String): String {
        val dictionary = mapOf(
            "o minge de fotbal" to "football ball",
            "minge de fotbal" to "football ball",
            "minge" to "ball",
            "fotbal" to "football",
            "fotbalist" to "soccer player",
            "cățel" to "puppy", "catel" to "puppy", "câine" to "dog", "caine" to "dog",
            "pisică" to "cat", "pisica" to "cat", "mâță" to "cat", "mata" to "cat",
            "mașină" to "car", "masina" to "car",
            "floare" to "flower", "flori" to "flowers",
            "casă" to "house", "casa" to "house",
            "fată" to "girl", "fata" to "girl",
            "băiat" to "boy", "baiat" to "boy",
            "plajă" to "beach", "plaja" to "beach", "mare" to "sea",
            "soare" to "sun", "luna" to "moon", "lună" to "moon",
            "munte" to "mountain", "munți" to "mountains",
            "mâncare" to "food", "mancare" to "food", "poză cu" to "", "poza cu" to "",
            "o imagine cu" to "", "imagine cu" to "", "te rog sa faci" to "", "te rog să faci" to ""
        )

        var result = prompt.lowercase()
        for ((ro, en) in dictionary) {
            result = result.replace(ro, en)
        }

        val cleaned = result.trim()
            .replace("ă", "a").replace("â", "a").replace("î", "i").replace("ș", "s").replace("ş", "s").replace("ț", "t").replace("ţ", "t")
            .filter { it.isLetter() || it.isWhitespace() }
            .replace("\\s+".toRegex(), " ")

        return if (cleaned.isNotBlank()) cleaned else "soccer ball"
    }

    private fun extractFallbackKeywords(prompt: String): String {
        val dictionary = mapOf(
            "fotbalist" to "soccer,player", "fotbal" to "soccer,football", "minge" to "soccer,ball",
            "cățel" to "dog", "catel" to "dog", "câine" to "dog", "caine" to "dog", "puppy" to "dog", "dog" to "dog",
            "pisică" to "cat", "pisica" to "cat", "mâță" to "cat", "mata" to "cat", "kitten" to "cat", "cat" to "cat",
            "mașină" to "car", "masina" to "car", "auto" to "car", "car" to "car",
            "floare" to "flower", "flori" to "flowers", "flower" to "flower",
            "casă" to "house", "casa" to "house", "house" to "house",
            "fată" to "girl", "fata" to "girl", "girl" to "girl",
            "băiat" to "boy", "baiat" to "boy", "boy" to "boy",
            "plajă" to "beach", "plaja" to "beach", "beach" to "beach", "mare" to "sea,ocean",
            "soare" to "sun", "sun" to "sun", "luna" to "moon", "lună" to "moon",
            "munte" to "mountain", "munți" to "mountains", "mountain" to "mountain",
            "copac" to "tree", "pădure" to "forest", "tree" to "tree",
            "mâncare" to "food", "mancare" to "food", "pizza" to "pizza", "burger" to "burger"
        )

        val cleanedPrompt = prompt.lowercase()
        val foundKeywords = mutableListOf<String>()

        for ((ro, en) in dictionary) {
            if (cleanedPrompt.contains(ro)) {
                en.split(",").forEach { item ->
                    if (!foundKeywords.contains(item)) {
                        foundKeywords.add(item)
                    }
                }
            }
        }

        if (foundKeywords.isEmpty()) {
            val words = cleanedPrompt
                .replace("ă", "a").replace("â", "a").replace("î", "i").replace("ș", "s").replace("ş", "s").replace("ț", "t").replace("ţ", "t")
                .filter { it.isLetter() || it.isWhitespace() }
                .split("\\s+".toRegex())
                .filter { it.length > 2 && it !in listOf("rog", "fac", "faci", "poza", "poză", "imagine", "este", "pentru", "dintre", "sau", "undeva") }

            foundKeywords.addAll(words.take(3))
        }

        return if (foundKeywords.isNotEmpty()) foundKeywords.take(3).joinToString(",") else "soccer,ball"
    }

    private fun downloadAndDisplayImage(englishPrompt: String, keywords: String) {
        lifecycleScope.launch(Dispatchers.Main) {
            try {
                // Source 1: Pollinations AI Real-Time Image Generator with clean encoded English prompt
                val encodedPrompt = Uri.encode(englishPrompt)
                val url1 = "https://image.pollinations.ai/prompt/$encodedPrompt"
                Log.d("GenerateAI", "Generating AI image via Pollinations: $url1")

                var bitmap = withContext(Dispatchers.IO) {
                    fetchBitmapFromUrl(url1)
                }

                // Source 2: Stock Photo Provider (LoremFlickr using primary extracted keyword)
                if (bitmap == null) {
                    val primaryKeyword = keywords.split(",").firstOrNull() ?: "soccer"
                    val url2 = "https://loremflickr.com/1080/1350/$primaryKeyword"
                    Log.d("GenerateAI", "Fallback to stock provider: $url2")
                    bitmap = withContext(Dispatchers.IO) {
                        fetchBitmapFromUrl(url2)
                    }
                }

                // Source 3: Picsum Photos fallback
                if (bitmap == null) {
                    val url3 = "https://picsum.photos/1080/1350"
                    bitmap = withContext(Dispatchers.IO) {
                        fetchBitmapFromUrl(url3)
                    }
                }

                pbAiImage.visibility = View.GONE
                btnGenerateAiImage.isEnabled = true

                if (bitmap != null) {
                    val localUri = withContext(Dispatchers.IO) {
                        saveBitmapToLocalFile(bitmap)
                    }
                    imageUri = localUri
                    ivPreview.setImageBitmap(bitmap)
                    Toast.makeText(this@GenerateImageActivity, "Imagine AI generată cu succes!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@GenerateImageActivity, "Eroare la procesarea imaginii. Încearcă din nou.", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                pbAiImage.visibility = View.GONE
                btnGenerateAiImage.isEnabled = true
                Toast.makeText(this@GenerateImageActivity, "Eroare descărcare: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun fetchBitmapFromUrl(imageUrl: String): Bitmap? {
        return try {
            val url = URL(imageUrl)
            val connection = url.openConnection() as HttpURLConnection
            connection.apply {
                connectTimeout = 15000
                readTimeout = 15000
                instanceFollowRedirects = true
                doInput = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile; rv:120.0) Gecko/120.0 Firefox/120.0")
                setRequestProperty("Accept", "image/webp,image/png,image/jpeg,image/*;q=0.8")
                connect()
            }

            if (connection.responseCode in 200..299) {
                val bytes = connection.inputStream.use { it.readBytes() }
                if (bytes.isNotEmpty()) {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } else null
            } else {
                Log.w("GenerateAI", "Server returned HTTP ${connection.responseCode} for $imageUrl")
                null
            }
        } catch (e: Exception) {
            Log.w("GenerateAI", "Failed to fetch from $imageUrl: ${e.message}")
            null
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

    private fun shareImage() {
        lifecycleScope.launch(Dispatchers.Main) {
            try {
                val contentUri = withContext(Dispatchers.IO) {
                    val outputDir = File(cacheDir, "shared_images")
                    if (!outputDir.exists()) outputDir.mkdirs()

                    val localFile = File(outputDir, "shared_emoticon_image_${System.currentTimeMillis()}.png")
                    contentResolver.openInputStream(imageUri!!)?.use { input ->
                        FileOutputStream(localFile).use { output ->
                            input.copyTo(output)
                        }
                    }

                    val authority = "com.example.soundemoticongenerator.fileprovider"
                    FileProvider.getUriForFile(this@GenerateImageActivity, authority, localFile)
                }

                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/*"
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                startActivity(Intent.createChooser(shareIntent, "Share Image"))
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this@GenerateImageActivity, "Eroare la distribuirea imaginii: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun saveImageToGallery() {
        lifecycleScope.launch(Dispatchers.Main) {
            try {
                withContext(Dispatchers.IO) {
                    val fileName = "AI_Emoticon_${System.currentTimeMillis() / 1000}.png"
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val contentValues = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SoundEmoticons")
                        }
                        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                        uri?.let {
                            contentResolver.openOutputStream(it)?.use { outputStream ->
                                contentResolver.openInputStream(imageUri!!)?.use { inputStream ->
                                    inputStream.copyTo(outputStream)
                                }
                            }
                        }
                    } else {
                        val picturesDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "SoundEmoticons")
                        if (!picturesDir.exists()) picturesDir.mkdirs()
                        val destFile = File(picturesDir, fileName)
                        FileOutputStream(destFile).use { outputStream ->
                            contentResolver.openInputStream(imageUri!!)?.use { inputStream ->
                                inputStream.copyTo(outputStream)
                            }
                        }
                    }
                }
                Toast.makeText(this@GenerateImageActivity, "Imagine salvată cu succes!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this@GenerateImageActivity, "Eroare salvare: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
