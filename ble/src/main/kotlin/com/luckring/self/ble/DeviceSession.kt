package com.luckring.self.ble

import com.luckring.self.protocol.Cmd
import com.luckring.self.protocol.DataType
import com.luckring.self.protocol.Frame
import com.luckring.self.protocol.FrameDecoder
import com.luckring.self.protocol.ProtocolConfig
import com.luckring.self.protocol.SendPriority
import com.luckring.self.protocol.SportStatus
import com.luckring.self.protocol.encode
import com.luckring.self.protocol.encodeAck
import com.luckring.self.protocol.encodeAlarmListRequest
import com.luckring.self.protocol.encodeDevInfoRequest
import com.luckring.self.protocol.encodeDevSyncRequest
import com.luckring.self.protocol.encodeHeartbeat
import com.luckring.self.protocol.encodeHistoryHeartRequest
import com.luckring.self.protocol.encodeHistoryHrvRequest
import com.luckring.self.protocol.encodeHistorySpo2Request
import com.luckring.self.protocol.encodeHistorySportRequest
import com.luckring.self.protocol.encodeHistoryTempRequest
import com.luckring.self.protocol.encodeSportSyncRequest
import com.luckring.self.protocol.payload.AlarmItem
import com.luckring.self.protocol.payload.AutoMonitorConfig
import com.luckring.self.protocol.payload.BatteryInfo
import com.luckring.self.protocol.payload.DevInfo
import com.luckring.self.protocol.payload.DeviceCapabilities
import com.luckring.self.protocol.payload.MixProperty
import com.luckring.self.protocol.payload.UnitSettings
import com.luckring.self.protocol.payload.encodeAlarmList
import com.luckring.self.protocol.payload.encodeAppOpening
import com.luckring.self.protocol.payload.encodeAppSport
import com.luckring.self.protocol.payload.encodeDataSwitch
import com.luckring.self.protocol.payload.encodeHeartAutoSwitch
import com.luckring.self.protocol.payload.encodeMixInfo
import com.luckring.self.protocol.payload.encodeMotionGameSwitch
import com.luckring.self.protocol.payload.encodeRealHeartSwitch
import com.luckring.self.protocol.payload.encodeRealHrvSwitch
import com.luckring.self.protocol.payload.encodeRealSpo2Switch
import com.luckring.self.protocol.payload.encodeRealTempSwitch
import com.luckring.self.protocol.payload.encodeTimeSync
import com.luckring.self.protocol.payload.encodeUnitSetting
import com.luckring.self.protocol.payload.encodeUserInfo
import com.luckring.self.protocol.payload.parseAlarmList
import com.luckring.self.protocol.payload.parseBattery
import com.luckring.self.protocol.payload.parseDevInfo
import com.luckring.self.protocol.payload.parseDevSyncMixInfo
import com.luckring.self.protocol.payload.parseDlogWearEvents
import com.luckring.self.protocol.payload.parseFunctionControl
import com.luckring.self.protocol.payload.parseHeartAutoSwitch
import com.luckring.self.protocol.payload.parseHistoryHeartPacket
import com.luckring.self.protocol.payload.parseHistoryHrvPacket
import com.luckring.self.protocol.payload.parseHistorySpo2Packet
import com.luckring.self.protocol.payload.parseHrControl
import com.luckring.self.protocol.payload.parseMotionData
import com.luckring.self.protocol.payload.parseRealHeart
import com.luckring.self.protocol.payload.parseRealHeartSamples
import com.luckring.self.protocol.payload.parseRealHrV2
import com.luckring.self.protocol.payload.parseRealHrvValue
import com.luckring.self.protocol.payload.parseRealSpo2
import com.luckring.self.protocol.payload.parseRealSpo2Samples
import com.luckring.self.protocol.payload.parseRealTempEndFlag
import com.luckring.self.protocol.payload.parseSleepPacket
import com.luckring.self.protocol.payload.parseSportPacket
import com.luckring.self.protocol.payload.parseTempPacket
import com.luckring.self.protocol.payload.parseUnitSetting
import com.luckring.self.protocol.toHexString
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private val DEFAULT_RECONNECT_BACKOFF_MS: List<Long> = listOf(
    1_000L,
    2_000L,
    4_000L,
    8_000L,
    15_000L,
    30_000L,
)
private const val DEFAULT_MAX_RECONNECT_ATTEMPTS: Int = 10

/**
 * Coordinates BLE transport ([BleCentral]), framing ([FrameDecoder]), serial priority writes
 * ([PriorityWriteQueue]), and heartbeat liveness ([HeartbeatMonitor]).
 */
class DeviceSession(
    private val central: BleCentral,
    private val scope: CoroutineScope,
    private val protocolConfig: ProtocolConfig = ProtocolConfig(),
    private val logger: BleLogger = BleLogger.NO_OP,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
    private val zoneOffsetProvider: () -> Duration = {
        val now = Instant.now()
        Duration.ofSeconds(ZoneId.systemDefault().rules.getOffset(now).totalSeconds.toLong())
    },
    private val autoReconnectBackoffMs: List<Long> = DEFAULT_RECONNECT_BACKOFF_MS,
    private val maxAutoReconnectAttempts: Int = DEFAULT_MAX_RECONNECT_ATTEMPTS,
) {
    private val _connectionState = MutableStateFlow(BleConnectionState.DISCONNECTED)
    val connectionState: StateFlow<BleConnectionState> = _connectionState.asStateFlow()

    val scannedDevices: StateFlow<List<ScannedRing>> = central.scannedDevices

    private val _boundMac = MutableStateFlow<String?>(null)
    val boundMac: StateFlow<String?> = _boundMac.asStateFlow()

    private val _reconnectStatus = MutableStateFlow("")
    val reconnectStatus: StateFlow<String> = _reconnectStatus.asStateFlow()

    private val _devInfo = MutableStateFlow<DevInfo?>(null)
    val devInfo: StateFlow<DevInfo?> = _devInfo.asStateFlow()

    private val _battery = MutableStateFlow<BatteryInfo?>(null)
    val battery: StateFlow<BatteryInfo?> = _battery.asStateFlow()

    private val _latestHeartBpm = MutableStateFlow<Int?>(null)
    val latestHeartBpm: StateFlow<Int?> = _latestHeartBpm.asStateFlow()

    private val _latestSpo2 = MutableStateFlow<Int?>(null)
    val latestSpo2: StateFlow<Int?> = _latestSpo2.asStateFlow()

    private val _latestHrvMs = MutableStateFlow<Int?>(null)
    val latestHrvMs: StateFlow<Int?> = _latestHrvMs.asStateFlow()

    private val _autoMonitorConfig = MutableStateFlow<AutoMonitorConfig?>(null)
    val autoMonitorConfig: StateFlow<AutoMonitorConfig?> = _autoMonitorConfig.asStateFlow()

    private val _measurementStatus = MutableStateFlow("空闲")
    val measurementStatus: StateFlow<String> = _measurementStatus.asStateFlow()

    private val _latestTempCelsius = MutableStateFlow<Float?>(null)
    val latestTempCelsius: StateFlow<Float?> = _latestTempCelsius.asStateFlow()

    private val _latestTempTimestampMs = MutableStateFlow<Long?>(null)
    val latestTempTimestampMs: StateFlow<Long?> = _latestTempTimestampMs.asStateFlow()

    private val _tempStatus = MutableStateFlow("空闲")
    val tempStatus: StateFlow<String> = _tempStatus.asStateFlow()

    private val _capabilities = MutableStateFlow<DeviceCapabilities?>(null)
    val capabilities: StateFlow<DeviceCapabilities?> = _capabilities.asStateFlow()

    private val _opticalProbe = MutableStateFlow(OpticalProbeState())
    val opticalProbe: StateFlow<OpticalProbeState> = _opticalProbe.asStateFlow()

    private val _latestHardwareWear = MutableStateFlow<HardwareWearEvent?>(null)
    val latestHardwareWear: StateFlow<HardwareWearEvent?> = _latestHardwareWear.asStateFlow()

    private val _wearEventHistory = MutableStateFlow<List<HardwareWearEvent>>(emptyList())
    val wearEventHistory: StateFlow<List<HardwareWearEvent>> = _wearEventHistory.asStateFlow()

    private val _motionStreaming = MutableStateFlow(false)
    val motionStreaming: StateFlow<Boolean> = _motionStreaming.asStateFlow()

    private val _motionPacketCount = MutableStateFlow(0)
    val motionPacketCount: StateFlow<Int> = _motionPacketCount.asStateFlow()

    private val _motionSamples = MutableSharedFlow<LiveMotionSample>(
        extraBufferCapacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val motionSamples: SharedFlow<LiveMotionSample> = _motionSamples.asSharedFlow()

    private val _events = MutableSharedFlow<RingEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<RingEvent> = _events.asSharedFlow()

    private var opticalProbeJob: Job? = null

    @Volatile
    private var opticalProbeStartMs: Long = 0L

    @Volatile
    private var realTempActive: Boolean = false

    @Volatile
    private var tempRemainingAutoSamples: Int = 0

    @Volatile
    private var currentMac: String? = null

    @Volatile
    private var currentDevType: Int = 1

    @Volatile
    private var userInitiatedDisconnect: Boolean = true

    @Volatile
    private var reconnectAttempt: Int = 0

    private var reconnectJob: Job? = null

    private val writeQueue = PriorityWriteQueue(
        scope = scope,
        writer = { packet -> central.writePacket(packet) },
        clockMs = clockMs,
        sleeper = sleeper,
    )

    private val heartbeatMonitor: HeartbeatMonitor = HeartbeatMonitor(
        scope = scope,
        onSendHeartbeat = {
            logger.log("HB", "send heartbeat (cmd=3, type=6)")
            writeQueue.enqueue(encodeHeartbeat(currentDevType), priority = SendPriority.HIGH)
        },
        onReconnectRequired = {
            val mac = currentMac ?: return@HeartbeatMonitor
            logger.log("HB", "3x timeout -> disconnect & auto-reconnect($mac)")
            // Launch on session scope so stopping heartbeatMonitor's job does not cancel disconnect.
            scope.launch {
                heartbeatMonitor.stop()
                central.disconnect()
            }
        },
        clockMs = clockMs,
        sleeper = sleeper,
    )

    private val decoder = FrameDecoder(
        config = protocolConfig,
        onFrame = { frame -> handleDecodedFrame(frame) },
        onError = { msg ->
            logger.log("PROTO", "ERR $msg")
            _events.tryEmit(RingEvent.ProtocolError(msg))
        },
    )

    private val collectorJobs = ArrayList<Job>(2)

    init {
        writeQueue.start()
        collectorJobs += scope.launch {
            central.connectionState.collect { transportState ->
                when (transportState) {
                    BleConnectionState.DISCONNECTED -> {
                        heartbeatMonitor.stop()
                        heartbeatMonitor.setPaused(false)
                        decoder.reset()
                        writeQueue.clear()
                        _measurementStatus.value = "空闲"
                        _connectionState.value = BleConnectionState.DISCONNECTED
                        val mac = currentMac
                        if (!userInitiatedDisconnect && mac != null) {
                            scheduleAutoReconnect(mac)
                        }
                    }
                    BleConnectionState.CONNECTING -> {
                        _connectionState.value = BleConnectionState.CONNECTING
                    }
                    BleConnectionState.FAKE_CONNECTING -> {
                        decoder.reset()
                        writeQueue.clear()
                        _connectionState.value = BleConnectionState.FAKE_CONNECTING
                        logger.log("SESS", "send DEVINFO(2) handshake")
                        writeQueue.enqueue(encodeDevInfoRequest(currentDevType), priority = SendPriority.HIGH)
                    }
                    BleConnectionState.CONNECTED -> {
                        _connectionState.value = BleConnectionState.CONNECTED
                    }
                }
            }
        }
        collectorJobs += scope.launch {
            central.incomingPackets.collect { packet ->
                decoder.feed(packet)
            }
        }
    }

    fun startScan() = central.startScan()

    fun stopScan() = central.stopScan()

    fun connect(mac: String, devType: Int = 1) {
        userInitiatedDisconnect = false
        reconnectAttempt = 0
        reconnectJob?.cancel()
        reconnectJob = null
        _reconnectStatus.value = ""
        currentMac = mac
        _boundMac.value = mac
        currentDevType = devType
        logger.log("SESS", "connect mac=$mac devType=$devType")
        central.stopScan()
        central.connect(mac)
    }

    fun disconnect() {
        logger.log("SESS", "disconnect()")
        userInitiatedDisconnect = true
        reconnectAttempt = 0
        reconnectJob?.cancel()
        reconnectJob = null
        _reconnectStatus.value = ""
        currentMac = null
        _boundMac.value = null
        heartbeatMonitor.stop()
        heartbeatMonitor.setPaused(false)
        cancelOpticalProbe()
        realTempActive = false
        tempRemainingAutoSamples = 0
        _motionStreaming.value = false
        decoder.reset()
        _measurementStatus.value = "空闲"
        _tempStatus.value = "空闲"
        central.disconnect()
    }

    fun setForeground(foreground: Boolean) {
        heartbeatMonitor.setForeground(foreground)
        if (_connectionState.value == BleConnectionState.CONNECTED) {
            logger.log("SESS", "foreground=$foreground -> SET_DATA_SWITCH(109)")
            sendFrame(
                cmd = Cmd.SPECIAL_START,
                dataType = DataType.SET_DATA_SWITCH,
                payload = encodeDataSwitch(enabled = foreground),
                priority = SendPriority.HIGH,
            )
        } else if (foreground && !userInitiatedDisconnect) {
            val mac = currentMac
            if (mac != null && _connectionState.value == BleConnectionState.DISCONNECTED) {
                logger.log("SESS", "foreground resume -> immediate reconnect($mac)")
                reconnectAttempt = 0
                reconnectJob?.cancel()
                reconnectJob = null
                _reconnectStatus.value = "恢复前台，正在重连..."
                central.connect(mac)
            }
        }
    }

    fun requestDevInfo() {
        scope.launch {
            logger.log("SESS", "request DEVINFO(2)")
            writeQueue.enqueue(encodeDevInfoRequest(currentDevType), priority = SendPriority.HIGH)
        }
    }

    fun requestDevSync() {
        scope.launch {
            logger.log("SESS", "request DEV_SYNC(9)")
            writeQueue.enqueue(encodeDevSyncRequest(currentDevType), priority = SendPriority.HIGH)
        }
    }

    /**
     * Triggers full ring data synchronization (K6SendDataManager: DEV_SYNC(9), SPORT_SYNC(4),
     * SLEEP_SYNC(6), plus explicit history requests for sport(5), heart(8), SpO2(40)).
     */
    fun requestHistorySync() {
        if (_connectionState.value != BleConnectionState.CONNECTED) {
            logger.log("SYNC", "skip history sync: not connected")
            return
        }
        scope.launch {
            logger.log("SYNC", "requestHistorySync: DEV_SYNC(9)+SPORT(4/5)+SLEEP(6)+HR(8)+O2(40)+HRV(42)")
            writeQueue.enqueue(encodeDevSyncRequest(currentDevType), priority = SendPriority.NORMAL)
            writeQueue.enqueue(encodeSportSyncRequest(currentDevType), priority = SendPriority.NORMAL)
            writeQueue.enqueue(encodeHistorySportRequest(currentDevType), priority = SendPriority.NORMAL)
            writeQueue.enqueue(encodeHeartbeat(currentDevType), priority = SendPriority.NORMAL)
            writeQueue.enqueue(encodeHistoryHeartRequest(currentDevType), priority = SendPriority.NORMAL)
            writeQueue.enqueue(encodeHistorySpo2Request(currentDevType), priority = SendPriority.NORMAL)
            writeQueue.enqueue(encodeHistoryHrvRequest(currentDevType), priority = SendPriority.NORMAL)
        }
    }

    private fun scheduleAutoReconnect(mac: String) {
        if (reconnectJob?.isActive == true) return
        if (reconnectAttempt >= maxAutoReconnectAttempts) {
            _reconnectStatus.value = "自动重连已达上限，请手动连接"
            logger.log("CONN", "auto-reconnect exhausted ($maxAutoReconnectAttempts attempts) for $mac")
            return
        }
        val delayMs = autoReconnectBackoffMs[minOf(reconnectAttempt, autoReconnectBackoffMs.lastIndex)]
        reconnectAttempt++
        val attemptNum = reconnectAttempt
        _reconnectStatus.value = "自动重连中（第 $attemptNum 次，${delayMs / 1000}秒后）"
        logger.log("CONN", "schedule auto-reconnect #$attemptNum for $mac in ${delayMs}ms")
        reconnectJob = scope.launch {
            sleeper(delayMs)
            if (!userInitiatedDisconnect && currentMac == mac && _connectionState.value == BleConnectionState.DISCONNECTED) {
                logger.log("CONN", "executing auto-reconnect #$attemptNum for $mac")
                central.connect(mac)
            }
        }
    }

    fun startRealHeart() {
        logger.log("SESS", "startRealHeart: pause HB + stopSport(130) + dataSwitch(109=1) + realHr(24=1)")
        heartbeatMonitor.setPaused(true)
        _measurementStatus.value = "心率测量中（请贴紧佩戴，等待 15~30 秒）"
        scope.launch {
            enqueueFrame(Cmd.SPECIAL_START, DataType.APP_SPORT, encodeAppSport(0, SportStatus.STOP, Duration.ZERO, 0), SendPriority.HIGH)
            enqueueFrame(Cmd.SPECIAL_START, DataType.SET_DATA_SWITCH, encodeDataSwitch(true), SendPriority.HIGH)
            enqueueFrame(Cmd.SPECIAL_START, DataType.REAL_HR, encodeRealHeartSwitch(true), SendPriority.MIDDLE)
        }
    }

    fun stopRealHeart() {
        logger.log("SESS", "stopRealHeart (type=24 open=0) + resume HB")
        heartbeatMonitor.setPaused(false)
        _measurementStatus.value = "空闲"
        sendFrame(
            cmd = Cmd.SPECIAL_START,
            dataType = DataType.REAL_HR,
            payload = encodeRealHeartSwitch(open = false),
            priority = SendPriority.MIDDLE,
        )
    }

    fun startRealSpo2() {
        logger.log("SESS", "startRealSpo2: pause HB + stopSport(130) + dataSwitch(109=1) + realO2(20=1)")
        heartbeatMonitor.setPaused(true)
        _measurementStatus.value = "血氧测量中（请保持静止，等待 20~30 秒）"
        scope.launch {
            enqueueFrame(Cmd.SPECIAL_START, DataType.APP_SPORT, encodeAppSport(0, SportStatus.STOP, Duration.ZERO, 0), SendPriority.HIGH)
            enqueueFrame(Cmd.SPECIAL_START, DataType.SET_DATA_SWITCH, encodeDataSwitch(true), SendPriority.HIGH)
            enqueueFrame(Cmd.SPECIAL_START, DataType.REAL_O2, encodeRealSpo2Switch(true), SendPriority.MIDDLE)
        }
    }

    fun stopRealSpo2() {
        logger.log("SESS", "stopRealSpo2 (type=20 open=0) + resume HB")
        heartbeatMonitor.setPaused(false)
        _measurementStatus.value = "空闲"
        sendFrame(
            cmd = Cmd.SPECIAL_START,
            dataType = DataType.REAL_O2,
            payload = encodeRealSpo2Switch(open = false),
            priority = SendPriority.MIDDLE,
        )
    }

    fun startRealHrv() {
        logger.log("SESS", "startRealHrv: pause HB + stopSport(130) + dataSwitch(109=1) + realHrv(45=1)")
        heartbeatMonitor.setPaused(true)
        _measurementStatus.value = "HRV 测量中（请保持静止，等待 30~45 秒）"
        scope.launch {
            enqueueFrame(Cmd.SPECIAL_START, DataType.APP_SPORT, encodeAppSport(0, SportStatus.STOP, Duration.ZERO, 0), SendPriority.HIGH)
            enqueueFrame(Cmd.SPECIAL_START, DataType.SET_DATA_SWITCH, encodeDataSwitch(true), SendPriority.HIGH)
            enqueueFrame(Cmd.SPECIAL_START, DataType.REAL_HRV, encodeRealHrvSwitch(true), SendPriority.MIDDLE)
        }
    }

    fun stopRealHrv() {
        logger.log("SESS", "stopRealHrv (type=45 open=0) + resume HB")
        heartbeatMonitor.setPaused(false)
        _measurementStatus.value = "空闲"
        sendFrame(
            cmd = Cmd.SPECIAL_START,
            dataType = DataType.REAL_HRV,
            payload = encodeRealHrvSwitch(open = false),
            priority = SendPriority.MIDDLE,
        )
    }

    /**
     * Writes automatic HR/SpO2 monitoring config (`HEART_AUTO_SWITCH = 128`) and triggers
     * a `DEV_SYNC(9)` read-back after 400ms so the UI reflects the actual interval firmware accepts.
     */
    fun setAutoMonitorConfig(config: AutoMonitorConfig) {
        if (_connectionState.value != BleConnectionState.CONNECTED) {
            logger.log("SESS", "skip setAutoMonitorConfig: not connected")
            return
        }
        logger.log("SESS", "setAutoMonitorConfig hr=${config.hrEnabled} interval=${config.intervalMinutes}m o2=${config.spo2Enabled}")
        scope.launch {
            enqueueFrame(
                cmd = Cmd.SPECIAL_START,
                dataType = DataType.HEART_AUTO_SWITCH,
                payload = encodeHeartAutoSwitch(config),
                priority = SendPriority.HIGH,
            )
            sleeper(400L)
            writeQueue.enqueue(encodeDevSyncRequest(currentDevType), priority = SendPriority.HIGH)
        }
    }

    fun startRealTemp(autoStopAfterSamples: Int = 3) {
        logger.log("SESS", "startRealTemp(autoStop=$autoStopAfterSamples): pause HB + stopSport(130) + dataSwitch(109=1) + realTemp(46=1)")
        realTempActive = true
        tempRemainingAutoSamples = autoStopAfterSamples.coerceAtLeast(0)
        heartbeatMonitor.setPaused(true)
        _tempStatus.value = "皮肤温度测量中（约 3 秒自动停测）"
        scope.launch {
            enqueueFrame(Cmd.SPECIAL_START, DataType.APP_SPORT, encodeAppSport(0, SportStatus.STOP, Duration.ZERO, 0), SendPriority.HIGH)
            enqueueFrame(Cmd.SPECIAL_START, DataType.SET_DATA_SWITCH, encodeDataSwitch(true), SendPriority.HIGH)
            enqueueFrame(Cmd.SPECIAL_START, DataType.REAL_TEMP, encodeRealTempSwitch(true), SendPriority.MIDDLE)
        }
    }

    fun stopRealTemp() {
        logger.log("SESS", "stopRealTemp (type=46 open=0)")
        realTempActive = false
        tempRemainingAutoSamples = 0
        if (!_opticalProbe.value.running && !_motionStreaming.value) {
            heartbeatMonitor.setPaused(false)
        }
        if (!_tempStatus.value.contains("已自动停测")) {
            _tempStatus.value = "空闲"
        }
        sendFrame(
            cmd = Cmd.SPECIAL_START,
            dataType = DataType.REAL_TEMP,
            payload = encodeRealTempSwitch(open = false),
            priority = SendPriority.MIDDLE,
        )
    }

    fun requestHistoryTemp() {
        if (_connectionState.value != BleConnectionState.CONNECTED) {
            logger.log("WEAR", "skip requestHistoryTemp: not connected")
            return
        }
        logger.log("WEAR", "requestHistoryTemp (cmd=3, type=47)")
        scope.launch {
            writeQueue.enqueue(encodeHistoryTempRequest(currentDevType), priority = SendPriority.NORMAL)
        }
    }

    /** Opens real-time 3-axis G-sensor stream (`MOTION_GAME=143 open=1 -> MOTION_DATA=144`). */
    fun startMotionStream() {
        if (_connectionState.value != BleConnectionState.CONNECTED) {
            logger.log("MOTION", "skip startMotionStream: not connected")
            return
        }
        logger.log("MOTION", "startMotionStream (type=143 open=1)")
        heartbeatMonitor.setPaused(true)
        _motionStreaming.value = true
        _motionPacketCount.value = 0
        scope.launch {
            if (realTempActive) {
                realTempActive = false
                tempRemainingAutoSamples = 0
                enqueueFrame(Cmd.SPECIAL_START, DataType.REAL_TEMP, encodeRealTempSwitch(false), SendPriority.HIGH)
            }
            enqueueFrame(Cmd.SPECIAL_START, DataType.SET_DATA_SWITCH, encodeDataSwitch(true), SendPriority.HIGH)
            enqueueFrame(Cmd.SPECIAL_START, DataType.MOTION_GAME, encodeMotionGameSwitch(true), SendPriority.HIGH)
        }
    }

    /** Closes real-time 3-axis G-sensor stream (`MOTION_GAME=143 open=0`) to save ring battery. */
    fun stopMotionStream() {
        val wasStreaming = _motionStreaming.value
        _motionStreaming.value = false
        if (!_opticalProbe.value.running && !realTempActive) {
            heartbeatMonitor.setPaused(false)
        }
        if (!wasStreaming && _connectionState.value != BleConnectionState.CONNECTED) return
        logger.log("MOTION", "stopMotionStream (type=143 open=0) totalPackets=${_motionPacketCount.value}")
        if (_connectionState.value == BleConnectionState.CONNECTED) {
            sendFrame(
                cmd = Cmd.SPECIAL_START,
                dataType = DataType.MOTION_GAME,
                payload = encodeMotionGameSwitch(false),
                priority = SendPriority.HIGH,
            )
        }
    }

    /**
     * Low-power active wear probe: stops any active temperature stream first so sensors never collide,
     * then starts optical HR sensor (off-wrist triggers HR_CONTROL=0 in ~1s; worn PPG takes ~21-22s).
     */
    fun runShortOpticalWearProbe(timeoutMs: Long = 28_000L) {
        if (_connectionState.value != BleConnectionState.CONNECTED) {
            logger.log("WEAR", "skip optical probe: not connected")
            return
        }
        opticalProbeJob?.cancel()
        opticalProbeStartMs = clockMs()
        _opticalProbe.value = OpticalProbeState(
            running = true,
            outcome = BleOpticalProbeOutcome.NONE,
            message = "短时光学探测中（脱手约 1 秒停，佩戴约 22 秒出脉搏，最长 ${timeoutMs / 1000} 秒）",
        )
        logger.log("WEAR", "start short optical wear probe timeout=${timeoutMs}ms tempActive=$realTempActive")
        if (realTempActive) {
            realTempActive = false
            tempRemainingAutoSamples = 0
            sendFrame(
                cmd = Cmd.SPECIAL_START,
                dataType = DataType.REAL_TEMP,
                payload = encodeRealTempSwitch(open = false),
                priority = SendPriority.HIGH,
            )
        }
        startRealHeart()
        opticalProbeJob = scope.launch {
            sleeper(timeoutMs)
            if (_opticalProbe.value.running) {
                val nowMs = clockMs()
                val elapsed = (nowMs - opticalProbeStartMs).coerceAtLeast(0L)
                logger.log("WEAR", "optical probe TIMEOUT_NO_SIGNAL elapsed=${elapsed}ms -> auto-stop")
                _opticalProbe.value = OpticalProbeState(
                    running = false,
                    outcome = BleOpticalProbeOutcome.TIMEOUT_NO_SIGNAL,
                    elapsedMs = elapsed,
                    completedAtMs = nowMs,
                    message = "${timeoutMs / 1000}秒内未出有效脉搏（耗时 ${elapsed}ms，已自动关灯，结论未定）",
                )
                stopRealHeart()
            }
        }
    }

    private fun cancelOpticalProbe() {
        opticalProbeJob?.cancel()
        opticalProbeJob = null
        if (_opticalProbe.value.running) {
            _opticalProbe.value = _opticalProbe.value.copy(running = false, message = "探测已中断")
        }
    }

    private fun completeOpticalProbeOnPulse(bpm: Int) {
        if (!_opticalProbe.value.running || bpm !in 30..240) return
        opticalProbeJob?.cancel()
        opticalProbeJob = null
        val nowMs = clockMs()
        val elapsed = (nowMs - opticalProbeStartMs).coerceAtLeast(0L)
        logger.log("WEAR", "optical probe PULSE_DETECTED bpm=$bpm elapsed=${elapsed}ms -> auto-stop")
        _opticalProbe.value = OpticalProbeState(
            running = false,
            outcome = BleOpticalProbeOutcome.PULSE_DETECTED,
            bpm = bpm,
            elapsedMs = elapsed,
            completedAtMs = nowMs,
            message = "检测到脉搏 $bpm bpm（耗时 ${elapsed}ms，已自动关灯）",
        )
        stopRealHeart()
    }

    private fun completeOpticalProbeOnOffWrist(ctrlType: Int) {
        if (!_opticalProbe.value.running) return
        opticalProbeJob?.cancel()
        opticalProbeJob = null
        val nowMs = clockMs()
        val elapsed = (nowMs - opticalProbeStartMs).coerceAtLeast(0L)
        logger.log("WEAR", "optical probe OFF_WRIST_STOPPED ctrlType=$ctrlType elapsed=${elapsed}ms")
        _opticalProbe.value = OpticalProbeState(
            running = false,
            outcome = BleOpticalProbeOutcome.OFF_WRIST_STOPPED,
            elapsedMs = elapsed,
            completedAtMs = nowMs,
            message = "戒指回报脱手自动停止（耗时 ${elapsed}ms）",
        )
        stopRealHeart()
    }

    /** Writes full alarm list to ring (DATA_TYPE_ALARM=106) and requests read-back verification. */
    fun sendAlarms(alarms: List<AlarmItem>) {
        logger.log("SESS", "sendAlarms count=${alarms.size} + read-back")
        scope.launch {
            enqueueFrame(Cmd.SPECIAL_START, DataType.ALARM, encodeAlarmList(alarms), SendPriority.NORMAL)
            sleeper(300L)
            writeQueue.enqueue(encodeAlarmListRequest(currentDevType), priority = SendPriority.NORMAL)
        }
    }

    fun requestAlarms() {
        logger.log("SESS", "requestAlarms (cmd=3, type=106)")
        scope.launch {
            writeQueue.enqueue(encodeAlarmListRequest(currentDevType), priority = SendPriority.NORMAL)
        }
    }

    fun sendUserInfo(userId: Int, sex: Int, age: Int, heightCm: Int, weightKg: Int) {
        logger.log("SESS", "sendUserInfo sex=$sex age=$age h=$heightCm w=$weightKg")
        sendFrame(
            cmd = Cmd.SPECIAL_START,
            dataType = DataType.USERINFO,
            payload = encodeUserInfo(userId, sex, age, heightCm, weightKg),
            priority = SendPriority.NORMAL,
        )
    }

    fun sendUnitSettings(settings: UnitSettings) {
        logger.log("SESS", "sendUnitSettings dist=${settings.distanceUnit} weight=${settings.weightUnit} temp=${settings.tempUnit}")
        sendFrame(
            cmd = Cmd.SPECIAL_START,
            dataType = DataType.UNIT_SETTING,
            payload = encodeUnitSetting(settings),
            priority = SendPriority.NORMAL,
        )
    }

    fun sendFrame(
        cmd: Int,
        dataType: Int,
        payload: ByteArray = ByteArray(0),
        priority: Int = SendPriority.NORMAL,
    ) {
        scope.launch {
            enqueueFrame(cmd, dataType, payload, priority)
        }
    }

    fun close() {
        userInitiatedDisconnect = true
        reconnectJob?.cancel()
        reconnectJob = null
        cancelOpticalProbe()
        realTempActive = false
        tempRemainingAutoSamples = 0
        _motionStreaming.value = false
        heartbeatMonitor.stop()
        writeQueue.stop()
        collectorJobs.forEach { it.cancel() }
        collectorJobs.clear()
        central.disconnect()
    }

    private suspend fun enqueueFrame(
        cmd: Int,
        dataType: Int,
        payload: ByteArray,
        priority: Int,
    ) {
        val packets = encode(
            devType = currentDevType,
            cmd = cmd,
            dataType = dataType,
            payload = payload,
            config = protocolConfig,
        )
        writeQueue.enqueue(packets, priority = priority)
    }

    private fun handleDecodedFrame(frame: Frame) {
        // CEProtocolB.java:63 adopts the ring's b[1] (e.g., 0xE3) for all subsequent outgoing frames.
        if (frame.devType != 0) {
            currentDevType = frame.devType
        }
        logger.log(
            "DEC",
            "cmd=${frame.cmd} type=${frame.dataType} devType=0x${frame.devType.toString(16)} len=${frame.dataLen} data=${frame.data.toHexString()}",
        )
        if (frame.isIncomingAck) {
            if (frame.dataType == DataType.SLEEP) {
                heartbeatMonitor.onHeartbeatAck()
            } else {
                if (frame.dataType == DataType.SLEEP) {
            // Ring replied to our SLEEP_SYNC (type=6) heartbeat with a sleep frame -> link is alive.
            heartbeatMonitor.onHeartbeatAck()
        } else {
            heartbeatMonitor.onDataReceived(frame.dataType)
        }
            }
            val status = frame.data.firstOrNull() ?: 0
            _events.tryEmit(RingEvent.AckReceived(frame.dataType, status))
            return
        }

        if (frame.dataType == DataType.SLEEP) {
            // Ring replied to our SLEEP_SYNC (type=6) heartbeat with a sleep frame -> link is alive.
            heartbeatMonitor.onHeartbeatAck()
        } else {
            heartbeatMonitor.onDataReceived(frame.dataType)
        }

        // Auto-reply ACK for frames requiring acknowledgement (E4; MOTION_DATA 144 has APP_NO_ACK)
        if (frame.requiresAckReply) {
            val ackPacket = encodeAck(
                devType = frame.devType,
                dataType = frame.dataType,
                n = frame.n,
                crcOk = true,
            )
            scope.launch {
                writeQueue.enqueueOne(ackPacket, priority = SendPriority.HIGH)
            }
        }

        dispatchPayload(frame.dataType, frame.data, rawFrame = frame)
    }

    private fun dispatchPayload(dataType: Int, payload: ByteArray, rawFrame: Frame?) {
        when (dataType) {
            DataType.DEVINFO -> {
                val info = parseDevInfo(payload)
                if (info != null) {
                    _devInfo.value = info
                    logger.log("PARSED", "DEVINFO ver=${info.softwareVersion} cid=${info.customerId}")
                    if (_connectionState.value == BleConnectionState.FAKE_CONNECTING) {
                        reconnectAttempt = 0
                        reconnectJob?.cancel()
                        reconnectJob = null
                        _reconnectStatus.value = ""
                        _connectionState.value = BleConnectionState.CONNECTED
                        heartbeatMonitor.start()
                        // Post-connect init matching K6SendDataManager: DEV_SYNC(9) + APP_SYNC(110) + SET_DATA_SWITCH(109=1) + APP_OPENING(165=1)
                        scope.launch {
                            logger.log("SESS", "post-connect: DEV_SYNC(9) + APP_SYNC(110) + DATA_SWITCH(109=1) + APP_OPENING(165=1)")
                            writeQueue.enqueue(encodeDevSyncRequest(currentDevType), priority = SendPriority.HIGH)
                            val timePayload = encodeTimeSync(
                                now = Instant.ofEpochMilli(clockMs()),
                                tzOffset = zoneOffsetProvider(),
                            )
                            val appSyncPayload = encodeMixInfo(
                                listOf(
                                    MixProperty(DataType.TIME, timePayload),
                                    MixProperty(DataType.SET_DATA_SWITCH, encodeDataSwitch(true)),
                                    MixProperty(DataType.PAIR_FINISH, byteArrayOf(1, 0)),
                                ),
                            )
                            enqueueFrame(Cmd.SPECIAL_START, DataType.APP_SYNC, appSyncPayload, SendPriority.HIGH)
                            enqueueFrame(Cmd.SPECIAL_START, DataType.SET_DATA_SWITCH, encodeDataSwitch(true), SendPriority.HIGH)
                            enqueueFrame(Cmd.SPECIAL_START, DataType.APP_OPENING, encodeAppOpening(), SendPriority.HIGH)
                        }
                    }
                    _events.tryEmit(RingEvent.DevInfoReceived(info))
                }
            }
            DataType.DEV_SYNC -> {
                val items = parseDevSyncMixInfo(payload)
                logger.log("PARSED", "DEV_SYNC items=${items.size}")
                for (item in items) {
                    logger.log("PARSED", "  subType=${item.dataType} data=${item.data.toHexString()}")
                    if (item.dataType != DataType.DEV_SYNC) {
                        dispatchPayload(item.dataType, item.data, rawFrame = null)
                    }
                }
            }
            DataType.BATTERY_INFO -> {
                val info = parseBattery(payload)
                if (info != null) {
                    _battery.value = info
                    logger.log("PARSED", "BATTERY level=${info.level}% charging=${info.chargerStatus}")
                    _events.tryEmit(RingEvent.BatteryReceived(info))
                }
            }
            DataType.REAL_HEART -> {
                val bpm = parseRealHeart(payload)
                if (bpm != null) {
                    _latestHeartBpm.value = bpm
                    _measurementStatus.value = "心率读数：$bpm bpm"
                    logger.log("PARSED", "REAL_HEART(7) bpm=$bpm")
                    _events.tryEmit(RingEvent.RealHeartReceived(bpm, parseRealHeartSamples(payload)))
                    completeOpticalProbeOnPulse(bpm)
                }
            }
            DataType.REAL_HR -> {
                val bpm = parseRealHrV2(payload) ?: parseRealHeart(payload)
                if (bpm != null) {
                    _latestHeartBpm.value = bpm
                    _measurementStatus.value = "心率读数：$bpm bpm"
                    logger.log("PARSED", "REAL_HR(24) bpm=$bpm")
                    _events.tryEmit(RingEvent.RealHeartReceived(bpm, emptyList()))
                    completeOpticalProbeOnPulse(bpm)
                }
            }
            DataType.REAL_O2 -> {
                val spo2 = parseRealSpo2(payload)
                if (spo2 != null) {
                    _latestSpo2.value = spo2
                    _measurementStatus.value = "血氧读数：$spo2%"
                    logger.log("PARSED", "REAL_O2(20) spo2=$spo2%")
                    _events.tryEmit(RingEvent.RealSpo2Received(spo2, parseRealSpo2Samples(payload)))
                }
            }
            DataType.HR_CONTROL -> {
                val ctrl = parseHrControl(payload)
                if (ctrl != null) {
                    heartbeatMonitor.setPaused(false)
                    _measurementStatus.value = if (ctrl.controlState == 0) {
                        "测量停止/请确认佩戴贴紧"
                    } else {
                        "测量完成"
                    }
                    logger.log("PARSED", "HR_CONTROL(21) type=${ctrl.controlType} state=${ctrl.controlState}")
                    _events.tryEmit(RingEvent.HrControlReceived(ctrl))
                    if (ctrl.controlState == 0) {
                        completeOpticalProbeOnOffWrist(ctrl.controlType)
                    }
                }
            }
            DataType.REAL_TEMP -> {
                logger.log("PARSED", "REAL_TEMP(46) raw=${payload.toHexString()}")
                val samples = parseTempPacket(payload)
                val latest = samples.lastOrNull()
                if (latest != null) {
                    _latestTempCelsius.value = latest.tempCelsius
                    _latestTempTimestampMs.value = clockMs()
                    logger.log("PARSED", "REAL_TEMP(46) parsed=${latest.tempCelsius}C count=${samples.size}")
                    _events.tryEmit(RingEvent.RealTempReceived(latest.tempCelsius, samples))
                    if (realTempActive && tempRemainingAutoSamples > 0) {
                        tempRemainingAutoSamples -= 1
                        if (tempRemainingAutoSamples == 0) {
                            _tempStatus.value = String.format("皮肤温度：%.1f℃（已自动停测）", latest.tempCelsius)
                            stopRealTemp()
                        } else {
                            _tempStatus.value = String.format("皮肤温度：%.1f℃（采样中...）", latest.tempCelsius)
                        }
                    } else {
                        _tempStatus.value = String.format("皮肤温度：%.1f℃", latest.tempCelsius)
                    }
                } else if (parseRealTempEndFlag(payload)) {
                    realTempActive = false
                    tempRemainingAutoSamples = 0
                    if (!_opticalProbe.value.running) {
                        heartbeatMonitor.setPaused(false)
                    }
                    _tempStatus.value = "温度测量已结束"
                    logger.log("PARSED", "REAL_TEMP(46) end flag received")
                }
            }
            DataType.DLOG -> {
                val wearEvents = parseDlogWearEvents(payload)
                if (wearEvents.isNotEmpty()) {
                    val mapped = wearEvents
                        .map { HardwareWearEvent(worn = it.worn, timestampMs = it.timestamp.toEpochMilli()) }
                        .sortedBy { it.timestampMs }
                    val latest = mapped.last()
                    val current = _latestHardwareWear.value
                    if (current == null || latest.timestampMs >= current.timestampMs) {
                        _latestHardwareWear.value = latest
                    }
                    val merged = (_wearEventHistory.value + mapped)
                        .distinctBy { it.timestampMs to it.worn }
                        .sortedBy { it.timestampMs }
                        .takeLast(10)
                    _wearEventHistory.value = merged
                    logger.log(
                        "WEAR",
                        "DLOG(250) hardware wear=${if (latest.worn) "WORN" else "OFF_WRIST"} count=${wearEvents.size} ts=${latest.timestampMs}",
                    )
                    _events.tryEmit(RingEvent.DlogWearEventsReceived(wearEvents))
                }
            }
            DataType.MOTION_GAME -> {
                logger.log("MOTION", "MOTION_GAME(143) status raw=${payload.toHexString()}")
            }
            DataType.MOTION_DATA -> {
                val sample = parseMotionData(payload)
                if (sample != null) {
                    val count = _motionPacketCount.value + 1
                    _motionPacketCount.value = count
                    if (count <= 5 || count % 50 == 0) {
                        logger.log("MOTION", "MOTION_DATA(144) #$count raw=${payload.toHexString()} x=${sample.x} y=${sample.y} z=${sample.z}")
                    }
                    _motionSamples.tryEmit(LiveMotionSample(sample.x, sample.y, sample.z, clockMs()))
                } else {
                    logger.log("MOTION", "MOTION_DATA(144) short raw=${payload.toHexString()}")
                }
            }
            DataType.HISTORY_TEMP -> {
                logger.log("PARSED", "HISTORY_TEMP(47) raw=${payload.toHexString()}")
                val samples = parseTempPacket(payload)
                val latest = samples.lastOrNull()
                if (latest != null) {
                    _latestTempCelsius.value = latest.tempCelsius
                    _latestTempTimestampMs.value = latest.timestamp.toEpochMilli()
                    logger.log("PARSED", "HISTORY_TEMP(47) count=${samples.size} latest=${latest.tempCelsius}C")
                    _events.tryEmit(RingEvent.HistoryTempReceived(samples))
                } else {
                    logger.log("PARSED", "HISTORY_TEMP(47) count=0")
                }
            }
            DataType.FUNCTION_CONTROL -> {
                val caps = parseFunctionControl(payload)
                if (caps != null) {
                    _capabilities.value = caps
                    logger.log(
                        "PARSED",
                        "FUNCTION_CONTROL(22) temp=${caps.hasTemperature} hrv=${caps.hasHrv} o2=${caps.hasO2} notify=${caps.hasNotify} call=${caps.hasIncomingCall}",
                    )
                    _events.tryEmit(RingEvent.FunctionControlReceived(caps))
                }
            }
            DataType.REAL_SPORT, DataType.HISTORY_SPORT -> {
                val records = parseSportPacket(payload)
                val latest = records.lastOrNull()
                if (latest != null) {
                    logger.log(
                        "PARSED",
                        "SPORT(type=$dataType) count=${records.size} steps=${latest.steps} dist=${latest.distanceMeters}m cal=${latest.caloriesCal}cal dur=${latest.duration.seconds}s",
                    )
                    _events.tryEmit(RingEvent.SportReceived(dataType, records))
                } else {
                    logger.log("PARSED", "SPORT(type=$dataType) count=0")
                }
            }
            DataType.HISTORY_HEART -> {
                val samples = parseHistoryHeartPacket(payload)
                logger.log("PARSED", "HISTORY_HEART(8) count=${samples.size}")
                if (samples.isNotEmpty()) {
                    _events.tryEmit(RingEvent.HistoryHeartReceived(samples))
                }
            }
            DataType.SLEEP -> {
                val events = parseSleepPacket(payload)
                logger.log("PARSED", "SLEEP(6) events=${events.size}")
                if (events.isNotEmpty()) {
                    _events.tryEmit(RingEvent.SleepReceived(events))
                }
            }
            DataType.HISTORY_O2 -> {
                val samples = parseHistorySpo2Packet(payload)
                logger.log("PARSED", "HISTORY_O2(40) count=${samples.size}")
                if (samples.isNotEmpty()) {
                    _events.tryEmit(RingEvent.HistorySpo2Received(samples))
                }
            }
            DataType.HISTORY_HRV -> {
                val samples = parseHistoryHrvPacket(payload)
                logger.log("PARSED", "HISTORY_HRV(42) count=${samples.size}")
                if (samples.isNotEmpty()) {
                    _events.tryEmit(RingEvent.HistoryHrvReceived(samples))
                }
            }
            DataType.REAL_HRV -> {
                val samples = parseHistoryHrvPacket(payload)
                val hrv = parseRealHrvValue(payload)
                if (hrv != null) {
                    _latestHrvMs.value = hrv
                    _measurementStatus.value = "HRV 读数：$hrv ms"
                    logger.log("PARSED", "REAL_HRV(45) hrv=${hrv}ms samples=${samples.size}")
                    _events.tryEmit(RingEvent.RealHrvReceived(hrv, samples))
                }
            }
            DataType.HEART_AUTO_SWITCH -> {
                val cfg = parseHeartAutoSwitch(payload)
                if (cfg != null) {
                    _autoMonitorConfig.value = cfg
                    logger.log("PARSED", "AUTO_MONITOR(128) hr=${cfg.hrEnabled} interval=${cfg.intervalMinutes}m o2=${cfg.spo2Enabled}")
                    _events.tryEmit(RingEvent.AutoMonitorConfigReceived(cfg))
                }
            }
            DataType.ALARM -> {
                val alarms = parseAlarmList(payload)
                logger.log("PARSED", "ALARM(106) count=${alarms.size}")
                _events.tryEmit(RingEvent.AlarmsReceived(alarms))
            }
            DataType.UNIT_SETTING -> {
                val units = parseUnitSetting(payload)
                if (units != null) {
                    logger.log("PARSED", "UNIT_SETTING(121) dist=${units.distanceUnit} weight=${units.weightUnit} temp=${units.tempUnit}")
                    _events.tryEmit(RingEvent.UnitSettingsReceived(units))
                }
            }
            else -> {
                if (rawFrame != null) {
                    _events.tryEmit(RingEvent.RawFrameReceived(rawFrame))
                }
            }
        }
    }
}
