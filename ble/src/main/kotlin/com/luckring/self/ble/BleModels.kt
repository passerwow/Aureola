package com.luckring.self.ble

import com.luckring.self.protocol.Frame
import com.luckring.self.protocol.payload.AlarmItem
import com.luckring.self.protocol.payload.AutoMonitorConfig
import com.luckring.self.protocol.payload.BatteryInfo
import com.luckring.self.protocol.payload.DevInfo
import com.luckring.self.protocol.payload.DeviceCapabilities
import com.luckring.self.protocol.payload.DlogWearEvent
import com.luckring.self.protocol.payload.HeartSample
import com.luckring.self.protocol.payload.HrControlStatus
import com.luckring.self.protocol.payload.HrvSample
import com.luckring.self.protocol.payload.SleepSegment
import com.luckring.self.protocol.payload.Spo2Sample
import com.luckring.self.protocol.payload.SportRecord
import com.luckring.self.protocol.payload.TempSample
import com.luckring.self.protocol.payload.UnitSettings

enum class BleConnectionState {
    DISCONNECTED,
    CONNECTING,
    /** Transport link & notifications are ready, waiting for DEVINFO(2) protocol handshake. */
    FAKE_CONNECTING,
    CONNECTED,
}

data class ScannedRing(
    val address: String,
    val name: String,
    val rssi: Int,
    val pid: Int,
    val modelHex: String,
    val firmwareHint: String,
    val batteryHint: Int,
    val batteryStatus: Int,
    val devType: Int,
)

enum class BleOpticalProbeOutcome {
    NONE,
    PULSE_DETECTED,
    OFF_WRIST_STOPPED,
    TIMEOUT_NO_SIGNAL,
}

data class OpticalProbeState(
    val running: Boolean = false,
    val outcome: BleOpticalProbeOutcome = BleOpticalProbeOutcome.NONE,
    val bpm: Int? = null,
    val elapsedMs: Long? = null,
    val completedAtMs: Long? = null,
    val message: String = "未探测",
)

data class HardwareWearEvent(
    val worn: Boolean,
    val timestampMs: Long,
)

data class LiveMotionSample(
    val x: Int,
    val y: Int,
    val z: Int,
    val timestampMs: Long,
)

sealed interface RingEvent {
    data class DevInfoReceived(val info: DevInfo) : RingEvent
    data class BatteryReceived(val battery: BatteryInfo) : RingEvent
    data class RealHeartReceived(val bpm: Int, val samples: List<HeartSample>) : RingEvent
    data class RealSpo2Received(val spo2: Int, val samples: List<Spo2Sample>) : RingEvent
    data class RealTempReceived(val tempCelsius: Float, val samples: List<TempSample>) : RingEvent
    data class HistoryTempReceived(val samples: List<TempSample>) : RingEvent
    data class FunctionControlReceived(val capabilities: DeviceCapabilities) : RingEvent
    data class DlogWearEventsReceived(val events: List<DlogWearEvent>) : RingEvent
    data class SportReceived(val dataType: Int, val records: List<SportRecord>) : RingEvent
    data class HistoryHeartReceived(val samples: List<HeartSample>) : RingEvent
    data class SleepReceived(val events: List<SleepSegment>) : RingEvent
    data class HistorySpo2Received(val samples: List<Spo2Sample>) : RingEvent
    data class HistoryHrvReceived(val samples: List<HrvSample>) : RingEvent
    data class RealHrvReceived(val hrvMs: Int, val samples: List<HrvSample>) : RingEvent
    data class AutoMonitorConfigReceived(val config: AutoMonitorConfig) : RingEvent
    data class AlarmsReceived(val alarms: List<AlarmItem>) : RingEvent
    data class UnitSettingsReceived(val settings: UnitSettings) : RingEvent
    data class HrControlReceived(val status: HrControlStatus) : RingEvent
    data class AckReceived(val dataType: Int, val statusByte: Byte) : RingEvent
    data class ProtocolError(val message: String) : RingEvent
    data class RawFrameReceived(val frame: Frame) : RingEvent
}
