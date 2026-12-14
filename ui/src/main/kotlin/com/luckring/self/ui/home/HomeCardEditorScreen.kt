package com.luckring.self.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.luckring.self.data.prefs.UserPreferencesStore
import com.luckring.self.ui.components.ExpressiveCard
import com.luckring.self.ui.components.MetricGlyph
import com.luckring.self.ui.components.TonalMetricBadge
import com.luckring.self.ui.theme.HealthPalette

private data class HomeCardMeta(
    val id: String,
    val title: String,
    val subtitle: String,
    val color: Color,
    val glyph: MetricGlyph,
)

private val HOME_CARD_CATALOG: Map<String, HomeCardMeta> = listOf(
    HomeCardMeta("SLEEP", "睡眠", "夜间分期、深睡比例与评分", HealthPalette.SleepDeep, MetricGlyph.SLEEP),
    HomeCardMeta("HEART", "心率", "全天心率曲线、静息与区间", HealthPalette.Heart, MetricGlyph.HEART),
    HomeCardMeta("HRV", "HRV · 压力", "心率变异性与实时压力指数", HealthPalette.Hrv, MetricGlyph.HRV),
    HomeCardMeta("SPO2", "血氧饱和度", "定时与手动血氧饱和度记录", HealthPalette.Spo2, MetricGlyph.SPO2),
    HomeCardMeta("WEIGHT", "体重", "体重趋势与 BMI 健康区间", HealthPalette.Weight, MetricGlyph.WEIGHT),
    HomeCardMeta("TEMP", "皮肤温度", "指端皮肤温度波动与趋势", HealthPalette.SkinTemp, MetricGlyph.TEMP),
    HomeCardMeta("VITALITY", "运动活力", "7 日 PAI 活力值与中高强度时长", HealthPalette.Vitality, MetricGlyph.VITALITY),
).associateBy { it.id }

@Composable
fun HomeCardEditorScreen(
    currentOrder: List<String>,
    onBack: () -> Unit,
    onSaveOrder: (List<String>) -> Unit,
) {
    val visibleCards = remember { mutableStateListOf<String>() }
    LaunchedEffect(currentOrder) {
        if (visibleCards.toList() != currentOrder) {
            visibleCards.clear()
            visibleCards.addAll(currentOrder)
        }
    }

    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowStepPx = with(LocalDensity.current) { 78.dp.toPx() }

    val hiddenCards = UserPreferencesStore.ALL_HOME_CARD_IDS.filterNot { it in visibleCards }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "编辑首页卡片",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            TextButton(
                onClick = {
                    visibleCards.clear()
                    visibleCards.addAll(UserPreferencesStore.DEFAULT_HOME_CARD_IDS)
                    onSaveOrder(visibleCards.toList())
                },
            ) {
                Text("恢复默认")
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    text = "已在首页显示（按住右侧手柄上下拖动排序）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }

            items(visibleCards.size, key = { idx -> visibleCards[idx] }) { idx ->
                val cardId = visibleCards[idx]
                val meta = HOME_CARD_CATALOG[cardId] ?: return@items
                val isDragging = draggingId == cardId

                ExpressiveCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 4f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetY else 0f
                            scaleX = if (isDragging) 1.02f else 1f
                            scaleY = if (isDragging) 1.02f else 1f
                            shadowElevation = if (isDragging) 18f else 0f
                        },
                    cornerRadius = 22.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TonalMetricBadge(color = meta.color, glyph = meta.glyph, size = 34.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = meta.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = meta.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (visibleCards.size > 1) {
                            IconButton(
                                onClick = {
                                    visibleCards.remove(cardId)
                                    onSaveOrder(visibleCards.toList())
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "隐藏卡片",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Filled.Menu,
                            contentDescription = "拖动排序",
                            tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(38.dp)
                                .pointerInput(cardId) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            draggingId = cardId
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggingId = null
                                            dragOffsetY = 0f
                                        },
                                        onDragEnd = {
                                            draggingId = null
                                            dragOffsetY = 0f
                                            onSaveOrder(visibleCards.toList())
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetY += dragAmount
                                            val curIdx = visibleCards.indexOf(cardId)
                                            if (curIdx >= 0) {
                                                if (dragOffsetY > rowStepPx * 0.65f && curIdx < visibleCards.lastIndex) {
                                                    val item = visibleCards.removeAt(curIdx)
                                                    visibleCards.add(curIdx + 1, item)
                                                    dragOffsetY -= rowStepPx
                                                } else if (dragOffsetY < -rowStepPx * 0.65f && curIdx > 0) {
                                                    val item = visibleCards.removeAt(curIdx)
                                                    visibleCards.add(curIdx - 1, item)
                                                    dragOffsetY += rowStepPx
                                                }
                                            }
                                        },
                                    )
                                }
                                .padding(8.dp),
                        )
                    }
                }
            }

            if (hiddenCards.isNotEmpty()) {
                item {
                    Text(
                        text = "未显示卡片（点击添加到首页）",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp),
                    )
                }
                items(hiddenCards.size, key = { idx -> "hidden_${hiddenCards[idx]}" }) { idx ->
                    val cardId = hiddenCards[idx]
                    val meta = HOME_CARD_CATALOG[cardId] ?: return@items
                    ExpressiveCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 22.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TonalMetricBadge(color = meta.color, glyph = meta.glyph, size = 34.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = meta.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = meta.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    visibleCards.add(cardId)
                                    onSaveOrder(visibleCards.toList())
                                },
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("添加", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}
