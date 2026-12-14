package com.luckring.self.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Remaining 14 tables from Chapter 05.1 built upfront with symmetric non-empty schemas
 * per Ruling Q5 so future features do not require destructive migrations.
 */

@Entity(
    tableName = "heart_rv_data",
    indices = [Index(value = ["userId", "time"], unique = true)],
)
data class HeartRVDataTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val devMac: String,
    val time: Long,
    val hrv: Int,
    val uploadTime: Long = 0L,
)

@Entity(
    tableName = "heart_rv_day_data",
    indices = [Index(value = ["userId", "date"], unique = true)],
)
data class HeartRVDayDataTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val date: Long,
    val avgHrv: Int,
    val minHrv: Int,
    val maxHrv: Int,
    val count: Int,
)

@Entity(
    tableName = "blood_oxygen",
    indices = [Index(value = ["userId", "time"], unique = true)],
)
data class BloodOxygenTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val devMac: String,
    val time: Long,
    val spo2: Int,
    val type: Int,
    val uploadTime: Long = 0L,
)

@Entity(
    tableName = "blood_oxygen_day",
    indices = [Index(value = ["userId", "date"], unique = true)],
)
data class BloodOxygenDayTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val date: Long,
    val avgSpo2: Int,
    val minSpo2: Int,
    val maxSpo2: Int,
    val count: Int,
)

@Entity(
    tableName = "temperature_data",
    indices = [Index(value = ["userId", "time"], unique = true)],
)
data class TemperatureDataTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val devMac: String,
    val time: Long,
    val temperature: Float,
    val uploadTime: Long = 0L,
)

@Entity(
    tableName = "temperature_day_data",
    indices = [Index(value = ["userId", "date"], unique = true)],
)
data class TemperatureDayDataTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val date: Long,
    val sleepAvgTemp: Float?,
    val dayAvgTemp: Float?,
    val minTemp: Float,
    val maxTemp: Float,
    val count: Int,
)

@Entity(
    tableName = "blood_pressure",
    indices = [Index(value = ["userId", "time"], unique = true)],
)
data class BloodPressureTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val devMac: String,
    val time: Long,
    val systolic: Int,
    val diastolic: Int,
    val uploadTime: Long = 0L,
)

@Entity(
    tableName = "blood_pressure_day",
    indices = [Index(value = ["userId", "date"], unique = true)],
)
data class BloodPressureDayTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val date: Long,
    val avgSystolic: Int,
    val avgDiastolic: Int,
    val count: Int,
)

@Entity(
    tableName = "blood_sugar",
    indices = [Index(value = ["userId", "time"], unique = true)],
)
data class BloodSugarTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val devMac: String,
    val time: Long,
    val glucose: Float,
    val uploadTime: Long = 0L,
)

@Entity(
    tableName = "blood_sugar_day",
    indices = [Index(value = ["userId", "date"], unique = true)],
)
data class BloodSugarDayTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val date: Long,
    val avgGlucose: Float,
    val minGlucose: Float,
    val maxGlucose: Float,
    val count: Int,
)

@Entity(
    tableName = "dev_day_sport",
    indices = [Index(value = ["userId", "date"], unique = true)],
)
data class DevDaySportTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val date: Long,
    val steps: Int,
    val distance: Int,
    /** Calories in cal (divide by 1000 for kcal). */
    val calories: Int,
    val duration: Int,
    val activityScore: Int,
)

@Entity(
    tableName = "dev_train_sport",
    indices = [Index(value = ["userId", "startTime"])],
)
data class DevTrainSportTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val devMac: String,
    val startTime: Long,
    val endTime: Long,
    val duration: Int,
    val sportType: Int,
    val calories: Int,
    val avgHeart: Int,
    val uploadTime: Long = 0L,
)

@Entity(
    tableName = "ai_analyze",
    indices = [Index(value = ["userId", "date"], unique = true)],
)
data class AiAnalyzeTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val date: Long,
    val content: String,
    val createTime: Long,
)

@Entity(
    tableName = "counter_data",
    indices = [Index(value = ["userId", "date"], unique = true)],
)
data class CounterDataTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val date: Long,
    val count: Int,
    val target: Int,
    val updateTime: Long,
)
