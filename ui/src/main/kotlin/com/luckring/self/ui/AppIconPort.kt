package com.luckring.self.ui

import kotlinx.coroutines.flow.StateFlow

/**
 * Selectable Velia-inspired minimalist launcher icon variants.
 * V1 is the default enabled activity-alias in AndroidManifest.
 */
enum class AppIconStyle(
    val aliasSuffix: String,
    val title: String,
    val subtitle: String,
) {
    V1(".IconObsidian", "黑曜双环", "银黑极简"),
    V2(".IconTitanium", "钛银棱环", "金属戒圈"),
    V3(".IconMidnight", "深蓝星环", "蓝灰微光"),
}

/**
 * Decouples `:ui` App Settings from `:app` PackageManager / activity-alias switching.
 */
interface AppIconPort {
    val currentIcon: StateFlow<AppIconStyle>
    fun onSelectIcon(style: AppIconStyle)
}
