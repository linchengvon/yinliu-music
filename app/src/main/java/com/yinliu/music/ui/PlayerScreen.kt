package com.yinliu.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.yinliu.music.MainViewModel
import com.yinliu.music.data.QueueRow
import com.yinliu.music.data.SongEntity
import com.yinliu.music.ui.theme.Aqua
import com.yinliu.music.ui.theme.Ink
import com.yinliu.music.ui.theme.Periwinkle

@Composable
fun PlayerScreen(vm: MainViewModel, currentRow: QueueRow, onBack: () -> Unit, onEditTags: (SongEntity) -> Unit) {
    val player by vm.player.collectAsState()
    val queue by vm.queue.collectAsState()
    val activePlaylistId by vm.activePlaylistId.collectAsState()
    val song = currentRow.song
    val duration = if (player.durationMs > 0) player.durationMs else song.durationMs
    var dragFraction by remember(currentRow.id) { mutableStateOf<Float?>(null) }
    val actualFraction = if (duration > 0) (player.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val shownFraction = dragFraction ?: actualFraction
    val shownPosition = if (dragFraction != null) (duration * shownFraction).toLong() else player.positionMs
    val playlistId = activePlaylistId

    // 全屏渐变直接铺在深色底上，需显式提供浅色内容色；否则默认黑色文字/箭头在深底上不可读。
    CompositionLocalProvider(LocalContentColor provides Color(0xFFECF1FF)) {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF17234A), Ink, Ink)))
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "收起播放页") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("正在播放", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "队列第 ${currentRow.occurrence} 项 · 共 ${queue.size} 项" + if (player.shuffleEnabled) " · 随机顺序" else "",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp
                )
            }
            IconButton(onClick = { onEditTags(song) }) { Icon(Icons.Rounded.Edit, contentDescription = "编辑当前歌曲标签", tint = Periwinkle) }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Artwork(
                song.artworkUri, song.uri, 236.dp,
                modifier = Modifier.shadow(26.dp, RoundedCornerShape(32.dp), ambientColor = Periwinkle, spotColor = Periwinkle),
                corner = 32.dp
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(song.title, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(5.dp))
        Text("${song.artist}  ·  ${song.album}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Slider(
            value = shownFraction,
            onValueChange = { dragFraction = it },
            onValueChangeFinished = { dragFraction?.let { vm.seekToFraction(it) }; dragFraction = null },
            colors = SliderDefaults.colors(thumbColor = Periwinkle, activeTrackColor = Periwinkle, inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(formatDuration(shownPosition), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(duration), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(if (player.shuffleEnabled) Aqua.copy(alpha = 0.18f) else Color.Transparent).clickable(onClick = { vm.toggleShuffle() }), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Shuffle, contentDescription = if (player.shuffleEnabled) "关闭随机播放" else "开启随机播放", tint = if (player.shuffleEnabled) Aqua else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { vm.previous() }, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = Color(0xFFE8EDFF), modifier = Modifier.size(38.dp))
            }
            Box(Modifier.size(72.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFFB5C5FF), Periwinkle))).clickable(onClick = { vm.togglePlayPause() }), contentAlignment = Alignment.Center) {
                if (player.isBuffering && player.playWhenReady) CircularProgressIndicator(Modifier.size(28.dp), color = Color(0xFF101A3F), strokeWidth = 3.dp)
                else Icon(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (player.isPlaying) "暂停" else "播放", tint = Color(0xFF101A3F), modifier = Modifier.size(42.dp))
            }
            IconButton(onClick = { vm.next() }, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = Color(0xFFE8EDFF), modifier = Modifier.size(38.dp))
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(if (player.repeatMode != Player.REPEAT_MODE_OFF) Periwinkle.copy(alpha = 0.16f) else Color.Transparent).clickable(onClick = { vm.cycleRepeatMode() }), contentAlignment = Alignment.Center) {
                Icon(if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, contentDescription = when (player.repeatMode) { Player.REPEAT_MODE_ALL -> "列表循环，点按切换为单曲循环"; Player.REPEAT_MODE_ONE -> "单曲循环，点按切换为顺序播放"; else -> "顺序播放，点按切换为列表循环" }, tint = if (player.repeatMode != Player.REPEAT_MODE_OFF) Periwinkle else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("播放队列", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.width(8.dp))
            Text("长按手柄拖动排序 · 副本是独立出现项", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        if (playlistId != null) {
            ReorderableQueueList(
                rows = queue,
                currentItemId = currentRow.id,
                onPlay = { row -> vm.playOccurrence(playlistId, row.id) },
                onDuplicate = { row -> vm.duplicateOccurrence(row.id) },
                onCopyToEnd = { row -> vm.copyOccurrenceToEnd(row.id) },
                onRemove = { row -> vm.removeOccurrence(playlistId, row.id) },
                onReorder = { ids -> vm.reorderQueue(playlistId, ids) },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        } else Spacer(Modifier.weight(1f))
    }
    }
}
