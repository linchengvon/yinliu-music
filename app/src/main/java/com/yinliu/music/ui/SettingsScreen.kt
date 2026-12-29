package com.yinliu.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yinliu.music.MainViewModel
import com.yinliu.music.ai.AiConfig
import com.yinliu.music.ai.AiConfigRules
import com.yinliu.music.ai.SummaryPeriod
import com.yinliu.music.domain.AudioFilterMode
import com.yinliu.music.ui.theme.ThemeMode

/** 设置页：外观、统计入口、可选 AI 配置与仅由用户主动触发的总结。 */
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit, onOpenStats: () -> Unit, onOpenMetadata: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var showAudioFilter by rememberSaveable { mutableStateOf(false) }
    val audioFilter by vm.audioFilter.collectAsState()
    if (showAudioFilter) {
        AudioFilterScreen(vm, onBack = { showAudioFilter = false })
        return
    }
    val mode by vm.themeMode.collectAsState()
    val stats by vm.stats.collectAsState()
    val config by vm.aiConfig.collectAsState()
    val configLoaded by vm.aiLoaded.collectAsState()
    val searchEnabled by vm.aiSearchEnabled.collectAsState()
    val generating by vm.aiGenerating.collectAsState()
    val summary by vm.aiSummary.collectAsState()
    val error by vm.aiError.collectAsState()
    var editConfig by remember { mutableStateOf(false) }
    var confirmClearConfig by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = colors.onSurface) }
            Column(Modifier.weight(1f)) {
                Text("设置", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground)
                Text("把「心乐」调成你喜欢的模样", fontSize = 12.sp, color = colors.onSurfaceVariant)
            }
            Surface(shape = RoundedCornerShape(12.dp), color = colors.primaryContainer) {
                Text("XINLE", Modifier.padding(horizontal = 10.dp, vertical = 6.dp), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimaryContainer, letterSpacing = 1.2.sp)
            }
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            // 外观：三个选项同一组单选，立即生效并仅保存在本机。
            SectionCard {
                SectionTitle(Icons.Rounded.Palette, "外观与昼夜主题", "浅色如白昼云朵，深色如夜航星海")
                Spacer(Modifier.height(13.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { item ->
                        val selected = item == mode
                        val icon = when (item) {
                            ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                            ThemeMode.LIGHT -> Icons.Rounded.LightMode
                            ThemeMode.DARK -> Icons.Rounded.DarkMode
                        }
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(17.dp))
                                .background(if (selected) colors.primary else colors.surfaceVariant)
                                .border(1.dp, if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(17.dp))
                                .clickable { vm.setThemeMode(item) }.padding(vertical = 12.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(icon, null, tint = if (selected) colors.onPrimary else colors.onSurfaceVariant, modifier = Modifier.size(21.dp))
                            Spacer(Modifier.height(5.dp))
                            Text(item.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) colors.onPrimary else colors.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(9.dp))
                Text("所有页面与弹层共用同一套主题；切换不需要联网，也不需要重启应用。", fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(12.dp))

            // 统计入口：与首页相同，读取全量播放历史，不依赖 AI。
            val statShape = RoundedCornerShape(23.dp)
            Row(
                Modifier.fillMaxWidth().clip(statShape).background(Brush.horizontalGradient(listOf(colors.surface, colors.tertiaryContainer.copy(alpha = 0.62f))))
                    .border(1.dp, colors.tertiary.copy(alpha = 0.16f), statShape).clickable(onClick = onOpenStats).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(15.dp)).background(colors.tertiary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.BarChart, null, tint = colors.tertiary, modifier = Modifier.size(23.dp))
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("我的听歌星光", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = colors.onSurface)
                    Text("今日 ${stats.todayCount} 次  ·  本月 ${stats.monthCount} 次  ·  本年 ${stats.yearCount} 次", fontSize = 11.sp, color = colors.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "打开听歌统计", tint = colors.tertiary)
            }
            Spacer(Modifier.height(12.dp))

            // 识别范围：在本机屏蔽录音/目录，或只保留白名单文件夹。
            val filterShape = RoundedCornerShape(23.dp)
            val filterSummary = when {
                audioFilter.mode == AudioFilterMode.WHITELIST ->
                    "文件夹白名单 · 已允许 ${audioFilter.allowedFolders.size} 个文件夹"
                audioFilter.blockedSongUris.isEmpty() && audioFilter.blockedFolders.isEmpty() ->
                    "排除屏蔽 · 目前保留全部音频"
                else ->
                    "排除屏蔽 · 已隐藏 ${audioFilter.blockedSongUris.size} 首音频、${audioFilter.blockedFolders.size} 个文件夹"
            }
            Row(
                Modifier.fillMaxWidth().clip(filterShape)
                    .background(Brush.horizontalGradient(listOf(colors.surface, colors.secondaryContainer.copy(alpha = 0.58f))))
                    .border(1.dp, colors.secondary.copy(alpha = 0.18f), filterShape)
                    .clickable { showAudioFilter = true }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(15.dp)).background(colors.secondary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.VisibilityOff, null, tint = colors.secondary, modifier = Modifier.size(23.dp))
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("音频识别与屏蔽", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = colors.onSurface)
                    Text(filterSummary, fontSize = 11.sp, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "打开音频识别与屏蔽", tint = colors.secondary)
            }
            Spacer(Modifier.height(12.dp))

            // 元数据补全独立入口：未配置 AI 时会给出提示，不会发送请求或修改标签。
            val metadataShape = RoundedCornerShape(23.dp)
            Row(
                Modifier.fillMaxWidth().clip(metadataShape)
                    .background(Brush.horizontalGradient(listOf(colors.surface, colors.primaryContainer.copy(alpha = 0.48f))))
                    .border(1.dp, colors.primary.copy(alpha = 0.18f), metadataShape)
                    .clickable(onClick = onOpenMetadata).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(15.dp)).background(colors.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = colors.primary, modifier = Modifier.size(23.dp))
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("AI 标签管家", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = colors.onSurface)
                    Text("只补缺失元数据 · 高置信才可写 · 可逐条确认或撤回", fontSize = 11.sp, color = colors.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "打开 AI 标签管家", tint = colors.primary)
            }
            Spacer(Modifier.height(12.dp))

            // AI：默认不配置、不联网。Key 加密落盘后绝不回显/记录。
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(39.dp).clip(CircleShape).background(Brush.linearGradient(listOf(colors.primaryContainer, colors.secondaryContainer))), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = colors.primary, modifier = Modifier.size(21.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("AI 灵感总结", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = colors.onSurface)
                        Text("可选功能 · 兼容 OpenAI Chat Completions", fontSize = 11.sp, color = colors.onSurfaceVariant)
                    }
                    Surface(shape = RoundedCornerShape(10.dp), color = if (config != null) colors.primaryContainer else colors.surfaceVariant) {
                        Text(if (config != null) "已配置" else "未配置", Modifier.padding(horizontal = 8.dp, vertical = 4.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (config != null) colors.primary else colors.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(11.dp))
                Text("仅在你点击「生成」时，把对应周期的本地播放次数与你填写的请求参数发送到你配置的接口，换取一小段总结文字。未配置或未点击时不会发出任何 AI 网络请求；本地播放、统计和歌单完全不受影响。", fontSize = 12.sp, lineHeight = 19.sp, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                when {
                    !configLoaded -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp, color = colors.primary)
                        Spacer(Modifier.width(8.dp)); Text("正在读取本机安全存储…", fontSize = 12.sp, color = colors.onSurfaceVariant)
                    }
                    config != null -> {
                        val saved = config!!
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surfaceVariant.copy(alpha = 0.58f)).padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Lock, null, tint = colors.primary, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("API Key 已加密存储 · 不回显", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(saved.baseUrl, fontSize = 11.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("模型：${saved.model}", fontSize = 11.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(9.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { editConfig = true }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                                Text("修改配置", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = { confirmClearConfig = true }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("清除配置", fontSize = 12.sp)
                            }
                        }
                    }
                    else -> Button(
                        onClick = { editConfig = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
                    ) { Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp)); Spacer(Modifier.width(7.dp)); Text("配置 AI 接口", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                }
                Spacer(Modifier.height(13.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { vm.setAiSearchEnabled(!searchEnabled) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("补全元数据时启用联网搜索", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                        Text("默认关闭。开启后，应用先从标题或分P提取干净歌名查询 iTunes 公开音乐目录（日本/美国），只发送这些检索词；目录无命中再依次查询百度、必应网页。只有连标题线索都没有时才比对本地曲库。返回的目录记录（标题/歌手/专辑）或网页摘要交 AI 核对；此搜索过程不上传音频、简介、文件路径或密钥。", fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = searchEnabled, onCheckedChange = { vm.setAiSearchEnabled(it) })
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))
                Spacer(Modifier.height(13.dp))
                Text("生成一段属于此刻的听歌小结", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                Text("只发送今日 / 本月 / 本年的真实播放次数，不发送 MP3 文件、路径或账号信息。", fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(9.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(SummaryPeriod.TODAY to "今日总结", SummaryPeriod.MONTH to "月度总结", SummaryPeriod.YEAR to "年度总结").forEach { (period, label) ->
                        FilledTonalButton(
                            onClick = { vm.generateSummary(period) }, enabled = config != null && !generating, modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 9.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer)
                        ) { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                    }
                }
                if (generating) {
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.primary)
                        Spacer(Modifier.width(9.dp)); Text("正在等待 AI 回应，本地音乐照常播放…", fontSize = 12.sp, color = colors.onSurfaceVariant)
                    }
                }
                if (error != null) {
                    Spacer(Modifier.height(12.dp))
                    Surface(shape = RoundedCornerShape(15.dp), color = colors.errorContainer, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Rounded.Info, null, tint = colors.onErrorContainer, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(error!!, fontSize = 12.sp, lineHeight = 18.sp, color = colors.onErrorContainer)
                        }
                    }
                }
                if (summary != null) {
                    Spacer(Modifier.height(12.dp))
                    Surface(shape = RoundedCornerShape(18.dp), color = colors.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("AI 为你写下的听歌小结", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                            }
                            Spacer(Modifier.height(7.dp))
                            Text(summary!!, fontSize = 14.sp, lineHeight = 23.sp, color = colors.onPrimaryContainer)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surfaceVariant.copy(alpha = 0.5f)).padding(14.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.CheckCircle, null, tint = colors.tertiary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("隐私优先：AI 为可选功能；API 配置使用 Android Keystore 加密保存在本机，不写入源码、日志或备份。清除配置后即刻恢复纯本地离线体验。", fontSize = 11.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    if (editConfig) {
        AiConfigDialog(
            existing = config,
            onDismiss = { editConfig = false },
            onSave = { candidate -> vm.saveAiConfig(candidate.baseUrl, candidate.apiKey, candidate.model, candidate.extraBodyJson); editConfig = false }
        )
    }
    if (confirmClearConfig) {
        AlertDialog(
            onDismissRequest = { confirmClearConfig = false },
            title = { Text("清除 AI 接口配置？", fontWeight = FontWeight.Bold) },
            text = { Text("将删除本机加密保存的 API 地址、Key 与模型配置，并清除当前页面已生成/正在显示的总结文案；听歌统计不受影响，之后可重新填写。") },
            confirmButton = { TextButton(onClick = { vm.clearAiConfig(); confirmClearConfig = false }) { Text("清除", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmClearConfig = false }) { Text("保留") } }
        )
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(23.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface).border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), shape).padding(16.dp)) { content() }
}

@Composable
private fun SectionTitle(icon: ImageVector, title: String, subtitle: String) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = colors.primary, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = colors.onSurface)
            Text(subtitle, fontSize = 11.sp, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun AiConfigDialog(existing: AiConfig?, onDismiss: () -> Unit, onSave: (AiConfig) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var baseUrl by remember { mutableStateOf(existing?.baseUrl.orEmpty()) }
    var apiKey by remember { mutableStateOf("") }
    var model by remember { mutableStateOf(existing?.model.orEmpty()) }
    var extra by remember { mutableStateOf(existing?.extraBodyJson.orEmpty()) }
    var showKey by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    fun commit() {
        val effectiveKey = if (apiKey.isBlank() && existing != null) existing.apiKey else apiKey
        val candidate = AiConfig(baseUrl = baseUrl, apiKey = effectiveKey, model = model, extraBodyJson = extra)
        val invalid = AiConfigRules.validate(candidate)
        if (invalid != null) {
            validationError = invalid
        } else {
            validationError = null
            onSave(candidate)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = { Text(if (existing == null) "配置 AI 接口" else "修改 AI 配置", fontWeight = FontWeight.ExtraBold, color = colors.onSurface) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("兼容 OpenAI Chat Completions 的服务。地址仅允许 HTTPS（本机 localhost 调试可用 HTTP）；Key 只写入 Android Keystore 加密存储。", fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it; validationError = null }, label = { Text("Base URL") }, placeholder = { Text("https://api.openai.com/v1") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = apiKey, onValueChange = { apiKey = it; validationError = null }, label = { Text("API Key") },
                    placeholder = { Text(if (existing != null) "留空则沿用已保存的 Key" else "sk-…（仅保存在本机）") },
                    supportingText = { if (existing != null) Text("已保存的 Key 不会回显；留空保持不变", fontSize = 10.sp) },
                    singleLine = true, visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { IconButton(onClick = { showKey = !showKey }) { Icon(if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = if (showKey) "隐藏 API Key" else "显示 API Key") } },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(value = model, onValueChange = { model = it; validationError = null }, label = { Text("模型名称") }, placeholder = { Text("例如 gpt-4o-mini") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = extra, onValueChange = { extra = it; validationError = null }, label = { Text("高级请求参数（可选 JSON 对象）") }, placeholder = { Text("{ \"temperature\": 0.7 }") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(5.dp))
                Text("额外字段原样合并进请求体，但禁止覆盖 model、messages、stream。", fontSize = 10.sp, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(colors.surfaceVariant.copy(alpha = 0.6f)).padding(10.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Lock, null, tint = colors.primary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("点击保存才会写入配置；保存与生成总结前都不会联网。开启系统备份已禁用，Key 不进入源码或日志。", fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant)
                }
                if (validationError != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(validationError!!, color = colors.error, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
        },
        confirmButton = { Button(onClick = { commit() }, shape = RoundedCornerShape(13.dp)) { Text("保存到本机", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
