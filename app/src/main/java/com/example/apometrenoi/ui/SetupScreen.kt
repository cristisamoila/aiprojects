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
import com.example.apometrenoi.data.ApartmentConfig
import com.example.apometrenoi.data.RoomConfig
import kotlinx.coroutines.launch

@Composable
fun SetupScreen(
    onConfigSaved: () -> Unit,
    onSaveRequested: suspend (ApartmentConfig) -> Unit
) {
    var numRoomsInput by remember { mutableStateOf("") }
    var isNumRoomsConfirmed by remember { mutableStateOf(false) }
    val rooms = remember { mutableStateListOf<RoomConfig>() }
    
    var roomName by remember { mutableStateOf("") }
    var hasColdWater by remember { mutableStateOf(true) }
    var hasHotWater by remember { mutableStateOf(true) }
    
    val scope = rememberCoroutineScope()
    val totalRooms = numRoomsInput.toIntOrNull() ?: 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.setup_title), 
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        if (!isNumRoomsConfirmed) {
            // Step 1: Total Rooms
            OutlinedTextField(
                value = numRoomsInput,
                onValueChange = { if (it.all { char -> char.isDigit() }) numRoomsInput = it },
                label = { Text(stringResource(R.string.setup_how_many_rooms)) },
                placeholder = { Text(stringResource(R.string.setup_num_rooms_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { if (totalRooms > 0) isNumRoomsConfirmed = true },
                enabled = totalRooms > 0,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.setup_start_button))
            }
        } else if (rooms.size < totalRooms) {
            // Step 2: Individual Room Setup
            val currentRoomNumber = rooms.size + 1
            
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.setup_room_step, currentRoomNumber, totalRooms), 
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    
                    val voiceController = rememberVoiceInputController()
                    val roomNameState = remember { mutableStateOf(roomName) }
                    LaunchedEffect(roomNameState.value) { roomName = roomNameState.value }
                    LaunchedEffect(roomName) { if (roomName != roomNameState.value) roomNameState.value = roomName }

                    OutlinedTextFieldWithCursorAtEnd(
                        value = roomName,
                        onValueChange = { 
                            roomName = it 
                            roomNameState.value = it
                        },
                        label = { Text(stringResource(R.string.setup_room_name_label)) },
                        placeholder = { Text(stringResource(R.string.setup_room_name_placeholder)) },
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            VoiceMicButton(
                                isListening = voiceController.isListeningFor(roomNameState),
                                onClick = { voiceController.startOrStopListening(roomNameState, false) }
                            )
                        }
                    )

                    Text(text = stringResource(R.string.setup_meters_question), style = MaterialTheme.typography.labelLarge)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = hasColdWater, onCheckedChange = { hasColdWater = it })
                        Text(stringResource(R.string.setup_has_cold))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = hasHotWater, onCheckedChange = { hasHotWater = it })
                        Text(stringResource(R.string.setup_has_hot))
                    }

                    Button(
                        onClick = {
                            if (roomName.isNotBlank() && (hasColdWater || hasHotWater)) {
                                rooms.add(RoomConfig(roomName.trim(), hasColdWater, hasHotWater))
                                roomName = ""
                                hasColdWater = true
                                hasHotWater = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = roomName.isNotBlank() && (hasColdWater || hasHotWater)
                    ) {
                        Text(
                            if (currentRoomNumber < totalRooms) 
                                stringResource(R.string.setup_next_room) 
                            else stringResource(R.string.setup_finish_room)
                        )
                    }
                }
            }
        } else {
            // Step 3: Final Review
            Text(text = stringResource(R.string.setup_summary_title), style = MaterialTheme.typography.titleMedium)
            
            rooms.forEachIndexed { index, room ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${index + 1}.", 
                            modifier = Modifier.width(24.dp),
                            fontWeight = FontWeight.Bold
                        )
                        Column {
                            Text(text = room.name, fontWeight = FontWeight.Bold)
                            Text(
                                text = stringResource(R.string.setup_tracking_prefix) + 
                                    (if(room.hasColdWater) stringResource(R.string.setup_cold_label) else "") + 
                                    (if(room.hasHotWater) stringResource(R.string.setup_hot_label) else ""),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    scope.launch {
                        onSaveRequested(ApartmentConfig(rooms.toList()))
                        onConfigSaved()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.setup_save_button))
            }
            
            TextButton(
                onClick = {
                    rooms.clear()
                    isNumRoomsConfirmed = false
                    numRoomsInput = ""
                    roomName = ""
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.setup_reset_button))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun SetupScreenPreview() {
    MaterialTheme {
        SetupScreen(
            onConfigSaved = {},
            onSaveRequested = {}
        )
    }
}