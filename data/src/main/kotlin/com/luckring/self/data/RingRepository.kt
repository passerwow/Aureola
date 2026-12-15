package com.luckring.self.data

import com.luckring.self.ble.BleConnectionState
import com.luckring.self.ble.BleLogger
import com.luckring.self.ble.BleOpticalProbeOutcome
import com.luckring.self.ble.DeviceSession
import com.luckring.self.ble.HardwareWearEvent
import com.luckring.self.ble.OpticalProbeState
import com.luckring.self.ble.RingEvent
import com.luckring.self.data.db.BloodOxygenDayTb
import com.luckring.self.data.db.BloodOxygenTb
import com.luckring.self.data.db.DevDaySportTb
import com.luckring.self.data.db.DevSportTb
import com.luckring.self.data.db.DevicesTb
import com.luckring.self.data.db.HeartDataTb
import com.luckring.self.data.db.HeartDayDataTb
import com.luckring.self.data.db.HeartRVDataTb
import com.luckring.self.data.db.HeartRVDayDataTb
import com.luckring.self.data.db.RingDatabase
import com.luckring.self.data.db.SleepDataTb
import com.luckring.self.data.db.SleepDayDataTb
import com.luckring.self.data.db.TemperatureDataTb
import com.luckring.self.data.db.TemperatureDayDataTb
import com.luckring.self.data.db.UserInfoTb
import com.luckring.self.data.prefs.BoundDevicePrefs
import com.luckring.self.data.prefs.UserGoalPrefs
import com.luckring.self.data.prefs.UserPreferencesStore
import com.luckring.self.data.prefs.UserProfilePrefs
import com.luckring.self.data.prefs.WeightEntry
import kotlin.math.roundToInt
import com.luckring.self.domain.ActivityCalculator
import com.luckring.self.domain.CardioLoadCalculator
import com.luckring.self.domain.CardioLoadSummary
import com.luckring.self.domain.HealthValidator
import com.luckring.self.domain.HeartRateSample
import com.luckring.self.domain.HrvSampleDomain
import com.luckring.self.domain.OpticalProbeOutcome
import com.luckring.self.domain.PeriodAggregator
import com.luckring.self.domain.RingProgress
import com.luckring.self.domain.SleepCalculator
import com.luckring.self.domain.SleepSegment as DomainSleepSegment
import com.luckring.self.domain.SleepStageType
import com.luckring.self.domain.SleepValidity
import com.luckring.self.domain.Spo2Sample
import com.luckring.self.domain.UnitFormatter
import com.luckring.self.domain.WearConfidence
import com.luckring.self.domain.WearEvaluation
import com.luckring.self.domain.WearSignals
import com.luckring.self.domain.WearState
import com.luckring.self.domain.WearStateDetector
import com.luckring.self.protocol.HeartMode
import com.luckring.self.protocol.payload.AlarmItem
import com.luckring.self.protocol.payload.DeviceCapabilities
import com.luckring.self.protocol.payload.HeartSample
import com.luckring.self.protocol.payload.HrvSample as ProtocolHrvSample
import com.luckring.self.protocol.payload.SleepSegment as ProtocolSleepEvent
import com.luckring.self.protocol.payload.Spo2Sample as ProtocolSpo2Sample
import com.luckring.self.protocol.payload.SportRecord
import com.luckring.self.protocol.payload.TempSample
import com.luckring.self.protocol.payload.UnitSettings
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val LOCAL_USER_ID = "local_self"
private const val ONE_DAY_SECONDS = 86_400L
private const val HISTORY_WINDOW_DAYS = 7L
private const val TREND_WINDOW_DAYS = 30L

data class SyncStatus(
    val isSyncing: Boolean = false,
    val lastSyncInstant: Instant? = null,
    val message: String = "未同步",
)

data class WearStatusSnapshot(
    val evaluation: WearEvaluation = WearEvaluation(
        state = WearState.UNKNOWN,
        confidence = WearConfidence.LOW,
        reason = "等待连接戒指后评估佩戴状态",
        passiveSummary = "未连接",
    ),
    val latestTempCelsius: Float? = null,
    val latestTempInstant: Instant? = null,
    val lastHrBpm: Int? = null,
    val lastHrInstant: Instant? = null,
    val lastStepDelta: Int = 0,
    val lastStepDeltaInstant: Instant? = null,
    val chargingStatus: Int? = null,
    val capabilities: DeviceCapabilities? = null,
    val opticalProbe: OpticalProbeState = OpticalProbeState(),
    val latestHardwareWear: HardwareWearEvent? = null,
    val wearEventHistory: List<HardwareWearEvent> = emptyList(),
)

data class HeartDayDetailData(
    val date: LocalDate,
    val samples: List<HeartDataTb>,
    val summary: HeartDayDataTb?,
    val sleepSummary: SleepDayDataTb?,
)

data class SportDayDetailData(
    val date: LocalDate,
    val records: List<DevSportTb>,
    val summary: DevDaySportTb?,
)

data class Spo2DayDetailData(
    val date: LocalDate,
    val samples: List<BloodOxygenTb>,
    val summary: BloodOxygenDayTb?,
)

data class TempDayDetailData(
    val date: LocalDate,
    val samples: List<TemperatureDataTb>,
    val summary: TemperatureDayDataTb?,
)

data class HrvDayDetailData(
    val date: LocalDate,
    val samples: List<HeartRVDataTb>,
    val summary: HeartRVDayDataTb?,
)

data class DashboardSnapshot(
    val boundDevice: BoundDevicePrefs? = null,
    val todaySport: DevDaySportTb? = null,
    val todayHeart: HeartDayDataTb? = null,
    val latestSleep: SleepDayDataTb? = null,
    val todaySpo2: BloodOxygenDayTb? = null,
    val todayHrv: HeartRVDayDataTb? = null,
    val latestTemp: TemperatureDataTb? = null,
    val totalHeartSamples: Int = 0,
    val totalSpo2Samples: Int = 0,
    val totalHrvSamples: Int = 0,
    val goals: UserGoalPrefs = UserGoalPrefs(),
    val userProfile: UserProfilePrefs = UserProfilePrefs(),
    val alarms: List<AlarmItem> = emptyList(),
    val alarmSyncStatus: String = "",
    val ringProgress: RingProgress = RingProgress(0.0, 0.0, 0.0),
    val rawRingProgress: RingProgress = RingProgress(0.0, 0.0, 0.0),
    val cardioLoad: CardioLoadSummary = CardioLoadSummary(0, 0, 0, 0, 0, 0.0),
    val todayHeartSamples: List<HeartDataTb> = emptyList(),
    val todaySpo2Samples: List<BloodOxygenTb> = emptyList(),
    val todayHrvSamples: List<HeartRVDataTb> = emptyList(),
    val todaySportRecords: List<DevSportTb> = emptyList(),
    val todayTempSamples: List<TemperatureDataTb> = emptyList(),
    val latestSleepSegments: List<SleepDataTb> = emptyList(),
    val recentSports: List<DevDaySportTb> = emptyList(),
    val recentHearts: List<HeartDayDataTb> = emptyList(),
    val recentSleeps: List<SleepDayDataTb> = emptyList(),
    val recentSpo2s: List<BloodOxygenDayTb> = emptyList(),
    val recentHrvs: List<HeartRVDayDataTb> = emptyList(),
    val recentTemps: List<TemperatureDayDataTb> = emptyList(),
    val weightHistory: List<WeightEntry> = emptyList(),
    val homeCardOrder: List<String> = UserPreferencesStore.DEFAULT_HOME_CARD_IDS,
    val syncStatus: SyncStatus = SyncStatus(),
    val currentDate: LocalDate = LocalDate.now(),
)

/**
 * Coordinates BLE events from [DeviceSession], validation & scoring from `:domain`,
 * Room persistence in [RingDatabase], and bound-device preferences in [UserPreferencesStore].
 */
class RingRepository(
    private val session: DeviceSession,
    private val database: RingDatabase,
    private val prefs: UserPreferencesStore,
    private val scope: CoroutineScope,
    private val logger: BleLogger = BleLogger.NO_OP,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val clockInstant: () -> Instant = { Instant.now() },
) {
    private val _syncStatus = MutableStateFlow(SyncStatus())
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val _alarmSyncStatus = MutableStateFlow("")

    private val _stepDeltaState = MutableStateFlow<Pair<Int, Instant?>>(0 to null)
    private var lastObservedTodaySteps: Int? = null
    private val _currentDay = MutableStateFlow(LocalDate.now(zoneIdProvider()))
    private var lastManualSyncMs: Long = 0L
    private var syncSettleJob: Job? = null

    val boundDevicePrefs: StateFlow<BoundDevicePrefs?> = prefs.boundDevice.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = null,
    )

    val keepAliveEnabled: StateFlow<Boolean> = prefs.keepAliveEnabled.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = false,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val dashboardSnapshot: StateFlow<DashboardSnapshot> = _currentDay.flatMapLatest { todayDate ->
        val zone = zoneIdProvider()
        val todayStartSec = PeriodAggregator.localDayStart(todayDate, zone).epochSecond
        val todayEndSec = todayStartSec + ONE_DAY_SECONDS
        val cardioWindowStartSec = PeriodAggregator.localDayStart(
            todayDate.minusDays(HISTORY_WINDOW_DAYS - 1),
            zone,
        ).epochSecond
        val trendWindowStartSec = PeriodAggregator.localDayStart(
            todayDate.minusDays(TREND_WINDOW_DAYS - 1),
            zone,
        ).epochSecond

        val dataFlow = combine(
            prefs.boundDevice,
            database.sportDao().observeDaySummaries(LOCAL_USER_ID, trendWindowStartSec),
            database.heartDao().observeDaySummaries(LOCAL_USER_ID, trendWindowStartSec),
            database.sleepDao().observeDaySummaries(LOCAL_USER_ID, trendWindowStartSec),
            database.spo2Dao().observeDaySummaries(LOCAL_USER_ID, trendWindowStartSec),
        ) { bound, sportDays, heartDays, sleepDays, spo2Days ->
            DashboardSnapshot(
                boundDevice = bound,
                // Strict today match so midnight rollover resets rings to 0 instead of faking yesterday's totals.
                todaySport = sportDays.lastOrNull { it.date == todayStartSec },
                todayHeart = heartDays.lastOrNull { it.date == todayStartSec } ?: heartDays.lastOrNull(),
                latestSleep = sleepDays.lastOrNull(),
                todaySpo2 = spo2Days.lastOrNull { it.date == todayStartSec } ?: spo2Days.lastOrNull(),
                recentSports = sportDays,
                recentHearts = heartDays,
                recentSleeps = sleepDays,
                recentSpo2s = spo2Days,
                currentDate = todayDate,
            )
        }

        val latestSleepSegmentsFlow = database.sleepDao().observeLatestDaySummary(LOCAL_USER_ID).flatMapLatest { latest ->
            if (latest == null) {
                flowOf(emptyList())
            } else {
                database.sleepDao().observeSegmentsForDate(LOCAL_USER_ID, latest.date)
            }
        }

        val extraTodayFlow = combine(
            database.sportDao().observeRecordsBetween(LOCAL_USER_ID, todayStartSec, todayEndSec),
            database.temperatureDao().observeLatestSample(LOCAL_USER_ID),
            database.temperatureDao().observeSamplesBetween(LOCAL_USER_ID, todayStartSec, todayEndSec),
            database.temperatureDao().observeDaySummaries(LOCAL_USER_ID, trendWindowStartSec),
            prefs.weightHistory,
        ) { sportRecs, latestTemp, todayTemps, recentTemps, weights ->
            ExtraMetricsBundle(sportRecs, latestTemp, todayTemps, recentTemps, weights)
        }

        val samplesFlow = combine(
            database.heartDao().observeSamplesBetween(LOCAL_USER_ID, todayStartSec, todayEndSec),
            database.spo2Dao().observeSamplesBetween(LOCAL_USER_ID, todayStartSec, todayEndSec),
            latestSleepSegmentsFlow,
            combine(
                database.heartDao().observeTotalSampleCount(LOCAL_USER_ID),
                database.spo2Dao().observeTotalSampleCount(LOCAL_USER_ID),
            ) { hrCount, o2Count -> hrCount to o2Count },
            extraTodayFlow,
        ) { todayHr, todayO2, sleepSegs, (hrCount, o2Count), extra ->
            SamplesBundle(
                todayHr = todayHr,
                todayO2 = todayO2,
                todaySportRecords = extra.sportRecs,
                latestTemp = extra.latestTemp,
                todayTemps = extra.todayTemps,
                recentTemps = extra.recentTemps,
                weightHistory = extra.weightHistory,
                sleepSegs = sleepSegs,
                hrCount = hrCount,
                o2Count = o2Count,
            )
        }

        val prefsAndCardioFlow = combine(
            prefs.userGoals,
            prefs.userProfile,
            prefs.alarms,
            _alarmSyncStatus,
            combine(
                database.heartDao().observeSamplesSince(LOCAL_USER_ID, cardioWindowStartSec),
                _syncStatus,
            ) { recentHr, sync -> recentHr to sync },
        ) { goals, profile, alarms, alarmStatus, (recentHrRows, sync) ->
            val curZone = zoneIdProvider()
            val curDate = LocalDate.now(curZone)
            val todayStartInstant = PeriodAggregator.localDayStart(curDate, curZone)
            val ageYears = UnitFormatter.calculateAgeYears(profile.birthYear, curDate.year)
            val cardio = CardioLoadCalculator.calculate(
                samples = recentHrRows.map { HeartRateSample(Instant.ofEpochSecond(it.time), it.heart) },
                todayStart = todayStartInstant,
                ageYears = ageYears,
            )
            PrefsCardioBundle(goals, profile, alarms, alarmStatus, cardio, sync)
        }

        val hrvFlow = combine(
            database.hrvDao().observeSamplesBetween(LOCAL_USER_ID, todayStartSec, todayEndSec),
            database.hrvDao().observeDaySummaries(LOCAL_USER_ID, trendWindowStartSec),
            database.hrvDao().observeTotalSampleCount(LOCAL_USER_ID),
            prefs.homeCardOrder,
        ) { todayHrvs, recentHrvs, hrvCount, homeOrder ->
            HrvMetricsBundle(todayHrvs, recentHrvs, hrvCount, homeOrder)
        }

        combine(dataFlow, samplesFlow, prefsAndCardioFlow, hrvFlow) { base, samples, pc, hrv ->
            val currentTodaySec = PeriodAggregator.localDayStart(LocalDate.now(zoneIdProvider()), zoneIdProvider()).epochSecond
            val sport = base.todaySport
            val progress = if (sport != null) {
                ActivityCalculator.ringProgress(
                    steps = sport.steps,
                    distanceMeters = sport.distance,
                    caloriesCal = sport.calories,
                    targets = pc.goals.toActivityTargets(),
                )
            } else {
                RingProgress(0.0, 0.0, 0.0)
            }
            val rawProgress = if (sport != null) {
                ActivityCalculator.ringProgressUnclamped(
                    steps = sport.steps,
                    distanceMeters = sport.distance,
                    caloriesCal = sport.calories,
                    targets = pc.goals.toActivityTargets(),
                )
            } else {
                RingProgress(0.0, 0.0, 0.0)
            }
            base.copy(
                todayHrv = hrv.recentHrvs.lastOrNull { it.date == currentTodaySec } ?: hrv.recentHrvs.lastOrNull(),
                latestTemp = samples.latestTemp,
                totalHeartSamples = samples.hrCount,
                totalSpo2Samples = samples.o2Count,
                totalHrvSamples = hrv.totalCount,
                todayHeartSamples = samples.todayHr,
                todaySpo2Samples = samples.todayO2,
                todayHrvSamples = hrv.todayHrvs,
                todaySportRecords = samples.todaySportRecords,
                todayTempSamples = samples.todayTemps,
                recentHrvs = hrv.recentHrvs,
                recentTemps = samples.recentTemps,
                weightHistory = samples.weightHistory,
                homeCardOrder = hrv.homeCardOrder,
                latestSleepSegments = samples.sleepSegs,
                goals = pc.goals,
                userProfile = pc.profile,
                alarms = pc.alarms,
                alarmSyncStatus = pc.alarmStatus,
                ringProgress = progress,
                rawRingProgress = rawProgress,
                cardioLoad = pc.cardioLoad,
                syncStatus = pc.sync,
                currentDate = todayDate,
            )
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = DashboardSnapshot(),
    )

    val wearStatus: StateFlow<WearStatusSnapshot> = run {
        val bleWearFlow = combine(
            session.connectionState,
            session.battery,
            session.latestTempCelsius,
            session.latestTempTimestampMs,
            session.opticalProbe,
        ) { connState, battery, tempC, tempMs, optical ->
            BleWearBundle(
                connected = connState == BleConnectionState.CONNECTED,
                chargingStatus = battery?.chargerStatus,
                tempCelsius = tempC,
                tempInstant = tempMs?.let(Instant::ofEpochMilli),
                opticalProbe = optical,
            )
        }
        val hwWearFlow = combine(
            session.latestHardwareWear,
            prefs.lastHardwareWear,
            session.wearEventHistory,
            session.capabilities,
        ) { liveHw, persistedHw, history, caps ->
            val effectiveHw = liveHw ?: persistedHw?.let { (worn, ts) -> HardwareWearEvent(worn, ts) }
            Triple(effectiveHw, history, caps)
        }
        combine(
            bleWearFlow,
            hwWearFlow,
            database.heartDao().observeLatestSample(LOCAL_USER_ID),
            _stepDeltaState,
        ) { ble, hwTriple, latestHr, stepDeltaPair ->
            val (latestHw, history, caps) = hwTriple
            val now = clockInstant()
            val hrInstant = latestHr?.let { Instant.ofEpochSecond(it.time) }
            val hrBpm = latestHr?.heart
            val domainOptical = when (ble.opticalProbe.outcome) {
                BleOpticalProbeOutcome.NONE -> OpticalProbeOutcome.NONE
                BleOpticalProbeOutcome.PULSE_DETECTED -> OpticalProbeOutcome.PULSE_DETECTED
                BleOpticalProbeOutcome.OFF_WRIST_STOPPED -> OpticalProbeOutcome.OFF_WRIST_STOPPED
                BleOpticalProbeOutcome.TIMEOUT_NO_SIGNAL -> OpticalProbeOutcome.TIMEOUT_NO_SIGNAL
            }
            val evaluation = WearStateDetector.evaluate(
                WearSignals(
                    connected = ble.connected,
                    chargingStatus = ble.chargingStatus,
                    now = now,
                    hardwareWearWorn = latestHw?.worn,
                    hardwareWearInstant = latestHw?.let { Instant.ofEpochMilli(it.timestampMs) },
                    lastValidHrInstant = hrInstant,
                    lastValidHrBpm = hrBpm,
                    lastTempCelsius = ble.tempCelsius?.toDouble(),
                    lastTempInstant = ble.tempInstant,
                    lastStepDeltaInstant = stepDeltaPair.second,
                    lastStepDelta = stepDeltaPair.first,
                    opticalProbeOutcome = domainOptical,
                    opticalProbeInstant = ble.opticalProbe.completedAtMs?.let(Instant::ofEpochMilli),
                    opticalProbeBpm = ble.opticalProbe.bpm,
                ),
            )
            WearStatusSnapshot(
                evaluation = evaluation,
                latestTempCelsius = ble.tempCelsius,
                latestTempInstant = ble.tempInstant,
                lastHrBpm = hrBpm,
                lastHrInstant = hrInstant,
                lastStepDelta = stepDeltaPair.first,
                lastStepDeltaInstant = stepDeltaPair.second,
                chargingStatus = ble.chargingStatus,
                capabilities = caps,
                opticalProbe = ble.opticalProbe,
                latestHardwareWear = latestHw,
                wearEventHistory = history,
            )
        }.stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = WearStatusSnapshot(),
        )
    }

    init {
        scope.launch {
            repairDailySportSummaries()
        }
        scope.launch {
            session.events.collect { event ->
                handleRingEvent(event)
            }
        }
        // Watch for local midnight rollover while the keep-alive process remains alive overnight.
        scope.launch {
            while (isActive) {
                delay(60_000L)
                refreshCurrentDate()
            }
        }
        // Automatically pull missed sleep/health history after reconnect (60s cooldown).
        scope.launch {
            var lastAutoSyncMs = 0L
            session.connectionState.collect { state ->
                if (state == BleConnectionState.CONNECTED) {
                    refreshCurrentDate()
                    val nowMs = clockInstant().toEpochMilli()
                    if (nowMs - lastAutoSyncMs >= 60_000L) {
                        lastAutoSyncMs = nowMs
                        delay(1_200L)
                        if (session.connectionState.value == BleConnectionState.CONNECTED) {
                            logger.log("SYNC", "post-connect auto history sync")
                            requestHistorySync()
                        }
                    }
                }
            }
        }
    }

    /** Refreshes the reactive date anchor so midnight rollover immediately switches Room day queries. */
    fun refreshCurrentDate() {
        val nowDate = LocalDate.now(zoneIdProvider())
        if (_currentDay.value != nowDate) {
            lastObservedTodaySteps = null
            _currentDay.value = nowDate
            logger.log("DATA", "midnight rollover -> switched active date to $nowDate")
        }
    }

    fun bindAndConnect(mac: String, name: String, devType: Int) {
        scope.launch {
            val nowSec = clockInstant().epochSecond
            prefs.saveBoundDevice(mac, name, devType)
            val existing = database.deviceDao().getByMac(mac)
            database.deviceDao().upsert(
                DevicesTb(
                    id = existing?.id ?: 0L,
                    userId = LOCAL_USER_ID,
                    mac = mac,
                    name = name,
                    pid = existing?.pid ?: 0,
                    customerId = existing?.customerId ?: 0,
                    firmwareVersion = existing?.firmwareVersion ?: "",
                    battery = existing?.battery ?: 0,
                    bindTime = existing?.bindTime ?: nowSec,
                    lastConnectTime = nowSec,
                ),
            )
            logger.log("DATA", "bound device mac=$mac name=$name")
            session.connect(mac, devType)
        }
    }

    fun autoConnectIfBound() {
        scope.launch {
            if (session.connectionState.value != BleConnectionState.DISCONNECTED) return@launch
            val bound = prefs.getBoundDevice() ?: return@launch
            logger.log("DATA", "autoConnectIfBound mac=${bound.mac} devType=${bound.devType}")
            session.connect(bound.mac, bound.devType)
        }
    }

    fun unbind() {
        scope.launch {
            val bound = prefs.getBoundDevice()
            session.disconnect()
            prefs.clearBoundDevice()
            if (bound != null) {
                database.deviceDao().deleteByMac(bound.mac)
            }
            logger.log("DATA", "unbound device mac=${bound?.mac}")
        }
    }

    fun requestHistorySync() {
        refreshCurrentDate()
        if (session.connectionState.value != BleConnectionState.CONNECTED) {
            _syncStatus.value = _syncStatus.value.copy(isSyncing = false, message = "未连接，无法同步")
            return
        }
        val nowMs = clockInstant().toEpochMilli()
        if (nowMs - lastManualSyncMs < 5_000L && _syncStatus.value.isSyncing) {
            logger.log("SYNC", "debounced duplicate manual history sync")
            return
        }
        lastManualSyncMs = nowMs
        _syncStatus.value = _syncStatus.value.copy(isSyncing = true, message = "正在向戒指拉取历史数据...")
        session.requestHistorySync()
        syncSettleJob?.cancel()
        syncSettleJob = scope.launch {
            delay(5_000L)
            if (_syncStatus.value.isSyncing) {
                markSynced("同步完成（暂无新数据）")
            }
        }
    }

    fun reconnectBound() {
        autoConnectIfBound()
    }

    fun requestBatteryRefresh() {
        if (session.connectionState.value == BleConnectionState.CONNECTED) {
            session.requestDevSync()
        }
    }

    fun requestHistoryTemp() {
        session.requestHistoryTemp()
    }

    fun setKeepAliveEnabled(enabled: Boolean) {
        scope.launch {
            prefs.setKeepAliveEnabled(enabled)
        }
    }

    fun updateHomeCardOrder(cardIds: List<String>) {
        scope.launch {
            prefs.saveHomeCardOrder(cardIds)
        }
    }

    fun updateGoals(goals: UserGoalPrefs) {
        scope.launch {
            prefs.saveUserGoals(goals)
            repairDailySportSummaries()
            logger.log("DATA", "updated goals steps=${goals.targetSteps} dist=${goals.targetDistanceMeters}m cal=${goals.targetCaloriesKcal}kcal sleep=${goals.targetSleepMinutes}m")
        }
    }

    fun saveAlarmsAndSync(alarms: List<AlarmItem>) {
        scope.launch {
            prefs.saveAlarms(alarms)
            if (session.connectionState.value == BleConnectionState.CONNECTED) {
                _alarmSyncStatus.value = "正在写入戒指并回读确认..."
                session.sendAlarms(alarms)
            } else {
                _alarmSyncStatus.value = "已保存本地（${alarms.size} 组，连上戒指后可点同步写入）"
            }
            logger.log("DATA", "saved alarms count=${alarms.size}")
        }
    }

    fun refreshAlarmsFromRing() {
        if (session.connectionState.value != BleConnectionState.CONNECTED) {
            _alarmSyncStatus.value = "未连接戒指，无法回读"
            return
        }
        _alarmSyncStatus.value = "正在从戒指回读闹钟..."
        session.requestAlarms()
    }

    fun saveUserProfileAndSync(profile: UserProfilePrefs) {
        scope.launch {
            prefs.saveUserProfile(profile)
            val goals = prefs.getUserGoals()
            val existing = database.userInfoDao().getUser(LOCAL_USER_ID)
            database.userInfoDao().upsert(
                UserInfoTb(
                    id = existing?.id ?: 0L,
                    uid = LOCAL_USER_ID,
                    nickname = profile.nickname.trim().ifEmpty { existing?.nickname?.takeIf { it != "LuckRing 用户" } ?: "Aureola 用户" },
                    avatar = existing?.avatar ?: "",
                    sex = profile.sex,
                    birthYear = profile.birthYear,
                    height = profile.heightCm,
                    weight = profile.weightKg.toFloat(),
                    targetStep = goals.targetSteps,
                    targetDistance = goals.targetDistanceMeters,
                    targetCalorie = goals.targetCaloriesKcal,
                    targetSleep = goals.targetSleepMinutes,
                    unitDistance = profile.unitDistance,
                    unitWeight = profile.unitWeight,
                    unitTemp = profile.unitTemp,
                    wearHand = existing?.wearHand ?: 0,
                ),
            )
            if (session.connectionState.value == BleConnectionState.CONNECTED) {
                val age = UnitFormatter.calculateAgeYears(profile.birthYear, LocalDate.now(zoneIdProvider()).year)
                session.sendUserInfo(
                    userId = 1,
                    sex = profile.sex,
                    age = age,
                    heightCm = profile.heightCm,
                    weightKg = profile.weightKg,
                )
                session.sendUnitSettings(
                    UnitSettings(
                        weightUnit = profile.unitWeight,
                        distanceUnit = profile.unitDistance,
                        tempUnit = profile.unitTemp,
                    ),
                )
            }
            logger.log("DATA", "saved profile sex=${profile.sex} birth=${profile.birthYear} h=${profile.heightCm} w=${profile.weightKg}")
        }
    }

    suspend fun getSleepSegmentsForDate(dateSec: Long): List<SleepDataTb> =
        database.sleepDao().getSegmentsForDate(LOCAL_USER_ID, dateSec)

    suspend fun getHeartDayDetail(date: LocalDate): HeartDayDetailData {
        val zone = zoneIdProvider()
        val dayStartSec = PeriodAggregator.localDayStart(date, zone).epochSecond
        val samples = database.heartDao().getSamplesBetween(LOCAL_USER_ID, dayStartSec, dayStartSec + ONE_DAY_SECONDS)
        val summary = database.heartDao().getDaySummaryForDate(LOCAL_USER_ID, dayStartSec)
        val sleepSummary = database.sleepDao().getDaySummaryForDate(LOCAL_USER_ID, dayStartSec)
        return HeartDayDetailData(
            date = date,
            samples = samples,
            summary = summary,
            sleepSummary = sleepSummary,
        )
    }

    suspend fun getSportDayDetail(date: LocalDate): SportDayDetailData {
        val zone = zoneIdProvider()
        val dayStartSec = PeriodAggregator.localDayStart(date, zone).epochSecond
        val records = database.sportDao().getRecordsBetween(LOCAL_USER_ID, dayStartSec, dayStartSec + ONE_DAY_SECONDS)
        val summary = database.sportDao().getDaySummaryForDate(LOCAL_USER_ID, dayStartSec)
        return SportDayDetailData(
            date = date,
            records = records,
            summary = summary,
        )
    }

    suspend fun getSpo2DayDetail(date: LocalDate): Spo2DayDetailData {
        val zone = zoneIdProvider()
        val dayStartSec = PeriodAggregator.localDayStart(date, zone).epochSecond
        val samples = database.spo2Dao().getSamplesBetween(LOCAL_USER_ID, dayStartSec, dayStartSec + ONE_DAY_SECONDS)
        val summary = database.spo2Dao().getDaySummaryForDate(LOCAL_USER_ID, dayStartSec)
        return Spo2DayDetailData(date = date, samples = samples, summary = summary)
    }

    suspend fun getTempDayDetail(date: LocalDate): TempDayDetailData {
        val zone = zoneIdProvider()
        val dayStartSec = PeriodAggregator.localDayStart(date, zone).epochSecond
        val samples = database.temperatureDao().getSamplesBetween(LOCAL_USER_ID, dayStartSec, dayStartSec + ONE_DAY_SECONDS)
        val summary = database.temperatureDao().getDaySummaryForDate(LOCAL_USER_ID, dayStartSec)
        return TempDayDetailData(date = date, samples = samples, summary = summary)
    }

    suspend fun getHrvDayDetail(date: LocalDate): HrvDayDetailData {
        val zone = zoneIdProvider()
        val dayStartSec = PeriodAggregator.localDayStart(date, zone).epochSecond
        val samples = database.hrvDao().getSamplesBetween(LOCAL_USER_ID, dayStartSec, dayStartSec + ONE_DAY_SECONDS)
        val summary = database.hrvDao().getDaySummaryForDate(LOCAL_USER_ID, dayStartSec)
        return HrvDayDetailData(date = date, samples = samples, summary = summary)
    }

    fun recordWeight(weightKg: Float) {
        val clamped = weightKg.coerceIn(20f, 300f)
        scope.launch {
            prefs.addWeightEntry(clamped, clockInstant().epochSecond)
            val currentProfile = prefs.getUserProfile()
            val updated = currentProfile.copy(weightKg = clamped.roundToInt())
            saveUserProfileAndSync(updated)
            logger.log("DATA", "recorded weight=${clamped}kg")
        }
    }

    private suspend fun handleRingEvent(event: RingEvent) {
        when (event) {
            is RingEvent.DevInfoReceived -> {
                prefs.updateDeviceMeta(event.info.softwareVersion, event.info.customerId)
                val mac = session.boundMac.value ?: prefs.getBoundDevice()?.mac ?: return
                val existing = database.deviceDao().getByMac(mac)
                val nowSec = clockInstant().epochSecond
                database.deviceDao().upsert(
                    DevicesTb(
                        id = existing?.id ?: 0L,
                        userId = LOCAL_USER_ID,
                        mac = mac,
                        name = existing?.name ?: "SmartRing",
                        pid = existing?.pid ?: 0,
                        customerId = event.info.customerId,
                        firmwareVersion = event.info.softwareVersion,
                        battery = existing?.battery ?: 0,
                        bindTime = existing?.bindTime ?: nowSec,
                        lastConnectTime = nowSec,
                    ),
                )
            }
            is RingEvent.BatteryReceived -> {
                val mac = session.boundMac.value ?: prefs.getBoundDevice()?.mac ?: return
                val existing = database.deviceDao().getByMac(mac) ?: return
                database.deviceDao().upsert(existing.copy(battery = event.battery.level))
            }
            is RingEvent.RealHeartReceived -> {
                val samples = if (event.samples.isNotEmpty()) {
                    event.samples
                } else {
                    listOf(HeartSample(clockInstant(), event.bpm))
                }
                persistHeartSamples(samples, mode = HeartMode.REAL_HEART)
            }
            is RingEvent.HistoryHeartReceived -> {
                persistHeartSamples(event.samples, mode = HeartMode.AUTO_HEART)
                markSynced("已入库心率 ${event.samples.size} 条")
            }
            is RingEvent.RealSpo2Received -> {
                val samples = if (event.samples.isNotEmpty()) {
                    event.samples
                } else {
                    listOf(ProtocolSpo2Sample(clockInstant(), event.spo2))
                }
                persistSpo2Samples(samples, mode = 1)
            }
            is RingEvent.HistorySpo2Received -> {
                persistSpo2Samples(event.samples, mode = 0)
                markSynced("已入库血氧 ${event.samples.size} 条")
            }
            is RingEvent.HistoryHrvReceived -> {
                persistHrvSamples(event.samples)
                markSynced("已入库 HRV ${event.samples.size} 条")
            }
            is RingEvent.RealHrvReceived -> {
                val samples = if (event.samples.isNotEmpty()) {
                    event.samples
                } else {
                    listOf(ProtocolHrvSample(clockInstant(), event.hrvMs))
                }
                persistHrvSamples(samples)
            }
            is RingEvent.AutoMonitorConfigReceived -> {
                logger.log(
                    "DATA",
                    "autoMonitorConfig hr=${event.config.hrEnabled} interval=${event.config.intervalMinutes}m o2=${event.config.spo2Enabled}",
                )
            }
            is RingEvent.SportReceived -> {
                persistSportRecords(event.records, sourceType = event.dataType)
                markSynced("已入库运动 ${event.records.size} 条")
            }
            is RingEvent.SleepReceived -> {
                persistSleepEvents(event.events)
                markSynced("已入库睡眠事件 ${event.events.size} 条")
            }
            is RingEvent.AlarmsReceived -> {
                prefs.saveAlarms(event.alarms)
                _alarmSyncStatus.value = "已从戒指回读确认（${event.alarms.size} 组闹钟）"
                logger.log("DATA", "alarms read-back verified count=${event.alarms.size}")
            }
            is RingEvent.UnitSettingsReceived -> {
                logger.log("DATA", "unit settings ack dist=${event.settings.distanceUnit} weight=${event.settings.weightUnit} temp=${event.settings.tempUnit}")
            }
            is RingEvent.RealTempReceived -> {
                persistTemperatureSamples(event.samples)
            }
            is RingEvent.HistoryTempReceived -> {
                persistTemperatureSamples(event.samples)
                markSynced("已收到历史温度 ${event.samples.size} 条")
            }
            is RingEvent.FunctionControlReceived -> {
                logger.log("DATA", "capabilities updated temp=${event.capabilities.hasTemperature} hrv=${event.capabilities.hasHrv}")
            }
            is RingEvent.DlogWearEventsReceived -> {
                val latest = event.events.maxByOrNull { it.timestamp }
                if (latest != null) {
                    prefs.saveLastHardwareWear(latest.worn, latest.timestamp.toEpochMilli())
                }
                logger.log("DATA", "hardware wear events count=${event.events.size} latestWorn=${latest?.worn}")
            }
            is RingEvent.AckReceived,
            is RingEvent.HrControlReceived,
            is RingEvent.ProtocolError,
            is RingEvent.RawFrameReceived,
            -> Unit
        }
    }

    private suspend fun persistHeartSamples(samples: List<HeartSample>, mode: Int) {
        val mac = session.boundMac.value ?: prefs.getBoundDevice()?.mac ?: ""
        val valid = samples.filter { HealthValidator.isValidHeartRate(it.bpm) }
        if (valid.isEmpty()) return

        database.heartDao().upsertSamples(
            valid.map {
                HeartDataTb(
                    userId = LOCAL_USER_ID,
                    devMac = mac,
                    time = it.timestamp.epochSecond,
                    heart = it.bpm,
                    type = mode,
                )
            },
        )
        val zone = zoneIdProvider()
        val affectedDayStarts = valid.map { PeriodAggregator.localDayStart(it.timestamp, zone).epochSecond }.distinct()
        for (dayStartSec in affectedDayStarts) {
            val dayRows = database.heartDao().getSamplesBetween(LOCAL_USER_ID, dayStartSec, dayStartSec + ONE_DAY_SECONDS)
            val summary = HealthValidator.summarizeHeartRate(
                dayRows.map { HeartRateSample(Instant.ofEpochSecond(it.time), it.heart) },
            ) ?: continue
            database.heartDao().upsertDaySummary(
                HeartDayDataTb(
                    userId = LOCAL_USER_ID,
                    date = dayStartSec,
                    avgHeart = summary.avgBpm,
                    minHeart = summary.minBpm,
                    maxHeart = summary.maxBpm,
                    restingHeart = summary.restingBpm,
                    count = summary.sampleCount,
                ),
            )
        }
        logger.log("DATA", "saved ${valid.size} HR samples across ${affectedDayStarts.size} day(s)")
    }

    private suspend fun persistSpo2Samples(samples: List<ProtocolSpo2Sample>, mode: Int) {
        val mac = session.boundMac.value ?: prefs.getBoundDevice()?.mac ?: ""
        val valid = samples.filter { HealthValidator.isValidSpo2(it.spo2) }
        if (valid.isEmpty()) return

        database.spo2Dao().upsertSamples(
            valid.map {
                BloodOxygenTb(
                    userId = LOCAL_USER_ID,
                    devMac = mac,
                    time = it.timestamp.epochSecond,
                    spo2 = it.spo2,
                    type = mode,
                )
            },
        )
        val zone = zoneIdProvider()
        val affectedDayStarts = valid.map { PeriodAggregator.localDayStart(it.timestamp, zone).epochSecond }.distinct()
        for (dayStartSec in affectedDayStarts) {
            val dayRows = database.spo2Dao().getSamplesBetween(LOCAL_USER_ID, dayStartSec, dayStartSec + ONE_DAY_SECONDS)
            val summary = HealthValidator.summarizeSpo2(
                dayRows.map { Spo2Sample(Instant.ofEpochSecond(it.time), it.spo2) },
            ) ?: continue
            database.spo2Dao().upsertDaySummary(
                BloodOxygenDayTb(
                    userId = LOCAL_USER_ID,
                    date = dayStartSec,
                    avgSpo2 = summary.avgPercent,
                    minSpo2 = summary.minPercent,
                    maxSpo2 = summary.maxPercent,
                    count = summary.sampleCount,
                ),
            )
        }
        logger.log("DATA", "saved ${valid.size} SpO2 samples across ${affectedDayStarts.size} day(s)")
    }

    private suspend fun persistHrvSamples(samples: List<ProtocolHrvSample>) {
        val mac = session.boundMac.value ?: prefs.getBoundDevice()?.mac ?: ""
        val valid = samples.filter { HealthValidator.isValidHrv(it.hrv) }
        if (valid.isEmpty()) return

        database.hrvDao().upsertSamples(
            valid.map {
                HeartRVDataTb(
                    userId = LOCAL_USER_ID,
                    devMac = mac,
                    time = it.timestamp.epochSecond,
                    hrv = it.hrv,
                )
            },
        )
        val zone = zoneIdProvider()
        val affectedDayStarts = valid.map { PeriodAggregator.localDayStart(it.timestamp, zone).epochSecond }.distinct()
        for (dayStartSec in affectedDayStarts) {
            val dayRows = database.hrvDao().getSamplesBetween(LOCAL_USER_ID, dayStartSec, dayStartSec + ONE_DAY_SECONDS)
            val summary = HealthValidator.summarizeHrv(
                dayRows.map { HrvSampleDomain(Instant.ofEpochSecond(it.time), it.hrv) },
            ) ?: continue
            database.hrvDao().upsertDaySummary(
                HeartRVDayDataTb(
                    userId = LOCAL_USER_ID,
                    date = dayStartSec,
                    avgHrv = summary.avgHrv,
                    minHrv = summary.minHrv,
                    maxHrv = summary.maxHrv,
                    count = summary.sampleCount,
                ),
            )
        }
        logger.log("DATA", "saved ${valid.size} HRV samples across ${affectedDayStarts.size} day(s)")
    }

    private suspend fun persistSportRecords(records: List<SportRecord>, sourceType: Int) {
        if (records.isEmpty()) return
        val mac = session.boundMac.value ?: prefs.getBoundDevice()?.mac ?: ""
        val zone = zoneIdProvider()
        val toUpsert = ArrayList<DevSportTb>(records.size)

        for (r in records) {
            // Bucket to 30-minute boundary matching DevSportDataManager.java:71
            val bucketStartSec = SportAggregator.floorToHalfHour(r.startTime, zone).epochSecond
            val existing = database.sportDao().getRecord(LOCAL_USER_ID, mac, bucketStartSec)
            val incomingSteps = r.steps.toInt()
            if (existing != null && existing.steps > incomingSteps) {
                continue
            }
            toUpsert.add(
                DevSportTb(
                    id = existing?.id ?: 0L,
                    userId = LOCAL_USER_ID,
                    devMac = mac,
                    startTime = bucketStartSec,
                    steps = incomingSteps,
                    distance = r.distanceMeters.toInt(),
                    calories = r.caloriesCal.toInt(),
                    duration = r.duration.seconds.toInt(),
                    type = sourceType,
                ),
            )
        }
        if (toUpsert.isNotEmpty()) {
            database.sportDao().upsertRecords(toUpsert)
        }

        val targets = prefs.getUserGoals().toActivityTargets()
        val affectedDayStarts = records.map { PeriodAggregator.localDayStart(it.startTime, zone).epochSecond }.distinct()
        for (dayStartSec in affectedDayStarts) {
            val dayRows = database.sportDao().getRecordsBetween(LOCAL_USER_ID, dayStartSec, dayStartSec + ONE_DAY_SECONDS)
            val cumulative = SportAggregator.selectDailyCumulative(dayRows) ?: continue
            val score = ActivityCalculator.activityScore(
                steps = cumulative.steps,
                distanceMeters = cumulative.distance,
                caloriesCal = cumulative.calories,
                targets = targets,
            )
            database.sportDao().upsertDaySummary(
                DevDaySportTb(
                    userId = LOCAL_USER_ID,
                    date = dayStartSec,
                    steps = cumulative.steps,
                    distance = cumulative.distance,
                    calories = cumulative.calories,
                    duration = cumulative.duration,
                    activityScore = score,
                ),
            )
            val todayStartSec = PeriodAggregator.localDayStart(LocalDate.now(zone), zone).epochSecond
            if (dayStartSec == todayStartSec) {
                val prev = lastObservedTodaySteps
                if (prev != null && cumulative.steps > prev) {
                    _stepDeltaState.value = (cumulative.steps - prev) to clockInstant()
                }
                lastObservedTodaySteps = cumulative.steps
            }
        }
        logger.log("DATA", "saved ${toUpsert.size} sport snapshot(s) across ${affectedDayStarts.size} day(s)")
    }

    private suspend fun persistTemperatureSamples(samples: List<TempSample>) {
        // Persist only valid human skin temperatures so off-finger desk tests stay out of health history DB.
        val valid = samples.filter { HealthValidator.isValidWristTemp(it.tempCelsius.toDouble()) }
        if (valid.isEmpty()) return
        val mac = session.boundMac.value ?: prefs.getBoundDevice()?.mac ?: ""
        database.temperatureDao().upsertSamples(
            valid.map {
                TemperatureDataTb(
                    userId = LOCAL_USER_ID,
                    devMac = mac,
                    time = it.timestamp.epochSecond,
                    temperature = it.tempCelsius,
                )
            },
        )
        val zone = zoneIdProvider()
        val affectedDays = valid.map { PeriodAggregator.localDayStart(it.timestamp, zone).epochSecond }.distinct()
        for (dayStartSec in affectedDays) {
            val dayRows = database.temperatureDao().getSamplesBetween(LOCAL_USER_ID, dayStartSec, dayStartSec + ONE_DAY_SECONDS)
            if (dayRows.isEmpty()) continue
            val avg = dayRows.map { it.temperature.toDouble() }.average().toFloat()
            database.temperatureDao().upsertDaySummary(
                TemperatureDayDataTb(
                    userId = LOCAL_USER_ID,
                    date = dayStartSec,
                    sleepAvgTemp = null,
                    dayAvgTemp = avg,
                    minTemp = dayRows.minOf { it.temperature },
                    maxTemp = dayRows.maxOf { it.temperature },
                    count = dayRows.size,
                ),
            )
        }
        logger.log("DATA", "saved ${valid.size} wrist temperature sample(s)")
    }

    /** Idempotent startup repair so upgrading from v0.3.0 immediately corrects previously summed daily totals. */
    private suspend fun repairDailySportSummaries() {
        val allRows = database.sportDao().getAllRecords(LOCAL_USER_ID)
        if (allRows.isEmpty()) return
        val zone = zoneIdProvider()
        val targets = prefs.getUserGoals().toActivityTargets()
        val byDay = allRows.groupBy {
            PeriodAggregator.localDayStart(Instant.ofEpochSecond(it.startTime), zone).epochSecond
        }
        for ((dayStartSec, dayRows) in byDay) {
            val cumulative = SportAggregator.selectDailyCumulative(dayRows) ?: continue
            val score = ActivityCalculator.activityScore(
                steps = cumulative.steps,
                distanceMeters = cumulative.distance,
                caloriesCal = cumulative.calories,
                targets = targets,
            )
            database.sportDao().upsertDaySummary(
                DevDaySportTb(
                    userId = LOCAL_USER_ID,
                    date = dayStartSec,
                    steps = cumulative.steps,
                    distance = cumulative.distance,
                    calories = cumulative.calories,
                    duration = cumulative.duration,
                    activityScore = score,
                ),
            )
        }
    }

    private suspend fun persistSleepEvents(events: List<ProtocolSleepEvent>) {
        val mac = session.boundMac.value ?: prefs.getBoundDevice()?.mac ?: ""
        val zone = zoneIdProvider()
        val targetSleep = Duration.ofMinutes(prefs.getUserGoals().targetSleepMinutes.toLong())
        val nights = SleepEventMapper.toNightSegments(events, zone)
        for (night in nights) {
            val existingRows = database.sleepDao().getSegmentsForDate(LOCAL_USER_ID, night.dateEpochSec)
            val existingDomain = existingRows.map { row ->
                DomainSleepSegment(
                    startTime = Instant.ofEpochSecond(row.startTime),
                    endTime = Instant.ofEpochSecond(row.endTime),
                    stage = SleepStageType.fromCode(row.sleepType),
                )
            }
            val mergedNight = SleepEventMapper.mergeWithExisting(
                dateEpochSec = night.dateEpochSec,
                existingSegments = existingDomain,
                incomingSegments = night.segments,
                zoneId = zone,
            )
            val summary = SleepCalculator.summarize(mergedNight.segments, targetSleep = targetSleep) ?: continue
            // Always persist raw segments so a <60m first half stays buffered for later merging.
            database.sleepDao().deleteSegmentsForDate(LOCAL_USER_ID, mergedNight.dateEpochSec)
            database.sleepDao().insertSegments(
                mergedNight.segments.map { seg ->
                    SleepDataTb(
                        userId = LOCAL_USER_ID,
                        devMac = mac,
                        startTime = seg.startTime.epochSecond,
                        endTime = seg.endTime.epochSecond,
                        sleepType = seg.stage.code,
                        date = mergedNight.dateEpochSec,
                    )
                },
            )
            if (summary.validity == SleepValidity.DISCARD) {
                logger.log(
                    "DATA",
                    "buffered short sleep (<60m) date=${mergedNight.dateEpochSec} total=${summary.totalDuration.toMinutes()}m mergedExisting=${existingRows.size}",
                )
                continue
            }
            database.sleepDao().upsertDaySummary(
                SleepDayDataTb(
                    userId = LOCAL_USER_ID,
                    date = mergedNight.dateEpochSec,
                    startTime = summary.startTime.epochSecond,
                    endTime = summary.endTime.epochSecond,
                    totalDuration = summary.totalDuration.toMinutes().toInt(),
                    deepDuration = summary.deepDuration.toMinutes().toInt(),
                    lightDuration = summary.lightDuration.toMinutes().toInt(),
                    remDuration = summary.remDuration.toMinutes().toInt(),
                    awakeDuration = summary.awakeDuration.toMinutes().toInt(),
                    awakeCount = summary.awakeCount,
                    movementCount = summary.movementCount,
                    sleepScore = summary.sleepScore,
                ),
            )
            logger.log(
                "DATA",
                "saved sleep date=${mergedNight.dateEpochSec} total=${summary.totalDuration.toMinutes()}m awake=${summary.awakeDuration.toMinutes()}m validity=${summary.validity} score=${summary.sleepScore} mergedExisting=${existingRows.size}",
            )
        }
    }

    private fun markSynced(detail: String) {
        _syncStatus.value = SyncStatus(
            isSyncing = false,
            lastSyncInstant = clockInstant(),
            message = detail,
        )
    }

    private data class ExtraMetricsBundle(
        val sportRecs: List<DevSportTb>,
        val latestTemp: TemperatureDataTb?,
        val todayTemps: List<TemperatureDataTb>,
        val recentTemps: List<TemperatureDayDataTb>,
        val weightHistory: List<WeightEntry>,
    )

    private data class SamplesBundle(
        val todayHr: List<HeartDataTb>,
        val todayO2: List<BloodOxygenTb>,
        val todaySportRecords: List<DevSportTb>,
        val latestTemp: TemperatureDataTb?,
        val todayTemps: List<TemperatureDataTb>,
        val recentTemps: List<TemperatureDayDataTb>,
        val weightHistory: List<WeightEntry>,
        val sleepSegs: List<SleepDataTb>,
        val hrCount: Int,
        val o2Count: Int,
    )

    private data class PrefsCardioBundle(
        val goals: UserGoalPrefs,
        val profile: UserProfilePrefs,
        val alarms: List<AlarmItem>,
        val alarmStatus: String,
        val cardioLoad: CardioLoadSummary,
        val sync: SyncStatus,
    )

    private data class HrvMetricsBundle(
        val todayHrvs: List<HeartRVDataTb>,
        val recentHrvs: List<HeartRVDayDataTb>,
        val totalCount: Int,
        val homeCardOrder: List<String>,
    )

    private data class BleWearBundle(
        val connected: Boolean,
        val chargingStatus: Int?,
        val tempCelsius: Float?,
        val tempInstant: Instant?,
        val opticalProbe: OpticalProbeState,
    )
}
