package com.example.apometrenoi.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class FirebaseSyncManager {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

    fun getDeviceBackupCode(context: Context): String {
        val prefs = context.getSharedPreferences("firebase_sync_prefs", Context.MODE_PRIVATE)
        var code = prefs.getString("sync_code", null)
        if (code.isNullOrBlank()) {
            val chars = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
            code = (1..6).map { chars.random() }.joinToString("")
            prefs.edit().putString("sync_code", code).apply()
        }
        return code
    }

    suspend fun ensureAuthenticated(): String? {
        return try {
            val currentUser = auth.currentUser
            if (currentUser != null) {
                currentUser.uid
            } else {
                val result = auth.signInAnonymously().await()
                result.user?.uid
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun syncDataToCloud(
        context: Context,
        config: ApartmentConfig?,
        history: List<MonthlyRecord>
    ): Pair<Boolean, String> {
        val syncCode = getDeviceBackupCode(context).uppercase()
        val configJson = config?.let { Json.encodeToString(it) } ?: ""
        val historyJson = Json.encodeToString(history)

        return try {
            val uid = ensureAuthenticated() ?: "anonymous_$syncCode"
            val dataMap = mapOf(
                "config" to configJson,
                "history" to historyJson,
                "shortCode" to syncCode,
                "uid" to uid,
                "lastUpdated" to System.currentTimeMillis()
            )

            firestore.collection("user_backups").document(uid).set(dataMap).await()
            firestore.collection("short_codes").document(syncCode).set(dataMap).await()

            Pair(true, "Salvat cu succes în Cloud")
        } catch (e: Exception) {
            Pair(false, "Eroare Firebase: ${e.localizedMessage ?: "Verificați fișierul google-services.json și regulile Firestore"}")
        }
    }

    suspend fun restoreDataFromCloud(
        codeOrUid: String
    ): Pair<ApartmentConfig?, List<MonthlyRecord>?>? {
        val cleanCode = codeOrUid.trim().uppercase()
        if (cleanCode.isBlank()) return null

        return try {
            var snapshot = firestore.collection("short_codes").document(cleanCode).get().await()
            if (!snapshot.exists()) {
                snapshot = firestore.collection("user_backups").document(cleanCode).get().await()
            }

            if (!snapshot.exists()) return null

            val configJson = snapshot.getString("config")
            val historyJson = snapshot.getString("history")

            val config = if (!configJson.isNullOrBlank()) {
                try { Json.decodeFromString<ApartmentConfig>(configJson) } catch (_: Exception) { null }
            } else null

            val history = if (!historyJson.isNullOrBlank()) {
                try { Json.decodeFromString<List<MonthlyRecord>>(historyJson) } catch (_: Exception) { null }
            } else null

            Pair(config, history)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
