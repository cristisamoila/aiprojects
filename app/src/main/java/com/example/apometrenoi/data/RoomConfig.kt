package com.example.apometrenoi.data

import kotlinx.serialization.Serializable

@Serializable
data class RoomConfig(
    val name: String,
    val hasColdWater: Boolean,
    val hasHotWater: Boolean
)

@Serializable
data class ApartmentConfig(
    val rooms: List<RoomConfig> = emptyList()
)

@Serializable
data class MeterReading(
    val oldRead: String = "",
    val newRead: String = ""
)

@Serializable
data class RoomReading(
    val roomName: String,
    val coldWater: MeterReading? = null,
    val hotWater: MeterReading? = null
)

@Serializable
data class MonthlyRecord(
    val month: String = "",
    val readings: List<RoomReading> = emptyList(),
    val year: Int = 2026
)