package com.luckring.self.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 10 core tables matching Chapter 05.2 column names and indexes verbatim.
 * All timestamps use epoch seconds except GPS tables (milliseconds), per Chapter 10.16.
 */

@Entity(
    tableName = "devices",
    indices = [Index(value = ["mac"], unique = true)],
)
data class DevicesTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val mac: String,
    val name: String,
    val pid: Int,
    val customerId: Int,
    val firmwareVersion: String,
    val battery: Int,
    val bindTime: Long,
    val lastConnectTime: Long,
)

@Entity(
    tableName = "user_info",
    indices = [Index(value = ["uid"], unique = true)],
)
data class UserInfoTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uid: String,
    val nickname: String,
    val avatar: String,
    val sex: Int,
    val birthYear: Int,
    val height: Int,
    val weight: Float,
    val targetStep: Int,
    val targetDistance: Int,
    val targetCalorie: Int,
    val targetSleep: Int,
    val unitDistance: Int,
    val unitWeight: Int,
    val unitTemp: Int,
    val wearHand: Int,
)

@Entity(
    tableName = "heart_data",
    indices = [
        Index(value = ["userId", "time"], unique = true),
        Index(value = ["time"]),
    ],
)
data class HeartDataTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val devMac: String,
    val time: Long,
    val heart: Int,
    val type: Int,
    val uploadTime: Long = 0L,
)

@Entity(
    tableName = "heart_day_data",
    indices = [Index(value = ["userId", "date"], unique = true)],
)
data class HeartDayDataTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val date: Long,
    val avgHeart: Int,
    val minHeart: Int,
    val maxHeart: Int,
    val restingHeart: Int,
    val count: Int,
)

@Entity(
    tableName = "sleep_data",
    indices = [Index(value = ["userId", "date"])],
)
data class SleepDataTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val devMac: String,
    val startTime: Long,
    val endTime: Long,
    val sleepType: Int,
    val date: Long,
    val uploadTime: Long = 0L,
)

@Entity(
    tableName = "sleep_day_data",
    indices = [Index(value = ["userId", "date"], unique = true)],
)
data class SleepDayDataTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val date: Long,
    val startTime: Long,
    val endTime: Long,
    val totalDuration: Int,
    val deepDuration: Int,
    val lightDuration: Int,
    val remDuration: Int,
    val awakeDuration: Int,
    val awakeCount: Int,
    val movementCount: Int,
    /** Nullable per Ruling Q6: L1 INSUFFICIENT sleep stores null and is excluded from averages. */
    val sleepScore: Int?,
)

@Entity(
    tableName = "dev_sport",
    indices = [Index(value = ["userId", "devMac", "startTime"], unique = true)],
)
data class DevSportTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val devMac: String,
    val startTime: Long,
    val steps: Int,
    val distance: Int,
    /** Calories in cal (divide by 1000 for kcal). */
    val calories: Int,
    val duration: Int,
    val type: Int,
    val uploadTime: Long = 0L,
)

@Entity(
    tableName = "dev_mix_sport",
    indices = [Index(value = ["userId", "startTime"])],
)
data class DevMixSportTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val devMac: String,
    val startTime: Long,
    val endTime: Long,
    val totalTime: Int,
    val steps: Int,
    val distance: Int,
    val calories: Int,
    val speed: Float,
    val sportType: Int,
    val dataSources: Int,
    val sportYear: Int,
    val sportMonth: Int,
    val uploadTime: Long = 0L,
)

@Entity(
    tableName = "gps_point",
    indices = [Index(value = ["sportId", "curTime"])],
)
data class GpsPointTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val devMac: String,
    val sportId: Long,
    val curTime: Long,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double,
    val speed: Float,
    val accuracy: Float,
    val heart: Int,
    val uploadTime: Long = 0L,
)

@Entity(
    tableName = "gps_step_info_point",
    indices = [Index(value = ["sportId", "time"])],
)
data class GpsStepInfoPointTb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val devMac: String,
    val sportId: Long,
    val type: Int,
    val time: Long,
    val step: Int,
    val distance: Int,
    val cadence: Float,
    val stride: Float,
    val pace: Float,
    val speed: Float,
    val reserveInt_1: Int = 0,
    val reserveInt_2: Int = 0,
    val reserveInt_3: Int = 0,
    val reserveFloat_1: Float = 0f,
    val reserveFloat_2: Float = 0f,
    val reserveFloat_3: Float = 0f,
)
