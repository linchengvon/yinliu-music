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
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    var query by remember { mutableStateOf("") }
    var browse by remember { mutableStateOf("歌曲") }
    val filtered = remember(songs, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) songs.sortedWith(compareBy<SongEntity> { it.title.lowercase() }.thenBy { it.artist.lowercase() })
        else songs.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) || it.album.lowercase().contains(q) || it.folder.lowercase().contains(q) }
            .sortedBy { it.title.lowercase() }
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
                        LibrarySongItem(song, onClick = { vm.playFromLibrary(song.uri) }, onAdd = { onAddToPlaylist(song) }, onEdit = { onEditTags(song) })
                    }
                } else {
                    grouped.forEach { (heading, groupSongs) ->
                        item(key = "header-$browse-$heading") {
                            Text("$heading  ·  ${groupSongs.size} 首", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                        }
                        items(groupSongs, key = { it.uri }) { song ->
                            LibrarySongItem(song, onClick = { vm.playFromLibrary(song.uri) }, onAdd = { onAddToPlaylist(song) }, onEdit = { onEditTags(song) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibrarySongItem(song: SongEntity, onClick: () -> Unit, onAdd: () -> Unit, onEdit: () -> Unit) {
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
