package com.luckring.self.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luckring.self.data.prefs.UserProfilePrefs
import com.luckring.self.domain.UnitFormatter
import com.luckring.self.ui.components.ExpressiveCard
import com.luckring.self.ui.theme.HealthPalette
import java.time.LocalDate

/**
 * Clean MD3E "我的" screen:
 * - Top-right '+' only (message icon & all commercial/social/VIP blocks removed)
 * - Clickable personal profile header
 * - Clean grouped settings list routing to secondary screens
 */
@Composable
fun SettingsScreen(
    profile: UserProfilePrefs,
    appVersion: String,
    onOpenAddDevice: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenDataBackup: () -> Unit,
    onOpenDeviceAuth: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    var infoDialogTitle by remember { mutableStateOf<String?>(null) }
    var infoDialogMessage by remember { mutableStateOf("") }

    if (infoDialogTitle != null) {
        AlertDialog(
            onDismissRequest = { infoDialogTitle = null },
            title = { Text(infoDialogTitle.orEmpty()) },
            text = { Text(infoDialogMessage) },
            confirmButton = {
                TextButton(onClick = { infoDialogTitle = null }) { Text("知道了") }
            },
        )
    }

    val age = remember(profile.birthYear) {
        UnitFormatter.calculateAgeYears(profile.birthYear, LocalDate.now().year)
    }
    val sexLabel = if (profile.sex == 0) "男" else "女"
    val initialChar = profile.nickname.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Top bar: right-aligned '+' only (no message icon)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = onOpenAddDevice,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "添加设备",
                    )
                }
            }
        }

        // Personal profile header row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .clickable(onClick = onOpenProfile)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = initialChar,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = profile.nickname,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$sexLabel | ${profile.heightCm}厘米 | ${age}岁",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "编辑资料",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Clean grouped settings list
        item {
            ExpressiveCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 28.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MeListRow(
                        icon = Icons.Filled.Settings,
                        badgeColor = HealthPalette.SleepDeep,
                        title = "App 设置",
                        onClick = onOpenAppSettings,
                    )
                    MeRowDivider()
                    MeListRow(
                        icon = Icons.Filled.Star,
                        badgeColor = HealthPalette.Hrv,
                        title = "数据备份与导出",
                        trailing = "本地离线",
                        onClick = onOpenDataBackup,
                    )
                    MeRowDivider()
                    MeListRow(
                        icon = Icons.Filled.Lock,
                        badgeColor = HealthPalette.Steps,
                        title = "设备授权管理",
                        onClick = onOpenDeviceAuth,
                    )
                    MeRowDivider()
                    MeListRow(
                        icon = Icons.Filled.Lock,
                        badgeColor = HealthPalette.Weight,
                        title = "系统权限",
                        onClick = onOpenPermissions,
                    )
                    MeRowDivider()
                    MeListRow(
                        icon = Icons.Filled.Build,
                        badgeColor = HealthPalette.Vitality,
                        title = "诊断与日志",
                        onClick = onOpenDiagnostics,
                    )
                    MeRowDivider()
                    MeListRow(
                        icon = Icons.Filled.Info,
                        badgeColor = Color(0xFF7C6CF6),
                        title = "App 版本",
                        trailing = "v$appVersion",
                        onClick = {
                            infoDialogTitle = "版本信息"
                            infoDialogMessage = "Aureola v$appVersion\n纯本地离线，无联网权限，数据只存手机里。"
                        },
                    )
                    MeRowDivider()
                    MeListRow(
                        icon = Icons.Filled.Info,
                        badgeColor = Color(0xFF2B8CEE),
                        title = "关于",
                        onClick = onOpenAbout,
                    )
                }
            }
        }
    }
}

@Composable
private fun MeListRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    trailing: String = "",
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(badgeColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing.isNotEmpty()) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun MeRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp, end = 18.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
    )
}
