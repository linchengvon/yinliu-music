package com.yinliu.music.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.yinliu.music.MainViewModel
import com.yinliu.music.data.QueueRow
import com.yinliu.music.data.SongEntity
import kotlinx.coroutines.flow.flowOf

/**
 * 全屏播放页。保留原 4 参数调用；末尾新增可选 onAddSongs，由 MusicApp 传入“打开添加歌曲弹窗”的回调。
 * 未传 onAddSongs 时，队列弹层里的“添加歌曲”会关闭弹层并调用 onBack，回到可添加歌曲的歌单页。
 */
@Composable
fun PlayerScreen(
    vm: MainViewModel,
    currentRow: QueueRow,
    onBack: () -> Unit,
    onEditTags: (SongEntity) -> Unit,
    onAddSongs: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val player by vm.player.collectAsState()
    val activePlaylistId by vm.activePlaylistId.collectAsState()
    val queueFlow = remember(activePlaylistId) {
        activePlaylistId?.let { playlistId -> vm.queueFor(playlistId) } ?: flowOf(emptyList<QueueRow>())
    }
    val queue by queueFlow.collectAsState(initial = emptyList())
    val history by vm.history.collectAsState()
    val allHistory by vm.allHistory.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val playlistName = playlists.firstOrNull { it.playlist.id == activePlaylistId }?.playlist?.name ?: ""
    // 历史 Tab 使用全量历史；allHistory 尚未发出首帧时退回 history 窗口，避免短暂空白。
    val sheetHistory = if (allHistory.isNotEmpty()) allHistory else history

    var showQueueSheet by remember { mutableStateOf(false) }
    val song = currentRow.song
    var sliderFraction by remember(currentRow.id) { mutableStateOf<Float?>(null) }
    val duration = player.durationMs.takeIf { it > 0L } ?: song.durationMs
    val actualFraction = if (duration > 0L) {
        (player.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val sliderValue = sliderFraction ?: actualFraction
    val shownPositionMs = if (sliderFraction != null) {
        (duration * sliderValue).toLong()
    } else {
        player.positionMs
    }
    val currentRepeatLabel = repeatModeLabel(player.repeatMode)
    val statusText = when {
        player.isBuffering && player.playWhenReady -> "缓冲中…"
        player.isPlaying -> "正在播放"
        player.connected -> "已暂停"
        else -> "播放器连接中…"
    }
    val openAddSongs: () -> Unit = {
        if (onAddSongs != null) {
            onAddSongs()
        } else {
            showQueueSheet = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        colors.surfaceContainerHigh,
                        colors.background,
                        colors.surfaceContainerLow
                    )
                )
            )
    ) {
        // 主题色派生的顶部柔光，不写死任何深浅底色。
        Box(
            Modifier
                .fillMaxWidth()
                .height(300.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(colors.primary.copy(alpha = 0.16f), Color.Transparent)
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 540.dp)
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "收起播放页",
                        tint = colors.onSurface
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "正在播放",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface
                    )
                    Text(
                        text = "${playlistName.ifBlank { "当前队列" }} · 第 ${currentRow.occurrence} 项 / 共 ${queue.size} 项",
                        fontSize = 11.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { onEditTags(song) }) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = "编辑当前歌曲标签",
                        tint = colors.onSurfaceVariant
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
            ) {
                val artSize = minOf(maxWidth - 32.dp, 264.dp).coerceAtLeast(160.dp)
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(artSize + 24.dp)
                        .clip(RoundedCornerShape(44.dp))
                        .background(
                            Brush.radialGradient(
                                listOf(colors.primary.copy(alpha = 0.22f), Color.Transparent)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Artwork(
                        artworkUri = song.artworkUri,
                        seed = song.uri,
                        size = artSize,
                        modifier = Modifier.shadow(
                            18.dp,
                            RoundedCornerShape(28.dp),
                            ambientColor = colors.primary.copy(alpha = 0.28f),
                            spotColor = colors.primary.copy(alpha = 0.32f)
                        ),
                        corner = 28.dp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = song.title.ifBlank { "未知歌曲" },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = song.artist.ifBlank { "未知歌手" },
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            )
            if (song.album.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = song.album,
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariant.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (player.isPlaying) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.60f)
                        )
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = statusText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))
            Slider(
                value = sliderValue,
                onValueChange = { sliderFraction = it },
                onValueChangeFinished = {
                    val target = sliderFraction
                    if (target != null) vm.seekToFraction(target)
                    sliderFraction = null
                },
                enabled = true,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = colors.primary,
                    activeTrackColor = colors.primary,
                    inactiveTrackColor = colors.primary.copy(alpha = 0.18f),
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "播放进度" }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(shownPositionMs),
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant
                )
                Text(
                    text = formatDuration(duration),
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(6.dp))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compact = maxWidth < 294.dp
                val sideSize = if (compact) 38.dp else 44.dp
                val stepSize = if (compact) 38.dp else 44.dp
                val playSize = if (compact) 60.dp else 68.dp
                val innerGap = if (compact) 1.dp else 2.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TransportToggleButton(
                        icon = Icons.Rounded.Shuffle,
                        contentDescription = if (player.shuffleEnabled) "关闭随机播放" else "开启随机播放",
                        active = player.shuffleEnabled,
                        onClick = { vm.toggleShuffle() },
                        size = sideSize,
                        iconSize = if (compact) 20.dp else 22.dp
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(innerGap)
                    ) {
                        TransportIconButton(
                            icon = Icons.Rounded.SkipPrevious,
                            contentDescription = "上一首",
                            onClick = { vm.previous() },
                            size = stepSize,
                            iconSize = if (compact) 26.dp else 28.dp
                        )
                        // 大播放/暂停按钮；队列模式按钮紧邻其右侧。
                        Surface(
                            onClick = { vm.togglePlayPause() },
                            modifier = Modifier.size(playSize),
                            shape = CircleShape,
                            color = colors.primary,
                            contentColor = colors.onPrimary,
                            shadowElevation = 8.dp
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (player.isBuffering && player.playWhenReady) {
                                    CircularProgressIndicator(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .semantics { contentDescription = "缓冲中" },
                                        color = colors.onPrimary,
                                        strokeWidth = 3.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (player.isPlaying) "暂停" else "播放",
                                        tint = colors.onPrimary,
                                        modifier = Modifier.size(if (compact) 32.dp else 36.dp)
                                    )
                                }
                            }
                        }
                        QueueModeButton(
                            open = showQueueSheet,
                            onClick = { showQueueSheet = true },
                            size = stepSize,
                            iconSize = if (compact) 20.dp else 22.dp
                        )
                        TransportIconButton(
                            icon = Icons.Rounded.SkipNext,
                            contentDescription = "下一首",
                            onClick = { vm.next() },
                            size = stepSize,
                            iconSize = if (compact) 26.dp else 28.dp
                        )
                    }
                    TransportToggleButton(
                        icon = if (player.repeatMode == Player.REPEAT_MODE_ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = repeatButtonDescription(player.repeatMode),
                        active = player.repeatMode != Player.REPEAT_MODE_OFF,
                        onClick = { vm.cycleRepeatMode() },
                        size = sideSize,
                        iconSize = if (compact) 20.dp else 22.dp
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "$currentRepeatLabel · 随机播放${if (player.shuffleEnabled) "开" else "关"}",
                fontSize = 11.sp,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(18.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceContainerLow.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(colors.primaryContainer.copy(alpha = 0.80f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = colors.onPrimaryContainer,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "播放队列",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.onSurface
                            )
                            Text(
                                text = buildString {
                                    if (playlistName.isNotBlank()) append(playlistName).append(" · ")
                                    append(queue.size).append(" 首")
                                    if (player.shuffleEnabled) append(" · 随机顺序")
                                },
                                fontSize = 11.sp,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = openAddSongs,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("添加", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        TextButton(
                            onClick = { showQueueSheet = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("管理队列", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (queue.isEmpty()) {
                        Text(
                            text = "队列为空，添加歌曲后继续播放。",
                            fontSize = 13.sp,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp)
                        )
                    } else {
                        Spacer(Modifier.height(6.dp))
                        queue.take(3).forEachIndexed { index, row ->
                            QueueSummaryRow(
                                row = row,
                                index = index,
                                isCurrent = row.id == player.currentItemId,
                                onPlay = {
                                    activePlaylistId?.let { playlistId ->
                                        vm.playOccurrence(playlistId, row.id)
                                    }
                                },
                                onRemove = { vm.removeOccurrence(row) }
                            )
                        }
                        if (queue.size > 3) {
                            Text(
                                text = "还有 ${queue.size - 3} 首 · 打开「管理队列」可拖动排序、复制或清空",
                                fontSize = 11.sp,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, top = 6.dp, end = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQueueSheet) {
        QueueModeSheet(
            player = player,
            queue = queue,
            history = sheetHistory,
            playlistName = playlistName,
            onDismiss = { showQueueSheet = false },
            onPlayOccurrence = { occurrenceId ->
                activePlaylistId?.let { playlistId ->
                    vm.playOccurrence(playlistId, occurrenceId)
                }
            },
            onRemoveOccurrence = { row -> vm.removeOccurrence(row) },
            onDuplicateOccurrence = { row -> vm.duplicateOccurrence(row) },
            onCopyToEnd = { row -> vm.copyOccurrenceToEnd(row) },
            onReorder = { ids -> vm.reorderQueue(ids) },
            onAddSongs = {
                showQueueSheet = false
                if (onAddSongs != null) {
                    onAddSongs()
                } else {
                    onBack()
                }
            },
            onClearQueue = { vm.clearQueue() },
            onCycleRepeat = { vm.cycleRepeatMode() },
            onToggleShuffle = { vm.toggleShuffle() },
            onPlayHistory = { entry -> vm.replayHistory(entry) }
        )
    }
}

@Composable
private fun QueueSummaryRow(
    row: QueueRow,
    index: Int,
    isCurrent: Boolean,
    onPlay: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isCurrent) colors.primaryContainer.copy(alpha = 0.60f) else Color.Transparent)
            .clickable(onClick = onPlay)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
            if (isCurrent) {
                Icon(
                    Icons.Rounded.GraphicEq,
                    contentDescription = "正在播放",
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Text(
                    "${index + 1}",
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        Artwork(row.song.artworkUri, row.song.uri, 34.dp, corner = 8.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                row.song.title.ifBlank { "未知歌曲" },
                fontSize = 13.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                row.song.artist.ifBlank { "未知歌手" },
                fontSize = 11.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "从队列移除 ${row.song.title}",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun TransportIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    size: Dp = 44.dp,
    iconSize: Dp = 28.dp
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = colors.onSurface,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun TransportToggleButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (active) colors.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun QueueModeButton(
    open: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (open) colors.primaryContainer else colors.surfaceContainerHigh)
            .border(
                1.dp,
                colors.primary.copy(alpha = if (open) 0.75f else 0.25f),
                CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.QueueMusic,
            contentDescription = if (open) "队列模式已打开" else "打开队列模式",
            tint = if (open) colors.onPrimaryContainer else colors.primary,
            modifier = Modifier.size(iconSize)
        )
    }
}

private fun repeatModeLabel(repeatMode: Int): String = when (repeatMode) {
    Player.REPEAT_MODE_ONE -> "单曲循环"
    Player.REPEAT_MODE_ALL -> "列表循环"
    else -> "顺序播放"
}

private fun repeatButtonDescription(repeatMode: Int): String = when (repeatMode) {
    Player.REPEAT_MODE_ALL -> "列表循环，点击切换为单曲循环"
    Player.REPEAT_MODE_ONE -> "单曲循环，点击切换为顺序播放"
    else -> "顺序播放，点击切换为列表循环"
}
