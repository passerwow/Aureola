package com.luckring.self.protocol

/**
 * Protocol framing and device constants verified against LuckRing 2.0.2 (CEProtocolB).
 * All numeric values must stay strictly aligned with firmware expectations.
 */
object ProtocolConstants {
    const val SERVICE_UUID: String = "0000f618-0000-1000-8000-00805f9b34fb"
    const val CCCD_UUID: String = "00002902-0000-1000-8000-00805f9b34fb"

    const val PACKET_SIZE: Int = 20
    const val HEAD_LEN: Int = 10
    const val FIRST_PAYLOAD_CAPACITY: Int = 10
    const val CONT_PAYLOAD_CAPACITY: Int = 19
    const val CONT_HEADER_LEN: Int = 1
    const val HEAD_PACKET_MARKER: Int = 0
    const val MAX_DATA_LEN: Int = 0xFFFF

    const val MAX_NORMAL_PAGES: Int = 255
    const val LARGE_CONT_INDEX_THRESHOLD: Int = 254
    const val LARGE_CONT_INDEX_MID: Int = 0xFE
    const val LARGE_CONT_INDEX_LAST: Int = 0xFF

    const val BYTE_MASK: Int = 0xFF
    const val CMD_LOW_NIBBLE_MASK: Int = 0x0F

    const val CRC16_INIT: Int = 0xFFFF
    const val CRC16_POLY: Int = 0xA001

    const val CALORIES_PER_KCAL: Double = 1000.0

    const val DEVINFO_MIN_LEN: Int = 6
    const val DEVINFO_EXTENDED_LEN: Int = 7
    const val DEVINFO_EXTENDED_ITEMS: Int = 12
    const val BATTERY_MIN_LEN: Int = 2
    const val BATTERY_WITH_MAC_LEN: Int = 8
    const val HEART_HISTORY_ITEM_LEN: Int = 5
    const val SLEEP_SEGMENT_ITEM_LEN: Int = 5
    const val SPORT_RECORD_ITEM_LEN: Int = 20
    const val TIME_SYNC_LEN: Int = 9
    const val APP_SPORT_LEN: Int = 10
    const val HISTORY_RANGE_LEN: Int = 8
    const val ALARM_PAYLOAD_LEN: Int = 5
    const val USER_INFO_LEN: Int = 9
    const val UNIT_SETTING_LEN: Int = 8
    const val PACKET_LIST_HEADER_LEN: Int = 3
    const val SLEEP_BLOCK_SLOTS: Int = 15
    const val SLEEP_BLOCK_BYTES: Int = 76
    const val TEMP_ITEM_LEN: Int = 8
    const val FUNCTION_CONTROL_MIN_LEN: Int = 4
    const val DLOG_ITEM_LEN: Int = 8
    const val DLOG_EVENT_WEAR: Int = 0x09
    const val MOTION_DATA_LEN: Int = 6
    const val HEART_AUTO_SWITCH_LEN: Int = 8
    const val HRV_HISTORY_ITEM_LEN: Int = 5
}

object Cmd {
    const val NULL: Int = 0
    const val SPECIAL_START: Int = 1
    const val SEND: Int = 2
    const val SEND_NO_ACK: Int = 3

    /** Wire cmd=4 is used for both requests and ACK packets (E4, CEProtocolB:66,171). */
    const val REQUEST: Int = 4
    const val ACK_WIRE: Int = 4
    const val ACK_LEGACY: Int = 5
    const val SPECIAL_END: Int = 250

    /** Internal marker assigned when an incoming wire ACK (cmd=4) is decoded (CEProtocolB:69). */
    const val INTERNAL_ACK: Int = -99

    /** Internal marker indicating a decoded data frame requires an ACK reply (CEProtocolB:89). */
    const val APP_ACK: Int = -10001

    /** Internal marker for dataType=144 (MOTION_DATA), which skips ACK replies (CEProtocolB:91). */
    const val APP_NO_ACK: Int = -10002
}

object AckCode {
    // Wire status bytes in ACK packet offset 10 (CEProtocolB:134-146, 175-179)
    const val WIRE_SUCCESS: Byte = 1
    const val WIRE_WRONG: Byte = 2
    const val WIRE_CRC_WRONG: Byte = 3
    const val WIRE_OVER: Byte = 4

    // Internal mapped ACK codes matching CEBC.AckApp
    const val NULL: Byte = -100
    const val SUCCESS: Byte = -101
    const val WRONG: Byte = -102
    const val CRC_WRONG: Byte = -103
    const val OVER: Byte = -104
}

/** Complete dataType table from Chapter 10 (must match firmware exactly). */
object DataType {
    const val DEVINFO: Int = 2
    const val BATTERY_INFO: Int = 3
    const val REAL_SPORT: Int = 4
    const val HISTORY_SPORT: Int = 5
    const val SLEEP: Int = 6
    const val REAL_HEART: Int = 7
    const val HISTORY_HEART: Int = 8
    const val DEV_SYNC: Int = 9
    const val MIX_SPORT: Int = 10
    const val FIND_PHONE: Int = 11
    const val BLE_PAIR_STATUS: Int = 12
    const val USER_CHANGE: Int = 13
    const val MUSIC_CONTROL: Int = 14
    const val CALL_CONTROL_TO_APP: Int = 15
    const val GSENSOR_TEST_DATA: Int = 16
    const val EXERCISE_HEART: Int = 17
    const val REAL_BP: Int = 18
    const val REAL_ECG: Int = 19
    const val REAL_O2: Int = 20
    const val HR_CONTROL: Int = 21
    const val FUNCTION_CONTROL: Int = 22
    const val HARDWARE_INFO: Int = 23
    const val REAL_HR: Int = 24
    const val BTEDR_ADDR: Int = 25
    const val QR_CODE_INFO: Int = 26
    const val QR_CODE_DEL: Int = 27
    const val QR_CODE_CLEAR: Int = 28
    const val PHONE_RESOLUTION: Int = 29
    const val SMS_REPLY: Int = 30
    const val ALIPAY_RAW_DATA: Int = 31
    const val HISTORY_O2: Int = 40
    const val HISTORY_BP: Int = 41
    const val HISTORY_HRV: Int = 42
    const val SLEEP_MONITOR: Int = 43
    const val GESTURE_CONFIG: Int = 44
    const val REAL_HRV: Int = 45
    const val REAL_TEMP: Int = 46
    const val HISTORY_TEMP: Int = 47
    const val SET_VALUABLE_ASSISTANT: Int = 48
    const val SPORT_NEW_DATA_REAL: Int = 50
    const val SPORT_NEW_DATA_RECORD: Int = 51
    const val BODY_RECOVERY_DATA: Int = 52
    const val BODY_RECOVERY_DATA_RECORD: Int = 53
    const val BLE_NAME: Int = 54
    const val TOUCH_CONTROL: Int = 59
    const val NOUSE: Int = 60
    const val SPORT_ITEM_SET: Int = 61
    const val SET_HEART_MAX: Int = 62
    const val EXERCISE_CMD: Int = 63
    const val REMINDER_EVENT: Int = 63
    const val EXERCISE_STATUS: Int = 64
    const val SWIM_SETTING: Int = 66
    const val GPS_ARGUMENT: Int = 67
    const val TEST_GPS_CMD: Int = 68
    const val APP_BOND: Int = 69
    const val PAIR_START: Int = 70
    const val TEST_GPS_DATA: Int = 71
    const val SETTING: Int = 72
    const val HISTORY_GPS: Int = 73
    const val USERINFO: Int = 102
    const val LANGUAGE_SETTING: Int = 103
    const val TIME: Int = 104
    const val WEATHER: Int = 105
    const val ALARM: Int = 106
    const val MESSAGE_NOTICE: Int = 107
    const val APP_CLOSE: Int = 108
    const val SET_DATA_SWITCH: Int = 109
    const val APP_SYNC: Int = 110
    const val SET_TARGET: Int = 111
    const val OPEN_BLE_PAIR: Int = 112
    const val MUSIC_CONTENT: Int = 113
    const val SITTING_REMIND: Int = 114
    const val FORGET_DISTURB: Int = 115
    const val PHOTOGRAPH_ONOFF: Int = 116
    const val CALL_CONTROL_TO_DEV: Int = 117
    const val RESET: Int = 118
    const val SHUTDOWN: Int = 119
    const val PAIR_FINISH: Int = 120
    const val UNIT_SETTING: Int = 121
    const val CALL_ALARM: Int = 122
    const val MESSAGE_ALARM: Int = 123
    const val MESSAGE_DISPLAY: Int = 124
    const val TARGET_ALARM: Int = 125
    const val DRINK_ALARM: Int = 126
    const val HAND_RISE_SWITCH: Int = 127
    const val HEART_AUTO_SWITCH: Int = 128
    const val WATCH_SETTING: Int = 129
    const val APP_SPORT: Int = 130
    const val WATCH_FACE_SYNC: Int = 131
    const val WATCH_FACE_INFO: Int = 132
    const val WOMAN_STAGE_INFO: Int = 133
    const val WATCH_FACE_START: Int = 134
    const val CONTACT_ADD: Int = 135
    const val CONTACT_DELETE: Int = 136
    const val CONTACT_CLEAN: Int = 137
    const val CONTACT_SYNC: Int = 138
    const val REAL_TIME_WEATHER: Int = 139
    const val WATCHFACE_PHOTO_DEL: Int = 140
    const val POWER_LOGO_DEL: Int = 141
    const val TEST_TOOL: Int = 142
    const val MOTION_GAME: Int = 143
    const val MOTION_DATA: Int = 144
    const val SET_LEFT_RIGHT_HAND: Int = 157
    const val SET_LIGHTEN: Int = 158
    const val UNBIND: Int = 159
    const val NIGHT_MODE: Int = 160
    const val SCREEN_BRIGHTNESS: Int = 161
    const val COUNTER: Int = 163
    const val DRUG_USE_ALARM: Int = 164
    const val APP_OPENING: Int = 165
    const val NEW_ALARM_DATA: Int = 166
    const val NEW_ALARM_REMINDER: Int = 167
    const val NEW_ALARM_COMMAND: Int = 168
    const val NEW_ALARM_SETTING: Int = 169
    const val VIBRATE_CMD: Int = 170
    const val MUSLIM_PRAYER_ALARM: Int = 172
    const val MUSLIM_PRAYER_ALARM_REMINDER: Int = 173
    const val OTA_STATUS: Int = 201
    const val OTA_DATA: Int = 202
    const val TEST_DEBUG: Int = 203
    const val CLEAN_DATA: Int = 207
    const val AGING_MODE: Int = 209
    const val DLOG: Int = 250
    const val SAR: Int = 253
    const val ALLOW_WATCH: Int = -200
    const val OTA_PROGRESS: Int = -100
}

object SleepStage {
    const val NONE: Int = 0
    const val START: Int = 1
    const val DEEP: Int = 2
    const val LIGHT: Int = 3
    const val WAKEUP: Int = 4
    const val MOVEMENT: Int = 5
}

object HeartMode {
    const val AUTO_REAL_HEART: Int = -2
    const val ALL_HEART: Int = -1
    const val AUTO_HEART: Int = 0
    const val REAL_HEART: Int = 1
    const val EXERCISE_HEART: Int = 2
}

object SportStatus {
    const val STOP: Int = 0
    const val START: Int = 1
    const val PAUSE: Int = 2
    const val CONTINUE: Int = 3
    const val STOP_FORCE: Int = 4
    const val SYNC: Int = 5
    const val SYNC_APP_TO_DEV: Int = 6
}

object ConnectionState {
    const val DISCONNECTED: Int = 0
    const val CONNECTED: Int = 1
    const val CONNECTING: Int = 2
    const val FAKE_CONNECTING: Int = 3
    const val STATE_CHANGE_BROADCAST: Int = 6
}

object DevicePid {
    const val MODEL_618: Int = 1
    const val MODEL_818: Int = 2
    const val MODEL_118: Int = 3
    const val MODEL_518: Int = 4
    const val MODEL_S2: Int = 5
}

object CallControl {
    const val NULL: Int = 0
    const val ANSWER: Int = 1
    const val HANGUP: Int = 2
    const val MUTE: Int = 3
}

object SendPriority {
    const val LOW: Int = -1
    const val NORMAL: Int = 0
    const val MIDDLE: Int = 1
    const val HIGH: Int = 2
    const val CURR: Int = 10
}

/**
 * Weekday repeat bitmask for `ALARM (dataType = 106)` verified against `AlarmAdapter.java:65-89`
 * and `ByteUtil.getBooleanArray`:
 * bit 7 = repeat enabled; bit 0 = Sunday .. bit 6 = Saturday; `0x7F` (127) = single / no repeat.
 */
object AlarmRepeat {
    const val NO_REPEAT: Int = 0x7F
    const val REPEAT_FLAG: Int = 0x80
    const val SUNDAY: Int = 1 shl 0
    const val MONDAY: Int = 1 shl 1
    const val TUESDAY: Int = 1 shl 2
    const val WEDNESDAY: Int = 1 shl 3
    const val THURSDAY: Int = 1 shl 4
    const val FRIDAY: Int = 1 shl 5
    const val SATURDAY: Int = 1 shl 6
    const val WEEKDAYS: Int = 0xBE
    const val WEEKEND: Int = 0xC1
    const val EVERY_DAY: Int = 0xFF
}
