package com.luckring.self.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luckring.self.data.prefs.UserProfilePrefs
import com.luckring.self.domain.UnitFormatter
import com.luckring.self.ui.components.ExpressiveCard
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProfileSection(
    profile: UserProfilePrefs,
    connected: Boolean,
    onSaveProfile: (UserProfilePrefs) -> Unit,
) {
    var nicknameInput by remember { mutableStateOf(profile.nickname) }
    var sex by remember { mutableIntStateOf(profile.sex) }
    var birthYearInput by remember { mutableStateOf(profile.birthYear.toString()) }
    var heightInput by remember { mutableStateOf(profile.heightCm.toString()) }
    var weightInput by remember { mutableStateOf(profile.weightKg.toString()) }
    var unitDistance by remember { mutableIntStateOf(profile.unitDistance) }
    var unitWeight by remember { mutableIntStateOf(profile.unitWeight) }
    var unitTemp by remember { mutableIntStateOf(profile.unitTemp) }
    var statusMsg by remember { mutableStateOf("") }

    LaunchedEffect(profile) {
        nicknameInput = profile.nickname
        sex = profile.sex
        birthYearInput = profile.birthYear.toString()
        heightInput = profile.heightCm.toString()
        weightInput = profile.weightKg.toString()
        unitDistance = profile.unitDistance
        unitWeight = profile.unitWeight
        unitTemp = profile.unitTemp
    }

    val currentYear = remember { LocalDate.now().year }
    val previewBirthYear = birthYearInput.toIntOrNull()?.coerceIn(1926, currentYear - 10) ?: profile.birthYear
    val previewAge = UnitFormatter.calculateAgeYears(previewBirthYear, currentYear)
    val previewMaxHr = 220 - previewAge

    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("个人资料与单位", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = "用于按真实年龄推算最大心率（当前约 $previewAge 岁 · 最大心率 $previewMaxHr bpm），并同步给戒指。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = nicknameInput,
                onValueChange = { nicknameInput = it.take(24) },
                label = { Text("昵称", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SingleChoiceSegmentedButtonRow {
                SegmentedButton(
                    selected = sex == 0,
                    onClick = { sex = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    label = { Text("男") },
                )
                SegmentedButton(
                    selected = sex == 1,
                    onClick = { sex = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    label = { Text("女") },
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = birthYearInput,
                    onValueChange = { birthYearInput = it.filter(Char::isDigit).take(4) },
                    label = { Text("出生年份", fontSize = 12.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = heightInput,
                    onValueChange = { heightInput = it.filter(Char::isDigit).take(3) },
                    label = { Text("身高(cm)", fontSize = 12.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = weightInput,
                    onValueChange = { weightInput = it.filter(Char::isDigit).take(3) },
                    label = { Text("体重(kg)", fontSize = 12.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(selected = unitDistance == 0, onClick = { unitDistance = 0 }, label = { Text("公里 (km)") })
                FilterChip(selected = unitDistance == 1, onClick = { unitDistance = 1 }, label = { Text("英里 (mi)") })
                FilterChip(selected = unitWeight == 0, onClick = { unitWeight = 0 }, label = { Text("千克 (kg)") })
                FilterChip(selected = unitWeight == 1, onClick = { unitWeight = 1 }, label = { Text("磅 (lb)") })
                FilterChip(selected = unitTemp == 0, onClick = { unitTemp = 0 }, label = { Text("摄氏 (℃)") })
                FilterChip(selected = unitTemp == 1, onClick = { unitTemp = 1 }, label = { Text("华氏 (℉)") })
            }

            if (statusMsg.isNotEmpty()) {
                Text(statusMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            Button(
                onClick = {
                    val saved = UserProfilePrefs(
                        nickname = nicknameInput.trim().ifEmpty { "LuckRing 用户" },
                        sex = sex,
                        birthYear = previewBirthYear,
                        heightCm = (heightInput.toIntOrNull() ?: profile.heightCm).coerceIn(60, 250),
                        weightKg = (weightInput.toIntOrNull() ?: profile.weightKg).coerceIn(20, 250),
                        unitDistance = unitDistance,
                        unitWeight = unitWeight,
                        unitTemp = unitTemp,
                    )
                    onSaveProfile(saved)
                    statusMsg = if (connected) {
                        "资料与单位已保存并同步到戒指，PAI 与心率区间已更新"
                    } else {
                        "资料与单位已保存本地，连上戒指后再次保存即可下发"
                    }
                },
            ) {
                Text(if (connected) "保存并同步到戒指" else "保存资料与单位")
            }
        }
    }
}
