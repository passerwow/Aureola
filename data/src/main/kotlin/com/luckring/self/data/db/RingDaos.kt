package com.luckring.self.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: DevicesTb)

    @Query("SELECT * FROM devices ORDER BY lastConnectTime DESC LIMIT 1")
    fun observeBoundDevice(): Flow<DevicesTb?>

    @Query("SELECT * FROM devices WHERE mac = :mac LIMIT 1")
    suspend fun getByMac(mac: String): DevicesTb?

    @Query("DELETE FROM devices WHERE mac = :mac")
    suspend fun deleteByMac(mac: String)
}

@Dao
interface UserInfoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(user: UserInfoTb)

    @Query("SELECT * FROM user_info WHERE uid = :uid LIMIT 1")
    fun observeUser(uid: String): Flow<UserInfoTb?>

    @Query("SELECT * FROM user_info WHERE uid = :uid LIMIT 1")
    suspend fun getUser(uid: String): UserInfoTb?
}

@Dao
interface HeartDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSamples(samples: List<HeartDataTb>)

    @Query("SELECT * FROM heart_data WHERE userId = :userId AND time >= :startSec AND time < :endSec ORDER BY time ASC")
    suspend fun getSamplesBetween(userId: String, startSec: Long, endSec: Long): List<HeartDataTb>

    @Query("SELECT * FROM heart_data WHERE userId = :userId AND time >= :startSec AND time < :endSec ORDER BY time ASC")
    fun observeSamplesBetween(userId: String, startSec: Long, endSec: Long): Flow<List<HeartDataTb>>

    @Query("SELECT * FROM heart_data WHERE userId = :userId AND time >= :startSec ORDER BY time ASC")
    fun observeSamplesSince(userId: String, startSec: Long): Flow<List<HeartDataTb>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDaySummary(summary: HeartDayDataTb)

    @Query("SELECT * FROM heart_day_data WHERE userId = :userId AND date >= :startDateSec ORDER BY date ASC")
    fun observeDaySummaries(userId: String, startDateSec: Long): Flow<List<HeartDayDataTb>>

    @Query("SELECT * FROM heart_day_data WHERE userId = :userId AND date = :dateSec LIMIT 1")
    suspend fun getDaySummaryForDate(userId: String, dateSec: Long): HeartDayDataTb?

    @Query("SELECT COUNT(*) FROM heart_data WHERE userId = :userId")
    fun observeTotalSampleCount(userId: String): Flow<Int>

    @Query("SELECT * FROM heart_data WHERE userId = :userId ORDER BY time DESC LIMIT 1")
    fun observeLatestSample(userId: String): Flow<HeartDataTb?>
}

@Dao
interface SleepDao {
    @Query("DELETE FROM sleep_data WHERE userId = :userId AND date = :dateSec")
    suspend fun deleteSegmentsForDate(userId: String, dateSec: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<SleepDataTb>)

    @Query("SELECT * FROM sleep_data WHERE userId = :userId AND date = :dateSec ORDER BY startTime ASC")
    suspend fun getSegmentsForDate(userId: String, dateSec: Long): List<SleepDataTb>

    @Query("SELECT * FROM sleep_data WHERE userId = :userId AND date = :dateSec ORDER BY startTime ASC")
    fun observeSegmentsForDate(userId: String, dateSec: Long): Flow<List<SleepDataTb>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDaySummary(summary: SleepDayDataTb)

    @Query("SELECT * FROM sleep_day_data WHERE userId = :userId AND date >= :startDateSec ORDER BY date ASC")
    fun observeDaySummaries(userId: String, startDateSec: Long): Flow<List<SleepDayDataTb>>

    @Query("SELECT * FROM sleep_day_data WHERE userId = :userId ORDER BY date DESC LIMIT 1")
    fun observeLatestDaySummary(userId: String): Flow<SleepDayDataTb?>

    @Query("SELECT * FROM sleep_day_data WHERE userId = :userId AND date = :dateSec LIMIT 1")
    suspend fun getDaySummaryForDate(userId: String, dateSec: Long): SleepDayDataTb?
}

@Dao
interface Spo2Dao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSamples(samples: List<BloodOxygenTb>)

    @Query("SELECT * FROM blood_oxygen WHERE userId = :userId AND time >= :startSec AND time < :endSec ORDER BY time ASC")
    suspend fun getSamplesBetween(userId: String, startSec: Long, endSec: Long): List<BloodOxygenTb>

    @Query("SELECT * FROM blood_oxygen WHERE userId = :userId AND time >= :startSec AND time < :endSec ORDER BY time ASC")
    fun observeSamplesBetween(userId: String, startSec: Long, endSec: Long): Flow<List<BloodOxygenTb>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDaySummary(summary: BloodOxygenDayTb)

    @Query("SELECT * FROM blood_oxygen_day WHERE userId = :userId AND date >= :startDateSec ORDER BY date ASC")
    fun observeDaySummaries(userId: String, startDateSec: Long): Flow<List<BloodOxygenDayTb>>

    @Query("SELECT * FROM blood_oxygen_day WHERE userId = :userId AND date = :dateSec LIMIT 1")
    suspend fun getDaySummaryForDate(userId: String, dateSec: Long): BloodOxygenDayTb?

    @Query("SELECT COUNT(*) FROM blood_oxygen WHERE userId = :userId")
    fun observeTotalSampleCount(userId: String): Flow<Int>
}

@Dao
interface SportDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecords(records: List<DevSportTb>)

    @Query("SELECT * FROM dev_sport WHERE userId = :userId AND devMac = :devMac AND startTime = :startTime LIMIT 1")
    suspend fun getRecord(userId: String, devMac: String, startTime: Long): DevSportTb?

    @Query("SELECT * FROM dev_sport WHERE userId = :userId ORDER BY startTime ASC")
    suspend fun getAllRecords(userId: String): List<DevSportTb>

    @Query("SELECT * FROM dev_sport WHERE userId = :userId AND startTime >= :startSec AND startTime < :endSec ORDER BY startTime ASC")
    suspend fun getRecordsBetween(userId: String, startSec: Long, endSec: Long): List<DevSportTb>

    @Query("SELECT * FROM dev_sport WHERE userId = :userId AND startTime >= :startSec AND startTime < :endSec ORDER BY startTime ASC")
    fun observeRecordsBetween(userId: String, startSec: Long, endSec: Long): Flow<List<DevSportTb>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDaySummary(summary: DevDaySportTb)

    @Query("SELECT * FROM dev_day_sport WHERE userId = :userId AND date >= :startDateSec ORDER BY date ASC")
    fun observeDaySummaries(userId: String, startDateSec: Long): Flow<List<DevDaySportTb>>

    @Query("SELECT * FROM dev_day_sport WHERE userId = :userId AND date = :dateSec LIMIT 1")
    suspend fun getDaySummaryForDate(userId: String, dateSec: Long): DevDaySportTb?

    @Query("SELECT * FROM dev_day_sport WHERE userId = :userId ORDER BY date DESC LIMIT 1")
    fun observeLatestDaySummary(userId: String): Flow<DevDaySportTb?>
}

@Dao
interface TemperatureDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSamples(samples: List<TemperatureDataTb>)

    @Query("SELECT * FROM temperature_data WHERE userId = :userId ORDER BY time DESC LIMIT 1")
    fun observeLatestSample(userId: String): Flow<TemperatureDataTb?>

    @Query("SELECT * FROM temperature_data WHERE userId = :userId AND time >= :startSec AND time < :endSec ORDER BY time ASC")
    fun observeSamplesBetween(userId: String, startSec: Long, endSec: Long): Flow<List<TemperatureDataTb>>

    @Query("SELECT * FROM temperature_data WHERE userId = :userId AND time >= :startSec AND time < :endSec ORDER BY time ASC")
    suspend fun getSamplesBetween(userId: String, startSec: Long, endSec: Long): List<TemperatureDataTb>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDaySummary(summary: TemperatureDayDataTb)

    @Query("SELECT * FROM temperature_day_data WHERE userId = :userId AND date >= :startDateSec ORDER BY date ASC")
    fun observeDaySummaries(userId: String, startDateSec: Long): Flow<List<TemperatureDayDataTb>>

    @Query("SELECT * FROM temperature_day_data WHERE userId = :userId AND date = :dateSec LIMIT 1")
    suspend fun getDaySummaryForDate(userId: String, dateSec: Long): TemperatureDayDataTb?
}

@Dao
interface HrvDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSamples(samples: List<HeartRVDataTb>)

    @Query("SELECT * FROM heart_rv_data WHERE userId = :userId AND time >= :startSec AND time < :endSec ORDER BY time ASC")
    suspend fun getSamplesBetween(userId: String, startSec: Long, endSec: Long): List<HeartRVDataTb>

    @Query("SELECT * FROM heart_rv_data WHERE userId = :userId AND time >= :startSec AND time < :endSec ORDER BY time ASC")
    fun observeSamplesBetween(userId: String, startSec: Long, endSec: Long): Flow<List<HeartRVDataTb>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDaySummary(summary: HeartRVDayDataTb)

    @Query("SELECT * FROM heart_rv_day_data WHERE userId = :userId AND date >= :startDateSec ORDER BY date ASC")
    fun observeDaySummaries(userId: String, startDateSec: Long): Flow<List<HeartRVDayDataTb>>

    @Query("SELECT * FROM heart_rv_day_data WHERE userId = :userId AND date = :dateSec LIMIT 1")
    suspend fun getDaySummaryForDate(userId: String, dateSec: Long): HeartRVDayDataTb?

    @Query("SELECT COUNT(*) FROM heart_rv_data WHERE userId = :userId")
    fun observeTotalSampleCount(userId: String): Flow<Int>
}
