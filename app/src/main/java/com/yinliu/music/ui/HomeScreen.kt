package com.yinliu.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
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
    onCreatePlaylist: () -> Unit,
    onOpenMetadata: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenStats: () -> Unit = {}
) {
    val scroll = rememberScrollState()
    val scanning by vm.scanning.collectAsState()
    val stats by vm.stats.collectAsState()
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(colors.background)) {
        // “心乐”自己的轻幻想背景：星点与柔光全部本地绘制，随主题自动变色。
        Canvas(Modifier.matchParentSize()) {
            drawCircle(colors.primary.copy(alpha = 0.055f), radius = size.width * 0.52f, center = Offset(size.width * 0.95f, size.height * 0.06f))
            drawCircle(colors.secondary.copy(alpha = 0.045f), radius = size.width * 0.42f, center = Offset(size.width * 0.02f, size.height * 0.36f))
            val spark = colors.tertiary.copy(alpha = 0.22f)
            val points = listOf(0.88f to 0.12f, 0.78f to 0.2f, 0.12f to 0.24f, 0.91f to 0.72f, 0.07f to 0.82f)
            points.forEachIndexed { index, (fx, fy) ->
                val c = Offset(size.width * fx, size.height * fy)
                val r = if (index % 2 == 0) 6.dp.toPx() else 3.5.dp.toPx()
                drawLine(spark, Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = 1.6.dp.toPx())
                drawLine(spark, Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = 1.6.dp.toPx())
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("心乐", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp, color = colors.onBackground)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.secondary, modifier = Modifier.size(19.dp))
                    }
                    Text("XINLE  ·  让每一段旋律都有归处", color = colors.onSurfaceVariant, fontSize = 11.sp, letterSpacing = 0.8.sp)
                }
                if (scanning) {
                    CircularProgressIndicator(Modifier.size(21.dp), strokeWidth = 2.dp, color = colors.primary)
                } else {
                    IconButton(onClick = onScan) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "重新扫描本机", tint = colors.primary)
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "打开设置", tint = colors.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(14.dp))
            HomeHero(
                currentRow = currentRow,
                player = player,
                songCount = songs.size,
                onOpenPlayer = onOpenPlayer,
                onToggle = { vm.togglePlayPause() },
                onScan = onScan,
                onImport = onImport
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onOpenMetadata,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(17.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(22.dp))
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("AI 辨别音乐标签", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text("联网查找歌名、歌手与专辑 · 先看结果再确认", fontSize = 11.sp, color = colors.onPrimary.copy(alpha = 0.86f), maxLines = 2)
                }
                Text("去辨别", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            extensions.forEach { extension -> extension.HomeEntry() }
            Spacer(Modifier.height(15.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("本地曲库", "${songs.size}", "首歌曲", Modifier.weight(1f), colors.primary)
                StatCard("我的歌单", "${playlists.size}", "个歌单", Modifier.weight(1f), colors.secondary)
                StatCard("听歌足迹", "${stats.totalCount}", "次播放", Modifier.weight(1f), colors.tertiary)
            }
            Spacer(Modifier.height(10.dp))
            // 统计入口：本地即时计算，不需要等 AI。
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(Brush.horizontalGradient(listOf(colors.primaryContainer, colors.surfaceVariant)))
                    .clickable(onClick = onOpenStats).padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(colors.primary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.BarChart, null, tint = colors.primary, modifier = Modifier.size(21.dp))
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("听歌星光报告", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.onPrimaryContainer)
                    Text("今日 ${stats.todayCount} 次  ·  本月 ${stats.monthCount} 次  ·  本年 ${stats.yearCount} 次", fontSize = 11.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("查看", color = colors.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(onClick = onImport, modifier = Modifier.weight(1f), shape = RoundedCornerShape(15.dp), colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer)) {
                    Icon(Icons.Rounded.FolderOpen, null, Modifier.size(17.dp)); Spacer(Modifier.width(6.dp)); Text("导入文件夹", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                FilledTonalButton(onClick = onScan, modifier = Modifier.weight(1f), shape = RoundedCornerShape(15.dp), colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.secondaryContainer, contentColor = colors.onSecondaryContainer)) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(17.dp)); Spacer(Modifier.width(6.dp)); Text("刷新媒体库", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (songs.isNotEmpty()) {
                Spacer(Modifier.height(15.dp))
                SectionHeader("最近加入", "查看全部", onOpenPlaylists)
                songs.sortedByDescending { it.addedAt }.take(4).forEach { song ->
                    SongRow(song, onClick = { vm.playFromLibrary(song.uri) }, trailing = {
                        IconButton(onClick = { vm.playFromLibrary(song.uri) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "播放 ${song.title}", tint = colors.primary)
                        }
                    })
                }
            }
            Spacer(Modifier.height(14.dp))
            SectionHeader("你的歌单", "管理", onOpenPlaylists)
            if (playlists.isEmpty()) {
                FilledTonalButton(onClick = onCreatePlaylist, shape = RoundedCornerShape(15.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null); Spacer(Modifier.width(6.dp)); Text("创建第一个歌单")
                }
            } else {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    playlists.take(6).forEach { p ->
                        val cardShape = RoundedCornerShape(20.dp)
                        Column(
                            Modifier.width(116.dp).clip(cardShape)
                                .background(colors.surface)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.72f), cardShape)
                                .clickable(onClick = { onOpenPlaylist(p.playlist.id) }).padding(11.dp)
                        ) {
                            Box(
                                Modifier.fillMaxWidth().height(82.dp).clip(RoundedCornerShape(15.dp))
                                    .background(Brush.linearGradient(listOf(colors.primaryContainer, colors.secondaryContainer.copy(alpha = 0.8f), colors.tertiaryContainer.copy(alpha = 0.75f)))),
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = colors.primary, modifier = Modifier.size(34.dp)) }
                            Spacer(Modifier.height(9.dp))
                            Text(p.playlist.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, color = colors.onSurface)
                            Text("${p.count} 首 · 我的珍藏", color = colors.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun HomeHero(
    currentRow: QueueRow?,
    player: PlayerUi,
    songCount: Int,
    onOpenPlayer: () -> Unit,
    onToggle: () -> Unit,
    onScan: () -> Unit,
    onImport: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(colors.primaryContainer, colors.tertiaryContainer.copy(alpha = 0.85f), colors.secondaryContainer)))
            .border(1.dp, colors.primary.copy(alpha = 0.22f), shape)
            .clickable(enabled = currentRow != null, onClick = onOpenPlayer).padding(20.dp)
    ) {
        // 柔光星尘：完全由主题 token 调色，浅色模式也有足够对比度。
        Canvas(Modifier.matchParentSize()) {
            drawCircle(colors.onPrimaryContainer.copy(alpha = 0.055f), radius = size.minDimension * 0.7f, center = Offset(size.width * 0.88f, size.height * 0.12f))
            drawCircle(colors.secondary.copy(alpha = 0.13f), radius = size.minDimension * 0.23f, center = Offset(size.width * 0.05f, size.height * 0.92f))
            drawCircle(colors.tertiary.copy(alpha = 0.22f), radius = 3.dp.toPx(), center = Offset(size.width * 0.91f, size.height * 0.8f), style = Stroke(1.3.dp.toPx()))
        }
        val ink = colors.onPrimaryContainer
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = colors.primary, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (currentRow != null) "正在播放 · NOW SINGING" else "STARLIGHT LIBRARY", fontSize = 11.sp, color = ink.copy(alpha = 0.82f), fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
            }
            Spacer(Modifier.height(13.dp))
            if (currentRow != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Artwork(currentRow.song.artworkUri, currentRow.song.uri, 82.dp, corner = 22.dp)
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text(currentRow.song.title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink)
                        Spacer(Modifier.height(4.dp))
                        Text(currentRow.song.artist, fontSize = 13.sp, color = ink.copy(alpha = 0.76f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(3.dp))
                        Text(currentRow.song.album, fontSize = 11.sp, color = ink.copy(alpha = 0.58f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(52.dp).clip(CircleShape).background(colors.primary).clickable(onClick = onToggle), contentAlignment = Alignment.Center) {
                        Icon(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (player.isPlaying) "暂停" else "播放", tint = colors.onPrimary, modifier = Modifier.size(29.dp))
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(58.dp).clip(RoundedCornerShape(20.dp)).background(colors.surface.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.GraphicEq, null, tint = colors.primary, modifier = Modifier.size(31.dp))
                    }
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (songCount == 0) "把第一颗音符，\n收藏进你的星海。" else "歌单里的下一首心动，\n正等着被你点亮。", fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                        Spacer(Modifier.height(4.dp))
                        Text(if (songCount == 0) "本地离线播放 · 从扫描或导入开始" else "曲库已有 $songCount 首歌，点一首让旋律流动。", fontSize = 11.sp, color = ink.copy(alpha = 0.7f))
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Button(onClick = onScan, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary)) {
                        Icon(Icons.Rounded.LibraryMusic, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("扫描本机音乐", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    FilledTonalButton(onClick = onImport, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.surface.copy(alpha = 0.68f), contentColor = ink)) {
                        Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp)); Spacer(Modifier.width(5.dp)); Text("导入", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, unit: String, modifier: Modifier = Modifier, accent: Color) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(19.dp)
    Column(
        modifier.clip(shape).background(Brush.verticalGradient(listOf(colors.surface, lerp(colors.surface, accent, 0.08f))))
            .border(1.dp, accent.copy(alpha = 0.15f), shape).padding(horizontal = 10.dp, vertical = 12.dp)
    ) {
        Text(label, color = colors.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = accent, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Spacer(Modifier.width(3.dp))
            Text(unit, color = colors.onSurfaceVariant, fontSize = 10.sp, modifier = Modifier.padding(bottom = 3.dp), maxLines = 1)
        }
    }
}
