package com.yinliu.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.yinliu.music.data.MonthlyNoteEntity
import com.yinliu.music.data.YearlyNoteEntity
import com.yinliu.music.domain.ListeningStats
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class StatsPeriod(val label: String, val hint: String) {
    DAY("按日", "最近 14 天"),
    MONTH("按月", "最近 12 个月"),
    YEAR("按年", "最近 5 年")
}

private enum class StatsSection(val label: String) {
    DAILY("日常统计"), JOURNAL("月记 · 年记"), REPORTS("分析报告")
}

private data class ChartBar(val label: String, val count: Int)
private enum class JournalScale(val label: String) { MONTH("月记"), YEAR("年记") }

private val noteTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA)
private fun formatNoteTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(noteTimeFormatter)

/** 统计与报告中心。原始统计、月/年记忆与新分析报告均为纯本地视图，只有主动点生成才联网。 */
@Composable
fun StatsScreen(vm: MainViewModel, onBack: () -> Unit, onOpenAiSettings: () -> Unit) {
    var section by rememberSaveable { mutableStateOf(StatsSection.DAILY) }
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val contentWidth = if (maxWidth > 920.dp) 920.dp else maxWidth
        Column(
            Modifier.fillMaxHeight().widthIn(max = contentWidth).fillMaxWidth()
                .align(Alignment.TopCenter).padding(horizontal = 18.dp)
        ) {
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
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                StatsSection.entries.forEach { item ->
                    val selected = item == section
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                            .background(if (selected) colors.primary else colors.surfaceVariant)
                            .clickable { section = item }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            item.label, color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                            fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.Center
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (section) {
                    StatsSection.DAILY -> DailyListeningContent(vm)
                    StatsSection.JOURNAL -> ListeningJournalContent(vm)
                    StatsSection.REPORTS -> AnalysisReportsContent(vm, onOpenAiSettings)
                }
            }
        }
    }
}

@Composable
private fun DailyListeningContent(vm: MainViewModel) {
    val stats by vm.stats.collectAsState()
    var period by rememberSaveable { mutableStateOf(StatsPeriod.DAY) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(4.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            colors.primaryContainer, colors.tertiaryContainer.copy(alpha = 0.86f),
                            colors.secondaryContainer.copy(alpha = 0.8f)
                        )
                    )
                ).padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = colors.primary, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(7.dp))
                Text(
                    "YOUR LISTENING CONSTELLATION", fontSize = 11.sp, letterSpacing = 1.1.sp,
                    fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer
                )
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
                    Text(
                        item.label, color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                        fontWeight = FontWeight.Bold, fontSize = 13.sp
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        ListeningBarChart(stats, period)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.CalendarMonth, null, tint = colors.tertiary, modifier = Modifier.padding(top = 2.dp).size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "只统计实际开始播放或队列自然切换产生的记录；暂停后继续、拖动进度不会重复计次。" +
                    "跨天、跨月、跨年按设备本地时区自动归入新周期，同一首歌重复播放分别计次。",
                fontSize = 12.sp, lineHeight = 19.sp, color = colors.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun StatBubble(
    label: String, count: Int, unit: String, modifier: Modifier = Modifier,
    accent: androidx.compose.ui.graphics.Color
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(colors.surface.copy(alpha = 0.66f))
            .padding(horizontal = 10.dp, vertical = 11.dp)
    ) {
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
                Column(
                    Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    if (bar.count > 0) {
                        Text("${bar.count}", fontSize = 9.sp, color = colors.primary, fontWeight = FontWeight.Bold, maxLines = 1)
                        Spacer(Modifier.height(2.dp))
                    }
                    val barModifier = Modifier.fillMaxWidth()
                        .fillMaxHeight(if (bar.count == 0) 0.012f else (fraction * 0.86f).coerceAtLeast(0.025f))
                        .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                        .then(
                            if (bar.count == 0) Modifier.background(colors.surfaceVariant)
                            else if (index == bars.lastIndex) Modifier.background(
                                Brush.verticalGradient(listOf(colors.secondary, colors.primary))
                            )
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
            Text(
                "这个区间还没有听歌记录，去首页播放一首吧。", modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center, fontSize = 12.sp, color = colors.onSurfaceVariant
            )
        }
    }
}

private data class JournalMemoryUi(
    val key: String, val title: String, val playCount: Int, val brief: String,
    val updatedAt: Long, val month: MonthlyNoteEntity? = null, val year: YearlyNoteEntity? = null
)

private fun monthlyMemories(notes: List<MonthlyNoteEntity>) = notes.map {
    JournalMemoryUi(
        key = "M-${it.year}-${it.month}", title = "${it.year} 年 ${it.month} 月",
        playCount = it.playCount,
        brief = "曲目 ${it.uniqueTracks} 首 · 歌手 ${it.uniqueArtists} 位",
        updatedAt = it.updatedAt, month = it
    )
}

private fun yearlyMemories(notes: List<YearlyNoteEntity>) = notes.map {
    JournalMemoryUi(
        key = "Y-${it.year}", title = "${it.year} 年", playCount = it.playCount,
        brief = "活跃 ${it.activeMonths} 个月 · 月均 ${if (it.activeMonths > 0) it.playCount / it.activeMonths else 0} 次",
        updatedAt = it.updatedAt, year = it
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListeningJournalContent(vm: MainViewModel) {
    val monthly by vm.monthlyNotes.collectAsState()
    val yearly by vm.yearlyNotes.collectAsState()
    var scale by rememberSaveable { mutableStateOf(JournalScale.MONTH) }
    var sheetKey by rememberSaveable(scale) { mutableStateOf<String?>(null) }
    val memories = remember(scale, monthly, yearly) {
        if (scale == JournalScale.MONTH) monthlyMemories(monthly) else yearlyMemories(yearly)
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(4.dp))
        Text("听歌记忆册", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground)
        Spacer(Modifier.height(4.dp))
        Text(
            "月记与年记随每次播放落库，使用完整历史聚合；清除临时缓存、重启或升级都不会丢失。",
            fontSize = 12.sp, lineHeight = 19.sp, color = colors.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            JournalScale.entries.forEach { item ->
                val selected = scale == item
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(15.dp))
                        .background(if (selected) colors.primary else colors.surfaceVariant)
                        .clickable { scale = item }.padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(item.label, color = if (selected) colors.onPrimary else colors.onSurfaceVariant, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(colors.primaryContainer.copy(alpha = 0.58f)).padding(16.dp)
        ) {
            Text(
                if (scale == JournalScale.MONTH) "每个自然月，都有一页小结" else "把一年，折成一张音乐明信片",
                fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (scale == JournalScale.MONTH) "按设备本地时区归入自然月；下方只列出真实有播放的月份，点开可看当月曲目与歌手覆盖。"
                else "年记由完整播放历史按本地自然年聚合；活跃月数只计算真的有播放的月份。",
                fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant
            )
            if (memories.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "已保存 ${memories.size} 份${scale.label} · 记录合计 ${memories.sumOf { it.playCount }} 次",
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.primary
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (memories.isEmpty()) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.surface)
                    .padding(horizontal = 20.dp, vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.CalendarMonth, null, tint = colors.tertiary, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("还没有${scale.label}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = colors.onSurface)
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "去播放一首歌，下一条实际播放事件就会生成对应的${scale.label}。",
                        textAlign = TextAlign.Center, fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                memories.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface)
                            .clickable { sheetKey = item.key }.padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                            Spacer(Modifier.height(4.dp))
                            Text(item.brief, fontSize = 12.sp, color = colors.onSurfaceVariant)
                            Spacer(Modifier.height(3.dp))
                            Text("最近记录 ${formatNoteTime(item.updatedAt)}", fontSize = 11.sp, color = colors.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${item.playCount}", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary)
                            Text("次播放", fontSize = 11.sp, color = colors.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(2.dp))
                        Icon(Icons.Rounded.ChevronRight, "查看${item.title}${scale.label}", tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "说明：月记保存当月播放次数、覆盖曲目数与歌手数；年记保存全年播放次数与活跃月数，不另存歌曲名称副本。" +
                "它们与播放历史在同一事务维护，因此跨天、跨月、跨年不会漏计或重复；清空全部播放历史时月记/年记会清零，永久分析报告不受影响。",
            fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant
        )
        Spacer(Modifier.height(28.dp))
    }
    val selected = memories.firstOrNull { it.key == sheetKey }
    if (selected != null) {
        ModalBottomSheet(onDismissRequest = { sheetKey = null }) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    if (scale == JournalScale.MONTH) Icons.Rounded.CalendarMonth else Icons.Rounded.AutoAwesome,
                    null, tint = colors.primary, modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text("${selected.title} · ${scale.label}", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = colors.onSurface)
                Spacer(Modifier.height(4.dp))
                Text("来自本机完整播放历史的聚合", fontSize = 12.sp, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    JournalMetric("播放次数", "${selected.playCount} 次", Modifier.weight(1f))
                    if (scale == JournalScale.MONTH) {
                        JournalMetric("覆盖曲目", "${selected.month?.uniqueTracks ?: 0} 首", Modifier.weight(1f))
                        JournalMetric("触及歌手", "${selected.month?.uniqueArtists ?: 0} 位", Modifier.weight(1f))
                    } else {
                        JournalMetric("活跃月份", "${selected.year?.activeMonths ?: 0} 个月", Modifier.weight(1f))
                        JournalMetric("活跃月均", "${selected.playCount / (selected.year?.activeMonths ?: 1).coerceAtLeast(1)} 次", Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("最近一次记录：${formatNoteTime(selected.updatedAt)}", fontSize = 12.sp, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { sheetKey = null }, modifier = Modifier.fillMaxWidth()) { Text("知道了") }
            }
        }
    }
}

@Composable
private fun JournalMetric(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(colors.surfaceVariant.copy(alpha = 0.64f)).padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, fontSize = 11.sp, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary, textAlign = TextAlign.Center)
    }
}
