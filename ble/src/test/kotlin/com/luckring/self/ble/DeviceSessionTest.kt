package com.luckring.self.ble

import com.luckring.self.protocol.Cmd
import com.luckring.self.protocol.DataType
import com.luckring.self.protocol.SleepStage
import com.luckring.self.protocol.encode
import com.luckring.self.protocol.hexToBytes
import com.luckring.self.protocol.putU32le
import com.luckring.self.protocol.u8
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceSessionTest {

    private class FakeBleCentral : BleCentral {
        override val connectionState = MutableStateFlow(BleConnectionState.DISCONNECTED)
        override val scannedDevices = MutableStateFlow<List<ScannedRing>>(emptyList())
        private val _incoming = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
        override val incomingPackets: SharedFlow<ByteArray> = _incoming

        val writtenPackets = ArrayList<ByteArray>()
        val connectedMacs = ArrayList<String>()
        var disconnectCount = 0

        override fun startScan() = Unit
        override fun stopScan() = Unit

        override fun connect(mac: String, autoConnect: Boolean) {
            connectedMacs.add(mac)
            connectionState.value = BleConnectionState.CONNECTING
        }

        override fun disconnect() {
            disconnectCount++
            connectionState.value = BleConnectionState.DISCONNECTED
        }

        override suspend fun writePacket(packet: ByteArray): Boolean {
            writtenPackets.add(packet)
            return true
        }

        fun emitIncoming(packet: ByteArray) {
            _incoming.tryEmit(packet)
        }
    }

    @Test
    fun `handshake requests DEVINFO, promotes to CONNECTED, auto-ACKs, and parses battery, HR, SpO2`() = runTest {
        val fake = FakeBleCentral()
        val session = DeviceSession(
            central = fake,
            scope = backgroundScope,
            clockMs = { testScheduler.currentTime },
            sleeper = { delay(it) },
        )

        session.connect("AA:BB:CC:DD:EE:FF", devType = 1)
        fake.connectionState.value = BleConnectionState.FAKE_CONNECTING
        runCurrent()

        // Must send DEVINFO(2) request automatically on FAKE_CONNECTING
        assertEquals(1, fake.writtenPackets.size)
        assertEquals(Cmd.SEND_NO_ACK, fake.writtenPackets[0].u8(4))
        assertEquals(DataType.DEVINFO, fake.writtenPackets[0].u8(5))

        // Ring responds with 7-byte DEVINFO (devType=0xE3, items=12, customerId = (2<<8)+16 = 528)
        val devInfoPackets = encode(
            devType = 0xE3,
            cmd = Cmd.SEND,
            dataType = DataType.DEVINFO,
            payload = "0C 10 02 03 04 05 02".hexToBytes(),
        )
        fake.emitIncoming(devInfoPackets[0])
        // Auto-ACK for DEVINFO + post-connect DEV_SYNC(9) + APP_SYNC(110) + SET_DATA_SWITCH(109=1) + APP_OPENING(165=1)
        advanceTimeBy(MIN_WRITE_INTERVAL_MS * 10)
        runCurrent()
        assertEquals(BleConnectionState.CONNECTED, session.connectionState.value)
        assertEquals("528.2.3.4.5", session.devInfo.value?.softwareVersion)
        assertTrue(fake.writtenPackets.any { it.u8(4) == Cmd.ACK_WIRE && it.u8(5) == DataType.DEVINFO && it.u8(10) == 1 })
        assertTrue(fake.writtenPackets.any { it.u8(1) == 0xE3 && it.u8(4) == Cmd.SEND_NO_ACK && it.u8(5) == DataType.DEV_SYNC })
        assertTrue(fake.writtenPackets.any { it.u8(1) == 0xE3 && it.u8(4) == Cmd.SPECIAL_START && it.u8(5) == DataType.APP_SYNC })
        assertTrue(fake.writtenPackets.any { it.u8(1) == 0xE3 && it.u8(4) == Cmd.SPECIAL_START && it.u8(5) == DataType.SET_DATA_SWITCH && it.u8(10) == 1 })
        assertTrue(fake.writtenPackets.any { it.u8(1) == 0xE3 && it.u8(4) == Cmd.SPECIAL_START && it.u8(5) == DataType.APP_OPENING && it.u8(10) == 1 })

        // DEV_SYNC(9) TLV container carrying nested BATTERY_INFO(3) = 88% charging
        val devSyncPackets = encode(
            devType = 0xE3,
            cmd = Cmd.SEND,
            dataType = DataType.DEV_SYNC,
            payload = "06 00 01 05 00 03 58 01".hexToBytes(),
        )
        fake.emitIncoming(devSyncPackets[0])
        advanceTimeBy(MIN_WRITE_INTERVAL_MS)
        runCurrent()
        assertEquals(88, session.battery.value?.level)
        assertEquals(1, session.battery.value?.chargerStatus)

        // Direct Battery (1-byte payload = 82%)
        val batPackets = encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.BATTERY_INFO, payload = "52".hexToBytes())
        fake.emitIncoming(batPackets[0])
        advanceTimeBy(MIN_WRITE_INTERVAL_MS)
        runCurrent()
        assertEquals(82, session.battery.value?.level)

        // Real-time Heart Rate (3-byte header + 5-byte record -> 76 bpm)
        val hrPackets = encode(
            devType = 0xE3,
            cmd = Cmd.SEND,
            dataType = DataType.REAL_HEART,
            payload = "01 00 01 00 F1 53 65 4C".hexToBytes(),
        )
        fake.emitIncoming(hrPackets[0])
        advanceTimeBy(MIN_WRITE_INTERVAL_MS)
        runCurrent()
        assertEquals(76, session.latestHeartBpm.value)

        // Real-time Heart Rate v2 on dataType=24 ([0x01, 0x4E] -> 78 bpm)
        val hrV2Packets = encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.REAL_HR, payload = "01 4E".hexToBytes())
        fake.emitIncoming(hrV2Packets[0])
        advanceTimeBy(MIN_WRITE_INTERVAL_MS)
        runCurrent()
        assertEquals(78, session.latestHeartBpm.value)

        // Real-time SpO2 (3-byte header + 5-byte record -> 98%)
        val o2Packets = encode(
            devType = 0xE3,
            cmd = Cmd.SEND,
            dataType = DataType.REAL_O2,
            payload = "01 00 01 00 F1 53 65 62".hexToBytes(),
        )
        fake.emitIncoming(o2Packets[0])
        advanceTimeBy(MIN_WRITE_INTERVAL_MS)
        runCurrent()
        assertEquals(98, session.latestSpo2.value)

        // MOTION_DATA (144) must NOT send an ACK reply
        val beforeMotionWrites = fake.writtenPackets.size
        val motionPackets = encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.MOTION_DATA, payload = "01 02".hexToBytes())
        fake.emitIncoming(motionPackets[0])
        advanceTimeBy(MIN_WRITE_INTERVAL_MS)
        runCurrent()
        assertEquals(beforeMotionWrites, fake.writtenPackets.size)

        // Start real-time HR pauses heartbeat and sends APP_SPORT(130) stop + SET_DATA_SWITCH(109=1) + REAL_HR(24=1)
        val beforeStartHr = fake.writtenPackets.size
        session.startRealHeart()
        advanceTimeBy(MIN_WRITE_INTERVAL_MS * 4)
        runCurrent()
        val startHrWrites = fake.writtenPackets.drop(beforeStartHr)
        assertTrue(startHrWrites.any { it.u8(5) == DataType.APP_SPORT })
        assertTrue(startHrWrites.any { it.u8(5) == DataType.SET_DATA_SWITCH && it.u8(10) == 1 })
        assertTrue(startHrWrites.any { it.u8(5) == DataType.REAL_HR && it.u8(10) == 1 })

        // Verify heartbeat is paused during measurement (advance 10s -> no SLEEP heartbeat sent)
        val countBeforeWait = fake.writtenPackets.size
        advanceTimeBy(10_000L)
        runCurrent()
        assertEquals(countBeforeWait, fake.writtenPackets.size)

        // HR_CONTROL(21) off-finger/stop updates status and resumes heartbeat
        val ctrlPackets = encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.HR_CONTROL, payload = "10".hexToBytes())
        fake.emitIncoming(ctrlPackets[0])
        advanceTimeBy(MIN_WRITE_INTERVAL_MS)
        runCurrent()
        assertTrue(session.measurementStatus.value.contains("停止"))

        session.close()
    }

    @Test
    fun `reconnects automatically after 3 consecutive heartbeat timeouts`() = runTest {
        val fake = FakeBleCentral()
        val session = DeviceSession(
            central = fake,
            scope = backgroundScope,
            clockMs = { testScheduler.currentTime },
            sleeper = { delay(it) },
        )

        session.connect("AA:BB:CC:DD:EE:FF", devType = 1)
        fake.connectionState.value = BleConnectionState.FAKE_CONNECTING
        runCurrent()

        val devInfoPackets = encode(
            devType = 1,
            cmd = Cmd.SEND,
            dataType = DataType.DEVINFO,
            payload = "06 10 02 03 04 05".hexToBytes(),
        )
        fake.emitIncoming(devInfoPackets[0])
        advanceTimeBy(MIN_WRITE_INTERVAL_MS)
        runCurrent()
        assertEquals(BleConnectionState.CONNECTED, session.connectionState.value)

        // Stay silent for 20s -> 3 consecutive timeouts -> disconnect + 1s delay + reconnect
        advanceTimeBy(20_000L)
        runCurrent()
        assertTrue(fake.disconnectCount >= 1)
        assertEquals(2, fake.connectedMacs.size)
        assertEquals("AA:BB:CC:DD:EE:FF", fake.connectedMacs[1])

        session.close()
    }

    @Test
    fun `unexpected disconnect triggers backoff reconnect and manual disconnect stops it`() = runTest {
        val fake = FakeBleCentral()
        val session = DeviceSession(
            central = fake,
            scope = backgroundScope,
            clockMs = { testScheduler.currentTime },
            sleeper = { delay(it) },
            autoReconnectBackoffMs = listOf(1_000L, 2_000L),
        )

        session.connect("11:22:33:44:55:66", devType = 1)
        assertEquals(1, fake.connectedMacs.size)

        // Simulate unexpected link drop -> 1s backoff -> attempt #1
        fake.connectionState.value = BleConnectionState.DISCONNECTED
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(2, fake.connectedMacs.size)

        // Drop again -> 2s backoff -> attempt #2
        fake.connectionState.value = BleConnectionState.DISCONNECTED
        advanceTimeBy(2_000L)
        runCurrent()
        assertEquals(3, fake.connectedMacs.size)

        // Manual disconnect must stop further auto-reconnects
        session.disconnect()
        advanceTimeBy(10_000L)
        runCurrent()
        assertEquals(3, fake.connectedMacs.size)

        session.close()
    }

    @Test
    fun `incoming SLEEP response refreshes heartbeat and history frames emit typed events`() = runTest {
        val fake = FakeBleCentral()
        val session = DeviceSession(
            central = fake,
            scope = backgroundScope,
            clockMs = { testScheduler.currentTime },
            sleeper = { delay(it) },
        )
        val receivedEvents = ArrayList<RingEvent>()
        val collectJob = backgroundScope.launch {
            session.events.collect { receivedEvents.add(it) }
        }

        session.connect("AA:BB:CC:DD:EE:FF", devType = 1)
        fake.connectionState.value = BleConnectionState.FAKE_CONNECTING
        runCurrent()
        fake.emitIncoming(
            encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.DEVINFO, payload = "06 10 02 03 04 05".hexToBytes())[0],
        )
        advanceTimeBy(MIN_WRITE_INTERVAL_MS * 10)
        runCurrent()

        // Reply with empty SLEEP(6) every 6s for 18s -> must NOT trigger disconnect
        repeat(3) {
            advanceTimeBy(6_000L)
            fake.emitIncoming(encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.SLEEP, payload = "00 00 00".hexToBytes())[0])
            runCurrent()
        }
        assertEquals(0, fake.disconnectCount)

        // Emit REAL_SPORT(4), HISTORY_HEART(8), HISTORY_O2(40), and non-empty SLEEP(6)
        val sportPayload = "01 00 01 00 F1 53 65 5B 02 00 00 C9 01 00 00 50 49 00 00 98 01 00 00".hexToBytes()
        for (p in encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.REAL_SPORT, payload = sportPayload)) {
            fake.emitIncoming(p)
        }
        val hrPayload = "01 00 01 00 F1 53 65 4B".hexToBytes()
        fake.emitIncoming(encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.HISTORY_HEART, payload = hrPayload)[0])
        val o2Payload = "01 00 01 00 F1 53 65 61".hexToBytes()
        fake.emitIncoming(encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.HISTORY_O2, payload = o2Payload)[0])

        val sleepPayload = ByteArray(3 + 76)
        sleepPayload[0] = 1
        sleepPayload[2] = 1
        sleepPayload[3] = 2
        sleepPayload[4] = SleepStage.START.toByte()
        sleepPayload.putU32le(5, 1700000000L)
        sleepPayload[9] = SleepStage.WAKEUP.toByte()
        sleepPayload.putU32le(10, 1700028800L)
        for (p in encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.SLEEP, payload = sleepPayload)) {
            fake.emitIncoming(p)
        }
        runCurrent()

        assertTrue(receivedEvents.any { it is RingEvent.SportReceived && it.records.first().steps == 603L })
        assertTrue(receivedEvents.any { it is RingEvent.HistoryHeartReceived && it.samples.first().bpm == 75 })
        assertTrue(receivedEvents.any { it is RingEvent.HistorySpo2Received && it.samples.first().spo2 == 97 })
        assertTrue(receivedEvents.any { it is RingEvent.SleepReceived && it.events.size == 2 })

        // Send alarms -> writes ALARM(106) and requests read-back(cmd=3, type=106); incoming ALARM emits AlarmsReceived
        val beforeAlarmWrites = fake.writtenPackets.size
        val sampleAlarms = listOf(
            com.luckring.self.protocol.payload.AlarmItem(
                hour = 7,
                minute = 30,
                repeatMask = com.luckring.self.protocol.AlarmRepeat.WEEKDAYS,
                enabled = true,
            ),
        )
        session.sendAlarms(sampleAlarms)
        advanceTimeBy(500L)
        runCurrent()
        val newAlarmWrites = fake.writtenPackets.drop(beforeAlarmWrites)
        assertTrue(newAlarmWrites.any { it.u8(5) == DataType.ALARM && (it.u8(4) and 0x0F) == Cmd.SPECIAL_START })
        assertTrue(newAlarmWrites.any { it.u8(5) == DataType.ALARM && (it.u8(4) and 0x0F) == Cmd.SEND_NO_ACK })

        val alarmReadbackPayload = com.luckring.self.protocol.payload.encodeAlarmList(sampleAlarms)
        fake.emitIncoming(encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.ALARM, payload = alarmReadbackPayload)[0])
        runCurrent()
        assertTrue(receivedEvents.any { it is RingEvent.AlarmsReceived && it.alarms == sampleAlarms })

        collectJob.cancel()
        session.close()
    }

    @Test
    fun `short optical probe auto-stops on valid HR and off-wrist HR_CONTROL, and parses temp and capabilities`() = runTest {
        val fake = FakeBleCentral()
        val session = DeviceSession(
            central = fake,
            scope = backgroundScope,
            clockMs = { testScheduler.currentTime },
            sleeper = { delay(it) },
        )
        val events = mutableListOf<RingEvent>()
        val collectJob = backgroundScope.launch { session.events.collect { events.add(it) } }

        session.connect("AA:BB:CC:DD:EE:FF", devType = 0xE3)
        fake.connectionState.value = BleConnectionState.FAKE_CONNECTING
        runCurrent()
        fake.emitIncoming(encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.DEVINFO, payload = "06 10 02 03 04 05".hexToBytes())[0])
        advanceTimeBy(MIN_WRITE_INTERVAL_MS * 6)
        runCurrent()

        // 1. FUNCTION_CONTROL(22) decodes capabilities
        fake.emitIncoming(encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.FUNCTION_CONTROL, payload = "22 10 F1 00".hexToBytes())[0])
        runCurrent()
        assertEquals(true, session.capabilities.value?.hasTemperature)
        assertEquals(false, session.capabilities.value?.hasNotify)
        assertTrue(events.any { it is RingEvent.FunctionControlReceived })

        // 2. REAL_TEMP(46) parses 8-byte K6_TempStruct record (35.8C = 0x0166 -> 66 01)
        val tempPayload = "01 00 01 00 F1 53 65 66 01 00 00".hexToBytes()
        for (p in encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.REAL_TEMP, payload = tempPayload)) {
            fake.emitIncoming(p)
        }
        runCurrent()
        assertEquals(35.8f, session.latestTempCelsius.value!!, 0.01f)
        assertTrue(events.any { it is RingEvent.RealTempReceived })

        // 3. Short optical probe auto-stops on valid pulse
        val beforeProbeWrites = fake.writtenPackets.size
        session.runShortOpticalWearProbe(timeoutMs = 10_000L)
        advanceTimeBy(500L)
        runCurrent()
        assertTrue(session.opticalProbe.value.running)

        fake.emitIncoming(encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.REAL_HEART, payload = "01 00 01 00 F1 53 65 4E".hexToBytes())[0])
        advanceTimeBy(MIN_WRITE_INTERVAL_MS * 3)
        runCurrent()
        assertEquals(false, session.opticalProbe.value.running)
        assertEquals(BleOpticalProbeOutcome.PULSE_DETECTED, session.opticalProbe.value.outcome)
        assertEquals(78, session.opticalProbe.value.bpm)
        val probeWrites = fake.writtenPackets.drop(beforeProbeWrites)
        assertTrue(probeWrites.any { it.u8(5) == DataType.REAL_HR && it.u8(10) == 0 })

        // 4. Short optical probe auto-stops on HR_CONTROL(state=0) off-wrist and stops active REAL_TEMP first
        session.startRealTemp(autoStopAfterSamples = 0)
        advanceTimeBy(MIN_WRITE_INTERVAL_MS * 4)
        runCurrent()
        val beforeOpticalWrites = fake.writtenPackets.size
        session.runShortOpticalWearProbe(timeoutMs = 10_000L)
        advanceTimeBy(300L)
        runCurrent()
        val opticalStartWrites = fake.writtenPackets.drop(beforeOpticalWrites)
        assertTrue(opticalStartWrites.any { it.u8(5) == DataType.REAL_TEMP && it.u8(10) == 0 })
        fake.emitIncoming(encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.HR_CONTROL, payload = "10".hexToBytes())[0])
        advanceTimeBy(MIN_WRITE_INTERVAL_MS * 2)
        runCurrent()
        assertEquals(false, session.opticalProbe.value.running)
        assertEquals(BleOpticalProbeOutcome.OFF_WRIST_STOPPED, session.opticalProbe.value.outcome)

        // 5. DLOG(250) hardware wear transition events update latestHardwareWear and wearEventHistory
        val dlogOff = "01 00 01 09 00 50 98 1F 6B 00 00".hexToBytes()
        for (p in encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.DLOG, payload = dlogOff)) {
            fake.emitIncoming(p)
        }
        runCurrent()
        assertEquals(false, session.latestHardwareWear.value?.worn)
        val dlogOn = "01 00 01 09 01 69 98 1F 6B 00 00".hexToBytes()
        for (p in encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.DLOG, payload = dlogOn)) {
            fake.emitIncoming(p)
        }
        runCurrent()
        assertEquals(true, session.latestHardwareWear.value?.worn)
        assertEquals(2, session.wearEventHistory.value.size)
        assertTrue(events.any { it is RingEvent.DlogWearEventsReceived })

        // 6. startRealTemp(autoStopAfterSamples = 2) auto-stops after 2 readings
        val beforeAutoTempWrites = fake.writtenPackets.size
        session.startRealTemp(autoStopAfterSamples = 2)
        advanceTimeBy(MIN_WRITE_INTERVAL_MS * 4)
        runCurrent()
        repeat(2) {
            for (p in encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.REAL_TEMP, payload = tempPayload)) {
                fake.emitIncoming(p)
            }
            advanceTimeBy(MIN_WRITE_INTERVAL_MS * 2)
            runCurrent()
        }
        val autoTempWrites = fake.writtenPackets.drop(beforeAutoTempWrites)
        assertTrue(autoTempWrites.any { it.u8(5) == DataType.REAL_TEMP && it.u8(10) == 0 })

        // 7. 3-axis G-sensor stream: startMotionStream(143=1) -> incoming MOTION_DATA(144) emits LiveMotionSample with zero ACK -> stopMotionStream(143=0)
        val receivedMotion = mutableListOf<LiveMotionSample>()
        val motionCollectJob = backgroundScope.launch { session.motionSamples.collect { receivedMotion.add(it) } }
        val beforeMotionStart = fake.writtenPackets.size
        session.startMotionStream()
        advanceTimeBy(MIN_WRITE_INTERVAL_MS * 3)
        runCurrent()
        assertTrue(session.motionStreaming.value)
        assertTrue(fake.writtenPackets.drop(beforeMotionStart).any { it.u8(5) == DataType.MOTION_GAME && it.u8(10) == 1 })

        val writesBeforeMotionRx = fake.writtenPackets.size
        // z=+1024 (00 04), x=-512 (00 FE), y=+256 (00 01)
        fake.emitIncoming(encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.MOTION_DATA, payload = "00 04 00 FE 00 01".hexToBytes())[0])
        advanceTimeBy(MIN_WRITE_INTERVAL_MS)
        runCurrent()
        assertEquals(writesBeforeMotionRx, fake.writtenPackets.size)
        assertEquals(1, session.motionPacketCount.value)
        assertEquals(1, receivedMotion.size)
        assertEquals(-512, receivedMotion[0].x)
        assertEquals(256, receivedMotion[0].y)
        assertEquals(1024, receivedMotion[0].z)

        val beforeMotionStop = fake.writtenPackets.size
        session.stopMotionStream()
        advanceTimeBy(MIN_WRITE_INTERVAL_MS * 2)
        runCurrent()
        assertEquals(false, session.motionStreaming.value)
        assertTrue(fake.writtenPackets.drop(beforeMotionStop).any { it.u8(5) == DataType.MOTION_GAME && it.u8(10) == 0 })

        motionCollectJob.cancel()
        collectJob.cancel()
        session.close()
    }

    @Test
    fun `auto monitor config write triggers readback and HRV history and real frames dispatch`() = runTest {
        val fake = FakeBleCentral()
        val session = DeviceSession(
            central = fake,
            scope = backgroundScope,
            clockMs = { testScheduler.currentTime },
            sleeper = { delay(it) },
        )
        val events = mutableListOf<RingEvent>()
        val collectJob = backgroundScope.launch { session.events.collect { events.add(it) } }

        session.connect("AA:BB:CC:DD:EE:FF", devType = 0xE3)
        fake.connectionState.value = BleConnectionState.FAKE_CONNECTING
        runCurrent()
        fake.emitIncoming(
            encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.DEVINFO, payload = "06 10 02 03 04 05".hexToBytes())[0],
        )
        advanceTimeBy(MIN_WRITE_INTERVAL_MS * 10)
        runCurrent()

        // 1. Incoming HEART_AUTO_SWITCH(128) updates StateFlow
        fake.emitIncoming(
            encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.HEART_AUTO_SWITCH, payload = "01 00 1E 00 00 00 00 00".hexToBytes())[0],
        )
        runCurrent()
        assertEquals(30, session.autoMonitorConfig.value?.intervalMinutes)
        assertEquals(true, session.autoMonitorConfig.value?.hrEnabled)

        // 2. setAutoMonitorConfig writes type=128 and requests DEV_SYNC(9) read-back
        val beforeAuto = fake.writtenPackets.size
        session.setAutoMonitorConfig(
            com.luckring.self.protocol.payload.AutoMonitorConfig(
                hrEnabled = true,
                intervalMinutes = 10,
                spo2Enabled = true,
            ),
        )
        advanceTimeBy(600L)
        runCurrent()
        val autoWrites = fake.writtenPackets.drop(beforeAuto)
        assertTrue(autoWrites.any { it.u8(5) == DataType.HEART_AUTO_SWITCH && it.u8(12) == 10 && it.u8(13) == 1 })
        assertTrue(autoWrites.any { it.u8(5) == DataType.DEV_SYNC && (it.u8(4) and 0x0F) == Cmd.SEND_NO_ACK })

        // 3. HISTORY_HRV(42) and REAL_HRV(45)
        val hrvPacket = "01 00 01 00 F1 53 65 38".hexToBytes()
        fake.emitIncoming(encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.HISTORY_HRV, payload = hrvPacket)[0])
        fake.emitIncoming(encode(devType = 0xE3, cmd = Cmd.SEND, dataType = DataType.REAL_HRV, payload = "01 42".hexToBytes())[0])
        runCurrent()
        assertTrue(events.any { it is RingEvent.HistoryHrvReceived && it.samples.first().hrv == 56 })
        assertEquals(66, session.latestHrvMs.value)

        collectJob.cancel()
        session.close()
    }
}
