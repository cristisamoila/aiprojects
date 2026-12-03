package com.example.apometrenoi.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.apometrenoi.R
import com.example.apometrenoi.data.*
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun HomeScreen(
    config: ApartmentConfig,
    latestRecord: MonthlyRecord?,
    recordToEdit: MonthlyRecord? = null,
    existingMonths: List<String>,
    history: List<MonthlyRecord> = emptyList(),
    onSaveRecord: suspend (MonthlyRecord) -> Unit,
    onUpdateRecord: suspend (String, MonthlyRecord) -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToChart: () -> Unit = {},
    onRestoreData: suspend (ApartmentConfig?, List<MonthlyRecord>?) -> Unit = { _, _ -> },
    onCancelEdit: () -> Unit = {}
) {
    val currentYear = remember { java.util.Calendar.getInstance()[java.util.Calendar.YEAR] }

    val initialMonthName = remember(recordToEdit, latestRecord) {
        recordToEdit?.month ?: getNextMonthName(latestRecord?.month)
    }
    val monthNameState = remember(recordToEdit, latestRecord) { mutableStateOf(initialMonthName) }
    var monthName by monthNameState
    var showOverwriteDialog by remember { mutableStateOf(false) }
    var showCloudSyncDialog by remember { mutableStateOf(false) }
    
    val voiceController = rememberVoiceInputController()
    
    val roomReadings = remember(config, latestRecord, recordToEdit) {
        config.rooms.map { room ->
            val prevRoomRead = latestRecord?.readings?.find { it.roomName == room.name }
            val editRoomRead = recordToEdit?.readings?.find { it.roomName == room.name }

            SimpleRoomReadingState(
                roomName = room.name,
                coldOld = mutableStateOf(editRoomRead?.coldWater?.oldRead ?: prevRoomRead?.coldWater?.newRead ?: ""),
                coldNew = mutableStateOf(editRoomRead?.coldWater?.newRead ?: ""),
                hotOld = mutableStateOf(editRoomRead?.hotWater?.oldRead ?: prevRoomRead?.hotWater?.newRead ?: ""),
                hotNew = mutableStateOf(editRoomRead?.hotWater?.newRead ?: ""),
                hasCold = room.hasColdWater,
                hasHot = room.hasHotWater
            )
        }
    }

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val saveSuccessMessage = stringResource(R.string.home_save_success, monthName)

    LaunchedEffect(latestRecord) {
        if (recordToEdit == null) {
            monthName = getNextMonthName(latestRecord?.month)
            roomReadings.forEach {
                it.coldNew.value = ""
                it.hotNew.value = ""
            }
        }
    }

    val totalCold = roomReadings.filter { it.hasCold }.sumOf {
        val old = it.coldOld.value.toDoubleOrNull() ?: 0.0
        val new = it.coldNew.value.toDoubleOrNull() ?: 0.0
        (new - old).coerceAtLeast(0.0)
    }
    val totalHot = roomReadings.filter { it.hasHot }.sumOf {
        val old = it.hotOld.value.toDoubleOrNull() ?: 0.0
        val new = it.hotNew.value.toDoubleOrNull() ?: 0.0
        (new - old).coerceAtLeast(0.0)
    }

    val executeSave = suspend {
        val trimmedMonth = monthName.trim()
        val formattedMonth = if (trimmedMonth.endsWith(currentYear.toString())) {
            trimmedMonth
        } else {
            "$trimmedMonth $currentYear"
        }
        val newRecord = MonthlyRecord(
            month = formattedMonth,
            readings = roomReadings.map { s ->
                RoomReading(
                    roomName = s.roomName,
                    coldWater = if (s.hasCold) MeterReading(s.coldOld.value, s.coldNew.value) else null,
                    hotWater = if (s.hasHot) MeterReading(s.hotOld.value, s.hotNew.value) else null
                )
            },
            year = currentYear
        )
        
        if (recordToEdit != null) {
            onUpdateRecord(recordToEdit.month, newRecord)
        } else {
            onSaveRecord(newRecord)
        }
        snackbarHostState.showSnackbar(saveSuccessMessage)
        if (recordToEdit != null) onCancelEdit()
    }

    if (showOverwriteDialog) {
        AlertDialog(
            onDismissRequest = { showOverwriteDialog = false },
            title = { Text(stringResource(R.string.home_overwrite_title)) },
            text = { Text(stringResource(R.string.home_overwrite_message, monthName)) },
            confirmButton = {
                Button(onClick = {
                    showOverwriteDialog = false
                    scope.launch { executeSave() }
                }) {
                    Text(stringResource(R.string.home_overwrite_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverwriteDialog = false }) {
                    Text(stringResource(R.string.home_overwrite_cancel))
                }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (recordToEdit != null) stringResource(R.string.history_rename_title) else stringResource(R.string.home_title), 
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.home_year_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text(
                            text = currentYear.toString(),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            OutlinedTextFieldWithCursorAtEnd(
                value = monthName,
                onValueChange = { monthName = it },
                label = { Text(stringResource(R.string.home_month_label)) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.home_month_placeholder)) },
                trailingIcon = {
                    VoiceMicButton(
                        isListening = voiceController.isListeningFor(monthNameState),
                        onClick = { voiceController.startOrStopListening(monthNameState, false) }
                    )
                }
            )

            SectionHeader(title = stringResource(R.string.home_cold_index), color = MaterialTheme.colorScheme.primary)
            
            roomReadings.filter { it.hasCold }.forEach { state ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = state.roomName, style = MaterialTheme.typography.titleMedium)
                        MeterInputRow(
                            oldVal = state.coldOld, 
                            newVal = state.coldNew,
                            voiceController = voiceController
                        )
                    }
                }
            }
            
            if (roomReadings.any { it.hasCold }) {
                TotalDisplay(
                    label = stringResource(R.string.home_total_cold, String.format(Locale.getDefault(), "%.2f", totalCold)),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            SectionHeader(title = stringResource(R.string.home_hot_index), color = MaterialTheme.colorScheme.error)
            
            roomReadings.filter { it.hasHot }.forEach { state ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = state.roomName, style = MaterialTheme.typography.titleMedium)
                        MeterInputRow(
                            oldVal = state.hotOld, 
                            newVal = state.hotNew,
                            voiceController = voiceController
                        )
                    }
                }
            }

            if (roomReadings.any { it.hasHot }) {
                TotalDisplay(
                    label = stringResource(R.string.home_total_hot, String.format(Locale.getDefault(), "%.2f", totalHot)),
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val isSameAsEditing = recordToEdit != null && recordToEdit.month.trim().lowercase() == monthName.trim().lowercase()
                    if (!isSameAsEditing && existingMonths.any { it.trim().lowercase() == monthName.trim().lowercase() }) {
                        showOverwriteDialog = true
                    } else {
                        scope.launch { executeSave() }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = monthName.isNotBlank()
            ) {
                Text(if (recordToEdit != null) stringResource(R.string.history_rename_confirm) else stringResource(R.string.home_save_readings))
            }

            if (showCloudSyncDialog) {
                CloudSyncDialog(
                    currentConfig = config,
                    currentHistory = history,
                    onDismiss = { showCloudSyncDialog = false },
                    onRestoredData = { restoredConfig, restoredHistory ->
                        onRestoreData(restoredConfig, restoredHistory)
                    }
                )
            }

            if (recordToEdit != null) {
                TextButton(
                    onClick = onCancelEdit,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.home_overwrite_cancel))
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onNavigateToHistory,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.home_view_history))
                    }
                    OutlinedButton(
                        onClick = onNavigateToChart,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.home_view_chart))
                    }
                }

                ElevatedButton(
                    onClick = { showCloudSyncDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.cloud_sync_title))
                }
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, color: androidx.compose.ui.graphics.Color) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.ExtraBold)
        HorizontalDivider(color = color.copy(alpha = 0.5f), thickness = 2.dp)
    }
}

@Composable
fun TotalDisplay(label: String, color: androidx.compose.ui.graphics.Color) {
    Surface(
        color = color.copy(alpha = 0.1f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
fun MeterInputRow(
    oldVal: MutableState<String>,
    newVal: MutableState<String>,
    voiceController: VoiceInputController
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextFieldWithCursorAtEnd(
            value = oldVal.value,
            onValueChange = { oldVal.value = it },
            label = { Text(stringResource(R.string.home_old_label)) },
            modifier = Modifier.weight(1f),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )
        OutlinedTextFieldWithCursorAtEnd(
            value = newVal.value,
            onValueChange = { newVal.value = it },
            label = { Text(stringResource(R.string.home_new_label)) },
            modifier = Modifier.weight(1f),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            trailingIcon = {
                VoiceMicButton(
                    isListening = voiceController.isListeningFor(newVal),
                    onClick = { voiceController.startOrStopListening(newVal, true) }
                )
            }
        )
    }
}

class SimpleRoomReadingState(
    val roomName: String,
    val coldOld: MutableState<String>,
    val coldNew: MutableState<String>,
    val hotOld: MutableState<String>,
    val hotNew: MutableState<String>,
    val hasCold: Boolean,
    val hasHot: Boolean
)

fun getNextMonthName(lastMonthStr: String?): String {
    val roMonths = listOf(
        "Ianuarie", "Februarie", "Martie", "Aprilie", "Mai", "Iunie",
        "Iulie", "August", "Septembrie", "Octombrie", "Noiembrie", "Decembrie"
    )
    val enMonths = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    val isRo = Locale.getDefault().language == "ro"
    val targetList = if (isRo) roMonths else enMonths

    if (lastMonthStr.isNullOrBlank()) {
        val currentMonthIndex = java.util.Calendar.getInstance()[java.util.Calendar.MONTH]
        return targetList[currentMonthIndex]
    }

    val cleanInput = lastMonthStr.trim()

    var foundIndex = roMonths.indexOfFirst { cleanInput.startsWith(it, ignoreCase = true) || cleanInput.contains(it, ignoreCase = true) }
    if (foundIndex == -1) {
        foundIndex = enMonths.indexOfFirst { cleanInput.startsWith(it, ignoreCase = true) || cleanInput.contains(it, ignoreCase = true) }
    }

    if (foundIndex != -1) {
        val nextIndex = (foundIndex + 1) % 12
        return targetList[nextIndex]
    }

    val currentMonthIndex = java.util.Calendar.getInstance()[java.util.Calendar.MONTH]
    return targetList[currentMonthIndex]
}

@Preview(showBackground = true)
@Composable
fun HomeScreenPreview() {
    MaterialTheme {
        HomeScreen(
            config = ApartmentConfig(
                rooms = listOf(
                    RoomConfig("Bucătărie", hasColdWater = true, hasHotWater = true),
                    RoomConfig("Baie", hasColdWater = true, hasHotWater = true)
                )
            ),
            latestRecord = MonthlyRecord(
                month = "Iunie 2026",
                readings = listOf(
                    RoomReading("Bucătărie", MeterReading("120", "125"), MeterReading("80", "84")),
                    RoomReading("Baie", MeterReading("210", "215"), MeterReading("140", "145"))
                )
            ),
            existingMonths = listOf("Mai 2026", "Iunie 2026"),
            onSaveRecord = {},
            onUpdateRecord = { _, _ -> },
            onNavigateToHistory = {},
            onNavigateToChart = {}
        )
    }
}