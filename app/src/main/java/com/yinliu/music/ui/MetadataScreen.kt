package com.yinliu.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yinliu.music.MainViewModel
import com.yinliu.music.data.SongEntity
import com.yinliu.music.data.TagCandidateEntity
import com.yinliu.music.data.TagEditBackupEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * AI 只做标签助手：请求由用户发起，结果只进待确认区；低置信/推断/需核对项不会进入批量写入。
 * 页面不显示 API Key，也不展示模型原始响应或任何搜索凭证。
 */
@Composable
fun MetadataScreen(vm: MainViewModel, songs: List<SongEntity>, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val config by vm.aiConfig.collectAsState()
    val loaded by vm.aiLoaded.collectAsState()
    val searchEnabled by vm.aiSearchEnabled.collectAsState()
    val selectedUri by vm.metadataSelectedUri.collectAsState()
    val candidates by vm.metadataCandidates.collectAsState()
    val backups by vm.metadataBackups.collectAsState()
    val ui by vm.metadataUi.collectAsState()
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val selectedSong = songs.firstOrNull { it.uri == selectedUri }
    val pending = candidates.filter { it.status == TagCandidateEntity.STATUS_PENDING }
    val failed = candidates.filter { it.status == TagCandidateEntity.STATUS_FAILED }
    val applied = candidates.filter { it.status == TagCandidateEntity.STATUS_APPLIED }
    val autoPending = pending.filter { it.autoEligible }
    var overwrite by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回设置", tint = colors.onSurface) }
            Column(Modifier.weight(1f)) {
                Text("AI 标签管家", fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground)
                Text("只补元数据 · 建议先看后写 · 可撤回", fontSize = 12.sp, color = colors.onSurfaceVariant)
            }
            Surface(shape = RoundedCornerShape(12.dp), color = colors.primaryContainer) {
                Text("LOCAL GUARD", Modifier.padding(horizontal = 9.dp, vertical = 6.dp), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimaryContainer)
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(shape = RoundedCornerShape(22.dp), color = colors.surface, border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(colors.primaryContainer, colors.secondaryContainer))), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = colors.primary, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(11.dp))
                            Column(Modifier.weight(1f)) {
                                Text("先检查，再确认写入", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = colors.onSurface)
                                Text("不修改音频本体；只改已选本地 MP3 或下载后的 M4A 标签", fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(11.dp))
                        GuardLine(Icons.Rounded.Wifi, "默认不联网。只有你配置并点击“开始检查”或下载时，才会向你的 AI 接口发送歌名/文件名等候选元数据，不传音频文件。")
                        GuardLine(Icons.Rounded.Search, "联网搜索${if (searchEnabled) "已开启" else "已关闭"}：${if (searchEnabled) "有歌名或分P线索时，应用先从标题提取干净歌名查询 iTunes 公开音乐目录（JP/US）；目录无命中再查百度、必应网页，把真实结果的标题与摘要交给 AI 核对；只有连标题线索都没有时才比对本地曲库，本地候选不是网页证据，必须人工确认。" else "不访问搜索引擎；AI 只能凭现有信息推断，全部标为“推断”，不会自动写入。"}")
                        GuardLine(Icons.Rounded.FactCheck, "模型的自报置信度只是线索。本地歌曲不会自动改；只有 AI 标签的标题和歌手都出现在应用真实取得的网页结果中、模型≥85%、证据非空且无人工复核标记时，才允许批量确认；仅出现在本地曲库的候选永远按推断处理。仍建议逐条核对。")
                        GuardLine(Icons.Rounded.Restore, "确认前保留原字段备份；同一批高置信写入可一次撤回。撤回只处理最近一批，不碰歌单、历史与统计数据。")
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
                    Column(Modifier.fillMaxWidth().padding(15.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lock, null, tint = colors.primary, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("接口与范围", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                            Spacer(Modifier.weight(1f))
                            Text(when { !loaded -> "加载中"; config != null -> "已配置"; else -> "未配置" }, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (config != null) colors.primary else colors.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(if (config != null) "模型：${config!!.model} · Key 已加密保存，不回显" else "未配置 AI 接口；点击检查不会发送请求或生成空记录。请回设置页填写兼容 OpenAI Chat Completions 的接口。", fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant)
                        Spacer(Modifier.height(9.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("联网搜索（元数据核对）", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                                Text("开启后先提取干净歌名检索 iTunes 公开音乐目录（JP/US），目录无命中再查百度、必应网页。返回的目录候选中标题与歌手须一致，或网页摘要须真实出现标题和歌手，才保留高置信，否则降级为推断；仅当标题和文件名都没有线索时才查本地曲库。关闭时只做推断。", fontSize = 10.sp, lineHeight = 15.sp, color = colors.onSurfaceVariant)
                            }
                            Switch(checked = searchEnabled, enabled = !ui.running, onCheckedChange = { vm.setAiSearchEnabled(it) })
                        }
                    }
                }
            }
            if (ui.running) {
                item {
                    Surface(shape = RoundedCornerShape(20.dp), color = colors.primaryContainer) {
                        Column(Modifier.fillMaxWidth().padding(15.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 2.dp, color = colors.primary)
                                Spacer(Modifier.width(9.dp))
                                Text("检查中 ${ui.completed}/${ui.total}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.onPrimaryContainer)
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { vm.cancelMetadataCheck() }) { Text("取消", fontWeight = FontWeight.Bold) }
                            }
                            if (ui.total > 0) LinearProgressIndicator(progress = { (ui.completed.toFloat() / ui.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = colors.primary)
                            Spacer(Modifier.height(7.dp))
                            Text("正在处理：${ui.currentTitle.take(48)}", fontSize = 12.sp, color = colors.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("串行、限速每秒 1 首；取消后剩余歌曲不会再发送，已完成结果保留。", fontSize = 10.sp, lineHeight = 15.sp, color = colors.onPrimaryContainer.copy(alpha = 0.8f))
                        }
                    }
                }
            }
            ui.error?.let { error ->
                item {
                    Surface(shape = RoundedCornerShape(18.dp), color = colors.errorContainer) {
                        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Rounded.Warning, null, tint = colors.onErrorContainer, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(error, Modifier.weight(1f), fontSize = 12.sp, lineHeight = 18.sp, color = colors.onErrorContainer)
                            IconButton(onClick = { vm.clearMetadataFeedback() }, modifier = Modifier.size(24.dp)) { Icon(Icons.Rounded.Close, "关闭提示", tint = colors.onErrorContainer) }
                        }
                    }
                }
            }
            ui.message?.let { text ->
                item {
                    Surface(shape = RoundedCornerShape(18.dp), color = colors.secondaryContainer) {
                        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = colors.onSecondaryContainer, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(text, Modifier.weight(1f), fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSecondaryContainer)
                        }
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(22.dp), color = colors.surface, border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))) {
                    Column(Modifier.fillMaxWidth().padding(15.dp)) {
                        Text("检查本地音乐", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = colors.onSurface)
                        Text(if (selectedSong == null) "未指定单曲：只自动检查缺歌手/专辑、标题仍是泛化占位值的本地 MP3。" else "已选：${selectedSong.title} · ${selectedSong.artist.ifBlank { "未知歌手" }}", fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant)
                        Spacer(Modifier.height(9.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { pickerOpen = true }, enabled = !ui.running, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                                Icon(Icons.Rounded.LibraryMusic, null, Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text(if (selectedSong == null) "指定一首" else "更换单曲", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            if (selectedSong != null) TextButton(onClick = { vm.selectMetadataSong(null) }, enabled = !ui.running) { Text("清除选择", fontSize = 12.sp) }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).clickable(enabled = !ui.running) { overwrite = !overwrite }.padding(vertical = 3.dp)) {
                            Checkbox(checked = overwrite, onCheckedChange = { overwrite = it }, enabled = !ui.running)
                            Spacer(Modifier.width(4.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (selectedSong == null) "批量覆盖已有字段" else "允许覆盖已选歌曲的已有字段", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                                Text("默认关闭：只填空缺。批量开启仅允许全部符合条件项；仅指定一首时可直接检查已完整标签。", fontSize = 10.sp, lineHeight = 15.sp, color = colors.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                vm.startMetadataCheck(
                                    selectedUris = selectedSong?.let { listOf(it.uri) },
                                    allowOverwrite = overwrite
                                )
                            },
                            enabled = config != null && loaded && !ui.running,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(15.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(17.dp)); Spacer(Modifier.width(7.dp))
                            Text(if (selectedSong == null) "检查全部符合条件的 MP3" else "让 AI 核对所选这一首", fontWeight = FontWeight.Bold)
                        }
                        Text("已配置且加载完成后可用；同一时间只跑一批。每首完成后立即保存提案，界面可随时离开，任务在后台继续。", fontSize = 10.sp, lineHeight = 15.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 7.dp))
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("待确认", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground)
                    Spacer(Modifier.width(7.dp))
                    Text("${pending.size} 条", fontSize = 12.sp, color = colors.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    FilledTonalButton(
                        onClick = { vm.batchConfirmHighConfidence() },
                        enabled = !ui.running && autoPending.isNotEmpty(),
                        shape = RoundedCornerShape(13.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                    ) { Icon(Icons.Rounded.FactCheck, null, Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text("确认高置信项${if (autoPending.isNotEmpty()) " (${autoPending.size})" else ""}", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
            }
            if (pending.isEmpty()) {
                item { EmptyCandidateCard("暂无待确认提案", "点击上方检查后，AI 的建议会出现在这里；在你确认前原文件不会改变。") }
            } else {
                items(pending, key = { "p-${it.id}" }) { item ->
                    CandidateCard(item, overwrite, ui.running, vm)
                }
            }
            if (failed.isNotEmpty()) {
                item { Text("失败记录（可重试）", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground) }
                items(failed, key = { "f-${it.id}" }) { item -> FailedCandidateCard(item, ui.running, vm) }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("改前备份", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground)
                        Text("${backups.size} 条可撤回批次记录。撤回不会删除下载的音频或歌单。", fontSize = 11.sp, color = colors.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = { vm.undoLastMetadataEdit() }, enabled = backups.isNotEmpty() && !ui.running, shape = RoundedCornerShape(13.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)) {
                        Icon(Icons.Rounded.Undo, null, Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text("撤回最近一批", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (backups.isEmpty()) {
                item { EmptyCandidateCard("还没有 AI 改前备份", "只有用户确认并实际写入才会生成备份；纯提案与失败请求不会留下“已应用”备份。") }
            } else {
                items(backups.take(12), key = { "b-${it.id}" }) { BackupCard(it) }
            }
            if (applied.isNotEmpty()) {
                item {
                    Text("已应用记录", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground)
                }
                items(applied.take(20), key = { "a-${it.id}" }) { item -> AppliedCard(item) }
            }
        }
    }

    if (pickerOpen) {
        SongPickerDialog(
            songs = songs,
            selectedUri = selectedUri,
            onDismiss = { pickerOpen = false },
            onPick = { vm.selectMetadataSong(it); pickerOpen = false }
        )
    }
}

@Composable
private fun GuardLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = colors.primary, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(7.dp))
        Text(text, Modifier.weight(1f), fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun EmptyCandidateCard(title: String, body: String) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(18.dp), color = colors.surfaceVariant.copy(alpha = 0.55f)) {
        Column(Modifier.fillMaxWidth().padding(15.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(body, fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun CandidateCard(item: TagCandidateEntity, overwrite: Boolean, busy: Boolean, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    val source = if (item.origin == TagCandidateEntity.ORIGIN_DOWNLOAD) "下载音频" else "本地 MP3"
    Surface(shape = RoundedCornerShape(22.dp), color = colors.surface, border = androidx.compose.foundation.BorderStroke(1.dp, if (item.autoEligible) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant.copy(alpha = 0.6f))) {
        Column(Modifier.fillMaxWidth().padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(9.dp), color = colors.secondaryContainer) {
                    Text(source, Modifier.padding(horizontal = 8.dp, vertical = 4.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.onSecondaryContainer)
                }
                Spacer(Modifier.width(7.dp))
                Text("置信度 ${(item.confidence * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (item.confidence >= 0.85) colors.primary else colors.tertiary)
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        item.needsReview -> "需人工核对"
                        item.inferenceOnly -> "AI 推断"
                        item.autoEligible -> "高置信 · 可确认"
                        else -> "待确认"
                    },
                    fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(9.dp))
            Text(item.fileName.ifBlank { item.songUri }.take(70), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(7.dp))
            FieldCompare("标题", item.originalTitle, item.proposedTitle)
            FieldCompare("歌手", item.originalArtist, item.proposedArtist)
            FieldCompare("专辑", item.originalAlbum, item.proposedAlbum)
            if (item.evidence.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text("判断依据：${item.evidence.take(240)}", fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant)
            }
            if (item.sourceNote.isNotBlank()) {
                Text("来源备注：${item.sourceNote.take(220)}", fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant)
            }
            if (!item.autoEligible) {
                Spacer(Modifier.height(6.dp))
                Text(
                    when {
                        item.inferenceOnly && !item.needsReview && item.evidence.isBlank() -> "这是没有取得真实联网候选时的 AI 推断，不会自动写入或进入高置信批量；请逐条核对后确认。"
                        item.inferenceOnly -> "本次未取得可核对的真实联网候选（未开启、无匹配或服务不可用），按推断处理，只能逐条确认。"
                        item.needsReview -> "存在需人工核对的标记或缺少明确证据/来源，不能自动写入，也不会进入高置信批量。"
                        else -> "未达到自动条件（示例：置信度低于 85% 或缺少证据）。"
                    },
                    fontSize = 11.sp, lineHeight = 17.sp, color = colors.tertiary
                )
            }
            Spacer(Modifier.height(11.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { vm.applyMetadataCandidate(item.id, overwrite) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(13.dp),
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 8.dp)
                ) { Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text("确认写入此首", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                OutlinedButton(onClick = { vm.dismissMetadataCandidate(item.id) }, enabled = !busy, shape = RoundedCornerShape(13.dp), contentPadding = PaddingValues(horizontal = 11.dp, vertical = 8.dp)) {
                    Text("忽略", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (!overwrite) Text("未开启覆盖：只会补全空缺/占位字段，已有内容不会被替换。", fontSize = 10.sp, lineHeight = 15.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun FieldCompare(label: String, original: String, proposed: String) {
    val colors = MaterialTheme.colorScheme
    if (proposed.isBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        Text(label, fontSize = 11.sp, color = colors.onSurfaceVariant, modifier = Modifier.width(36.dp))
        Column(Modifier.weight(1f)) {
            if (original.isNotBlank()) Text(original, fontSize = 11.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("→ $proposed", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
        }
    }
}

@Composable
private fun FailedCandidateCard(item: TagCandidateEntity, busy: Boolean, vm: MainViewModel) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(18.dp), color = colors.surface, border = androidx.compose.foundation.BorderStroke(1.dp, colors.error.copy(alpha = 0.4f))) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(item.fileName.ifBlank { item.songUri }.take(60), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(item.errorMessage.ifBlank { "请求或解析失败，未生成可用提案，原标签未改。" }, fontSize = 11.sp, lineHeight = 17.sp, color = colors.error)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.retryMetadataCandidate(item.id) }, enabled = !busy, shape = RoundedCornerShape(12.dp)) { Text("重试此首", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                TextButton(onClick = { vm.dismissMetadataCandidate(item.id) }, enabled = !busy) { Text("移除失败记录", fontSize = 12.sp) }
            }
        }
    }
}

private val backupTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault())

@Composable
private fun BackupCard(item: TagEditBackupEntity) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(17.dp), color = colors.surfaceVariant.copy(alpha = 0.55f)) {
        Column(Modifier.fillMaxWidth().padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Restore, null, tint = colors.primary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (item.origin == TagCandidateEntity.ORIGIN_DOWNLOAD) "下载音频 · 原始标签" else "本地 MP3 · 原始标签", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                Spacer(Modifier.weight(1f))
                Text(backupTimeFormatter.format(Instant.ofEpochMilli(item.appliedAt)), fontSize = 10.sp, color = colors.onSurfaceVariant)
            }
            Spacer(Modifier.height(5.dp))
            Text("原：${item.originalTitle.ifBlank { "（空）" }} · ${item.originalArtist.ifBlank { "（空）" }} · ${item.originalAlbum.ifBlank { "（空）" }}", fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("改为：${item.appliedTitle.ifBlank { "（空）" }} · ${item.appliedArtist.ifBlank { "（空）" }} · ${item.appliedAlbum.ifBlank { "（空）" }}", fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AppliedCard(item: TagCandidateEntity) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = colors.surface) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, null, tint = colors.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(7.dp))
            Column(Modifier.weight(1f)) {
                Text(item.proposedTitle.ifBlank { item.originalTitle }.take(48), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${item.proposedArtist.ifBlank { item.originalArtist }} · ${item.proposedAlbum.ifBlank { item.originalAlbum }}", fontSize = 10.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(if (item.origin == TagCandidateEntity.ORIGIN_DOWNLOAD) "下载 M4A" else "本地 MP3", fontSize = 10.sp, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun SongPickerDialog(songs: List<SongEntity>, selectedUri: String?, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    val filtered = remember(songs, query) {
        val q = query.trim().lowercase()
        songs.filter { q.isEmpty() || it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) || it.folder.lowercase().contains(q) }
            .sortedBy { it.title.lowercase() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("指定一首本地音乐", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it.take(60) }, singleLine = true,
                    placeholder = { Text("搜索歌名、歌手、文件夹") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                if (filtered.isEmpty()) Text("没有匹配的本地音乐", fontSize = 12.sp, color = colors.onSurfaceVariant, modifier = Modifier.padding(10.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 350.dp)) {
                    items(filtered, key = { it.uri }) { song ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(song.uri) }.padding(horizontal = 7.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.LibraryMusic, null, tint = if (song.uri == selectedUri) colors.primary else colors.onSurfaceVariant, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(song.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${song.artist.ifBlank { "未知歌手" }} · ${song.folder}", fontSize = 10.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
