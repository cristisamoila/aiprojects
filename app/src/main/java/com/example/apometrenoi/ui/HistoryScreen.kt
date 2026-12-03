package com.example.apometrenoi.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.apometrenoi.R
import com.example.apometrenoi.data.MeterReading
import com.example.apometrenoi.data.MonthlyRecord
import com.example.apometrenoi.data.RoomReading
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    history: List<MonthlyRecord>,
    onBack: () -> Unit,
    onEditRecord: (MonthlyRecord) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.history_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.history_back))
                    }
                }
            )
        }
    ) { padding ->
        if (history.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.history_empty))
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(history) { record ->
                    HistoryMonthCard(
                        record = record,
                        onEdit = { onEditRecord(record) }
                    )
                }
            }
        }
    }
}

@Composable
fun HistoryMonthCard(
    record: MonthlyRecord,
    onEdit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = record.month,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(20.dp))
                }
            }

            Spacer(Modifier.height(12.dp))

            // --- COLD WATER SECTION ---
            Text(
                text = stringResource(R.string.home_cold_index),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            WaterTypeHistory(
                readings = record.readings,
                isCold = true,
                color = MaterialTheme.colorScheme.primary,
                totalLabelRes = R.string.home_total_cold
            )

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(thickness = 0.5.dp)
            Spacer(Modifier.height(8.dp))

            // --- HOT WATER SECTION ---
            Text(
                text = stringResource(R.string.home_hot_index),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
            )
            WaterTypeHistory(
                readings = record.readings,
                isCold = false,
                color = MaterialTheme.colorScheme.error,
                totalLabelRes = R.string.home_total_hot
            )
        }
    }
}

@Composable
fun WaterTypeHistory(
    readings: List<RoomReading>,
    isCold: Boolean,
    color: androidx.compose.ui.graphics.Color,
    totalLabelRes: Int
) {
    val relevantReadings = readings.filter { (if (isCold) it.coldWater else it.hotWater) != null }
    
    if (relevantReadings.isEmpty()) {
        Text("-", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
        return
    }

    Column(modifier = Modifier.padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        var totalConsumption = 0.0
        
        relevantReadings.forEach { reading ->
            val meter = if (isCold) reading.coldWater else reading.hotWater
            meter?.let {
                val consumption = (it.newRead.toDoubleOrNull() ?: 0.0) - (it.oldRead.toDoubleOrNull() ?: 0.0)
                totalConsumption += consumption.coerceAtLeast(0.0)
                val consStr = String.format(Locale.getDefault(), "%.2f", consumption)
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = reading.roomName, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${it.oldRead} → ${it.newRead} ($consStr mc)",
                        style = MaterialTheme.typography.bodySmall,
                        color = color
                    )
                }
            }
        }
        
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), thickness = 0.5.dp)
        
        Text(
            text = stringResource(totalLabelRes, String.format(Locale.getDefault(), "%.2f", totalConsumption)),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.align(Alignment.End)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun HistoryScreenPreview() {
    MaterialTheme {
        HistoryScreen(
            history = listOf(
                MonthlyRecord(
                    month = "Iulie 2026",
                    readings = listOf(
                        RoomReading("Bucătărie", MeterReading("125", "130"), MeterReading("84", "88")),
                        RoomReading("Baie", MeterReading("215", "222"), MeterReading("145", "150"))
                    )
                ),
                MonthlyRecord(
                    month = "Iunie 2026",
                    readings = listOf(
                        RoomReading("Bucătărie", MeterReading("120", "125"), MeterReading("80", "84")),
                        RoomReading("Baie", MeterReading("210", "215"), MeterReading("140", "145"))
                    )
                )
            ),
            onBack = {},
            onEditRecord = {}
        )
    }
}