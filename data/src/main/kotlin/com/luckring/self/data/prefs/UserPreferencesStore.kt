package com.luckring.self.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.luckring.self.domain.ActivityTargets
import com.luckring.self.domain.DomainConstants
import com.luckring.self.protocol.AlarmRepeat
import com.luckring.self.protocol.payload.AlarmItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

private val Context.ringPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "luckring_prefs")

data class WeightEntry(
    val epochSec: Long,
    val weightKg: Float,
)

data class BoundDevicePrefs(
    val mac: String,
    val name: String,
    val devType: Int,
    val firmwareVersion: String,
    val customerId: Int,
)

data class UserGoalPrefs(
    val targetSteps: Int = 8_000,
    val targetDistanceMeters: Int = 5_000,
    val targetCaloriesKcal: Int = 300,
    val targetSleepMinutes: Int = DomainConstants.DEFAULT_TARGET_SLEEP_MINUTES.toInt(),
) {
    fun toActivityTargets(): ActivityTargets = ActivityTargets(
        targetSteps = targetSteps,
        targetDistanceMeters = targetDistanceMeters,
        targetCaloriesKcal = targetCaloriesKcal,
    )
}

/** Personal biometric profile & display/ring unit settings (`0 = metric`, `1 = imperial`). */
data class UserProfilePrefs(
    val nickname: String = "Aureola 用户",
    val sex: Int = 0,
    val birthYear: Int = 1996,
    val heightCm: Int = 170,
    val weightKg: Int = 65,
    val unitDistance: Int = 0,
    val unitWeight: Int = 0,
    val unitTemp: Int = 0,
)

class UserPreferencesStore(context: Context) {
    private val dataStore = context.applicationContext.ringPrefsDataStore

    private object Keys {
        val BOUND_MAC = stringPreferencesKey("bound_mac")
        val BOUND_NAME = stringPreferencesKey("bound_name")
        val BOUND_DEV_TYPE = intPreferencesKey("bound_dev_type")
        val FIRMWARE_VERSION = stringPreferencesKey("firmware_version")
        val CUSTOMER_ID = intPreferencesKey("customer_id")
        val TARGET_STEPS = intPreferencesKey("target_steps")
        val TARGET_DISTANCE = intPreferencesKey("target_distance")
        val TARGET_CALORIES = intPreferencesKey("target_calories")
        val TARGET_SLEEP = intPreferencesKey("target_sleep")
        val PROFILE_NICKNAME = stringPreferencesKey("profile_nickname")
        val PROFILE_SEX = intPreferencesKey("profile_sex")
        val PROFILE_BIRTH_YEAR = intPreferencesKey("profile_birth_year")
        val PROFILE_HEIGHT_CM = intPreferencesKey("profile_height_cm")
        val PROFILE_WEIGHT_KG = intPreferencesKey("profile_weight_kg")
        val UNIT_DISTANCE = intPreferencesKey("unit_distance")
        val UNIT_WEIGHT = intPreferencesKey("unit_weight")
        val UNIT_TEMP = intPreferencesKey("unit_temp")
        val ALARMS_SERIALIZED = stringPreferencesKey("alarms_serialized")
        val KEEP_ALIVE_ENABLED = booleanPreferencesKey("keep_alive_enabled")
        val LAST_WEAR_WORN = intPreferencesKey("last_wear_worn")
        val LAST_WEAR_TIME_MS = longPreferencesKey("last_wear_time_ms")
        val WEIGHT_HISTORY = stringPreferencesKey("weight_history")
        val HOME_CARDS_ORDER = stringPreferencesKey("home_cards_order")
    }

    val boundDevice: Flow<BoundDevicePrefs?> = dataStore.data.map { prefs ->
        val mac = prefs[Keys.BOUND_MAC] ?: return@map null
        BoundDevicePrefs(
            mac = mac,
            name = prefs[Keys.BOUND_NAME] ?: "SmartRing",
            devType = prefs[Keys.BOUND_DEV_TYPE] ?: 1,
            firmwareVersion = prefs[Keys.FIRMWARE_VERSION] ?: "",
            customerId = prefs[Keys.CUSTOMER_ID] ?: 0,
        )
    }

    val userGoals: Flow<UserGoalPrefs> = dataStore.data.map { prefs ->
        UserGoalPrefs(
            targetSteps = prefs[Keys.TARGET_STEPS] ?: 8_000,
            targetDistanceMeters = prefs[Keys.TARGET_DISTANCE] ?: 5_000,
            targetCaloriesKcal = prefs[Keys.TARGET_CALORIES] ?: 300,
            targetSleepMinutes = prefs[Keys.TARGET_SLEEP] ?: DomainConstants.DEFAULT_TARGET_SLEEP_MINUTES.toInt(),
        )
    }

    val userProfile: Flow<UserProfilePrefs> = dataStore.data.map { prefs ->
        UserProfilePrefs(
            nickname = prefs[Keys.PROFILE_NICKNAME]?.takeIf { it.isNotBlank() && it != "LuckRing 用户" } ?: "Aureola 用户",
            sex = prefs[Keys.PROFILE_SEX] ?: 0,
            birthYear = prefs[Keys.PROFILE_BIRTH_YEAR] ?: 1996,
            heightCm = prefs[Keys.PROFILE_HEIGHT_CM] ?: 170,
            weightKg = prefs[Keys.PROFILE_WEIGHT_KG] ?: 65,
            unitDistance = prefs[Keys.UNIT_DISTANCE] ?: 0,
            unitWeight = prefs[Keys.UNIT_WEIGHT] ?: 0,
            unitTemp = prefs[Keys.UNIT_TEMP] ?: 0,
        )
    }

    val alarms: Flow<List<AlarmItem>> = dataStore.data.map { prefs ->
        decodeAlarms(prefs[Keys.ALARMS_SERIALIZED].orEmpty())
    }

    val keepAliveEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.KEEP_ALIVE_ENABLED] ?: false
    }

    val lastHardwareWear: Flow<Pair<Boolean, Long>?> = dataStore.data.map { prefs ->
        val state = prefs[Keys.LAST_WEAR_WORN] ?: return@map null
        val ts = prefs[Keys.LAST_WEAR_TIME_MS] ?: return@map null
        if (state != 0 && state != 1) return@map null
        (state == 1) to ts
    }

    val weightHistory: Flow<List<WeightEntry>> = dataStore.data.map { prefs ->
        decodeWeightHistory(prefs[Keys.WEIGHT_HISTORY].orEmpty())
    }

    val homeCardOrder: Flow<List<String>> = dataStore.data.map { prefs ->
        decodeHomeCardOrder(prefs[Keys.HOME_CARDS_ORDER])
    }

    suspend fun getBoundDevice(): BoundDevicePrefs? = boundDevice.first()

    suspend fun getUserGoals(): UserGoalPrefs = userGoals.first()

    suspend fun getUserProfile(): UserProfilePrefs = userProfile.first()

    suspend fun saveBoundDevice(mac: String, name: String, devType: Int) {
        dataStore.edit { prefs ->
            prefs[Keys.BOUND_MAC] = mac
            prefs[Keys.BOUND_NAME] = name
            prefs[Keys.BOUND_DEV_TYPE] = devType
        }
    }

    suspend fun updateDeviceMeta(firmwareVersion: String, customerId: Int) {
        dataStore.edit { prefs ->
            prefs[Keys.FIRMWARE_VERSION] = firmwareVersion
            prefs[Keys.CUSTOMER_ID] = customerId
        }
    }

    suspend fun saveUserGoals(goals: UserGoalPrefs) {
        dataStore.edit { prefs ->
            prefs[Keys.TARGET_STEPS] = goals.targetSteps
            prefs[Keys.TARGET_DISTANCE] = goals.targetDistanceMeters
            prefs[Keys.TARGET_CALORIES] = goals.targetCaloriesKcal
            prefs[Keys.TARGET_SLEEP] = goals.targetSleepMinutes
        }
    }

    suspend fun saveUserProfile(profile: UserProfilePrefs) {
        dataStore.edit { prefs ->
            prefs[Keys.PROFILE_NICKNAME] = profile.nickname.trim().ifEmpty { "Aureola 用户" }
            prefs[Keys.PROFILE_SEX] = profile.sex
            prefs[Keys.PROFILE_BIRTH_YEAR] = profile.birthYear
            prefs[Keys.PROFILE_HEIGHT_CM] = profile.heightCm
            prefs[Keys.PROFILE_WEIGHT_KG] = profile.weightKg
            prefs[Keys.UNIT_DISTANCE] = profile.unitDistance
            prefs[Keys.UNIT_WEIGHT] = profile.unitWeight
            prefs[Keys.UNIT_TEMP] = profile.unitTemp
        }
    }

    suspend fun saveAlarms(alarms: List<AlarmItem>) {
        dataStore.edit { prefs ->
            prefs[Keys.ALARMS_SERIALIZED] = encodeAlarms(alarms)
        }
    }

    suspend fun setKeepAliveEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.KEEP_ALIVE_ENABLED] = enabled
        }
    }

    suspend fun saveLastHardwareWear(worn: Boolean, timestampMs: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_WEAR_WORN] = if (worn) 1 else 0
            prefs[Keys.LAST_WEAR_TIME_MS] = timestampMs
        }
    }

    suspend fun addWeightEntry(weightKg: Float, epochSec: Long) {
        val clamped = weightKg.coerceIn(20f, 300f)
        val dayKey = epochSec / 86_400L
        dataStore.edit { prefs ->
            val current = decodeWeightHistory(prefs[Keys.WEIGHT_HISTORY].orEmpty())
                .filterNot { it.epochSec / 86_400L == dayKey }
                .toMutableList()
            current.add(WeightEntry(epochSec = epochSec, weightKg = (clamped * 10f).roundToInt() / 10f))
            val trimmed = current.sortedBy { it.epochSec }.takeLast(365)
            prefs[Keys.WEIGHT_HISTORY] = encodeWeightHistory(trimmed)
        }
    }

    suspend fun saveHomeCardOrder(cardIds: List<String>) {
        val sanitized = cardIds.distinct().filter { it in ALL_HOME_CARD_IDS }
            .ifEmpty { DEFAULT_HOME_CARD_IDS }
        dataStore.edit { prefs ->
            prefs[Keys.HOME_CARDS_ORDER] = sanitized.joinToString(",")
        }
    }

    suspend fun clearBoundDevice() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.BOUND_MAC)
            prefs.remove(Keys.BOUND_NAME)
            prefs.remove(Keys.BOUND_DEV_TYPE)
            prefs.remove(Keys.FIRMWARE_VERSION)
            prefs.remove(Keys.CUSTOMER_ID)
        }
    }

    companion object {
        internal fun encodeAlarms(alarms: List<AlarmItem>): String =
            alarms.joinToString(";") { a ->
                "${a.hour}:${a.minute}:${a.repeatMask}:${if (a.enabled) 1 else 0}"
            }

        internal fun decodeAlarms(raw: String): List<AlarmItem> {
            if (raw.isBlank()) return emptyList()
            return raw.split(";").mapNotNull { token ->
                val parts = token.split(":")
                if (parts.size != 4) return@mapNotNull null
                val h = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return@mapNotNull null
                val m = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return@mapNotNull null
                val r = parts[2].toIntOrNull() ?: AlarmRepeat.EVERY_DAY
                val on = parts[3] == "1"
                AlarmItem(hour = h, minute = m, repeatMask = r, enabled = on)
            }
        }

        internal fun encodeWeightHistory(entries: List<WeightEntry>): String =
            entries
                .sortedBy { it.epochSec }
                .joinToString(";") { e ->
                    val tenths = (e.weightKg.coerceIn(20f, 300f) * 10f).roundToInt()
                    "${e.epochSec}:$tenths"
                }

        internal fun decodeWeightHistory(raw: String): List<WeightEntry> {
            if (raw.isBlank()) return emptyList()
            return raw.split(";").mapNotNull { token ->
                val parts = token.split(":")
                if (parts.size != 2) return@mapNotNull null
                val ts = parts[0].toLongOrNull()?.takeIf { it > 0L } ?: return@mapNotNull null
                val tenths = parts[1].toIntOrNull()?.takeIf { it in 200..3000 } ?: return@mapNotNull null
                WeightEntry(epochSec = ts, weightKg = tenths / 10f)
            }.sortedBy { it.epochSec }
        }

        val ALL_HOME_CARD_IDS: List<String> = listOf(
            "SLEEP",
            "HEART",
            "HRV",
            "SPO2",
            "WEIGHT",
            "TEMP",
            "VITALITY",
        )

        val DEFAULT_HOME_CARD_IDS: List<String> = listOf(
            "SLEEP",
            "HEART",
            "HRV",
            "SPO2",
            "WEIGHT",
            "TEMP",
        )

        internal fun decodeHomeCardOrder(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return DEFAULT_HOME_CARD_IDS
            val parsed = raw.split(",")
                .map { it.trim() }
                .filter { it in ALL_HOME_CARD_IDS }
                .distinct()
            return parsed.ifEmpty { DEFAULT_HOME_CARD_IDS }
        }
    }
}
