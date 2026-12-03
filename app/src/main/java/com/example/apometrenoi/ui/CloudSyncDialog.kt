package com.example.apometrenoi.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.apometrenoi.R
import com.example.apometrenoi.data.ApartmentConfig
import com.example.apometrenoi.data.FirebaseSyncManager
import com.example.apometrenoi.data.MonthlyRecord
import com.example.apometrenoi.data.RoomConfig
import kotlinx.coroutines.launch

@Composable
fun CloudSyncDialog(
    currentConfig: ApartmentConfig?,
    currentHistory: List<MonthlyRecord>,
    onDismiss: () -> Unit,
    onRestoredData: suspend (ApartmentConfig?, List<MonthlyRecord>?) -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val syncManager = remember { FirebaseSyncManager() }

    val syncCode = remember { syncManager.getDeviceBackupCode(context) }
    var inputRestoreCode by remember { mutableStateOf("") }
    var isSyncing by remember { mutableStateOf(false) }
    var isRestoring by remember { mutableStateOf(false) }
    var syncStatusMessage by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val (success, message) = syncManager.syncDataToCloud(context, currentConfig, currentHistory)
        if (success) {
            syncStatusMessage = context.getString(R.string.cloud_sync_success)
        } else {
            syncStatusMessage = message
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.CloudSync,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(stringResource(R.string.cloud_sync_title))
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // --- Display User Sync Code ---
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.cloud_your_code_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = syncCode,
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 3.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            IconButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(syncCode))
                                    Toast.makeText(context, context.getString(R.string.cloud_code_copied), Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                if (syncStatusMessage.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(syncStatusMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }

                // --- Manual Sync Button ---
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isSyncing = true
                            val (ok, message) = syncManager.syncDataToCloud(context, currentConfig, currentHistory)
                            if (ok) {
                                syncStatusMessage = context.getString(R.string.cloud_sync_success)
                                Toast.makeText(context, context.getString(R.string.cloud_sync_success), Toast.LENGTH_SHORT).show()
                            } else {
                                syncStatusMessage = message
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                            isSyncing = false
                        }
                    },
                    enabled = !isSyncing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                    } else {
                        Icon(Icons.Default.CloudSync, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sincronizează Acum în Cloud")
                    }
                }

                HorizontalDivider()

                // --- Restore Section ---
                Text(
                    text = stringResource(R.string.cloud_restore_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = inputRestoreCode,
                    onValueChange = { inputRestoreCode = it.uppercase() },
                    label = { Text(stringResource(R.string.cloud_restore_code_label)) },
                    placeholder = { Text("ex. A7B9K2") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Button(
                    onClick = {
                        if (inputRestoreCode.isNotBlank()) {
                            isRestoring = true
                            scope.launch {
                                val restored = syncManager.restoreDataFromCloud(inputRestoreCode)
                                if (restored != null && (restored.first != null || !restored.second.isNullOrEmpty())) {
                                    onRestoredData(restored.first, restored.second)
                                    Toast.makeText(context, context.getString(R.string.cloud_restore_success), Toast.LENGTH_LONG).show()
                                    onDismiss()
                                } else {
                                    Toast.makeText(context, context.getString(R.string.cloud_restore_failed), Toast.LENGTH_LONG).show()
                                }
                                isRestoring = false
                            }
                        }
                    },
                    enabled = inputRestoreCode.isNotBlank() && !isRestoring,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isRestoring) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Default.CloudDownload, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.cloud_restore_button))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.home_overwrite_cancel))
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
fun CloudSyncDialogPreview() {
    MaterialTheme {
        CloudSyncDialog(
            currentConfig = ApartmentConfig(
                rooms = listOf(RoomConfig("Bucătărie", hasColdWater = true, hasHotWater = true))
            ),
            currentHistory = emptyList(),
            onDismiss = {},
            onRestoredData = { _, _ -> }
        )
    }
}
