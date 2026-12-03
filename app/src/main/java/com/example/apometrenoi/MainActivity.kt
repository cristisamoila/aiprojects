package com.example.apometrenoi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.apometrenoi.data.DataStorage
import com.example.apometrenoi.data.FirebaseSyncManager
import com.example.apometrenoi.ui.ChartScreen
import com.example.apometrenoi.ui.HistoryScreen
import com.example.apometrenoi.ui.HomeScreen
import com.example.apometrenoi.ui.SetupScreen

class MainActivity : ComponentActivity() {
    private lateinit var dataStorage: DataStorage

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dataStorage = DataStorage(applicationContext)

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val configState by dataStorage.apartmentConfigFlow.collectAsState(initial = null)
                    val history by dataStorage.historyFlow.collectAsState(initial = emptyList())
                    val latestRecord = history.lastOrNull()
                    
                    val syncManager = remember { FirebaseSyncManager() }
                    var isInitialized by remember { mutableStateOf(false) }
                    
                    LaunchedEffect(configState, history) {
                        isInitialized = true
                        if (configState != null || history.isNotEmpty()) {
                            syncManager.syncDataToCloud(applicationContext, configState, history)
                        }
                    }

                    if (!isInitialized) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        val navController = rememberNavController()
                        val startDestination = if (configState == null) "setup" else "home"
                        
                        var recordToEdit by remember { mutableStateOf<com.example.apometrenoi.data.MonthlyRecord?>(null) }

                        NavHost(
                            navController = navController, 
                            startDestination = startDestination,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable("setup") {
                                SetupScreen(
                                    onConfigSaved = {
                                        navController.navigate("home") {
                                            popUpTo("setup") { inclusive = true }
                                        }
                                    },
                                    onSaveRequested = { configData ->
                                        dataStorage.saveApartmentConfig(configData)
                                    }
                                )
                            }
                            composable("home") {
                                configState?.let { currentConfig ->
                                    HomeScreen(
                                        config = currentConfig,
                                        latestRecord = latestRecord,
                                        recordToEdit = recordToEdit,
                                        existingMonths = history.map { it.month },
                                        history = history,
                                        onSaveRecord = { record ->
                                            dataStorage.addMonthlyRecord(record)
                                        },
                                        onUpdateRecord = { oldMonth, newRecord ->
                                            dataStorage.updateMonthlyRecord(oldMonth, newRecord)
                                        },
                                        onNavigateToHistory = {
                                            navController.navigate("history")
                                        },
                                        onNavigateToChart = {
                                            navController.navigate("chart")
                                        },
                                        onRestoreData = { restoredConfig, restoredHistory ->
                                            dataStorage.restoreAllData(restoredConfig, restoredHistory)
                                        },
                                        onCancelEdit = {
                                            recordToEdit = null
                                            navController.popBackStack()
                                        }
                                    )
                                }
                            }
                            composable("history") {
                                HistoryScreen(
                                    history = history,
                                    onBack = { navController.popBackStack() },
                                    onEditRecord = { record ->
                                        recordToEdit = record
                                        navController.navigate("home")
                                    }
                                )
                            }
                            composable("chart") {
                                ChartScreen(
                                    history = history,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}