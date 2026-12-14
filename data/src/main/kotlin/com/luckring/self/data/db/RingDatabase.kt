package com.luckring.self.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

@Database(
    entities = [
        DevicesTb::class,
        UserInfoTb::class,
        HeartDataTb::class,
        HeartDayDataTb::class,
        HeartRVDataTb::class,
        HeartRVDayDataTb::class,
        BloodOxygenTb::class,
        BloodOxygenDayTb::class,
        SleepDataTb::class,
        SleepDayDataTb::class,
        TemperatureDataTb::class,
        TemperatureDayDataTb::class,
        BloodPressureTb::class,
        BloodPressureDayTb::class,
        BloodSugarTb::class,
        BloodSugarDayTb::class,
        DevSportTb::class,
        DevDaySportTb::class,
        DevMixSportTb::class,
        DevTrainSportTb::class,
        GpsPointTb::class,
        GpsStepInfoPointTb::class,
        AiAnalyzeTb::class,
        CounterDataTb::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class RingDatabase : RoomDatabase() {
    abstract fun deviceDao(): DeviceDao
    abstract fun userInfoDao(): UserInfoDao
    abstract fun heartDao(): HeartDao
    abstract fun sleepDao(): SleepDao
    abstract fun spo2Dao(): Spo2Dao
    abstract fun sportDao(): SportDao
    abstract fun temperatureDao(): TemperatureDao
    abstract fun hrvDao(): HrvDao

    companion object {
        const val DB_NAME = "luckring_self.db"

        /**
         * Ruling Q5: destructive migrations are strictly forbidden; add explicit Migration objects
         * to [RingDatabaseMigrations.ALL] whenever schema version increments.
         */
        fun create(context: Context): RingDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                RingDatabase::class.java,
                DB_NAME,
            )
                .addMigrations(*RingDatabaseMigrations.ALL)
                .build()
    }
}

object RingDatabaseMigrations {
    val ALL: Array<Migration> = emptyArray()
}
