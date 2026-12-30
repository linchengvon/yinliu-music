package com.yinliu.music.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yinliu.music.MainViewModel
import com.yinliu.music.data.SongEntity

@Composable
fun LibraryScreen(vm: MainViewModel, onScan: () -> Unit, onImport: () -> Unit, onAddToPlaylist: (SongEntity) -> Unit, onEditTags: (SongEntity) -> Unit) {
    val songs by vm.songs.collectAsState()
    val scanning by vm.scanning.collectAsState()
    val deleting by vm.deletingSongs.collectAsState()
    var query by remember { mutableStateOf("") }
    var browse by remember { mutableStateOf("歌曲") }
    var manageMode by remember { mutableStateOf(false) }
    var selectedUris by remember { mutableStateOf(emptySet<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    // 扫描到文件消失、或删歌后的曲库刷新时，不保留已经不存在的选择。
    LaunchedEffect(songs) {
        val available = songs.mapTo(mutableSetOf()) { it.uri }
        selectedUris = selectedUris.intersect(available)
    }
    val filtered = remember(songs, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) songs.sortedWith(compareBy<SongEntity> { it.title.lowercase() }.thenBy { it.artist.lowercase() })
        else songs.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) || it.album.lowercase().contains(q) || it.folder.lowercase().contains(q) }
            .sortedBy { it.title.lowercase() }
    }
    val selectedSongs = songs.filter { it.uri in selectedUris }
    val allFilteredSelected = filtered.isNotEmpty() && filtered.all { it.uri in selectedUris }
    val toggleSelection: (String) -> Unit = { uri ->
        selectedUris = if (uri in selectedUris) selectedUris - uri else selectedUris + uri
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("本地曲库", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Text("${songs.size} 首 MP3 · 扫描本机媒体库或导入整个文件夹", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            IconButton(onClick = onImport) { Icon(Icons.Rounded.FolderOpen, contentDescription = "导入文件夹", tint = MaterialTheme.colorScheme.secondary) }
            IconButton(onClick = onScan) { Icon(Icons.Rounded.Refresh, contentDescription = "扫描本机音乐", tint = MaterialTheme.colorScheme.primary) }
            TextButton(
                enabled = !deleting,
                onClick = {
                    manageMode = !manageMode
                    if (!manageMode) selectedUris = emptySet()
                }
            ) { Text(if (manageMode) "完成" else "管理", fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text("搜索歌名、歌手、专辑或文件夹") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            shape = RoundedCornerShape(17.dp), modifier = Modifier.fillMaxWidth()
        )
        if (scanning) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary)
            Text("正在扫描本地音频…", fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 4.dp))
        }
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            listOf("歌曲", "歌手", "文件夹").forEach { label ->
                FilterChip(selected = browse == label, onClick = { browse = label }, label = { Text("按$label") })
            }
        }
        Spacer(Modifier.height(8.dp))
        if (manageMode) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("已选 ${selectedSongs.size} 首", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                TextButton(
                    enabled = filtered.isNotEmpty() && !deleting,
                    onClick = {
                        selectedUris = if (allFilteredSelected) selectedUris - filtered.mapTo(mutableSetOf()) { it.uri }
                        else selectedUris + filtered.map { it.uri }
                    }
                ) { Text(if (allFilteredSelected) "取消当前全选" else "全选当前列表") }
            }
            Button(
                onClick = { confirmDelete = true }, enabled = selectedSongs.isNotEmpty() && !deleting,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (deleting) "正在删除…" else "删除所选 (${selectedSongs.size})")
            }
            if (deleting) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 5.dp), color = MaterialTheme.colorScheme.error)
            }
            Text("点选歌曲后可永久删除音频文件；删除前还会再次确认。", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 2.dp))
        }
        if (filtered.isEmpty()) {
            if (songs.isEmpty()) EmptyHint(Icons.Rounded.LibraryMusic, "曲库还是空的", "点击右上角刷新按钮扫描设备中的 MP3；也可以用文件夹图标通过系统文件选择器导入。应用不会上传你的文件。")
            else EmptyHint(Icons.Rounded.Search, "没有匹配的歌曲", "换一个歌名、歌手或专辑关键词试试。")
        } else {
            val grouped = remember(filtered, browse) {
                if (browse == "歌手") filtered.groupBy { it.artist.ifBlank { "未知歌手" } }
                else filtered.groupBy { s -> s.folder.substringAfterLast('/').ifBlank { s.folder } }
            }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (browse == "歌曲") {
                    items(filtered, key = { it.uri }) { song ->
                        LibrarySongItem(song, managing = manageMode, selected = song.uri in selectedUris,
                            onClick = { if (manageMode) toggleSelection(song.uri) else vm.playFromLibrary(song.uri) },
                            onAdd = { onAddToPlaylist(song) }, onEdit = { onEditTags(song) })
                    }
                } else {
                    grouped.forEach { (heading, groupSongs) ->
                        item(key = "header-$browse-$heading") {
                            Text("$heading  ·  ${groupSongs.size} 首", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                        }
                        items(groupSongs, key = { it.uri }) { song ->
                            LibrarySongItem(song, managing = manageMode, selected = song.uri in selectedUris,
                                onClick = { if (manageMode) toggleSelection(song.uri) else vm.playFromLibrary(song.uri) },
                                onAdd = { onAddToPlaylist(song) }, onEdit = { onEditTags(song) })
                        }
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("永久删除 ${selectedSongs.size} 首本地音乐？") },
            text = {
                Column {
                    Text("将删除这些音频文件，并从本地曲库、歌单和播放队列移除；删除后不可恢复。播放历史与统计保留。")
                    if (selectedSongs.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        selectedSongs.take(3).forEach { song ->
                            Text("· ${song.title} — ${song.artist}", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                        }
                        if (selectedSongs.size > 3) Text("…以及另外 ${selectedSongs.size - 3} 首", fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("系统媒体库中的音频还会显示一次系统删除确认。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        val uris = selectedSongs.map { it.uri }
                        selectedUris = emptySet()
                        vm.deleteLocalSongs(uris)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                ) { Text("永久删除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun LibrarySongItem(song: SongEntity, managing: Boolean, selected: Boolean, onClick: () -> Unit, onAdd: () -> Unit, onEdit: () -> Unit) {
    if (managing) {
        SongRow(
            song = song, onClick = onClick, highlighted = selected,
            leading = { Checkbox(checked = selected, onCheckedChange = { onClick() }) },
            trailing = { if (selected) Text("已选", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        )
        return
    }
    var menu by remember { mutableStateOf(false) }
    Box {
        SongRow(
            song = song, onClick = onClick, trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f), modifier = Modifier.size(22.dp))
                    IconButton(onClick = { menu = true }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作：${song.title}")
                    }
                }
            }
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("播放") }, leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) }, onClick = { menu = false; onClick() })
            DropdownMenuItem(text = { Text("添加到歌单…") }, leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null) }, onClick = { menu = false; onAdd() })
            DropdownMenuItem(text = { Text("编辑歌曲标签…") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; onEdit() })
        }
    }
}
