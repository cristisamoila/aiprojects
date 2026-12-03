package com.example.soundemoticongenerator

import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

class MainActivity : AppCompatActivity() {

    private var imageUri: Uri? = null
    private var soundUri: Uri? = null

    private lateinit var ivPreview: ImageView
    private lateinit var tvSoundStatus: TextView
    private lateinit var btnShareEmoticon: Button
    private lateinit var btnSaveToDownloads: Button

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

    private val requestPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
        if (isGranted) {
            saveSoundToDownloads()
        } else {
            Toast.makeText(this, "Permission denied to save files", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Navigation Buttons
        findViewById<Button>(R.id.btn_nav_generate_image).setOnClickListener {
            val intent = Intent(this, GenerateImageActivity::class.java)
            startActivity(intent)
        }

        findViewById<Button>(R.id.btn_nav_generate_video).setOnClickListener {
            val intent = Intent(this, VideoEmoticonActivity::class.java)
            startActivity(intent)
        }

        // Direct Share (Pic + Audio) controls
        ivPreview = findViewById(R.id.iv_preview)
        tvSoundStatus = findViewById(R.id.tv_sound_status)
        btnShareEmoticon = findViewById(R.id.btn_share_emoticon)
        btnSaveToDownloads = findViewById(R.id.btn_save_to_downloads)

        findViewById<Button>(R.id.btn_select_image).setOnClickListener {
            pickImage.launch("image/*")
        }

        findViewById<Button>(R.id.btn_select_sound).setOnClickListener {
            pickSound.launch("*/*")
        }

        btnShareEmoticon.setOnClickListener {
            if (imageUri != null && soundUri != null) {
                saveAndShare()
            } else {
                Toast.makeText(this, getString(R.string.msg_select_both), Toast.LENGTH_SHORT).show()
            }
        }

        btnSaveToDownloads.setOnClickListener {
            if (soundUri != null) {
                checkPermissionAndSave()
            } else {
                Toast.makeText(this, getString(R.string.msg_select_sound_first), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun checkPermissionAndSave() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveSoundToDownloads()
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
                saveSoundToDownloads()
            } else {
                requestPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }

    private fun saveSoundToDownloads() {
        try {
            val fileName = "SoundEmoticon_Audio_${System.currentTimeMillis() / 1000}.mp3"
            val mimeType = "audio/mpeg"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                uri?.let {
                    contentResolver.openOutputStream(it)?.use { outputStream ->
                        copyUriToStream(soundUri!!, outputStream)
                    }
                    Toast.makeText(this, "Saved as: $fileName in Downloads", Toast.LENGTH_LONG).show()
                }
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val destFile = File(downloadsDir, fileName)
                FileOutputStream(destFile).use { outputStream ->
                    copyUriToStream(soundUri!!, outputStream)
                }
                Toast.makeText(this, "Saved as: $fileName in Downloads", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "${getString(R.string.msg_error_saving)}: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun copyUriToStream(uri: Uri, outputStream: OutputStream) {
        contentResolver.openInputStream(uri)?.use { inputStream ->
            inputStream.copyTo(outputStream)
        }
    }

    private fun saveAndShare() {
        try {
            val outputDir = File(cacheDir, "shared_emoticons")
            if (!outputDir.exists()) {
                outputDir.mkdirs()
            }

            val soundExt = if (isMp4(soundUri!!)) "mp4" else "mp3"
            val localSoundFile = copyUriToLocalFile(soundUri!!, "emoticon_sound.$soundExt", outputDir)

            val localImageFile = copyUriToLocalFile(imageUri!!, "emoticon_image.png", outputDir)
            if (localImageFile != null && localSoundFile != null) {
                shareFiles(localImageFile, localSoundFile)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun shareFiles(imageFile: File, soundFile: File) {
        val authority = "com.example.soundemoticongenerator.fileprovider"
        val imageContentUri = FileProvider.getUriForFile(this, authority, imageFile)
        val soundContentUri = FileProvider.getUriForFile(this, authority, soundFile)

        val uris = arrayListOf(imageContentUri, soundContentUri)

        val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_SUBJECT, getString(R.string.share_subject))
            putExtra(Intent.EXTRA_TEXT, getString(R.string.share_body))
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            clipData = ClipData.newRawUri(null, imageContentUri).apply {
                addItem(ClipData.Item(soundContentUri))
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "Share Emoticon"))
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
            e.printStackTrace()
            null
        }
    }

    private fun isMp4(uri: Uri): Boolean {
        val type = contentResolver.getType(uri)
        return type?.contains("video/mp4") == true || uri.toString().endsWith(".mp4", ignoreCase = true)
    }
}
