package com.luckring.self.service

import com.luckring.self.ble.BleConnectionState
import com.luckring.self.domain.WearState

data class KeepAliveNotificationContent(
    val title: String,
    val text: String,
)

/** Pure formatter for the ongoing keep-alive status bar notification. */
object KeepAliveNotificationFormatter {

    fun format(
        connectionState: BleConnectionState,
        batteryLevel: Int?,
        chargingStatus: Int?,
        wearState: WearState,
        todaySteps: Int,
        lastSyncTimeText: String?,
    ): KeepAliveNotificationContent {
        val title = when (connectionState) {
            BleConnectionState.CONNECTED -> {
                val batPart = when {
                    batteryLevel == null -> "已连接"
                    chargingStatus != null && chargingStatus != 0 -> "已连接 · 电量 ${batteryLevel}%（充电中）"
                    else -> "已连接 · 电量 ${batteryLevel}%"
                }
                "LuckRing · $batPart"
            }
            BleConnectionState.CONNECTING,
            BleConnectionState.FAKE_CONNECTING,
            -> "LuckRing · 连接中..."
            BleConnectionState.DISCONNECTED -> "LuckRing · 未连接"
        }

        val statusPart = when (connectionState) {
            BleConnectionState.CONNECTED -> when (wearState) {
                WearState.WORN -> "佩戴中"
                WearState.OFF_CHARGING -> "未佩戴（充电中）"
                WearState.OFF_WRIST -> "已摘下"
                WearState.UNKNOWN -> "佩戴待确认"
            }
            BleConnectionState.CONNECTING,
            BleConnectionState.FAKE_CONNECTING,
            -> "正在重连戒指"
            BleConnectionState.DISCONNECTED -> "后台保活等待重连"
        }

        val parts = mutableListOf(statusPart, "今日 $todaySteps 步")
        if (!lastSyncTimeText.isNullOrBlank()) {
            parts.add("同步于 $lastSyncTimeText")
        }
        return KeepAliveNotificationContent(
            title = title,
            text = parts.joinToString(" · "),
        )
    }
}
