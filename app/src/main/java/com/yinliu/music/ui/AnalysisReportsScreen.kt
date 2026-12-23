package com.yinliu.music.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yinliu.music.MainViewModel
import com.yinliu.music.ai.PromptTemplateDefaults
import com.yinliu.music.ai.PromptTemplateRules
import com.yinliu.music.data.AnalysisReportEntity
import com.yinliu.music.domain.AnalysisRange
import com.yinliu.music.domain.ListeningJournal
import com.yinliu.music.domain.MonthKey
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val reportTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA)
private fun formatReportTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(reportTimeFormatter)

private enum class ReportRangeMode(val label: String) { RECENT("近半年"), FULL_YEAR("全年"), CUSTOM("自定义月份") }

/** 分析报告子中心：永久档案、生成入口、只读模板卡片与详情导航都在本机完成。 */
@Composable
internal fun AnalysisReportsContent(vm: MainViewModel, onOpenAiSettings: () -> Unit) {
    val reports by vm.analysisReports.collectAsState()
    val generating by vm.reportGenerating.collectAsState()
    val reportError by vm.reportError.collectAsState()
    val lastGeneratedId by vm.lastGeneratedReportId.collectAsState()
    val aiConfig by vm.aiConfig.collectAsState()
    val aiLoaded by vm.aiLoaded.collectAsState()
    val template by vm.promptTemplate.collectAsState()
    val customTemplate by vm.promptTemplateIsCustom.collectAsState()
    var openedReportId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showRangePicker by rememberSaveable { mutableStateOf(false) }
    var showTemplateEditor by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(lastGeneratedId) {
        val id = lastGeneratedId
        if (id != null) {
            showRangePicker = false
            showTemplateEditor = false
            openedReportId = id
            vm.consumeGeneratedReportId()
        }
    }

    val openedReport = openedReportId?.let { id -> reports.firstOrNull { it.id == id } }
    if (openedReportId != null) {
        if (openedReport != null) {
            ReportDetail(
                report = openedReport,
                vm = vm,
                onBack = { openedReportId = null }
            )
        } else {
            Column(
                Modifier.fillMaxSize().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("正在打开这份报告…", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { openedReportId = null }) { Text("返回报告列表") }
            }
        }
        return
    }
    if (showTemplateEditor) {
        PromptTemplateEditor(vm = vm, onBack = { showTemplateEditor = false })
        return
    }

    val colors = MaterialTheme.colorScheme
    var intervalFilter by rememberSaveable { mutableStateOf("") }
    var timeFilter by rememberSaveable { mutableStateOf("all") }
    val intervals = remember(reports) { reports.map { it.intervalLabel }.distinct() }
    LaunchedEffect(intervals, intervalFilter) {
        if (intervalFilter.isNotEmpty() && intervalFilter !in intervals) intervalFilter = ""
    }
    val timeOptions = listOf("all" to "全部时间", "7d" to "近 7 天生成", "30d" to "近 30 天生成")
    val filteredReports = remember(reports, intervalFilter, timeFilter) {
        val now = System.currentTimeMillis()
        val cutoff = when (timeFilter) {
            "7d" -> now - 7L * 24 * 60 * 60 * 1000
            "30d" -> now - 30L * 24 * 60 * 60 * 1000
            else -> Long.MIN_VALUE
        }
        reports.filter { (intervalFilter.isEmpty() || it.intervalLabel == intervalFilter) && it.generatedAt >= cutoff }
            .sortedWith(compareByDescending<AnalysisReportEntity> { it.generatedAt }.thenByDescending { it.id })
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(4.dp))
        Text("听歌分析报告", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground)
        Spacer(Modifier.height(4.dp))
        Text(
            "选一段时间，让私人听歌报告撰写者把真实播放写成有记忆点的篇章。报告永久保存在本机，直到你主动删除。",
            fontSize = 12.sp, lineHeight = 19.sp, color = colors.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))

        // 配置状态只显示模型名等非敏感信息，Key 从不回到 UI。
        when {
            !aiLoaded -> InfoPanel(
                title = "正在读取本机 AI 配置…", body = "读取完成前不会发出任何网络请求。",
                icon = Icons.Rounded.Lock, container = colors.surfaceVariant, accent = colors.onSurfaceVariant
            )
            aiConfig == null -> InfoPanel(
                title = "尚未配置 AI 接口", body = "可以浏览模板与旧报告；生成前请先到设置保存接口配置。",
                icon = Icons.Rounded.Lock, container = colors.tertiaryContainer.copy(alpha = 0.70f), accent = colors.onTertiaryContainer,
                actionLabel = "去设置配置", onAction = onOpenAiSettings
            )
            else -> InfoPanel(
                title = "AI 接口已就绪 · ${aiConfig?.model.orEmpty()}",
                body = "仅在你点击生成后请求所选区间；只发送区间聚合和渲染后的提示词，不发送音频、历史明细或 API Key。",
                icon = Icons.Rounded.Lock, container = colors.primaryContainer.copy(alpha = 0.64f), accent = colors.onPrimaryContainer
            )
        }
        if (generating) {
            Spacer(Modifier.height(9.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.primaryContainer.copy(alpha = 0.74f)).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("正在撰写区间听歌报告…", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.onPrimaryContainer)
                }
                Spacer(Modifier.height(9.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.primary, trackColor = colors.surface.copy(alpha = 0.6f))
                Spacer(Modifier.height(7.dp))
                Text("请保持网络可用；离开此页不会中断。成功返回并保存前，不会新增任何报告。", fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant)
            }
        }
        reportError?.let { error ->
            Spacer(Modifier.height(9.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.errorContainer).padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = colors.onErrorContainer, modifier = Modifier.padding(top = 2.dp).size(19.dp))
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text("这次没有生成新报告", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.onErrorContainer)
                    Spacer(Modifier.height(2.dp))
                    Text(error, fontSize = 12.sp, lineHeight = 18.sp, color = colors.onErrorContainer)
                }
                IconButton(onClick = { vm.clearReportError() }) {
                    Icon(Icons.Rounded.Close, "关闭提示", tint = colors.onErrorContainer, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(13.dp))
        Button(
            onClick = { showRangePicker = true }, enabled = !generating && aiLoaded, modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (generating) "报告生成中…" else "生成分析报告", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { showTemplateEditor = true }, enabled = !generating, modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("编辑提示词模板", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(11.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface).padding(15.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (customTemplate) Icons.Rounded.Edit else Icons.Rounded.Lock, null, tint = colors.secondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
                Text(
                    if (customTemplate) "当前提示词模板 · 本机自定义" else "当前提示词模板 · 内置默认（只读）",
                    fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.onSurface, modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(7.dp))
            Text(
                template.replace('\n', ' ').trim().take(150) + if (template.length > 150) "…" else "",
                fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant,
                maxLines = 3, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(7.dp))
            Text(
                if (customTemplate) "模板仅保存在本机，重启后仍默认使用；只有点上方按钮才会进入编辑。"
                else "默认模板锁定为只读；只有点“编辑提示词模板”后才会打开编辑框。",
                fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("报告档案", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground)
            Spacer(Modifier.width(8.dp))
            Text("${reports.size} 份 · 仅本机可见", fontSize = 12.sp, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(9.dp))
        if (reports.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ReportFilterMenu(
                    selectedLabel = intervalFilter.ifEmpty { "全部区间" },
                    options = listOf("" to "全部区间") + intervals.map { it to it },
                    onSelected = { intervalFilter = it }, modifier = Modifier.weight(1f)
                )
                ReportFilterMenu(
                    selectedLabel = timeOptions.firstOrNull { it.first == timeFilter }?.second ?: "全部时间",
                    options = timeOptions, onSelected = { timeFilter = it }, modifier = Modifier.weight(1f)
                )
            }
            if (intervalFilter.isNotEmpty() || timeFilter != "all") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("筛选后 ${filteredReports.size} 份", fontSize = 11.sp, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                    TextButton(onClick = { intervalFilter = ""; timeFilter = "all" }) { Text("清除筛选", fontSize = 12.sp) }
                }
            } else {
                Spacer(Modifier.height(4.dp))
            }
        }
        when {
            reports.isEmpty() -> EmptyReportsCard("还没有分析报告", "选择一段真实的听歌区间，生成成功后才会在这里留下第一份永久报告。")
            filteredReports.isEmpty() -> EmptyReportsCard("当前筛选下没有报告", "换一个区间或生成时间，或者清除筛选查看全部永久报告。")
            else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredReports.forEach { report ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp)).background(colors.surface)
                            .clickable { openedReportId = report.id }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(report.intervalLabel, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${formatReportTime(report.generatedAt)} · ${if (report.templateVersion == PromptTemplateDefaults.VERSION_CUSTOM) "本机自定义模板" else "内置默认模板"}",
                                fontSize = 11.sp, color = colors.onSurfaceVariant
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                report.summary.replace('\n', ' '), fontSize = 12.sp, lineHeight = 18.sp,
                                color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(5.dp))
                            Text("永久保存 · 点开阅读全文", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.primary)
                        }
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.AutoAwesome, null, tint = colors.tertiary)
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "报告保存生成时的区间统计快照与 AI 正文；之后再听歌或删除原始历史，都不会改写它。删除报告仅删除所选的一份。",
            fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant
        )
        Spacer(Modifier.height(28.dp))
    }

    if (showRangePicker) {
        ReportRangePickerSheet(
            vm = vm,
            onDismiss = { showRangePicker = false },
            onGenerate = { range ->
                showRangePicker = false
                vm.generateAnalysisReport(range)
            },
            onOpenAiSettings = {
                showRangePicker = false
                onOpenAiSettings()
            }
        )
    }
}

@Composable
private fun InfoPanel(
    title: String, body: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    container: Color, accent: Color, actionLabel: String? = null, onAction: (() -> Unit)? = null
) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(container).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = accent)
        }
        Spacer(Modifier.height(5.dp))
        Text(body, fontSize = 12.sp, lineHeight = 18.sp, color = accent.copy(alpha = 0.88f))
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(5.dp))
            TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)) {
                Text(actionLabel, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun EmptyReportsCard(title: String, body: String) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.surface)
            .padding(horizontal = 22.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = colors.tertiary, modifier = Modifier.size(32.dp))
            Spacer(Modifier.height(9.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = colors.onSurface)
            Spacer(Modifier.height(5.dp))
            Text(body, textAlign = TextAlign.Center, fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun ReportFilterMenu(
    selectedLabel: String, options: List<Pair<String, String>>, onSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { expanded = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(selectedLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.ExpandMore, "展开筛选选项", modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label, fontWeight = if (value == options.firstOrNull { it.first == value }?.first) FontWeight.Normal else FontWeight.Normal) },
                    onClick = { expanded = false; onSelected(value) }
                )
            }
        }
    }
}

@Composable
private fun ReportDetail(report: AnalysisReportEntity, vm: MainViewModel, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val plainText = reportPlainText(report)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回报告列表", tint = colors.onSurface)
            }
            Text("报告详情", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground)
        }
        Spacer(Modifier.height(6.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.primaryContainer.copy(alpha = 0.64f)).padding(17.dp)) {
            Text(report.intervalLabel, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimaryContainer)
            Spacer(Modifier.height(6.dp))
            Text(
                "生成于 ${formatReportTime(report.generatedAt)} · 报告 #${report.id}",
                fontSize = 12.sp, color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "模型：${report.modelName} · ${if (report.templateVersion == PromptTemplateDefaults.VERSION_CUSTOM) "本机自定义模板" else "内置默认模板"}",
                fontSize = 12.sp, color = colors.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "生成时的区间统计快照", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onSurface
        )
        Spacer(Modifier.height(6.dp))
        Text(
            report.summary, fontSize = 13.sp, lineHeight = 21.sp, color = colors.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surface.copy(alpha = 0.74f)).padding(14.dp)
        )
        Spacer(Modifier.height(15.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = colors.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text("AI 听歌分析", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
        }
        Spacer(Modifier.height(8.dp))
        SelectionContainer {
            Text(report.content, fontSize = 15.sp, lineHeight = 25.sp, color = colors.onSurface)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "以上正文在生成成功时保存；它不是实时摘要，后续播放或清空原始历史都不会改写这份报告。",
            fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant
        )
        Spacer(Modifier.height(15.dp))
        Button(onClick = { copyReportText(context, plainText) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("复制报告全文", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { shareReportText(context, plainText) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("分享纯文本")
        }
        Spacer(Modifier.height(8.dp))
        TextButton(
            onClick = { confirmDelete = true }, colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text("删除这份报告", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(5.dp))
        Text(
            "复制/分享只处理已保存的纯文本，不会调用 AI，也不包含 API 配置。系统分享会把文本交给你选择的目标应用。",
            fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant
        )
        Spacer(Modifier.height(28.dp))
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这份分析报告？") },
            text = {
                Text(
                    "将永久删除「${report.intervalLabel}」于 ${formatReportTime(report.generatedAt)} 生成的这份报告（#${report.id}）。\n\n" +
                        "其他报告、月记/年记、原始历史和提示词模板都会保留；此操作不可撤销。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteAnalysisReport(report.id) { onBack() }
                }) { Text("确认删除这份", color = colors.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("保留") } }
        )
    }
}

private fun reportPlainText(report: AnalysisReportEntity): String = buildString {
    append("听歌分析报告｜").append(report.intervalLabel).append('\n')
    append("生成时间：").append(formatReportTime(report.generatedAt)).append('\n')
    append("模型：").append(report.modelName).append('\n')
    append("模板：").append(if (report.templateVersion == PromptTemplateDefaults.VERSION_CUSTOM) "本机自定义模板" else "内置默认模板").append("\n\n")
    append(report.content).append("\n\n")
    append("—— 生成时的区间统计快照 ——\n").append(report.summary).append('\n')
}

private fun copyReportText(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard?.setPrimaryClip(ClipData.newPlainText("听歌分析报告", text))
    Toast.makeText(context, "报告全文已复制到本机剪贴板", Toast.LENGTH_SHORT).show()
}

private fun shareReportText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "我的听歌分析报告")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "分享报告纯文本"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportRangePickerSheet(
    vm: MainViewModel, onDismiss: () -> Unit, onGenerate: (AnalysisRange) -> Unit, onOpenAiSettings: () -> Unit
) {
    val history by vm.allHistory.collectAsState()
    val aiConfig by vm.aiConfig.collectAsState()
    val aiLoaded by vm.aiLoaded.collectAsState()
    val generating by vm.reportGenerating.collectAsState()
    val now = remember { LocalDate.now() }
    var mode by rememberSaveable { mutableStateOf(ReportRangeMode.RECENT) }
    var selectedYear by rememberSaveable { mutableStateOf(now.year) }
    var startMonth by rememberSaveable { mutableStateOf(1) }
    var endMonth by rememberSaveable { mutableStateOf(6) }
    val range = remember(mode, selectedYear, startMonth, endMonth) {
        when (mode) {
            ReportRangeMode.RECENT -> AnalysisRange.recentSixMonths(now)
            ReportRangeMode.FULL_YEAR -> AnalysisRange.fullYear(selectedYear)
            ReportRangeMode.CUSTOM -> AnalysisRange(MonthKey(selectedYear, startMonth), MonthKey(selectedYear, endMonth))
        }
    }
    val preview = remember(history, range) { ListeningJournal.aggregate(history, range) }
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
                .padding(horizontal = 22.dp).padding(bottom = 26.dp)
        ) {
            Text("选择分析区间", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.onSurface)
            Spacer(Modifier.height(4.dp))
            Text("只统计所选自然月，首尾月份都包含；区间外的播放不会进入预览、提示词或报告。", fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(13.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                ReportRangeMode.entries.forEach { item ->
                    val selected = mode == item
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(13.dp))
                            .background(if (selected) colors.primary else colors.surfaceVariant)
                            .clickable { mode = item }.padding(vertical = 10.dp, horizontal = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(item.label, fontSize = 13.sp, maxLines = 1, fontWeight = FontWeight.Bold, color = if (selected) colors.onPrimary else colors.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (mode != ReportRangeMode.RECENT) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface.copy(alpha = 0.74f)).padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selectedYear-- }, enabled = selectedYear > 1970) {
                        Icon(Icons.Rounded.Remove, "上一年")
                    }
                    Text(
                        if (mode == ReportRangeMode.FULL_YEAR) "${selectedYear} 年 · 全年 1—12 月" else "${selectedYear} 年",
                        modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.onSurface
                    )
                    IconButton(onClick = { selectedYear++ }, enabled = selectedYear < now.year) {
                        Icon(Icons.Rounded.Add, "下一年")
                    }
                }
                if (mode == ReportRangeMode.CUSTOM) {
                    Spacer(Modifier.height(11.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        MonthStepper(
                            label = "起始月", month = startMonth, modifier = Modifier.weight(1f),
                            canDecrease = startMonth > 1, canIncrease = startMonth < 12,
                            onDecrease = {
                                if (startMonth > 1) {
                                    startMonth--
                                    if (endMonth < startMonth) endMonth = startMonth
                                }
                            },
                            onIncrease = {
                                if (startMonth < 12) {
                                    startMonth++
                                    if (endMonth < startMonth) endMonth = startMonth
                                }
                            }
                        )
                        MonthStepper(
                            label = "结束月", month = endMonth, modifier = Modifier.weight(1f),
                            canDecrease = endMonth > 1, canIncrease = endMonth < 12,
                            onDecrease = {
                                if (endMonth > 1) {
                                    endMonth--
                                    if (startMonth > endMonth) startMonth = endMonth
                                }
                            },
                            onIncrease = {
                                if (endMonth < 12) {
                                    endMonth++
                                    if (startMonth > endMonth) startMonth = endMonth
                                }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(11.dp))
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp)).background(colors.primaryContainer.copy(alpha = 0.67f)).padding(16.dp)) {
                Text("本次统计区间", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(3.dp))
                Text(range.label, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimaryContainer)
                Spacer(Modifier.height(5.dp))
                Text("${range.start.storageKey} 至 ${range.end.storageKey} · 共 ${range.monthCount} 个自然月", fontSize = 12.sp, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Text(
                    "${preview.totalPlays} 次播放 · ${preview.uniqueTracks} 首曲目 · ${preview.uniqueArtists} 位歌手 · ${preview.activeDays} 个活跃日",
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onSurface
                )
            }
            Spacer(Modifier.height(10.dp))
            when {
                !aiLoaded -> Text("正在读取本机 AI 配置…", fontSize = 12.sp, color = colors.onSurfaceVariant)
                aiConfig == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "尚未配置 AI 接口，当前不会发出请求。请先到设置保存配置。",
                        fontSize = 12.sp, lineHeight = 18.sp, color = colors.error, modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenAiSettings) { Text("去设置") }
                }
                preview.totalPlays == 0 -> Text(
                    "这个区间暂无播放记录，不会发出 AI 请求，也不会保存空报告。请换一个区间。",
                    fontSize = 12.sp, lineHeight = 18.sp, color = colors.error
                )
                else -> Text(
                    "模型：${aiConfig?.model.orEmpty()}。请求只包含此区间的聚合数据与渲染后的模板说明；新报告新增保存，不覆盖旧报告。",
                    fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(15.dp))
            Button(
                onClick = { onGenerate(range) },
                enabled = aiLoaded && aiConfig != null && !generating && preview.totalPlays > 0,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (generating) "正在生成…" else "生成并保存这份报告", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(5.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("先不生成") }
        }
    }
}

@Composable
private fun MonthStepper(
    label: String, month: Int, modifier: Modifier = Modifier,
    canDecrease: Boolean, canIncrease: Boolean, onDecrease: () -> Unit, onIncrease: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(17.dp)).background(colors.surface.copy(alpha = 0.74f)).padding(horizontal = 5.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, fontSize = 11.sp, color = colors.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = onDecrease, enabled = canDecrease,
                contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)
            ) { Icon(Icons.Rounded.Remove, "起始月减一或结束月减一", modifier = Modifier.size(17.dp)) }
            Text("$month 月", modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.onSurface)
            OutlinedButton(
                onClick = onIncrease, enabled = canIncrease,
                contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)
            ) { Icon(Icons.Rounded.Add, "起始月加一或结束月加一", modifier = Modifier.size(17.dp)) }
        }
    }
}

@Composable
private fun PromptTemplateEditor(vm: MainViewModel, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var draft by rememberSaveable { mutableStateOf(vm.promptTemplate.value) }
    var validationError by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmRestore by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().widthIn(max = 760.dp).align(Alignment.TopCenter).imePadding()
                .padding(horizontal = 18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 54.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "取消编辑返回", tint = colors.onSurface)
                }
                Column(Modifier.weight(1f)) {
                    Text("编辑提示词模板", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground)
                    Text("编辑中 · 仅保存在本机，未保存的修改不会生效", fontSize = 11.sp, color = colors.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                "可用占位符：{{dateRange}} 表示本次区间名称，{{stats}} 表示聚合统计引用。即使删掉占位符，应用仍会安全附加真实区间统计并隔离模板与数据。",
                fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(9.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it; validationError = null },
                modifier = Modifier.fillMaxWidth().weight(1f),
                label = { Text("提示词模板正文") },
                placeholder = { Text("写下你希望私人听歌报告撰写者遵循的风格、结构与边界…") },
                isError = validationError != null,
                supportingText = {
                    Text(validationError ?: "${draft.length} / ${PromptTemplateDefaults.MAX_TEMPLATE_CHARS} 字符 · 仅本机保存")
                },
                textStyle = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "模板只定义写作方式，不能扩大数据范围；请求仍只包含所选区间的聚合。点击保存后会替换本机后续默认模板，取消不会改动当前模板或任何旧报告。",
                fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(11.dp))
            Button(
                onClick = {
                    val invalid = PromptTemplateRules.validate(draft)
                    if (invalid != null) validationError = invalid
                    else if (vm.savePromptTemplate(draft)) onBack()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Save, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("保存模板到本机", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(7.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("取消") }
                OutlinedButton(onClick = { confirmRestore = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("恢复默认")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("恢复内置默认模板？") },
            text = { Text("当前本机自定义模板会被清除，之后默认使用只读的内置模板。已有分析报告和原始听歌统计保持不变。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    if (vm.restoreDefaultPromptTemplate()) onBack()
                }) { Text("恢复默认", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("继续编辑") } }
        )
    }
}
