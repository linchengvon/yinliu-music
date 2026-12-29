package com.yinliu.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yinliu.music.MainViewModel
import com.yinliu.music.data.SongEntity
import com.yinliu.music.domain.AUDIO_FOLDER_KEY_SEPARATOR
import com.yinliu.music.domain.AudioFilterMode
import com.yinliu.music.domain.AudioLibraryPolicy
import com.yinliu.music.domain.audioFolderKey
import com.yinliu.music.domain.audioFolderName
import com.yinliu.music.domain.audioSourceLabel

/**
 * 本机曲库识别范围。改动即时保存并反映到所有曲库/歌单监听流；
 * 界面只操作规则，不接触音频文件、历史、统计或报告内容。
 */
@Composable
fun AudioFilterScreen(vm: MainViewModel, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val policy by vm.audioFilter.collectAsState()
    val allSongs by vm.allDiscoveredSongs.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val visibleCount = remember(allSongs, policy) { allSongs.count(policy::allows) }
    val folders = remember(allSongs) {
        allSongs.groupBy { audioFolderKey(it.source, it.folder) }
            .toList()
            .sortedWith(compareBy({ audioFolderName(it.first).lowercase() }, { it.first.substringBefore(AUDIO_FOLDER_KEY_SEPARATOR) }))
    }
    val filteredSongs = remember(allSongs, query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) allSongs else allSongs.filter { song ->
            song.title.lowercase().contains(needle) ||
                song.artist.lowercase().contains(needle) ||
                song.album.lowercase().contains(needle) ||
                song.folder.lowercase().contains(needle)
        }
    }
    BackHandler(onBack = onBack)

    Column(Modifier.fillMaxSize().background(colors.background)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回设置", tint = colors.onSurface)
            }
            Column(Modifier.weight(1f)) {
                Text("音频识别与屏蔽", fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = colors.onBackground)
                Text("筛选在本机完成 · 不改动或删除音频文件", fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
            Surface(shape = RoundedCornerShape(12.dp), color = colors.primaryContainer) {
                Text(
                    "LOCAL",
                    Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimaryContainer, letterSpacing = 1.sp
                )
            }
            Spacer(Modifier.width(4.dp))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 42.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            item(key = "status") {
                FilterCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(43.dp).clip(RoundedCornerShape(15.dp)).background(colors.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (policy.mode == AudioFilterMode.EXCLUDE) Icons.Rounded.VisibilityOff else Icons.Rounded.FolderOpen,
                                contentDescription = null, tint = colors.primary, modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${policy.mode.label} · $visibleCount / ${allSongs.size} 首可用",
                                fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = colors.onSurface
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                when {
                                    allSongs.isEmpty() -> "还没有发现的音频。先返回曲库扫描设备或导入文件夹，再回来筛选。"
                                    policy.mode == AudioFilterMode.EXCLUDE && visibleCount == allSongs.size -> "当前全部保留。勾选下面的文件夹或单曲即可屏蔽，无需重新扫描。"
                                    policy.mode == AudioFilterMode.EXCLUDE -> "已隐藏 ${allSongs.size - visibleCount} 首。取消勾选后，它们会重新回到曲库。"
                                    policy.allowedFolders.isEmpty() -> "尚未选择文件夹，所以曲库暂时为空。请在下方勾选想保留的文件夹。"
                                    else -> "只保留勾选的文件夹。未勾选的 ${allSongs.size - visibleCount} 首不会进入曲库、歌单显示或播放队列。"
                                },
                                fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "modes") {
                Column {
                    FilterSectionTitle("选择识别方式", "切换只改变当前模式，另一份名单仍保留在本机")
                    Spacer(Modifier.height(7.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        ModeOptionCard(
                            Modifier.weight(1f), icon = Icons.Rounded.VisibilityOff, title = "排除屏蔽",
                            subtitle = "先全部保留，再屏蔽", selected = policy.mode == AudioFilterMode.EXCLUDE
                        ) { vm.setAudioFilterMode(AudioFilterMode.EXCLUDE) }
                        ModeOptionCard(
                            Modifier.weight(1f), icon = Icons.Rounded.FolderOpen, title = "文件夹白名单",
                            subtitle = "只保留勾选的文件夹", selected = policy.mode == AudioFilterMode.WHITELIST
                        ) { vm.setAudioFilterMode(AudioFilterMode.WHITELIST) }
                    }
                }
            }

            if (policy.mode == AudioFilterMode.EXCLUDE) {
                item(key = "folders-head") {
                    FilterSectionTitle("按文件夹屏蔽", "勾选后整个文件夹隐藏；适合先挡住录音、Record 等目录", Modifier.padding(top = 4.dp))
                }
                if (folders.isEmpty()) {
                    item(key = "folders-empty") { FilterPlaceholder("暂无可管理的文件夹", "扫描设备或导入音频后，这里会出现它们所在的文件夹。") }
                } else {
                    items(folders, key = { "folder:${it.first}" }) { (key, songs) ->
                        val blocked = key in policy.blockedFolders
                        FolderRuleRow(
                            folderKey = key, count = songs.size, checked = blocked,
                            actionLabel = if (blocked) "已屏蔽该文件夹" else "屏蔽该文件夹"
                        ) { vm.setFolderBlocked(key, !blocked) }
                    }
                }

                item(key = "songs-head") {
                    Column(Modifier.padding(top = 7.dp)) {
                        FilterSectionTitle("按单首音频屏蔽", "只挡住个别录音；已屏蔽 ${policy.blockedSongUris.size} 首")
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = query, onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("搜索歌名、歌手、专辑或文件夹") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "清空搜索")
                                }
                            },
                            singleLine = true, shape = RoundedCornerShape(16.dp)
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "显示 ${filteredSongs.size} / ${allSongs.size} 首 · 点击歌曲或右侧方框切换屏蔽",
                            fontSize = 11.sp, color = colors.onSurfaceVariant
                        )
                    }
                }
                if (allSongs.isEmpty()) {
                    item(key = "songs-empty") { FilterPlaceholder("曲库还是空的", "完成一次扫描或文件夹导入，就能在这里逐首选择。") }
                } else if (filteredSongs.isEmpty()) {
                    item(key = "search-empty") { FilterPlaceholder("没有匹配的音频", "换个关键词，或清空搜索查看全部。") }
                } else {
                    items(filteredSongs, key = { "song:${it.uri}" }) { song ->
                        val blocked = song.uri in policy.blockedSongUris
                        BlockableSongRow(song, blocked) { vm.setSongBlocked(song, !blocked) }
                    }
                }
            } else {
                item(key = "whitelist-head") {
                    Column(Modifier.padding(top = 4.dp)) {
                        FilterSectionTitle("要保留哪些文件夹", "仅勾选的文件夹可被识别；同一文件夹内的音频一起保留")
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "白名单已选 ${policy.allowedFolders.size} 个文件夹",
                                Modifier.weight(1f), fontSize = 11.sp, color = colors.onSurfaceVariant
                            )
                            TextButton(onClick = { vm.replaceAllowedFolders(folders.map { it.first }.toSet()) }, enabled = folders.isNotEmpty()) {
                                Text("全选现有", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = { vm.replaceAllowedFolders(emptySet()) }, enabled = policy.allowedFolders.isNotEmpty()) {
                                Text("清空", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (folders.isEmpty()) {
                    item(key = "whitelist-empty") { FilterPlaceholder("还没有文件夹可选", "先在曲库扫描或导入音频，再回来勾选要保留的文件夹。") }
                } else {
                    items(folders, key = { "allow:${it.first}" }) { (key, songs) ->
                        val allowed = key in policy.allowedFolders
                        FolderRuleRow(
                            folderKey = key, count = songs.size, checked = allowed,
                            actionLabel = if (allowed) "已加入白名单" else "加入白名单"
                        ) { vm.setFolderAllowed(key, !allowed) }
                    }
                }
            }

            item(key = "reset") {
                Column(Modifier.padding(top = 6.dp)) {
                    OutlinedButton(
                        onClick = { vm.resetAudioFilter() },
                        enabled = policy != AudioLibraryPolicy(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(17.dp)
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("恢复默认识别（保留全部音频）", fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "规则会立即保存在本机，重启、更新和重新扫描后仍生效。被屏蔽的音频不会出现在曲库、歌单和播放队列中；若正在播放，会先停止再移除被屏蔽的队列项。播放历史、月记年记、AI 报告、标签和音频文件都保留；恢复默认识别不会自动恢复此前已从歌单移除的条目。",
                        Modifier.padding(horizontal = 5.dp, vertical = 9.dp),
                        fontSize = 11.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterCard(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(23.dp)
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.fillMaxWidth().padding(15.dp)) { content() }
    }
}

@Composable
private fun FilterSectionTitle(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ModeOptionCard(
    modifier: Modifier, icon: ImageVector, title: String, subtitle: String,
    selected: Boolean, onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(19.dp)
    Column(
        modifier.clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surface)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.55f), shape)
            .toggleable(value = selected, role = Role.RadioButton, onValueChange = { if (it) onClick() })
            .padding(horizontal = 11.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (selected) colors.primary else colors.onSurfaceVariant, modifier = Modifier.size(21.dp))
            Spacer(Modifier.weight(1f))
            if (selected) Icon(Icons.Rounded.CheckCircle, contentDescription = "当前模式", tint = colors.primary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = colors.onSurface, maxLines = 2)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, fontSize = 11.sp, lineHeight = 15.sp, color = colors.onSurfaceVariant, maxLines = 2)
    }
}

@Composable
private fun FolderRuleRow(
    folderKey: String, count: Int, checked: Boolean, actionLabel: String, onToggle: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(19.dp)
    val source = folderKey.substringBefore(AUDIO_FOLDER_KEY_SEPARATOR)
    Surface(
        modifier = Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() }),
        shape = shape,
        color = if (checked) colors.primaryContainer.copy(alpha = 0.55f) else colors.surface,
        border = BorderStroke(1.dp, if (checked) colors.primary.copy(alpha = 0.6f) else colors.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(39.dp).clip(RoundedCornerShape(13.dp)).background(if (checked) colors.primary else colors.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = if (checked) colors.onPrimary else colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(audioFolderName(folderKey), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text("${audioSourceLabel(source)} · $count 首 · $actionLabel", fontSize = 11.sp, color = colors.onSurfaceVariant, maxLines = 2)
            }
            Checkbox(
                checked = checked, onCheckedChange = null,
                modifier = Modifier.semantics { contentDescription = "$actionLabel：${audioFolderName(folderKey)}" }
            )
        }
    }
}

@Composable
private fun BlockableSongRow(song: SongEntity, blocked: Boolean, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = shape,
        color = if (blocked) colors.surfaceVariant.copy(alpha = 0.7f) else colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f))
    ) {
        Row(Modifier.fillMaxWidth().padding(end = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            SongRow(
                song = song, onClick = onToggle, modifier = Modifier.weight(1f),
                supportingContent = {
                    Text(
                        if (blocked) "已屏蔽 · 不会出现在曲库和队列" else "${song.folder.ifBlank { "未分类" }} · 保留在曲库",
                        fontSize = 11.sp, color = if (blocked) colors.primary else colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                },
                highlighted = blocked
            )
            Checkbox(
                checked = blocked, onCheckedChange = { onToggle() },
                modifier = Modifier.semantics { contentDescription = if (blocked) "取消屏蔽 ${song.title}" else "屏蔽 ${song.title}" }
            )
        }
    }
}

@Composable
private fun FilterPlaceholder(title: String, text: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(19.dp), color = colors.surfaceVariant.copy(alpha = 0.48f)
    ) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = colors.primary, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Column {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.onSurface)
                Spacer(Modifier.height(2.dp))
                Text(text, fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant)
            }
        }
    }
}
