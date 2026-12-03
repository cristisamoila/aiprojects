package com.example.apometrenoi.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString

val Context.dataStore by preferencesDataStore(name = "settings")

class DataStorage(private val context: Context) {
    companion object {
        private val APARTMENT_CONFIG_KEY = stringPreferencesKey("apartment_config")
        private val RECORDS_HISTORY_KEY = stringPreferencesKey("records_history")
    }

    val apartmentConfigFlow: Flow<ApartmentConfig?> = context.dataStore.data
        .map { preferences ->
            val json = preferences[APARTMENT_CONFIG_KEY]
            if (json != null) {
                try {
                    Json.decodeFromString<ApartmentConfig>(json)
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }
        }

    val historyFlow: Flow<List<MonthlyRecord>> = context.dataStore.data
        .map { preferences ->
            val json = preferences[RECORDS_HISTORY_KEY]
            if (json != null) {
                try {
                    Json.decodeFromString<List<MonthlyRecord>>(json)
                } catch (_: Exception) {
                    emptyList()
                }
            } else {
                emptyList()
            }
        }

    suspend fun saveApartmentConfig(config: ApartmentConfig) {
        context.dataStore.edit { preferences ->
            preferences[APARTMENT_CONFIG_KEY] = Json.encodeToString(config)
        }
    }

    suspend fun addMonthlyRecord(record: MonthlyRecord) {
        context.dataStore.edit { preferences ->
            val currentJson = preferences[RECORDS_HISTORY_KEY]
            val currentList = if (currentJson != null) {
                try {
                    Json.decodeFromString<List<MonthlyRecord>>(currentJson)
                } catch (_: Exception) {
                    emptyList()
                }
            } else {
                emptyList()
            }
            
            // Remove existing record for the same month if it exists to avoid duplicates
            val filteredList = currentList.filter { it.month.trim().lowercase() != record.month.trim().lowercase() }
            
            val newList = filteredList + record
            preferences[RECORDS_HISTORY_KEY] = Json.encodeToString(newList)
        }
    }

    suspend fun updateMonthlyRecord(oldMonthName: String, newRecord: MonthlyRecord) {
        context.dataStore.edit { preferences ->
            val currentJson = preferences[RECORDS_HISTORY_KEY]
            if (currentJson != null) {
                try {
                    val currentList = Json.decodeFromString<List<MonthlyRecord>>(currentJson)
                    // Map the list to replace the old record at its current position
                    val newList = currentList.map { 
                        if (it.month.trim().lowercase() == oldMonthName.trim().lowercase()) newRecord else it 
                    }
                    preferences[RECORDS_HISTORY_KEY] = Json.encodeToString(newList)
                } catch (_: Exception) {}
            }
        }
    }

    suspend fun restoreAllData(config: ApartmentConfig?, history: List<MonthlyRecord>?) {
        context.dataStore.edit { preferences ->
            if (config != null) {
                preferences[APARTMENT_CONFIG_KEY] = Json.encodeToString(config)
            }
            if (history != null) {
                preferences[RECORDS_HISTORY_KEY] = Json.encodeToString(history)
            }
        }
    }

    suspend fun clearAllData() {
        context.dataStore.edit { it.clear() }
    }
}