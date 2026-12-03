package com.example.apometrenoi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.apometrenoi.R
import com.example.apometrenoi.data.MeterReading
import com.example.apometrenoi.data.MonthlyRecord
import com.example.apometrenoi.data.RoomReading
import java.util.Locale

val ColdBlueColor = Color(0xFF2196F3)
val HotRedColor = Color(0xFFF44336)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartScreen(
    history: List<MonthlyRecord>,
    onBack: () -> Unit
) {
    val currentYear = remember { java.util.Calendar.getInstance()[java.util.Calendar.YEAR] }
    var selectedYearFilter by remember { mutableStateOf<Int?>(currentYear) }

    val availableYears = remember(history) {
        (history.map { it.year } + currentYear).distinct().sortedDescending()
    }

    val filteredHistory = remember(history, selectedYearFilter) {
        if (selectedYearFilter == null) history else history.filter { it.year == selectedYearFilter }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.chart_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.history_back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        if (history.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.chart_no_data),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // --- Year Filter Row ---
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedYearFilter == null,
                        onClick = { selectedYearFilter = null },
                        label = { Text(stringResource(R.string.chart_all_years)) }
                    )
                    availableYears.forEach { yr ->
                        FilterChip(
                            selected = selectedYearFilter == yr,
                            onClick = { selectedYearFilter = yr },
                            label = { Text(stringResource(R.string.chart_year_filter, yr)) }
                        )
                    }
                }

                // --- Legend Card ---
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendItem(
                            color = ColdBlueColor,
                            label = stringResource(R.string.chart_cold_water)
                        )
                        LegendItem(
                            color = HotRedColor,
                            label = stringResource(R.string.chart_hot_water)
                        )
                    }
                }

                if (filteredHistory.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.chart_no_data),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    // --- Calculate Data ---
                    val monthDataList = filteredHistory.map { record ->
                        val cold = record.readings.sumOf { room ->
                            val r = room.coldWater
                            if (r != null) {
                                val newR = r.newRead.toDoubleOrNull() ?: 0.0
                                val oldR = r.oldRead.toDoubleOrNull() ?: 0.0
                                (newR - oldR).coerceAtLeast(0.0)
                            } else 0.0
                        }
                        val hot = record.readings.sumOf { room ->
                            val r = room.hotWater
                            if (r != null) {
                                val newR = r.newRead.toDoubleOrNull() ?: 0.0
                                val oldR = r.oldRead.toDoubleOrNull() ?: 0.0
                                (newR - oldR).coerceAtLeast(0.0)
                            } else 0.0
                        }
                        MonthChartData(monthName = record.month, coldConsumption = cold, hotConsumption = hot)
                    }

                    val maxVal = monthDataList.flatMap { listOf(it.coldConsumption, it.hotConsumption) }
                        .maxOrNull()?.coerceAtLeast(1.0) ?: 1.0

                    // --- Bar Chart Display ---
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = selectedYearFilter?.let { stringResource(R.string.chart_year_filter, it) }
                                    ?: stringResource(R.string.chart_all_years),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            val maxBarHeight = 180.dp

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                monthDataList.forEach { item ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.Bottom,
                                            modifier = Modifier.height(maxBarHeight + 28.dp)
                                        ) {
                                            // Cold Bar (Blue)
                                            BarColumn(
                                                value = item.coldConsumption,
                                                maxValue = maxVal,
                                                maxHeight = maxBarHeight,
                                                color = ColdBlueColor
                                            )

                                            // Hot Bar (Red)
                                            BarColumn(
                                                value = item.hotConsumption,
                                                maxValue = maxVal,
                                                maxHeight = maxBarHeight,
                                                color = HotRedColor
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        val monthLabel = if (item.monthName.contains(" ")) {
                                            item.monthName.replaceFirst(" ", "\n")
                                        } else {
                                            item.monthName
                                        }

                                        Text(
                                            text = monthLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 14.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // --- Summary Statistics ---
                    val avgCold = monthDataList.map { it.coldConsumption }.average().takeIf { !it.isNaN() } ?: 0.0
                    val avgHot = monthDataList.map { it.hotConsumption }.average().takeIf { !it.isNaN() } ?: 0.0

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.setup_summary_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${stringResource(R.string.chart_cold_water)} (Avg): ${String.format(Locale.getDefault(), "%.2f", avgCold)} mc",
                                color = ColdBlueColor,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${stringResource(R.string.chart_hot_water)} (Avg): ${String.format(Locale.getDefault(), "%.2f", avgHot)} mc",
                                color = HotRedColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun BarColumn(
    value: Double,
    maxValue: Double,
    maxHeight: androidx.compose.ui.unit.Dp,
    color: Color
) {
    val heightFraction = (value / maxValue).toFloat().coerceIn(0.05f, 1.0f)
    val calculatedHeight = maxHeight * heightFraction

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom
    ) {
        Text(
            text = String.format(Locale.getDefault(), "%.1f", value),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .width(22.dp)
                .height(calculatedHeight)
                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                .background(color)
        )
    }
}

data class MonthChartData(
    val monthName: String,
    val coldConsumption: Double,
    val hotConsumption: Double
)

@Preview(showBackground = true)
@Composable
fun ChartScreenPreview() {
    MaterialTheme {
        ChartScreen(
            history = listOf(
                MonthlyRecord(
                    month = "Mai 2026",
                    readings = listOf(
                        RoomReading("Bucătărie", MeterReading("110", "120"), MeterReading("75", "80")),
                        RoomReading("Baie", MeterReading("200", "210"), MeterReading("130", "140"))
                    ),
                    year = 2026
                ),
                MonthlyRecord(
                    month = "Iunie 2026",
                    readings = listOf(
                        RoomReading("Bucătărie", MeterReading("120", "125"), MeterReading("80", "84")),
                        RoomReading("Baie", MeterReading("210", "215"), MeterReading("140", "145"))
                    ),
                    year = 2026
                ),
                MonthlyRecord(
                    month = "Iulie 2026",
                    readings = listOf(
                        RoomReading("Bucătărie", MeterReading("125", "131"), MeterReading("84", "89")),
                        RoomReading("Baie", MeterReading("215", "223"), MeterReading("145", "152"))
                    ),
                    year = 2026
                )
            ),
            onBack = {}
        )
    }
}
