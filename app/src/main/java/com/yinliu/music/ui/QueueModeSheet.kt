package com.yinliu.music.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.yinliu.music.PlayerUi
import com.yinliu.music.data.PlaybackHistoryEntity
import com.yinliu.music.data.QueueRow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 网易云风格队列底部弹层（纯数据/回调，不直接依赖 ViewModel）。
 *
 * 当前播放 Tab：播放模式切换、添加/清空、可整行长按拖拽的队列（直接 X 删除）、重复次数实时徽标。
 * 历史播放 Tab：全量历史记录（每条独立展示；传入 onPlayHistory 时可直接回放，不提供单条删除）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueModeSheet(
    player: PlayerUi,
    queue: List<QueueRow>,
    history: List<PlaybackHistoryEntity>,
    playlistName: String,
    onDismiss: () -> Unit,
    onPlayOccurrence: (Long) -> Unit,
    onRemoveOccurrence: (QueueRow) -> Unit,
    onDuplicateOccurrence: (QueueRow) -> Unit,
    onCopyToEnd: (QueueRow) -> Unit,
    onReorder: (List<Long>) -> Unit,
    onAddSongs: () -> Unit,
    onClearQueue: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onPlayHistory: ((PlaybackHistoryEntity) -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    var showClearConfirm by remember { mutableStateOf(false) }
    // 次数只基于传入的 queue 实时计算，不查曲库；队列增删/复制后 recomposition 自动更新。
    val duplicateCounts = remember(queue) { queue.groupingBy { it.song.uri }.eachCount() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        tonalElevation = 0.dp,
        scrimColor = colors.scrim.copy(alpha = 0.45f),
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = colors.onSurfaceVariant.copy(alpha = 0.40f))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "队列",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface
                    )
                    val source = playlistName.takeIf { it.isNotBlank() }
                    Text(
                        text = if (source != null) "来自 $source" else "当前播放队列",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "关闭队列弹层",
                        tint = colors.onSurfaceVariant
                    )
                }
            }

            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = colors.primary,
                divider = {}
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            "当前播放 (${queue.size})",
                            fontSize = 13.sp,
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    selectedContentColor = colors.primary,
                    unselectedContentColor = colors.onSurfaceVariant
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            "历史播放 (${history.size})",
                            fontSize = 13.sp,
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    selectedContentColor = colors.primary,
                    unselectedContentColor = colors.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (selectedTab == 0) {
                    CurrentQueueTab(
                        player = player,
                        queue = queue,
                        playlistName = playlistName,
                        duplicateCounts = duplicateCounts,
                        onPlayOccurrence = onPlayOccurrence,
                        onRemoveOccurrence = onRemoveOccurrence,
                        onDuplicateOccurrence = onDuplicateOccurrence,
                        onCopyToEnd = onCopyToEnd,
                        onReorder = onReorder,
                        onAddSongs = onAddSongs,
                        onRequestClear = { showClearConfirm = true },
                        onCycleRepeat = onCycleRepeat,
                        onToggleShuffle = onToggleShuffle
                    )
                } else {
                    HistoryTab(history = history, onPlayHistory = onPlayHistory)
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            icon = {
                Icon(
                    Icons.Rounded.DeleteSweep,
                    contentDescription = null,
                    tint = colors.error
                )
            },
            title = { Text("清空当前队列？") },
            text = {
                Text("将移除当前队列中的 ${queue.size} 个条目；历史播放记录和本地歌曲不会被删除。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearQueue()
                    }
                ) {
                    Text("清空", color = colors.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun CurrentQueueTab(
    player: PlayerUi,
    queue: List<QueueRow>,
    playlistName: String,
    duplicateCounts: Map<String, Int>,
    onPlayOccurrence: (Long) -> Unit,
    onRemoveOccurrence: (QueueRow) -> Unit,
    onDuplicateOccurrence: (QueueRow) -> Unit,
    onCopyToEnd: (QueueRow) -> Unit,
    onReorder: (List<Long>) -> Unit,
    onAddSongs: () -> Unit,
    onRequestClear: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "播放模式",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ModeChip(
                    icon = if (player.repeatMode == Player.REPEAT_MODE_ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    label = repeatModeLabel(player.repeatMode),
                    selected = player.repeatMode != Player.REPEAT_MODE_OFF,
                    onClick = onCycleRepeat,
                    modifier = Modifier.weight(1f)
                )
                ModeChip(
                    icon = Icons.Rounded.Shuffle,
                    label = if (player.shuffleEnabled) "随机播放：开" else "随机播放：关",
                    selected = player.shuffleEnabled,
                    onClick = onToggleShuffle,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onAddSongs,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("添加歌曲", fontSize = 13.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onRequestClear,
                    enabled = queue.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                    border = BorderStroke(
                        1.dp,
                        if (queue.isNotEmpty()) {
                            colors.error.copy(alpha = 0.45f)
                        } else {
                            colors.outlineVariant.copy(alpha = 0.50f)
                        }
                    )
                ) {
                    Icon(
                        Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("清空队列", fontSize = 13.sp, maxLines = 1)
                }
            }
        }

        if (queue.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                EmptyHint(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    title = "当前队列还是空的",
                    body = "点击上方「添加歌曲」把喜欢的歌加进来；同一首歌可以重复添加，并按出现顺序独立排列。"
                )
            }
        } else {
            ReorderableQueueList(
                rows = queue,
                currentItemId = player.currentItemId,
                onPlay = { row -> onPlayOccurrence(row.id) },
                onDuplicate = onDuplicateOccurrence,
                onCopyToEnd = onCopyToEnd,
                onRemove = onRemoveOccurrence,
                onReorder = onReorder,
                directDelete = true,
                duplicateCountFor = { row -> duplicateCounts[row.song.uri] ?: 1 },
                sourceLabel = playlistName,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}

@Composable
private fun ModeChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
        border = BorderStroke(
            1.dp,
            if (selected) colors.primary.copy(alpha = 0.35f) else colors.outlineVariant.copy(alpha = 0.55f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HistoryTab(
    history: List<PlaybackHistoryEntity>,
    onPlayHistory: ((PlaybackHistoryEntity) -> Unit)?
) {
    val colors = MaterialTheme.colorScheme
    if (history.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            EmptyHint(
                icon = Icons.Rounded.History,
                title = "还没有播放记录",
                body = "播放过的歌曲会按时间出现在这里；历史记录独立保存，清空当前队列不会删除它。"
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "history_header") {
            Text(
                text = "最近播放",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
            )
        }
        items(history, key = { it.id }) { entry ->
            HistoryRow(
                entry = entry,
                onPlay = onPlayHistory?.let { callback -> { callback(entry) } }
            )
        }
    }
}

@Composable
private fun HistoryRow(
    entry: PlaybackHistoryEntity,
    onPlay: (() -> Unit)?
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val clickModifier = if (onPlay != null) Modifier.clickable(onClick = onPlay) else Modifier
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainerLow)
            .then(clickModifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(colors.primaryContainer.copy(alpha = 0.75f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.History,
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.title.ifBlank { "未知歌曲" },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                entry.artist.ifBlank { "未知歌手" },
                fontSize = 12.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val timeText = formatHistoryTime(entry.playedAt)
            val source = entry.playlistName?.takeIf { it.isNotBlank() }
            Text(
                text = if (source != null) "$timeText · 来自 $source" else timeText,
                fontSize = 11.sp,
                color = colors.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onPlay != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "播放历史记录：${entry.title}",
                    tint = colors.primary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

private fun repeatModeLabel(repeatMode: Int): String = when (repeatMode) {
    Player.REPEAT_MODE_ONE -> "单曲循环"
    Player.REPEAT_MODE_ALL -> "列表循环"
    else -> "顺序播放"
}

private val HistoryTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
private val HistoryDateTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.getDefault())

private fun formatHistoryTime(playedAt: Long): String {
    val dateTime = Instant.ofEpochMilli(playedAt).atZone(ZoneId.systemDefault())
    return if (dateTime.toLocalDate() == LocalDate.now()) {
        "今天 ${dateTime.format(HistoryTimeFormatter)}"
    } else {
        dateTime.format(HistoryDateTimeFormatter)
    }
}
