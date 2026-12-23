package com.yinliu.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.yinliu.music.data.QueueRow
import kotlin.math.roundToInt

/**
 * 队列中的每一行都是一个 queueItemId（出现项），不是歌曲去重后的投影。
 * 长按拖动手柄后仅重排本地预览；松手才提交一次数据库事务和播放器队列同步。
 */
@Composable
fun ReorderableQueueList(
    rows: List<QueueRow>,
    currentItemId: Long?,
    onPlay: (QueueRow) -> Unit,
    onDuplicate: (QueueRow) -> Unit,
    onCopyToEnd: (QueueRow) -> Unit,
    onRemove: (QueueRow) -> Unit,
    onReorder: (List<Long>) -> Unit,
    modifier: Modifier = Modifier
) {
    val display = remember { mutableStateListOf<QueueRow>() }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val fontScale = LocalDensity.current.fontScale
    // 大字号下同步增加行高，避免标题/歌手两行被固定 70dp 的卡片裁切；拖动距离仍按同一行高计算。
    val rowHeight = if (fontScale > 1.25f) (ROW_HEIGHT.value * fontScale.coerceAtMost(1.6f)).dp else ROW_HEIGHT
    val rowHeightPx = with(LocalDensity.current) { rowHeight.toPx() }

    LaunchedEffect(rows) {
        if (draggingId == null) {
            display.clear()
            display.addAll(rows)
        }
    }
    fun cancelDrag() {
        draggingId = null
        dragOffset = 0f
        display.clear()
        display.addAll(rows)
    }
    fun finishDrag() {
        if (draggingId == null) return
        val ids = display.map { it.id }
        draggingId = null
        dragOffset = 0f
        if (ids != rows.map { it.id }) onReorder(ids)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // 窄屏（常见 360–440dp 手机）收起三个次级按钮，释放标题宽度；平板/宽屏保留快捷操作。
        val compactActions = maxWidth < 500.dp
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(display, key = { it.id }) { row ->
                val dragging = draggingId == row.id
                var actionsOpen by remember(row.id) { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth().height(rowHeight)
                        .zIndex(if (dragging) 2f else 0f)
                        .graphicsLayer {
                            translationY = if (dragging) dragOffset else 0f
                            shadowElevation = if (dragging) 12f else 0f
                        }
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            when {
                                dragging -> MaterialTheme.colorScheme.primaryContainer
                                row.id == currentItemId -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(if (compactActions) 32.dp else 38.dp), contentAlignment = Alignment.Center) {
                        if (row.id == currentItemId) {
                            Icon(
                                Icons.Rounded.GraphicEq,
                                contentDescription = "当前播放项",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Text("${row.occurrence}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(
                        Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = { onPlay(row) }).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Artwork(row.song.artworkUri, row.song.uri, 44.dp, corner = 10.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                row.song.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = if (row.id == currentItemId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "${row.song.artist} · ${formatDuration(row.song.durationMs)}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (compactActions) {
                        Box(contentAlignment = Alignment.Center) {
                            IconButton(onClick = { actionsOpen = true }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    Icons.Rounded.MoreVert,
                                    contentDescription = "更多操作：${row.song.title}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            DropdownMenu(expanded = actionsOpen, onDismissRequest = { actionsOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("在下一行插入副本") },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(19.dp)) },
                                    onClick = { actionsOpen = false; onDuplicate(row) }
                                )
                                DropdownMenuItem(
                                    text = { Text("复制到队列末尾") },
                                    leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null, modifier = Modifier.size(19.dp)) },
                                    onClick = { actionsOpen = false; onCopyToEnd(row) }
                                )
                                DropdownMenuItem(
                                    text = { Text("从此歌单移除", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
                                    },
                                    onClick = { actionsOpen = false; onRemove(row) }
                                )
                            }
                        }
                    } else {
                        IconButton(onClick = { onDuplicate(row) }, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = "在下一行插入同一首歌的副本",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { onCopyToEnd(row) }, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Rounded.PlaylistAdd,
                                contentDescription = "复制到队列末尾",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { onRemove(row) }, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "从此歌单移除这一项",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Box(
                        Modifier.width(if (compactActions) 36.dp else 40.dp).fillMaxSize()
                            .pointerInput(rows, display, rowHeightPx) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingId = row.id
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        if (draggingId == null) return@detectDragGesturesAfterLongPress
                                        dragOffset += amount.y
                                        val from = display.indexOfFirst { it.id == draggingId }
                                        if (from < 0) return@detectDragGesturesAfterLongPress
                                        val target = (from + (dragOffset / rowHeightPx).roundToInt()).coerceIn(0, display.lastIndex)
                                        if (target != from) {
                                            val moved = display.removeAt(from)
                                            display.add(target, moved)
                                            dragOffset -= (target - from) * rowHeightPx
                                        }
                                    },
                                    onDragEnd = { finishDrag() },
                                    onDragCancel = { cancelDrag() }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.DragHandle,
                            contentDescription = "长按拖动手柄调整顺序",
                            tint = if (dragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

private val ROW_HEIGHT = 70.dp
