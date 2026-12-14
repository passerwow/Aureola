package com.luckring.self.protocol

import com.luckring.self.protocol.payload.AlarmItem
import com.luckring.self.protocol.payload.MixProperty
import com.luckring.self.protocol.payload.AutoMonitorConfig
import com.luckring.self.protocol.payload.UnitSettings
import com.luckring.self.protocol.payload.encodeHeartAutoSwitch
import com.luckring.self.protocol.payload.encodeRealHrvSwitch
import com.luckring.self.protocol.payload.parseHeartAutoSwitch
import com.luckring.self.protocol.payload.parseHistoryHrvPacket
import com.luckring.self.protocol.payload.parseRealHrvValue
import com.luckring.self.protocol.payload.encodeAlarm
import com.luckring.self.protocol.payload.encodeAlarmList
import com.luckring.self.protocol.payload.encodeAppOpening
import com.luckring.self.protocol.payload.encodeAppSport
import com.luckring.self.protocol.payload.encodeDataSwitch
import com.luckring.self.protocol.payload.encodeHistoryRangeRequest
import com.luckring.self.protocol.payload.encodeMixInfo
import com.luckring.self.protocol.payload.encodeMotionGameSwitch
import com.luckring.self.protocol.payload.encodeRealHeartSwitch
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
import com.luckring.self.protocol.payload.parseHistoryHeart
import com.luckring.self.protocol.payload.parseHistoryHeartPacket
import com.luckring.self.protocol.payload.parseHistorySpo2Packet
import com.luckring.self.protocol.payload.parseHrControl
import com.luckring.self.protocol.payload.parseMotionData
import com.luckring.self.protocol.payload.parseRealHeart
import com.luckring.self.protocol.payload.parseRealHeartSamples
import com.luckring.self.protocol.payload.parseRealHrV2
import com.luckring.self.protocol.payload.parseRealSpo2
import com.luckring.self.protocol.payload.parseRealSpo2Samples
import com.luckring.self.protocol.payload.parseRealTempEndFlag
import com.luckring.self.protocol.payload.parseSleep
import com.luckring.self.protocol.payload.parseSleepPacket
import com.luckring.self.protocol.payload.parseSport
import com.luckring.self.protocol.payload.parseSportPacket
import com.luckring.self.protocol.payload.parseTempPacket
import com.luckring.self.protocol.payload.parseUnitSetting
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadsTest {

    @Test
    fun `parseDevInfo handles standard 6-byte and extended 7-byte items=12 payloads`() {
        val std = parseDevInfo("06 10 02 03 04 05".hexToBytes())!!
        assertEquals(16, std.customerId)
        assertEquals("2", std.hardwareVersion)
        assertEquals("16.2.3.4.5", std.softwareVersion)

        // items=12 -> customerId = (0x02 << 8) + 0x10 = 528
        val ext = parseDevInfo("0C 10 02 03 04 05 02".hexToBytes())!!
        assertEquals(528, ext.customerId)
        assertEquals("528.2.3.4.5", ext.softwareVersion)

        // Truncated payloads return null
        assertNull(parseDevInfo("06 10 02".hexToBytes()))
        assertNull(parseDevInfo("0C 10 02 03 04 05".hexToBytes()))
    }

    @Test
    fun `parseBattery handles 1-byte, 2-byte, with MAC, and empty input`() {
        val oneByte = parseBattery("4A".hexToBytes())!!
        assertEquals(74, oneByte.level)
        assertEquals(0, oneByte.chargerStatus)
        assertNull(oneByte.mac)

        val shortOnly = parseBattery("55 01".hexToBytes())!!
        assertEquals(85, shortOnly.level)
        assertEquals(1, shortOnly.chargerStatus)
        assertNull(shortOnly.mac)

        val withMac = parseBattery("64 02 AA BB CC DD EE FF".hexToBytes())!!
        assertEquals(100, withMac.level)
        assertEquals(2, withMac.chargerStatus)
        assertEquals("AA:BB:CC:DD:EE:FF", withMac.mac)

        assertNull(parseBattery(ByteArray(0)))
    }

    @Test
    fun `parseRealHeart and parseRealSpo2 decode both 3+5N and 1-byte fallback`() {
        // 1-byte fallback
        assertEquals(72, parseRealHeart("48".hexToBytes()))
        assertNull(parseRealHeart(ByteArray(0)))
        assertEquals(98, parseRealSpo2("62".hexToBytes()))
        assertNull(parseRealSpo2(ByteArray(0)))

        // 3-byte prefix (allItem=1, itemCount=1) + 5-byte record (1700000000s, bpm=76)
        val realHr = "01 00 01 00 F1 53 65 4C".hexToBytes()
        val hrSamples = parseRealHeartSamples(realHr)
        assertEquals(1, hrSamples.size)
        assertEquals(Instant.ofEpochSecond(1700000000L), hrSamples[0].timestamp)
        assertEquals(76, hrSamples[0].bpm)
        assertEquals(76, parseRealHeart(realHr))

        // 3-byte prefix (allItem=1, itemCount=1) + 5-byte record (1700000000s, spo2=97)
        val realO2 = "01 00 01 00 F1 53 65 61".hexToBytes()
        val o2Samples = parseRealSpo2Samples(realO2)
        assertEquals(1, o2Samples.size)
        assertEquals(Instant.ofEpochSecond(1700000000L), o2Samples[0].timestamp)
        assertEquals(97, o2Samples[0].spo2)
        assertEquals(97, parseRealSpo2(realO2))

        // Real-time switches
        assertEquals("01", encodeRealHeartSwitch(true).toHexString())
        assertEquals("00", encodeRealHeartSwitch(false).toHexString())
        assertEquals("01 00 00 00 00", encodeRealSpo2Switch(true).toHexString())
        assertEquals("00 00 00 00 00", encodeRealSpo2Switch(false).toHexString())
    }

    @Test
    fun `parseHistoryHeart decodes 5-byte little-endian records to Instant`() {
        // 1700000000 = 0x6553F100 -> LE: 00 F1 53 65; bpm=75 (0x4B)
        // 1700000060 = 0x6553F13C -> LE: 3C F1 53 65; bpm=80 (0x50)
        val raw = "00 F1 53 65 4B 3C F1 53 65 50".hexToBytes()
        val samples = parseHistoryHeart(raw)
        assertEquals(2, samples.size)
        assertEquals(Instant.ofEpochSecond(1700000000L), samples[0].timestamp)
        assertEquals(75, samples[0].bpm)
        assertEquals(Instant.ofEpochSecond(1700000060L), samples[1].timestamp)
        assertEquals(80, samples[1].bpm)
    }

    @Test
    fun `parseSleep decodes 5-byte stage plus little-endian timestamp`() {
        val raw = "01 00 F1 53 65 02 84 F5 53 65".hexToBytes()
        val segments = parseSleep(raw)
        assertEquals(2, segments.size)
        assertEquals(SleepStage.START, segments[0].stage)
        assertEquals(Instant.ofEpochSecond(1700000000L), segments[0].timestamp)
        assertEquals(SleepStage.DEEP, segments[1].stage)
        assertEquals(Instant.ofEpochSecond(1700001156L), segments[1].timestamp)
    }

    @Test
    fun `parseSport decodes 20-byte record and converts calories to kcal`() {
        // startTime=1700000000 (00 F1 53 65), steps=5000 (88 13 00 00),
        // distance=3500m (AC 0D 00 00), calories=125500 cal = 125.5 kcal (3C EA 01 00),
        // duration=1800s (08 07 00 00)
        val raw = "00 F1 53 65 88 13 00 00 AC 0D 00 00 3C EA 01 00 08 07 00 00".hexToBytes()
        val records = parseSport(raw)
        assertEquals(1, records.size)
        val r = records[0]
        assertEquals(Instant.ofEpochSecond(1700000000L), r.startTime)
        assertEquals(5000L, r.steps)
        assertEquals(3500L, r.distanceMeters)
        assertEquals(125500L, r.caloriesCal)
        assertEquals(125.5, r.kcal, 0.0001)
        assertEquals(Duration.ofSeconds(1800), r.duration)
    }

    @Test
    fun `encodeTimeSync builds 9-byte K6_CESyncTime payload for positive and negative offsets`() {
        // UTC+8 = 28800s = 0x00007080 -> LE 80 70 00 00
        val utcPlus8 = encodeTimeSync(
            now = Instant.ofEpochSecond(1700000000L),
            tzOffset = Duration.ofHours(8),
            timeFormat24h = true,
            dateFormatMd = false,
        )
        assertEquals("00 F1 53 65 80 70 00 00 01", utcPlus8.toHexString())

        // UTC-5 = -18000s = 0xFFFFB9B0 -> LE B0 B9 FF FF
        val utcMinus5 = encodeTimeSync(
            now = Instant.ofEpochSecond(1700000000L),
            tzOffset = Duration.ofHours(-5),
            timeFormat24h = false,
            dateFormatMd = true,
        )
        assertEquals("00 F1 53 65 B0 B9 FF FF 02", utcMinus5.toHexString())
    }

    @Test
    fun `encodeAppSport, encodeHistoryRangeRequest, and encodeAlarm match byte layouts`() {
        val sport = encodeAppSport(
            sportType = 5,
            status = SportStatus.START,
            duration = Duration.ofSeconds(600),
            distanceMeters = 1200,
        )
        assertEquals("05 01 58 02 00 00 B0 04 00 00", sport.toHexString())

        val range = encodeHistoryRangeRequest(
            start = Instant.ofEpochSecond(1700000000L),
            end = Instant.ofEpochSecond(1700086400L),
        )
        assertEquals("00 F1 53 65 80 42 55 65", range.toHexString())

        val alarm = encodeAlarm(index = 0, hour = 7, minute = 30, repeatMask = 0x1F, enabled = true)
        assertEquals("00 07 1E 1F 01", alarm.toHexString())
    }

    @Test
    fun `parseDevSyncMixInfo unpacks nested battery and devInfo items and parseRealHrV2 decodes live bpm`() {
        // Container: totalLen=15 (0F 00), itemCount=2
        // Item 1: len=5 (05 00), type=3 (BATTERY), payload=[0x58, 0x01] (88%, charging)
        // Item 2: len=9 (09 00), type=2 (DEVINFO), payload=[06 10 02 03 04 05]
        val raw = "0F 00 02 05 00 03 58 01 09 00 02 06 10 02 03 04 05".hexToBytes()
        val items = parseDevSyncMixInfo(raw)
        assertEquals(2, items.size)
        assertEquals(DataType.BATTERY_INFO, items[0].dataType)
        assertEquals(88, parseBattery(items[0].data)!!.level)
        assertEquals(DataType.DEVINFO, items[1].dataType)
        assertEquals("16.2.3.4.5", parseDevInfo(items[1].data)!!.softwareVersion)

        assertEquals(emptyList<Any>(), parseDevSyncMixInfo("01".hexToBytes()))

        assertEquals(74, parseRealHrV2("01 4A".hexToBytes()))
        assertNull(parseRealHrV2("00 4A".hexToBytes()))
        assertNull(parseRealHrV2("01".hexToBytes()))

        // encodeMixInfo round-trip + dataSwitch + appOpening + hrControl
        val props = listOf(
            MixProperty(DataType.SET_DATA_SWITCH, encodeDataSwitch(true)),
            MixProperty(DataType.PAIR_FINISH, "01 00".hexToBytes()),
        )
        val encodedMix = encodeMixInfo(props)
        assertEquals(props, parseDevSyncMixInfo(encodedMix))
        assertEquals("01", encodeDataSwitch(true).toHexString())
        assertEquals("00", encodeDataSwitch(false).toHexString())
        assertEquals("01", encodeAppOpening().toHexString())

        val ctrl = parseHrControl("10".hexToBytes())!!
        assertEquals(1, ctrl.controlType)
        assertEquals(0, ctrl.controlState)
        assertNull(parseHrControl(ByteArray(0)))
    }

    @Test
    fun `parseHistoryHeartPacket, parseHistorySpo2Packet, parseSportPacket, and parseSleepPacket match K6 wire layouts`() {
        // HISTORY_HEART(8): 3-byte prefix (allItem=2, itemCount=2) + two 5-byte records
        val hrPacket = "02 00 02 00 F1 53 65 4B 3C F1 53 65 50".hexToBytes()
        val hrList = parseHistoryHeartPacket(hrPacket)
        assertEquals(2, hrList.size)
        assertEquals(75, hrList[0].bpm)
        assertEquals(80, hrList[1].bpm)
        assertEquals(0, parseHistoryHeartPacket("00 00 00".hexToBytes()).size)

        // HISTORY_O2(40): 3-byte prefix + one 5-byte record (spo2=97%)
        val o2List = parseHistorySpo2Packet("01 00 01 00 F1 53 65 61".hexToBytes())
        assertEquals(1, o2List.size)
        assertEquals(97, o2List[0].spo2)

        // REAL_SPORT(4) 23-byte payload matching live ring capture:
        // allItem=1, itemCount=1, startTime=1700000000, steps=603 (5B 02 00 00),
        // distance=457m (C9 01 00 00), calories=18768 cal (50 49 00 00), duration=408s (98 01 00 00)
        val sportPacket = (
            "01 00 01 " +
                "00 F1 53 65 5B 02 00 00 C9 01 00 00 50 49 00 00 98 01 00 00"
            ).hexToBytes()
        val sportList = parseSportPacket(sportPacket)
        assertEquals(1, sportList.size)
        assertEquals(603L, sportList[0].steps)
        assertEquals(457L, sportList[0].distanceMeters)
        assertEquals(18768L, sportList[0].caloriesCal)
        assertEquals(Duration.ofSeconds(408), sportList[0].duration)

        // SLEEP(6): 3-byte header (blockCount=2) + two 76-byte fixed blocks
        val sleepBytes = ByteArray(3 + 76 * 2)
        sleepBytes[0] = 2
        sleepBytes[1] = 0
        sleepBytes[2] = 2 // 2 blocks
        // Block 0: itemsInBlock=2 (START at 1700000000, DEEP at 1700001800) + garbage in slot 2 that must be ignored
        sleepBytes[3] = 2
        sleepBytes[4] = SleepStage.START.toByte()
        sleepBytes.putU32le(5, 1700000000L)
        sleepBytes[9] = SleepStage.DEEP.toByte()
        sleepBytes.putU32le(10, 1700001800L)
        sleepBytes[14] = SleepStage.WAKEUP.toByte()
        sleepBytes.putU32le(15, 1700009999L) // slot 2 >= itemsInBlock(2) -> ignored
        // Block 1 at offset 3 + 76 = 79: itemsInBlock=1 (WAKEUP at 1700010000)
        sleepBytes[79] = 1
        sleepBytes[80] = SleepStage.WAKEUP.toByte()
        sleepBytes.putU32le(81, 1700010000L)

        val sleepEvents = parseSleepPacket(sleepBytes)
        assertEquals(3, sleepEvents.size)
        assertEquals(SleepStage.START, sleepEvents[0].stage)
        assertEquals(Instant.ofEpochSecond(1700000000L), sleepEvents[0].timestamp)
        assertEquals(SleepStage.DEEP, sleepEvents[1].stage)
        assertEquals(Instant.ofEpochSecond(1700001800L), sleepEvents[1].timestamp)
        assertEquals(SleepStage.WAKEUP, sleepEvents[2].stage)
        assertEquals(Instant.ofEpochSecond(1700010000L), sleepEvents[2].timestamp)
        assertEquals(0, parseSleepPacket("00 00 00".hexToBytes()).size)

        // Sync request encoders
        assertEquals(DataType.REAL_SPORT, encodeSportSyncRequest(0xE3)[0].u8(5))
        assertEquals(DataType.HISTORY_SPORT, encodeHistorySportRequest(0xE3)[0].u8(5))
        assertEquals(DataType.HISTORY_HEART, encodeHistoryHeartRequest(0xE3)[0].u8(5))
        assertEquals(DataType.HISTORY_O2, encodeHistorySpo2Request(0xE3)[0].u8(5))
        assertEquals(DataType.ALARM, encodeAlarmListRequest(0xE3)[0].u8(5))
        assertEquals(DataType.HISTORY_TEMP, encodeHistoryTempRequest(0xE3)[0].u8(5))
    }

    @Test
    fun `encodeAlarmList and parseAlarmList round-trip verified K6 alarm format`() {
        val alarms = listOf(
            AlarmItem(hour = 7, minute = 30, repeatMask = AlarmRepeat.WEEKDAYS, enabled = true),
            AlarmItem(hour = 22, minute = 0, repeatMask = 0, enabled = false),
        )
        val bytes = encodeAlarmList(alarms)
        // count=2, item0=[00 BE 07 1E 01], item1=[00 7F 16 00 00]
        assertEquals("02 00 BE 07 1E 01 00 7F 16 00 00", bytes.toHexString())

        val decoded = parseAlarmList(bytes)
        assertEquals(2, decoded.size)
        assertEquals(AlarmItem(7, 30, AlarmRepeat.WEEKDAYS, true), decoded[0])
        assertEquals(AlarmItem(22, 0, AlarmRepeat.NO_REPEAT, false), decoded[1])

        assertTrue(parseAlarmList(ByteArray(0)).isEmpty())
        assertTrue(parseAlarmList("00".hexToBytes()).isEmpty())
        // Truncated second item is safely skipped
        assertEquals(1, parseAlarmList("02 00 FF 08 00 01 00 FF".hexToBytes()).size)
    }

    @Test
    fun `encodeUserInfo and encodeUnitSetting match verified K6 layouts`() {
        val userBytes = encodeUserInfo(userId = 1, sex = 0, age = 30, heightCm = 175, weightKg = 70)
        // userId=1 LE (01 00 00 00), sex=0, age=30 (1E), height=175 (AF), weight=70 (46), reserved=00
        assertEquals("01 00 00 00 00 1E AF 46 00", userBytes.toHexString())

        val metric = UnitSettings(weightUnit = 0, distanceUnit = 0, tempUnit = 0)
        assertEquals("00 00 00 00 00 00 00 00", encodeUnitSetting(metric).toHexString())
        assertEquals(metric, parseUnitSetting(encodeUnitSetting(metric)))

        val imperial = UnitSettings(weightUnit = 1, distanceUnit = 1, tempUnit = 1)
        assertEquals("11 01 00 00 00 00 00 00", encodeUnitSetting(imperial).toHexString())
        assertEquals(imperial, parseUnitSetting(encodeUnitSetting(imperial)))

        val mixed = UnitSettings(weightUnit = 0, distanceUnit = 1, tempUnit = 1)
        assertEquals("10 01 00 00 00 00 00 00", encodeUnitSetting(mixed).toHexString())
        assertEquals(mixed, parseUnitSetting(encodeUnitSetting(mixed)))

        assertNull(parseUnitSetting(byteArrayOf(0x00)))
    }

    @Test
    fun `encodeRealTempSwitch and parseTempPacket match K6 temperature format`() {
        assertEquals("01", encodeRealTempSwitch(true).toHexString())
        assertEquals("00", encodeRealTempSwitch(false).toHexString())

        // 3-byte header [02 00 02] + 2 records of 8B:
        // rec0: epoch=1700000000 (0x6553F100 -> 00 F1 53 65), temp=365 (0x016D -> 6D 01 -> 36.5°C), pad=00 00
        // rec1: epoch=1700000060 (0x6553F13C -> 3C F1 53 65), temp=254 (0x00FE -> FE 00 -> 25.4°C), pad=00 00
        val packet = "02 00 02 00 F1 53 65 6D 01 00 00 3C F1 53 65 FE 00 00 00".hexToBytes()
        val samples = parseTempPacket(packet)
        assertEquals(2, samples.size)
        assertEquals(Instant.ofEpochSecond(1_700_000_000L), samples[0].timestamp)
        assertEquals(36.5f, samples[0].tempCelsius, 0.01f)
        assertEquals(Instant.ofEpochSecond(1_700_000_060L), samples[1].timestamp)
        assertEquals(25.4f, samples[1].tempCelsius, 0.01f)

        // Single record with declaredCount=0 falls back to availableCount
        val singlePacket = "01 00 00 00 F1 53 65 5B 01 00 00".hexToBytes()
        val single = parseTempPacket(singlePacket)
        assertEquals(1, single.size)
        assertEquals(34.7f, single[0].tempCelsius, 0.01f)

        assertTrue(parseTempPacket("00 00 00".hexToBytes()).isEmpty())
        assertTrue(parseRealTempEndFlag("00".hexToBytes()))
        assertTrue(parseRealTempEndFlag("00 00".hexToBytes()))
        assertFalse(parseRealTempEndFlag("01 24".hexToBytes()))
        assertFalse(parseRealTempEndFlag(ByteArray(0)))
    }

    @Test
    fun `parseFunctionControl decodes real ring capability bitmap 22 10 F1 00`() {
        val caps = parseFunctionControl("22 10 F1 00".hexToBytes())
        assertNotNull(caps)
        assertFalse(caps!!.hasBp)
        assertTrue(caps.hasO2)
        assertFalse(caps.hasEcg)
        assertFalse(caps.has24hSleep)
        assertTrue(caps.hasHrMeasureButton)
        assertTrue(caps.hasGesture)
        assertTrue(caps.hasHrv)
        assertTrue(caps.hasTemperature)
        assertTrue(caps.hasO2AutoSwitch)
        assertFalse(caps.hasNotify)
        assertFalse(caps.isTouchScreen)
        assertFalse(caps.hasIncomingCall)

        assertNull(parseFunctionControl("22 10 F1".hexToBytes()))
    }

    @Test
    fun `parseDlogWearEvents decodes real ring 0x09 wear transitions and skips other DLOG records`() {
        val offWrist = parseDlogWearEvents("01 00 01 09 00 50 98 1F 6B 00 00".hexToBytes())
        assertEquals(1, offWrist.size)
        assertFalse(offWrist[0].worn)
        assertEquals(Instant.ofEpochSecond(0x6B1F9850L), offWrist[0].timestamp)

        val worn = parseDlogWearEvents("01 00 01 09 01 69 98 1F 6B 00 00".hexToBytes())
        assertEquals(1, worn.size)
        assertTrue(worn[0].worn)
        assertEquals(Instant.ofEpochSecond(0x6B1F9869L), worn[0].timestamp)

        // Real multi-record packet containing 0x09 (wear off) + 0x05 (other event)
        val batch = parseDlogWearEvents(
            "02 00 02 09 00 A1 97 1F 6B 00 00 05 03 A1 97 1F 6B 00 00".hexToBytes(),
        )
        assertEquals(1, batch.size)
        assertFalse(batch[0].worn)
        assertEquals(Instant.ofEpochSecond(0x6B1F97A1L), batch[0].timestamp)

        assertTrue(parseDlogWearEvents("00 00 00".hexToBytes()).isEmpty())
    }

    @Test
    fun `encodeMotionGameSwitch and parseMotionData match OEM Z-X-Y signed 16-bit LE layout`() {
        assertEquals("01", encodeMotionGameSwitch(true).toHexString())
        assertEquals("00", encodeMotionGameSwitch(false).toHexString())

        // z = +1024 (0x0400 -> 00 04), x = -512 (0xFE00 -> 00 FE), y = +256 (0x0100 -> 00 01)
        val sample = parseMotionData("00 04 00 FE 00 01".hexToBytes())
        assertNotNull(sample)
        assertEquals(-512, sample!!.x)
        assertEquals(256, sample.y)
        assertEquals(1024, sample.z)

        // Negative Z (-1 = FF FF), zero X (00 00), negative Y (-1000 = 18 FC)
        val neg = parseMotionData("FF FF 00 00 18 FC".hexToBytes())
        assertNotNull(neg)
        assertEquals(0, neg!!.x)
        assertEquals(-1000, neg.y)
        assertEquals(-1, neg.z)

        assertNull(parseMotionData("00 04 00 FE 00".hexToBytes()))
    }

    @Test
    fun `parseHeartAutoSwitch and encodeHeartAutoSwitch match captured ring payload 01 00 1E 00 00 00 00 00`() {
        val captured = parseHeartAutoSwitch("01 00 1E 00 00 00 00 00".hexToBytes())
        assertNotNull(captured)
        assertTrue(captured!!.hrEnabled)
        assertFalse(captured.hr24hEnabled)
        assertEquals(30, captured.intervalMinutes)
        assertFalse(captured.spo2Enabled)

        for (interval in listOf(5, 10, 15, 30, 60)) {
            val cfg = AutoMonitorConfig(hrEnabled = true, hr24hEnabled = false, intervalMinutes = interval, spo2Enabled = true)
            val encoded = encodeHeartAutoSwitch(cfg)
            assertEquals(8, encoded.size)
            assertEquals(cfg, parseHeartAutoSwitch(encoded))
        }
        assertNull(parseHeartAutoSwitch("01 00 1E".hexToBytes()))
    }

    @Test
    fun `HRV request, real switch, and 3+5N history packet decoding work cleanly`() {
        val req = encodeHistoryHrvRequest(devType = 0xE3)
        assertEquals(1, req.size)
        assertEquals(DataType.HISTORY_HRV, req[0][5].toInt() and 0xFF)
        assertEquals("01", encodeRealHrvSwitch(true).toHexString())
        assertEquals("00", encodeRealHrvSwitch(false).toHexString())

        // 3-byte header [02 00 02] + 2 records of 5B:
        // rec0: epoch=1700000000 (00 F1 53 65), hrv=52 (0x34)
        // rec1: epoch=1700001800 (08 F8 53 65), hrv=64 (0x40)
        val packet = "02 00 02 00 F1 53 65 34 08 F8 53 65 40".hexToBytes()
        val samples = parseHistoryHrvPacket(packet)
        assertEquals(2, samples.size)
        assertEquals(Instant.ofEpochSecond(1_700_000_000L), samples[0].timestamp)
        assertEquals(52, samples[0].hrv)
        assertEquals(Instant.ofEpochSecond(1_700_001_800L), samples[1].timestamp)
        assertEquals(64, samples[1].hrv)

        assertEquals(64, parseRealHrvValue(packet))
        assertEquals(58, parseRealHrvValue("01 3A".hexToBytes()))
        assertNull(parseRealHrvValue("00 3A".hexToBytes()))
        assertTrue(parseHistoryHrvPacket("00 00 00".hexToBytes()).isEmpty())
    }
}
