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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.yinliu.music.MainViewModel
import com.yinliu.music.data.PlaylistSummary
import com.yinliu.music.data.QueueRow
import com.yinliu.music.data.SongEntity

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistSummary>,
    activePlaylistId: Long?,
    currentItemId: Long?,
    onCreate: () -> Unit,
    onOpen: (Long) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("歌单", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text("同一首歌可以出现多次 · 每个位置都是独立的存在", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            FilledTonalButton(onClick = onCreate, shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("新建")
            }
        }
        Spacer(Modifier.height(16.dp))
        if (playlists.isEmpty()) {
            EmptyHint(Icons.AutoMirrored.Rounded.PlaylistPlay, "还没有歌单", "点右上角新建一个歌单，把喜欢的旋律按自己的顺序排好。")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(playlists, key = { it.playlist.id }) { summary ->
                    PlaylistCard(summary, isActive = activePlaylistId == summary.playlist.id && currentItemId != null, onClick = { onOpen(summary.playlist.id) })
                }
            }
        }
    }
}

@Composable
private fun PlaylistCard(summary: PlaylistSummary, isActive: Boolean, onClick: () -> Unit) {
    val palette = MaterialTheme.colorScheme
    val accent = when (summary.playlist.id % 3L) { 0L -> palette.primary; 1L -> palette.secondary; else -> palette.tertiary }
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.horizontalGradient(listOf(palette.surfaceContainerHigh, palette.surfaceContainerLow)))
            .border(1.dp, palette.outlineVariant.copy(alpha = 0.72f), shape)
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(68.dp).clip(RoundedCornerShape(19.dp))
                .background(Brush.linearGradient(listOf(palette.primaryContainer, palette.secondaryContainer.copy(alpha = 0.8f)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (isActive) Icons.Rounded.GraphicEq else Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = if (isActive) palette.secondary else palette.primary, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(summary.playlist.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (isActive) {
                    Spacer(Modifier.width(7.dp))
                    Text("播放中", color = accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(accent.copy(alpha = 0.13f)).padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(formatPlaylistMeta(summary.count, summary.totalDurationMs), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            if (summary.firstSong != null) {
                Spacer(Modifier.height(4.dp))
                Text("首曲 · ${summary.firstSong.title}", color = palette.onSurfaceVariant, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.Rounded.PlayArrow, contentDescription = "打开歌单", tint = palette.onSurfaceVariant, modifier = Modifier.size(24.dp))
    }
}

@Composable
fun PlaylistDetailScreen(vm: MainViewModel, playlistId: Long, onBack: () -> Unit, onOpenPlayer: () -> Unit) {
    val summaries by vm.playlists.collectAsState()
    val summary = summaries.firstOrNull { it.playlist.id == playlistId }
    val queueFlow = remember(playlistId) { vm.queueFor(playlistId) }
    val queue by queueFlow.collectAsState(initial = emptyList())
    val activePlaylistId by vm.activePlaylistId.collectAsState()
    val player by vm.player.collectAsState()
    var showAdd by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    val isActive = activePlaylistId == playlistId
    val palette = MaterialTheme.colorScheme
    // Counts belong to this playlist's occurrence queue, never to the global library.
    val occurrenceCounts = remember(queue) { queue.groupingBy { it.song.uri }.eachCount() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // 带文字的实心按钮：不仅在深色背景上可读，也明确告诉用户这里是退出当前歌单的入口。
            FilledTonalButton(
                onClick = onBack,
                shape = RoundedCornerShape(12.dp),
                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                    containerColor = palette.surfaceContainerHigh,
                    contentColor = palette.onSurface
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回歌单列表", modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(4.dp))
                Text("返回", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            Text(
                "歌单详情",
                Modifier.weight(1f).padding(horizontal = 8.dp),
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = palette.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = { showRename = true }) {
                Icon(Icons.Rounded.Edit, contentDescription = "重命名歌单", tint = palette.onSurface)
            }
            IconButton(onClick = { showDelete = true }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除歌单", tint = palette.error) }
        }
        if (summary == null) {
            EmptyHint(Icons.AutoMirrored.Rounded.PlaylistPlay, "正在打开歌单…", "如果歌单已被删除，请返回上一页。")
        } else {
            val heroShape = RoundedCornerShape(24.dp)
            Column(
                Modifier.fillMaxWidth().clip(heroShape)
                    .background(Brush.linearGradient(listOf(palette.primaryContainer, palette.tertiaryContainer.copy(alpha = 0.86f))))
                    .border(1.dp, palette.outlineVariant.copy(alpha = 0.72f), heroShape)
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(60.dp).clip(RoundedCornerShape(18.dp)).background(palette.onPrimaryContainer.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = palette.onPrimaryContainer, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(summary.playlist.name, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = palette.onPrimaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(formatPlaylistMeta(summary.count, summary.totalDurationMs), color = palette.onPrimaryContainer.copy(alpha = 0.76f), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { queue.firstOrNull()?.let { vm.playOccurrence(playlistId, it.id) } }, enabled = queue.isNotEmpty(), modifier = Modifier.weight(1f), shape = RoundedCornerShape(13.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp), colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.onPrimary)) {
                        Icon(Icons.Rounded.PlayArrow, null, Modifier.size(19.dp)); Spacer(Modifier.width(4.dp)); Text("播放全部", fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(onClick = { showAdd = true }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(13.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp), colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(containerColor = palette.secondaryContainer, contentColor = palette.onSecondaryContainer)) {
                        Icon(Icons.Rounded.PlaylistAdd, null, Modifier.size(19.dp)); Spacer(Modifier.width(4.dp)); Text("添加歌曲")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                Text("队列顺序", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${queue.size} 项 · 长按歌曲任意位置拖动", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(5.dp))
            if (queue.isEmpty()) {
                EmptyHint(Icons.Rounded.PlaylistAdd, "这个歌单还是空的", "点「添加歌曲」从本地曲库挑选；同一首歌可重复加入，并可拖动排列。")
            } else {
                ReorderableQueueList(
                    rows = queue,
                    currentItemId = if (isActive && player.currentItemId != null) player.currentItemId else null,
                    onPlay = { row -> vm.playOccurrence(playlistId, row.id) },
                    onDuplicate = { row -> vm.duplicateOccurrence(row.id) },
                    onCopyToEnd = { row -> vm.copyOccurrenceToEnd(row.id) },
                    onRemove = { row -> vm.removeOccurrence(playlistId, row.id) },
                    onReorder = { ids -> vm.reorderQueue(playlistId, ids) },
                    duplicateCountFor = { row -> occurrenceCounts[row.song.uri] ?: 1 },
                    sourceLabel = summary.playlist.name,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
    if (showAdd && summary != null) {
        AddSongsDialog(
            vm = vm,
            playlistId = playlistId,
            playlistName = summary.playlist.name,
            onDismiss = { showAdd = false }
        )
    }
    if (showRename && summary != null) {
        TextInputDialog(title = "重命名歌单", initial = summary.playlist.name, confirmLabel = "保存", onDismiss = { showRename = false }, onConfirm = { vm.renamePlaylist(playlistId, it); showRename = false })
    }
    if (showDelete && summary != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("删除歌单？") },
            text = { Text("将删除「${summary.playlist.name}」及其队列配置；曲库中的 MP3 文件和历史播放记录会保留。") },
            confirmButton = { TextButton(onClick = { vm.deletePlaylist(playlistId); showDelete = false; onBack() }) { Text("删除", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("取消") } }
        )
    }
}

@Composable
fun AddSongsDialog(
    vm: MainViewModel,
    playlistId: Long,
    playlistName: String,
    onDismiss: () -> Unit
) {
    val songs by vm.songs.collectAsState()
    val queue by remember(playlistId) { vm.queueFor(playlistId) }.collectAsState(initial = emptyList())
    // Same-song occurrences are counted independently for this playlist. Keep zeroes visible
    // for every library track so omissions can be checked before leaving this window.
    val occurrenceCounts = remember(queue) { queue.groupingBy { it.song.uri }.eachCount() }
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp)) {
            Column(Modifier.padding(18.dp)) {
                Text("添加到「$playlistName」", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Spacer(Modifier.height(4.dp))
                Text("每点一次 + 就新增一个独立出现项，可以重复添加同一首歌。每首歌下方的次数实时统计它在本歌单中的出现项。", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                if (songs.isEmpty()) {
                    EmptyHint(Icons.Rounded.PlaylistAdd, "曲库还没有歌曲", "先关闭窗口，在首页扫描本机或导入文件夹。")
                } else {
                    LazyColumn(Modifier.weight(1f, fill = false)) {
                        items(songs, key = { it.uri }) { song ->
                            val addedCount = occurrenceCounts[song.uri] ?: 0
                            SongRow(
                                song,
                                onClick = { vm.addToPlaylist(playlistId, song.uri) },
                                trailing = {
                                    IconButton(onClick = { vm.addToPlaylist(playlistId, song.uri) }) {
                                        Icon(Icons.Rounded.Add, contentDescription = "添加 ${song.title}，本歌单已添加 $addedCount 次", tint = MaterialTheme.colorScheme.primary)
                                    }
                                },
                                supportingContent = {
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = if (addedCount > 0) colors.primaryContainer else colors.surfaceVariant,
                                        contentColor = if (addedCount > 0) colors.onPrimaryContainer else colors.onSurfaceVariant
                                    ) {
                                        Text(
                                            "本歌单已添加 $addedCount 次",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("完成") }
            }
        }
    }
}

@Composable
fun TextInputDialog(title: String, initial: String = "", confirmLabel: String = "确定", onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(value = text, onValueChange = { if (it.length <= 40) text = it }, singleLine = true, label = { Text("名称（最多 40 字）") }, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) onConfirm(text) }, enabled = text.isNotBlank()) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
