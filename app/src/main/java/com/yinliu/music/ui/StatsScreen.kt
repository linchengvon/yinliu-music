package com.yinliu.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yinliu.music.MainViewModel
import com.yinliu.music.domain.ListeningStats
import java.util.Locale

private enum class StatsPeriod(val label: String, val hint: String) {
    DAY("按日", "最近 14 天"),
    MONTH("按月", "最近 12 个月"),
    YEAR("按年", "最近 5 年")
}

private data class ChartBar(val label: String, val count: Int)

/** 纯本地统计页：日/月/年数字来自实际播放事件，完全不联网。 */
@Composable
fun StatsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val stats by vm.stats.collectAsState()
    var period by rememberSaveable { mutableStateOf(StatsPeriod.DAY) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = colors.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text("听歌统计", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground)
                Text("把每一次心动，留成自己的星光轨迹", fontSize = 12.sp, color = colors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(colors.primaryContainer, colors.tertiaryContainer.copy(alpha = 0.86f), colors.secondaryContainer.copy(alpha = 0.8f))))
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = colors.primary, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(7.dp))
                Text("YOUR LISTENING CONSTELLATION", fontSize = 11.sp, letterSpacing = 1.1.sp, fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                StatBubble("今日", stats.todayCount, "次", Modifier.weight(1f), colors.primary)
                StatBubble("本月", stats.monthCount, "次", Modifier.weight(1f), colors.secondary)
                StatBubble("本年", stats.yearCount, "次", Modifier.weight(1f), colors.tertiary)
            }
            Spacer(Modifier.height(12.dp))
            Text("累计播放 ${stats.totalCount} 次 · 以本机播放历史为准", fontSize = 11.sp, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StatsPeriod.entries.forEach { item ->
                val selected = item == period
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(15.dp))
                        .background(if (selected) colors.primary else colors.surfaceVariant)
                        .clickable { period = item }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(item.label, color = if (selected) colors.onPrimary else colors.onSurfaceVariant, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        ListeningBarChart(stats, period)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.CalendarMonth, null, tint = colors.tertiary, modifier = Modifier.padding(top = 2.dp).size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text("只统计实际开始播放或队列自然切换产生的记录；暂停后继续、拖动进度不会重复计次。跨天、跨月、跨年按设备本地时区自动归入新周期，同一首歌重复播放分别计次。", fontSize = 12.sp, lineHeight = 19.sp, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun StatBubble(label: String, count: Int, unit: String, modifier: Modifier = Modifier, accent: androidx.compose.ui.graphics.Color) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(colors.surface.copy(alpha = 0.66f)).padding(horizontal = 10.dp, vertical = 11.dp)) {
        Text(label, fontSize = 11.sp, color = colors.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$count", fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1)
            Spacer(Modifier.width(3.dp))
            Text(unit, fontSize = 11.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
        }
    }
}

@Composable
private fun ListeningBarChart(stats: ListeningStats, period: StatsPeriod) {
    val colors = MaterialTheme.colorScheme
    val bars: List<ChartBar>
    val peak: Int
    when (period) {
        StatsPeriod.DAY -> {
            bars = stats.daily.map { ChartBar("%02d".format(it.date.dayOfMonth), it.count) }
            peak = stats.dailyMaxCount
        }
        StatsPeriod.MONTH -> {
            bars = stats.monthly.map { ChartBar("%d月".format(it.yearMonth.monthValue), it.count) }
            peak = stats.monthlyMaxCount
        }
        StatsPeriod.YEAR -> {
            bars = stats.yearly.map { ChartBar(it.year.toString(), it.count) }
            peak = stats.yearlyMaxCount
        }
    }
    val windowTotal = bars.sumOf { it.count }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.surface).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.BarChart, null, tint = colors.secondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(7.dp))
            Text(period.hint, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = colors.onSurface)
            Spacer(Modifier.weight(1f))
            Text("窗口内 $windowTotal 次 · 峰值 $peak 次", fontSize = 11.sp, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().height(168.dp),
            horizontalArrangement = Arrangement.spacedBy(if (period == StatsPeriod.YEAR) 12.dp else 4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            bars.forEachIndexed { index, bar ->
                val fraction = if (peak == 0) 0f else bar.count.toFloat() / peak
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    if (bar.count > 0) {
                        Text("${bar.count}", fontSize = 9.sp, color = colors.primary, fontWeight = FontWeight.Bold, maxLines = 1)
                        Spacer(Modifier.height(2.dp))
                    }
                    val barModifier = Modifier.fillMaxWidth()
                        .fillMaxHeight(if (bar.count == 0) 0.012f else (fraction * 0.86f).coerceAtLeast(0.025f))
                        .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                        .then(
                            if (bar.count == 0) Modifier.background(colors.surfaceVariant)
                            else if (index == bars.lastIndex) Modifier.background(Brush.verticalGradient(listOf(colors.secondary, colors.primary)))
                            else Modifier.background(Brush.verticalGradient(listOf(colors.primary, colors.tertiary.copy(alpha = 0.74f))))
                        )
                    Box(barModifier)
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (period == StatsPeriod.YEAR) 12.dp else 4.dp)) {
            bars.forEachIndexed { index, bar ->
                val showLabel = period != StatsPeriod.DAY || index % 2 == 0 || index == bars.lastIndex
                Text(
                    if (showLabel) bar.label else "",
                    Modifier.weight(1f), fontSize = if (period == StatsPeriod.YEAR) 11.sp else 9.sp,
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1
                )
            }
        }
        if (windowTotal == 0) {
            Spacer(Modifier.height(10.dp))
            Text("这个区间还没有听歌记录，去首页播放一首吧。", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 12.sp, color = colors.onSurfaceVariant)
        }
    }
}
