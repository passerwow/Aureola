package com.luckring.self.service

import com.luckring.self.ble.BleConnectionState
import com.luckring.self.domain.WearState
import org.junit.Assert.assertEquals
import org.junit.Test

class KeepAliveNotificationFormatterTest {

    @Test
    fun `formats connected worn state with battery steps and sync time`() {
        val content = KeepAliveNotificationFormatter.format(
            connectionState = BleConnectionState.CONNECTED,
            batteryLevel = 86,
            chargingStatus = 0,
            wearState = WearState.WORN,
            todaySteps = 4216,
            lastSyncTimeText = "15:30",
        )
        assertEquals("LuckRing · 已连接 · 电量 86%", content.title)
        assertEquals("佩戴中 · 今日 4216 步 · 同步于 15:30", content.text)
    }

    @Test
    fun `formats charging and off-wrist states clearly`() {
        val charging = KeepAliveNotificationFormatter.format(
            connectionState = BleConnectionState.CONNECTED,
            batteryLevel = 95,
            chargingStatus = 1,
            wearState = WearState.OFF_CHARGING,
            todaySteps = 1200,
            lastSyncTimeText = null,
        )
        assertEquals("LuckRing · 已连接 · 电量 95%（充电中）", charging.title)
        assertEquals("未佩戴（充电中） · 今日 1200 步", charging.text)

        val offWrist = KeepAliveNotificationFormatter.format(
            connectionState = BleConnectionState.CONNECTED,
            batteryLevel = null,
            chargingStatus = null,
            wearState = WearState.OFF_WRIST,
            todaySteps = 0,
            lastSyncTimeText = "",
        )
        assertEquals("LuckRing · 已连接", offWrist.title)
        assertEquals("已摘下 · 今日 0 步", offWrist.text)
    }

    @Test
    fun `formats connecting and disconnected states`() {
        val connecting = KeepAliveNotificationFormatter.format(
            connectionState = BleConnectionState.CONNECTING,
            batteryLevel = 80,
            chargingStatus = 0,
            wearState = WearState.WORN,
            todaySteps = 300,
            lastSyncTimeText = null,
        )
        assertEquals("LuckRing · 连接中...", connecting.title)
        assertEquals("正在重连戒指 · 今日 300 步", connecting.text)

        val disconnected = KeepAliveNotificationFormatter.format(
            connectionState = BleConnectionState.DISCONNECTED,
            batteryLevel = null,
            chargingStatus = null,
            wearState = WearState.UNKNOWN,
            todaySteps = 500,
            lastSyncTimeText = "14:00",
        )
        assertEquals("LuckRing · 未连接", disconnected.title)
        assertEquals("后台保活等待重连 · 今日 500 步 · 同步于 14:00", disconnected.text)
    }
}
