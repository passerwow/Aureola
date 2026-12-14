package com.luckring.self.protocol.payload

import com.luckring.self.protocol.AlarmRepeat
import com.luckring.self.protocol.ProtocolConstants
import com.luckring.self.protocol.putU16le
import com.luckring.self.protocol.putU32le
import com.luckring.self.protocol.s16le
import com.luckring.self.protocol.u16le
import com.luckring.self.protocol.u24le
import com.luckring.self.protocol.u32le
import com.luckring.self.protocol.u8
import java.time.Duration
import java.time.Instant

/**
 * Parsed `DEVINFO (dataType = 2)` response (verified against `K6_DevInfoStruct.java:26-139`).
 * All fields are raw unsigned bytes; softwareVersion is synthesized as `customerId.hardwareId.codeId.pictureId.fontId`.
 */
data class DevInfo(
    val items: Int,
    val customerId: Int,
    val hardwareId: Int,
    val codeId: Int,
    val pictureId: Int,
    val fontId: Int,
) {
    val hardwareVersion: String get() = hardwareId.toString()
    val softwareVersion: String get() = "$customerId.$hardwareId.$codeId.$pictureId.$fontId"
}

fun parseDevInfo(data: ByteArray): DevInfo? {
    if (data.size < ProtocolConstants.DEVINFO_MIN_LEN) return null
    val items = data.u8(0)
    val customerLow = data.u8(1)
    val hardwareId = data.u8(2)
    val codeId = data.u8(3)
    val pictureId = data.u8(4)
    val fontId = data.u8(5)
    val customerHigh = if (items == ProtocolConstants.DEVINFO_EXTENDED_ITEMS) {
        if (data.size < ProtocolConstants.DEVINFO_EXTENDED_LEN) return null
        data.u8(6) shl 8
    } else {
        0
    }
    return DevInfo(
        items = items,
        customerId = customerHigh + customerLow,
        hardwareId = hardwareId,
        codeId = codeId,
        pictureId = pictureId,
        fontId = fontId,
    )
}

/** Parsed `BATTERY_INFO (dataType = 3)` response: [0]=level (0..100), optional [1]=chargerStatus, optional [2..7]=MAC. */
data class BatteryInfo(
    val level: Int,
    val chargerStatus: Int,
    val mac: String?,
)

fun parseBattery(data: ByteArray): BatteryInfo? {
    if (data.isEmpty()) return null
    val chargerStatus = if (data.size >= ProtocolConstants.BATTERY_MIN_LEN) data.u8(1) else 0
    val mac = if (data.size >= ProtocolConstants.BATTERY_WITH_MAC_LEN) {
        data.copyOfRange(2, ProtocolConstants.BATTERY_WITH_MAC_LEN)
            .joinToString(":") { "%02X".format(it.toInt() and ProtocolConstants.BYTE_MASK) }
    } else {
        null
    }
    return BatteryInfo(level = data.u8(0), chargerStatus = chargerStatus, mac = mac)
}

/** Single SpO2 reading from `REAL_O2 (dataType = 20)`: [0..3]=epochSec LE, [4]=spo2%. */
data class Spo2Sample(
    val timestamp: Instant,
    val spo2: Int,
)

/**
 * Parses `REAL_HEART (dataType = 7)` samples (`ProcessDATA_TYPE_HEART_REAL.java:11-21`).
 * Standard format has a 3-byte header (`[0..1]=allItem LE, [2]=itemCount`) followed by 5-byte `HeartSample`s.
 */
fun parseRealHeartSamples(data: ByteArray): List<HeartSample> {
    if (data.size < 3 + ProtocolConstants.HEART_HISTORY_ITEM_LEN) return emptyList()
    return parseHistoryHeart(data.copyOfRange(3, data.size))
}

/** Parses latest bpm from `REAL_HEART (dataType = 7)`, supporting both 3+5N and 1-byte fallback. */
fun parseRealHeart(data: ByteArray): Int? {
    if (data.isEmpty()) return null
    val samples = parseRealHeartSamples(data)
    if (samples.isNotEmpty()) return samples.last().bpm
    return if (data.size == 1) data.u8(0) else null
}

/**
 * Parses `REAL_O2 (dataType = 20)` samples (`ProcessDATA_TYPE_REAL_O2.java:29-43`).
 * Format: `[0..1]=allItem LE, [2]=itemCount`, followed by `itemCount` 5-byte `(epochSec LE, spo2)` records.
 */
fun parseRealSpo2Samples(data: ByteArray): List<Spo2Sample> {
    if (data.size < 3 + ProtocolConstants.HEART_HISTORY_ITEM_LEN) return emptyList()
    val declaredCount = data.u8(2)
    val availableCount = (data.size - 3) / ProtocolConstants.HEART_HISTORY_ITEM_LEN
    val count = minOf(declaredCount, availableCount)
    val out = ArrayList<Spo2Sample>(count)
    var off = 3
    repeat(count) {
        out.add(
            Spo2Sample(
                timestamp = Instant.ofEpochSecond(data.u32le(off)),
                spo2 = data.u8(off + 4),
            ),
        )
        off += ProtocolConstants.HEART_HISTORY_ITEM_LEN
    }
    return out
}

/** Parses latest SpO2% from `REAL_O2 (dataType = 20)`, supporting both 3+5N and 1-byte fallback. */
fun parseRealSpo2(data: ByteArray): Int? {
    if (data.isEmpty()) return null
    val samples = parseRealSpo2Samples(data)
    if (samples.isNotEmpty()) return samples.last().spo2
    return if (data.size == 1) data.u8(0) else null
}

/** Encodes `REAL_HR (dataType = 24)` measurement switch (`K6_DATA_TYPE_REAL_HR.java:22-52`). */
fun encodeRealHeartSwitch(open: Boolean): ByteArray =
    byteArrayOf(if (open) 1 else 0)

/** Encodes `REAL_O2 (dataType = 20)` measurement switch (`K6_DATA_TYPE_REAL_O2.java:26-60`). */
fun encodeRealSpo2Switch(open: Boolean): ByteArray =
    byteArrayOf(if (open) 1 else 0, 0, 0, 0, 0)

/** Parses `REAL_HR (dataType = 24)` live reading (`K6_DATA_TYPE_REAL_HR.java:10-16`): `[0]!=0 -> bpm=[1]`. */
fun parseRealHrV2(data: ByteArray): Int? =
    if (data.size >= 2 && data[0].toInt() != 0) data.u8(1) else null

/** Single nested TLV entry inside `DEV_SYNC (dataType = 9)` (`K6_MixInfoStruct.java:55-72`). */
data class MixProperty(
    val dataType: Int,
    val data: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MixProperty) return false
        return dataType == other.dataType && data.contentEquals(other.data)
    }

    override fun hashCode(): Int = 31 * dataType + data.contentHashCode()
}

/**
 * Unpacks `DEV_SYNC (dataType = 9)` container (`K6_MixInfoStruct.java:55-72`):
 * `[0..1]=totalLen LE, [2]=itemCount`, then each item `[0..1]=itemLen LE, [2]=subDataType, [3..itemLen)=payload`.
 */
fun parseDevSyncMixInfo(data: ByteArray): List<MixProperty> {
    if (data.size < 3) return emptyList()
    val itemCount = data.u8(2)
    val out = ArrayList<MixProperty>(itemCount)
    var off = 3
    repeat(itemCount) {
        if (off + 3 > data.size) return out
        val itemLen = data.u16le(off)
        if (itemLen < 3 || off + itemLen > data.size) return out
        val subType = data.u8(off + 2)
        val subData = data.copyOfRange(off + 3, off + itemLen)
        out.add(MixProperty(dataType = subType, data = subData))
        off += itemLen
    }
    return out
}

/**
 * Encodes `APP_SYNC (dataType = 110)` mix container (`K6_MixInfoStruct.java:74-98`):
 * `[0..1]=itemsTotalBytes+1 LE, [2]=count`, then each item `[0..1]=itemLen LE, [2]=dataType, [3..]=data`.
 */
fun encodeMixInfo(properties: List<MixProperty>): ByteArray {
    var itemsLen = 0
    for (p in properties) {
        itemsLen += p.data.size + 3
    }
    val out = ByteArray(itemsLen + 3)
    out.putU16le(0, itemsLen + 1)
    out[2] = (properties.size and ProtocolConstants.BYTE_MASK).toByte()
    var off = 3
    for (p in properties) {
        val itemLen = p.data.size + 3
        out.putU16le(off, itemLen)
        out[off + 2] = (p.dataType and ProtocolConstants.BYTE_MASK).toByte()
        p.data.copyInto(out, destinationOffset = off + 3)
        off += itemLen
    }
    return out
}

/** Encodes `SET_DATA_SWITCH (dataType = 109)` foreground data-push switch (`K6SendDataManager:919-924`). */
fun encodeDataSwitch(enabled: Boolean): ByteArray =
    byteArrayOf(if (enabled) 1 else 0)

/** Encodes `APP_OPENING (dataType = 165)` notification (`K6SendDataManager:223-229`). */
fun encodeAppOpening(): ByteArray = byteArrayOf(1)

/** Parsed `HR_CONTROL (dataType = 21)` measurement status (`K6_DATA_TYPE_HR_CONTROL.java:16-22`). */
data class HrControlStatus(
    val controlType: Int,
    val controlState: Int,
)

fun parseHrControl(data: ByteArray): HrControlStatus? {
    if (data.isEmpty()) return null
    val raw = data.u8(0)
    return HrControlStatus(
        controlType = (raw ushr 4) and 0x0F,
        controlState = raw and 0x0F,
    )
}

/** Single record from `HISTORY_HEART (dataType = 8)`: [0..3]=epochSec LE, [4]=bpm. */
data class HeartSample(
    val timestamp: Instant,
    val bpm: Int,
)

fun parseHistoryHeart(data: ByteArray): List<HeartSample> {
    val count = data.size / ProtocolConstants.HEART_HISTORY_ITEM_LEN
    val out = ArrayList<HeartSample>(count)
    var off = 0
    while (off + ProtocolConstants.HEART_HISTORY_ITEM_LEN <= data.size) {
        out.add(
            HeartSample(
                timestamp = Instant.ofEpochSecond(data.u32le(off)),
                bpm = data.u8(off + 4),
            ),
        )
        off += ProtocolConstants.HEART_HISTORY_ITEM_LEN
    }
    return out
}

/**
 * Parses `HISTORY_HEART (dataType = 8)` wire packet (`ProcessDATA_TYPE_HEART_HISTORY.java:14-20`):
 * 3-byte prefix (`[0..1]=allItem LE, [2]=itemCount`) followed by 5-byte `(epochSec LE, bpm)` items.
 */
fun parseHistoryHeartPacket(data: ByteArray): List<HeartSample> {
    val headerLen = ProtocolConstants.PACKET_LIST_HEADER_LEN
    if (data.size < headerLen + ProtocolConstants.HEART_HISTORY_ITEM_LEN) return emptyList()
    val declaredCount = data.u8(2)
    val availableCount = (data.size - headerLen) / ProtocolConstants.HEART_HISTORY_ITEM_LEN
    val count = if (declaredCount > 0) minOf(declaredCount, availableCount) else availableCount
    return parseHistoryHeart(
        data.copyOfRange(headerLen, headerLen + count * ProtocolConstants.HEART_HISTORY_ITEM_LEN),
    )
}

/**
 * Parses `HISTORY_O2 (dataType = 40)` wire packet (`ProcessDATA_TYPE_REAL_O2_HISTORY.java:30-43`):
 * 3-byte prefix (`[0..1]=allItem LE, [2]=itemCount`) followed by 5-byte `(epochSec LE, spo2)` items.
 */
fun parseHistorySpo2Packet(data: ByteArray): List<Spo2Sample> =
    parseRealSpo2Samples(data)

/** Single segment from `SLEEP (dataType = 6)`: [0]=sleepStage, [1..4]=epochSec LE. */
data class SleepSegment(
    val stage: Int,
    val timestamp: Instant,
)

fun parseSleep(data: ByteArray): List<SleepSegment> {
    val count = data.size / ProtocolConstants.SLEEP_SEGMENT_ITEM_LEN
    val out = ArrayList<SleepSegment>(count)
    var off = 0
    while (off + ProtocolConstants.SLEEP_SEGMENT_ITEM_LEN <= data.size) {
        out.add(
            SleepSegment(
                stage = data.u8(off),
                timestamp = Instant.ofEpochSecond(data.u32le(off + 1)),
            ),
        )
        off += ProtocolConstants.SLEEP_SEGMENT_ITEM_LEN
    }
    return out
}

/**
 * Parses `SLEEP (dataType = 6)` wire packet (`ProcessDATA_TYPE_SLEEP_NEW.java:129-185`):
 * `[0..1]=allItem LE, [2]=blockCount`, then `blockCount` fixed 76-byte blocks where each block is
 * `[0]=itemsInBlock` followed by 15 fixed 5-byte slots (`[0]=stage, [1..4]=epochSec LE`).
 */
fun parseSleepPacket(data: ByteArray): List<SleepSegment> {
    val headerLen = ProtocolConstants.PACKET_LIST_HEADER_LEN
    if (data.size < headerLen) return emptyList()
    val blockCount = data.u8(2)
    if (blockCount == 0) return emptyList()

    val out = ArrayList<SleepSegment>()
    var off = headerLen
    repeat(blockCount) {
        if (off >= data.size) return out
        val itemsInBlock = data.u8(off)
        off += 1
        for (slot in 0 until ProtocolConstants.SLEEP_BLOCK_SLOTS) {
            if (off + ProtocolConstants.SLEEP_SEGMENT_ITEM_LEN > data.size) return out
            val stage = data.u8(off)
            val epochSec = data.u32le(off + 1)
            off += ProtocolConstants.SLEEP_SEGMENT_ITEM_LEN
            if (slot < itemsInBlock && epochSec > 0L) {
                out.add(SleepSegment(stage = stage, timestamp = Instant.ofEpochSecond(epochSec)))
            }
        }
    }
    return out
}

/**
 * Single record from `HISTORY_SPORT (5)` / `MIX_SPORT (10)` (20 bytes, verified against `K6_Sport.java:12-18`):
 * - [0..3]: startTime (epoch seconds, u32le)
 * - [4..7]: steps (u32le)
 * - [8..11]: distance in meters (u24le in 4-byte slot)
 * - [12..15]: calories in cal (NOT kcal; u24le in 4-byte slot)
 * - [16..19]: duration in seconds (u24le in 4-byte slot)
 */
data class SportRecord(
    val startTime: Instant,
    val steps: Long,
    val distanceMeters: Long,
    val caloriesCal: Long,
    val duration: Duration,
) {
    /** Display value in kilocalories (spec 4.5.6: device reports calories, divide by 1000). */
    val kcal: Double get() = caloriesCal / ProtocolConstants.CALORIES_PER_KCAL
}

fun parseSport(data: ByteArray): List<SportRecord> {
    val count = data.size / ProtocolConstants.SPORT_RECORD_ITEM_LEN
    val out = ArrayList<SportRecord>(count)
    var off = 0
    while (off + ProtocolConstants.SPORT_RECORD_ITEM_LEN <= data.size) {
        out.add(
            SportRecord(
                startTime = Instant.ofEpochSecond(data.u32le(off)),
                steps = data.u32le(off + 4),
                distanceMeters = data.u24le(off + 8).toLong(),
                caloriesCal = data.u24le(off + 12).toLong(),
                duration = Duration.ofSeconds(data.u24le(off + 16).toLong()),
            ),
        )
        off += ProtocolConstants.SPORT_RECORD_ITEM_LEN
    }
    return out
}

/**
 * Parses `REAL_SPORT (4)` and `HISTORY_SPORT (5)` wire packets (`ProcessDATA_TYPE_SPORT.java:31-46`):
 * `[0..1]=allItem LE, [2]=itemCount`, followed by `itemCount` 20-byte `K6_Sport` records.
 */
fun parseSportPacket(data: ByteArray): List<SportRecord> {
    val headerLen = ProtocolConstants.PACKET_LIST_HEADER_LEN
    if (data.size < headerLen + ProtocolConstants.SPORT_RECORD_ITEM_LEN) return emptyList()
    val declaredCount = data.u8(2)
    val availableCount = (data.size - headerLen) / ProtocolConstants.SPORT_RECORD_ITEM_LEN
    val count = minOf(declaredCount, availableCount)
    return parseSport(
        data.copyOfRange(headerLen, headerLen + count * ProtocolConstants.SPORT_RECORD_ITEM_LEN),
    )
}

/**
 * Encodes `TIME (dataType = 104)` payload (9 bytes, verified against `K6_CESyncTime.java:37-46`):
 * - [0..3]: UTC epoch seconds (s32le)
 * - [4..7]: timezone offset in seconds (s32le, signed)
 * - [8]: bit0 = timeFormat24h flag, bit1 = dateFormatMd flag
 */
fun encodeTimeSync(
    now: Instant,
    tzOffset: Duration,
    timeFormat24h: Boolean = false,
    dateFormatMd: Boolean = false,
): ByteArray {
    val out = ByteArray(ProtocolConstants.TIME_SYNC_LEN)
    out.putU32le(0, now.epochSecond)
    out.putU32le(4, tzOffset.seconds)
    val timeBit = if (timeFormat24h) 1 else 0
    val dateBit = if (dateFormatMd) 1 else 0
    out[8] = ((timeBit xor (dateBit shl 1)) and ProtocolConstants.BYTE_MASK).toByte()
    return out
}

/** Encodes `APP_SPORT (dataType = 130)` control payload (10 bytes): [0]=type, [1]=status, [2..5]=sec LE, [6..9]=meters LE. */
fun encodeAppSport(
    sportType: Int,
    status: Int,
    duration: Duration,
    distanceMeters: Long,
): ByteArray {
    val out = ByteArray(ProtocolConstants.APP_SPORT_LEN)
    out[0] = (sportType and ProtocolConstants.BYTE_MASK).toByte()
    out[1] = (status and ProtocolConstants.BYTE_MASK).toByte()
    out.putU32le(2, duration.seconds)
    out.putU32le(6, distanceMeters)
    return out
}

/** Encodes history query range payload (8 bytes): [0..3]=startSec LE, [4..7]=endSec LE. */
fun encodeHistoryRangeRequest(start: Instant, end: Instant): ByteArray {
    val out = ByteArray(ProtocolConstants.HISTORY_RANGE_LEN)
    out.putU32le(0, start.epochSecond)
    out.putU32le(4, end.epochSecond)
    return out
}

/** Encodes `ALARM (dataType = 106)` payload (5 bytes): [0]=index, [1]=hour, [2]=minute, [3]=repeatMask, [4]=onOff. */
fun encodeAlarm(
    index: Int,
    hour: Int,
    minute: Int,
    repeatMask: Int,
    enabled: Boolean,
): ByteArray {
    val out = ByteArray(ProtocolConstants.ALARM_PAYLOAD_LEN)
    out[0] = (index and ProtocolConstants.BYTE_MASK).toByte()
    out[1] = (hour and ProtocolConstants.BYTE_MASK).toByte()
    out[2] = (minute and ProtocolConstants.BYTE_MASK).toByte()
    out[3] = (repeatMask and ProtocolConstants.BYTE_MASK).toByte()
    out[4] = if (enabled) 1 else 0
    return out
}

/** Single ring alarm entry verified against `K6_SendAlarmInfoStruct.java:32-40`. */
data class AlarmItem(
    val hour: Int,
    val minute: Int,
    val repeatMask: Int = AlarmRepeat.EVERY_DAY,
    val enabled: Boolean = true,
)

/**
 * Encodes full `ALARM (dataType = 106)` list payload (`K6SendDataManager.sendAlarmInfo:202-220`):
 * `[0] = count`, followed by `count * 5` bytes `[type=0, weekRepeat, hour, min, switchState]`.
 */
fun encodeAlarmList(alarms: List<AlarmItem>): ByteArray {
    val out = ByteArray(1 + alarms.size * ProtocolConstants.ALARM_PAYLOAD_LEN)
    out[0] = (alarms.size and ProtocolConstants.BYTE_MASK).toByte()
    alarms.forEachIndexed { idx, alarm ->
        val base = 1 + idx * ProtocolConstants.ALARM_PAYLOAD_LEN
        val normalizedRepeat = if ((alarm.repeatMask and ProtocolConstants.BYTE_MASK) == 0) {
            AlarmRepeat.NO_REPEAT
        } else {
            alarm.repeatMask and ProtocolConstants.BYTE_MASK
        }
        out[base] = 0
        out[base + 1] = normalizedRepeat.toByte()
        out[base + 2] = (alarm.hour.coerceIn(0, 23) and ProtocolConstants.BYTE_MASK).toByte()
        out[base + 3] = (alarm.minute.coerceIn(0, 59) and ProtocolConstants.BYTE_MASK).toByte()
        out[base + 4] = if (alarm.enabled) 1 else 0
    }
    return out
}

/**
 * Parses `ALARM (dataType = 106)` read-back payload (`ProcessDATA_TYPE_ALARM.java:21-27`):
 * `[0] = count`, then `i * 5` items where `[off+2]=repeat, [off+3]=hour, [off+4]=min, [off+5]=switchState`.
 */
fun parseAlarmList(data: ByteArray): List<AlarmItem> {
    if (data.isEmpty()) return emptyList()
    val count = data.u8(0)
    val out = ArrayList<AlarmItem>(count)
    for (i in 0 until count) {
        val off = i * ProtocolConstants.ALARM_PAYLOAD_LEN
        if (off + 5 >= data.size) break
        val repeat = data.u8(off + 2).let { if (it == 0) AlarmRepeat.NO_REPEAT else it }
        val hour = data.u8(off + 3)
        val minute = data.u8(off + 4)
        val enabled = data.u8(off + 5) == 1
        if (hour in 0..23 && minute in 0..59) {
            out.add(AlarmItem(hour = hour, minute = minute, repeatMask = repeat, enabled = enabled))
        }
    }
    return out
}

/**
 * Encodes `USERINFO (dataType = 102)` payload (9 bytes, verified against `K6_SendUserInfo.java:44-73`):
 * `[0..3]=userId LE`, `[4]=sex (0=male, 1=female)`, `[5]=age`, `[6]=heightCm`, `[7]=weightKg`, `[8]=0`.
 */
fun encodeUserInfo(
    userId: Int,
    sex: Int,
    age: Int,
    heightCm: Int,
    weightKg: Int,
): ByteArray {
    val out = ByteArray(ProtocolConstants.USER_INFO_LEN)
    out.putU32le(0, userId.toLong() and 0xFFFF_FFFFL)
    out[4] = (if (sex == 0) 0 else 1).toByte()
    out[5] = age.coerceIn(1, 120).toByte()
    out[6] = heightCm.coerceIn(60, 250).toByte()
    out[7] = weightKg.coerceIn(20, 250).toByte()
    out[8] = 0
    return out
}

/** Display & device unit preferences (`0 = metric kg/km/C`, `1 = imperial lb/mi/F`). */
data class UnitSettings(
    val weightUnit: Int = 0,
    val distanceUnit: Int = 0,
    val tempUnit: Int = 0,
)

/**
 * Encodes `UNIT_SETTING (dataType = 121)` payload (8 bytes, `K6_UnitSettingStruct.java:15-20`):
 * `[0] = (weightUnit & 0x0F) ^ ((distanceUnit & 0x0F) << 4)`, `[1] = tempUnit & 0x0F`, `[2..7] = 0`.
 */
fun encodeUnitSetting(settings: UnitSettings): ByteArray {
    val out = ByteArray(ProtocolConstants.UNIT_SETTING_LEN)
    val packed = ((settings.weightUnit and 0x0F) xor ((settings.distanceUnit and 0x0F) shl 4)) and ProtocolConstants.BYTE_MASK
    out[0] = packed.toByte()
    out[1] = (settings.tempUnit and 0x0F).toByte()
    return out
}

/** Parses `UNIT_SETTING (dataType = 121)` payload (`K6_UnitSettingStruct.java:59-64`). */
fun parseUnitSetting(data: ByteArray): UnitSettings? {
    if (data.size < 2) return null
    val b0 = data.u8(0)
    return UnitSettings(
        weightUnit = b0 and 0x0F,
        distanceUnit = (b0 ushr 4) and 0x0F,
        tempUnit = data.u8(1) and 0x0F,
    )
}

/**
 * Single temperature record (`K6_TempStruct.java:61-65`):
 * `[0..3]=epochSec LE`, `[4..5]=tempDeciC u16le / 10.0f` (unit: °C), `[6..7]=reserved`.
 */
data class TempSample(
    val timestamp: Instant,
    val tempCelsius: Float,
)

/** Encodes `REAL_TEMP (dataType = 46)` measurement switch (`K6_DATA_TYPE_REAL_TEMP.java:22-53`). */
fun encodeRealTempSwitch(open: Boolean): ByteArray =
    byteArrayOf(if (open) 1 else 0)

/** Parses raw 8-byte `K6_TempStruct` records (`K6_TempStruct.parseFloat`). */
fun parseTempSamples(data: ByteArray): List<TempSample> {
    val count = data.size / ProtocolConstants.TEMP_ITEM_LEN
    val out = ArrayList<TempSample>(count)
    var off = 0
    while (off + ProtocolConstants.TEMP_ITEM_LEN <= data.size) {
        out.add(
            TempSample(
                timestamp = Instant.ofEpochSecond(data.u32le(off)),
                tempCelsius = data.u16le(off + 4) / 10.0f,
            ),
        )
        off += ProtocolConstants.TEMP_ITEM_LEN
    }
    return out
}

/**
 * Parses `REAL_TEMP (46)` / `HISTORY_TEMP (47)` wire packets
 * (`ProcessDATA_TYPE_REAL_TEMP.java:11-22`, `ProcessDATA_TYPE_HISTORY_REAL_TEMP.java:11-23`):
 * 3-byte prefix (`[0..1]=allItem LE, [2]=itemCount`) followed by 8-byte `TempSample` records.
 */
fun parseTempPacket(data: ByteArray): List<TempSample> {
    val headerLen = ProtocolConstants.PACKET_LIST_HEADER_LEN
    if (data.size < headerLen + ProtocolConstants.TEMP_ITEM_LEN) return emptyList()
    val declaredCount = data.u8(2)
    val availableCount = (data.size - headerLen) / ProtocolConstants.TEMP_ITEM_LEN
    val count = if (declaredCount > 0) minOf(declaredCount, availableCount) else availableCount
    return parseTempSamples(
        data.copyOfRange(headerLen, headerLen + count * ProtocolConstants.TEMP_ITEM_LEN),
    )
}

/** Short status fallback for `REAL_TEMP (46)` (`K6_DATA_TYPE_REAL_TEMP.java:10-16`): `[0]==0` means ended. */
fun parseRealTempEndFlag(data: ByteArray): Boolean =
    data.size in 1..2 && data[0].toInt() == 0

/** Hardware feature bitmap decoded from `FUNCTION_CONTROL (dataType = 22)` (`K6_DATA_TYPE_FUNCTION_CONTROL.java`). */
data class DeviceCapabilities(
    val hasBp: Boolean,
    val hasO2: Boolean,
    val hasEcg: Boolean,
    val has24hSleep: Boolean,
    val hasHrMeasureButton: Boolean,
    val hasGesture: Boolean,
    val hasHrv: Boolean,
    val hasTemperature: Boolean,
    val hasO2AutoSwitch: Boolean,
    val hasNotify: Boolean,
    val isTouchScreen: Boolean,
    val hasIncomingCall: Boolean,
)

/** Parses `FUNCTION_CONTROL (dataType = 22)` 4-byte capability bitmap (`K6_DATA_TYPE_FUNCTION_CONTROL.java:59-197`). */
fun parseFunctionControl(data: ByteArray): DeviceCapabilities? {
    if (data.size < ProtocolConstants.FUNCTION_CONTROL_MIN_LEN) return null
    val b0 = data.u8(0)
    val b1 = data.u8(1)
    val b2 = data.u8(2)
    val b3 = data.u8(3)
    return DeviceCapabilities(
        hasBp = (b0 and 1) != 0,
        hasO2 = ((b0 ushr 1) and 1) != 0,
        hasEcg = ((b0 ushr 2) and 1) != 0,
        // Bit 5 is inverted in OEM SDK: 0 means 24h sleep supported (K6_DATA_TYPE_FUNCTION_CONTROL.java:78)
        has24hSleep = ((b0 ushr 5) and 1) == 0,
        hasHrMeasureButton = ((b1 ushr 4) and 1) != 0,
        hasGesture = ((b2 ushr 4) and 1) != 0,
        hasHrv = ((b2 ushr 5) and 1) != 0,
        hasTemperature = ((b2 ushr 6) and 1) != 0,
        hasO2AutoSwitch = ((b2 ushr 7) and 1) != 0,
        hasNotify = (b3 and 1) != 0,
        isTouchScreen = ((b3 ushr 1) and 1) != 0,
        hasIncomingCall = ((b3 ushr 3) and 1) != 0,
    )
}

/**
 * Hardware wear transition event pushed by firmware in `DLOG (dataType = 250 / 0xFA)`:
 * 8-byte record `[0]=0x09, [1]=0(off-wrist)/1(worn), [2..5]=epochSec LE, [6..7]=00 00`.
 */
data class DlogWearEvent(
    val worn: Boolean,
    val timestamp: Instant,
)

/**
 * Extracts hardware wear events (`eventCode = 0x09`) from `DLOG (dataType = 250)` packets
 * (`ProcessDATA_TYPE_DLOG.java:33-50`: 3-byte header + N * 8-byte records).
 */
fun parseDlogWearEvents(data: ByteArray): List<DlogWearEvent> {
    val headerLen = ProtocolConstants.PACKET_LIST_HEADER_LEN
    if (data.size < headerLen + ProtocolConstants.DLOG_ITEM_LEN) return emptyList()
    val declaredCount = data.u8(2)
    val availableCount = (data.size - headerLen) / ProtocolConstants.DLOG_ITEM_LEN
    val count = if (declaredCount > 0) minOf(declaredCount, availableCount) else availableCount
    val out = ArrayList<DlogWearEvent>()
    var off = headerLen
    repeat(count) {
        if (data.u8(off) == ProtocolConstants.DLOG_EVENT_WEAR) {
            val state = data.u8(off + 1)
            if (state == 0 || state == 1) {
                out.add(
                    DlogWearEvent(
                        worn = state == 1,
                        timestamp = Instant.ofEpochSecond(data.u32le(off + 2)),
                    ),
                )
            }
        }
        off += ProtocolConstants.DLOG_ITEM_LEN
    }
    return out
}

/**
 * 3-axis G-sensor (accelerometer) sample from `MOTION_DATA (dataType = 144)`.
 * Verified wire order (`ProcessDATA_TYPE_MOTION_DATA.java:27-29` + `SMGameClient.java:1818-1833`):
 * `[0..1]=z (s16le)`, `[2..3]=x (s16le)`, `[4..5]=y (s16le)`.
 */
data class MotionSample(
    val x: Int,
    val y: Int,
    val z: Int,
)

/** Encodes `MOTION_GAME (dataType = 143)` G-sensor stream switch (`K6SendDataManager.sendSwitchGSensor`). */
fun encodeMotionGameSwitch(open: Boolean): ByteArray =
    byteArrayOf(if (open) 1 else 0)

/** Parses raw 6-byte `MOTION_DATA (dataType = 144)` payload into signed 3-axis G-sensor values. */
fun parseMotionData(data: ByteArray): MotionSample? {
    if (data.size < ProtocolConstants.MOTION_DATA_LEN) return null
    return MotionSample(
        x = data.s16le(2),
        y = data.s16le(4),
        z = data.s16le(0),
    )
}

/**
 * Automatic heart-rate & SpO2 monitoring configuration (`HEART_AUTO_SWITCH`, `dataType = 128`).
 * Verified against `K6_DATA_TYPE_HEART_AUTO_SWITCH.java:33-112` (8-byte payload):
 * `[0]=autoHrOn (0/1), [1]=hr24hOn (0/1), [2]=intervalMinutes (u8), [3]=autoSpo2On (0/1), [4..7]=0`.
 */
data class AutoMonitorConfig(
    val hrEnabled: Boolean,
    val hr24hEnabled: Boolean = false,
    val intervalMinutes: Int = 30,
    val spo2Enabled: Boolean = false,
)

fun encodeHeartAutoSwitch(config: AutoMonitorConfig): ByteArray {
    val out = ByteArray(ProtocolConstants.HEART_AUTO_SWITCH_LEN)
    out[0] = if (config.hrEnabled) 1 else 0
    out[1] = if (config.hr24hEnabled) 1 else 0
    out[2] = (config.intervalMinutes.coerceIn(1, 255) and ProtocolConstants.BYTE_MASK).toByte()
    out[3] = if (config.spo2Enabled) 1 else 0
    return out
}

fun parseHeartAutoSwitch(data: ByteArray): AutoMonitorConfig? {
    if (data.size < 4) return null
    return AutoMonitorConfig(
        hrEnabled = data.u8(0) != 0,
        hr24hEnabled = data.u8(1) != 0,
        intervalMinutes = data.u8(2),
        spo2Enabled = data.u8(3) != 0,
    )
}

/** Single HRV reading from `HISTORY_HRV (42)` or `REAL_HRV (45)`: [0..3]=epochSec LE, [4]=hrvMs (u8). */
data class HrvSample(
    val timestamp: Instant,
    val hrv: Int,
)

/** Encodes `REAL_HRV (dataType = 45)` measurement switch (`K6_DATA_TYPE_REAL_HRV.java:22-53`). */
fun encodeRealHrvSwitch(open: Boolean): ByteArray =
    byteArrayOf(if (open) 1 else 0)

/**
 * Parses `HISTORY_HRV (42)` and `REAL_HRV (45)` list packets (`ProcessDATA_TYPE_HISTORY_HEART_REAL_V.java:11-21`):
 * 3-byte header (`[0..1]=allItem LE, [2]=itemCount`) followed by 5-byte `(epochSec LE, hrv u8)` records.
 */
fun parseHistoryHrvPacket(data: ByteArray): List<HrvSample> {
    val headerLen = ProtocolConstants.PACKET_LIST_HEADER_LEN
    if (data.size < headerLen + ProtocolConstants.HRV_HISTORY_ITEM_LEN) return emptyList()
    val declaredCount = data.u8(2)
    val availableCount = (data.size - headerLen) / ProtocolConstants.HRV_HISTORY_ITEM_LEN
    val count = if (declaredCount > 0) minOf(declaredCount, availableCount) else availableCount
    val out = ArrayList<HrvSample>(count)
    var off = headerLen
    repeat(count) {
        out.add(
            HrvSample(
                timestamp = Instant.ofEpochSecond(data.u32le(off)),
                hrv = data.u8(off + 4),
            ),
        )
        off += ProtocolConstants.HRV_HISTORY_ITEM_LEN
    }
    return out
}

/** Parses live HRV value from `REAL_HRV (45)` supporting both 3+5N packets and 2-byte `[active, value]` replies. */
fun parseRealHrvValue(data: ByteArray): Int? {
    if (data.size >= ProtocolConstants.PACKET_LIST_HEADER_LEN + ProtocolConstants.HRV_HISTORY_ITEM_LEN) {
        return parseHistoryHrvPacket(data).lastOrNull()?.hrv
    }
    return if (data.size >= 2 && data[0].toInt() != 0) data.u8(1) else null
}
