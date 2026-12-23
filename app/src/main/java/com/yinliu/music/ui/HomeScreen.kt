package com.yinliu.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yinliu.music.MainViewModel
import com.yinliu.music.PlayerUi
import com.yinliu.music.data.PlaylistSummary
import com.yinliu.music.data.QueueRow
import com.yinliu.music.data.SongEntity
import com.yinliu.music.extension.MusicExtension
import com.yinliu.music.ui.theme.Aqua
import com.yinliu.music.ui.theme.DeepNavy
import com.yinliu.music.ui.theme.Panel
import com.yinliu.music.ui.theme.PanelElevated
import com.yinliu.music.ui.theme.Periwinkle

@Composable
fun HomeScreen(
    vm: MainViewModel,
    songs: List<SongEntity>,
    playlists: List<PlaylistSummary>,
    currentRow: QueueRow?,
    player: PlayerUi,
    extensions: List<MusicExtension>,
    onScan: () -> Unit,
    onImport: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onCreatePlaylist: () -> Unit
) {
    val scroll = rememberScrollState()
    val scanning by vm.scanning.collectAsState()
    val history by vm.history.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("心乐", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.onBackground)
                Text("XINLE  ·  本地音乐，离线自由", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, letterSpacing = 1.1.sp)
            }
            if (scanning) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            IconButton(onClick = onScan) {
                Icon(Icons.Rounded.Refresh, contentDescription = "重新扫描本机", tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF354A9C), Color(0xFF28346C), Color(0xFF171F3D))))
                .clickable(enabled = currentRow != null, onClick = onOpenPlayer)
                .padding(22.dp)
        ) {
            Column {
                Text(if (currentRow != null) "正在播放" else "让音乐回到耳边", fontSize = 12.sp, color = Periwinkle, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(12.dp))
                if (currentRow != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Artwork(currentRow.song.artworkUri, currentRow.song.uri, 78.dp, corner = 20.dp)
                        Spacer(Modifier.width(15.dp))
                        Column(Modifier.weight(1f)) {
                            Text(currentRow.song.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Color.White)
                            Spacer(Modifier.height(4.dp))
                            Text(currentRow.song.artist, fontSize = 13.sp, color = Color(0xFFD2DAFF), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(3.dp))
                            Text(currentRow.song.album, fontSize = 12.sp, color = Color(0xFFA9B8E8), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clickable { vm.togglePlayPause() }, contentAlignment = Alignment.Center) {
                            Icon(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (player.isPlaying) "暂停" else "播放", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }
                } else {
                    Text(
                        if (songs.isEmpty()) "从扫描本地 MP3 开始，\n你的歌单与每一次心动，都只留在这台设备。"
                        else "曲库已有 ${songs.size} 首歌，点一首或选择一个歌单，让旋律流动起来。",
                        fontSize = 19.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, color = Color.White
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onScan, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1B2A60))) {
                            Icon(Icons.Rounded.LibraryMusic, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("扫描本机音乐", fontWeight = FontWeight.Bold)
                        }
                        FilledTonalButton(onClick = onImport, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color.White.copy(alpha = 0.14f), contentColor = Color.White)) {
                            Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("导入文件夹")
                        }
                    }
                }
            }
        }
        extensions.forEach { extension -> extension.HomeEntry() }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("本地曲库", "${songs.size}", "首歌曲", Modifier.weight(1f), Periwinkle)
            StatCard("我的歌单", "${playlists.size}", "个歌单", Modifier.weight(1f), Aqua)
            StatCard("听歌足迹", "${history.size}", "次播放", Modifier.weight(1f), MaterialTheme.colorScheme.tertiary)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(onClick = onImport, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp)); Spacer(Modifier.width(7.dp)); Text("导入文件夹")
            }
            FilledTonalButton(onClick = onScan, modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(7.dp)); Text("刷新媒体库")
            }
        }
        if (songs.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            SectionHeader("最近加入", "查看全部", onOpenPlaylists)
            songs.sortedByDescending { it.addedAt }.take(4).forEach { song ->
                SongRow(song, onClick = { vm.playFromLibrary(song.uri) }, trailing = {
                    IconButton(onClick = { vm.playFromLibrary(song.uri) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "播放 ${song.title}", tint = MaterialTheme.colorScheme.primary)
                    }
                })
            }
        }
        Spacer(Modifier.height(14.dp))
        SectionHeader("你的歌单", "管理", onOpenPlaylists)
        if (playlists.isEmpty()) {
            FilledTonalButton(onClick = onCreatePlaylist, shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null); Spacer(Modifier.width(6.dp)); Text("创建第一个歌单")
            }
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                playlists.take(6).forEach { p ->
                    Column(Modifier.width(116.dp).clip(RoundedCornerShape(18.dp)).background(Panel).clickable(onClick = { onOpenPlaylist(p.playlist.id) }).padding(12.dp)) {
                        Box(
                            Modifier.fillMaxWidth().height(82.dp).clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(listOf(PanelElevated, MaterialTheme.colorScheme.primaryContainer))),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp)) }
                        Spacer(Modifier.height(9.dp))
                        Text(p.playlist.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                        Text("${p.count} 首", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun StatCard(label: String, value: String, unit: String, modifier: Modifier = Modifier, accent: Color = Periwinkle) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Panel).padding(horizontal = 14.dp, vertical = 13.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = accent, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(4.dp))
            Text(unit, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}
