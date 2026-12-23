package com.yinliu.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.yinliu.music.data.QueueRow
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

/** 每行固定的槽位高度；拖拽位置计算与 LazyColumn 槽位共用同一常量。 */
private val QueueRowHeight = 78.dp
private val QueueRowVerticalPadding = 3.dp
private val QueueRowShape = RoundedCornerShape(18.dp)

/**
 * 纯函数：根据手指位移、列表滚动位移计算松手后的最终下标。
 * 返回值始终落在 0..lastIndex 内；fromIndex 非法时原样返回（或 0）。
 */
internal fun computeQueueDropIndex(
    fromIndex: Int,
    dragDeltaPx: Float,
    scrollDeltaPx: Float,
    rowHeightPx: Float,
    lastIndex: Int
): Int {
    if (lastIndex <= 0 || rowHeightPx <= 0f || fromIndex !in 0..lastIndex) {
        return fromIndex.coerceIn(0, maxOf(lastIndex, 0))
    }
    val shift = ((dragDeltaPx + scrollDeltaPx) / rowHeightPx).roundToInt()
    return (fromIndex + shift).coerceIn(0, lastIndex)
}

/**
 * 纯函数：返回插入提示线在“当前静态列表内容坐标”中的 Y 像素。
 * 目标在当前项之后时，空位在目标项之后；目标在当前项之前时，空位在目标项之前。
 */
internal fun queueInsertionContentY(
    fromIndex: Int,
    targetIndex: Int,
    rowHeightPx: Float
): Float? = when {
    fromIndex < 0 || targetIndex < 0 || targetIndex == fromIndex || rowHeightPx <= 0f -> null
    targetIndex > fromIndex -> (targetIndex + 1) * rowHeightPx
    else -> targetIndex * rowHeightPx
}

/** 纯函数：按独立 item.id 重排，重复歌曲的不同出现项不会被合并。 */
internal fun reorderQueueIds(rows: List<QueueRow>, fromIndex: Int, targetIndex: Int): List<Long> {
    val ids = rows.map { it.id }
    if (fromIndex !in ids.indices || targetIndex !in ids.indices || fromIndex == targetIndex) return ids
    return ids.toMutableList().apply {
        val moved = removeAt(fromIndex)
        add(targetIndex, moved)
    }
}

/**
 * 自定义长按拖拽手势：整行任意位置长按超过系统阈值后进入“已握持”状态。
 * - 长按后没有位移就松手：不消费事件，仍按普通点击处理；
 * - 长按后移动超过 touch slop：开始拖拽，并消费后续 move/up；
 * - 滚动列表（长按前移动超过 slop）或按钮点击（up 被消费）不会误触发拖拽。
 */
private suspend fun PointerInputScope.detectRowLongPressDrag(
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val pointerId = down.id
        val touchSlop = viewConfiguration.touchSlop
        val longPressTimeout = viewConfiguration.longPressTimeoutMillis
        var previousPosition = down.position

        val canceledBeforeLongPress = withTimeoutOrNull(longPressTimeout) {
            var stillHolding = true
            while (stillHolding) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == pointerId }
                when {
                    change == null || !change.pressed || change.isConsumed -> stillHolding = false
                    event.changes.any { it.id != pointerId && it.pressed } -> stillHolding = false
                    (change.position - down.position).getDistance() > touchSlop -> stillHolding = false
                    else -> previousPosition = change.position
                }
            }
            false
        }
        if (canceledBeforeLongPress != null) return@awaitEachGesture

        var previous = previousPosition
        var dragging = false
        var canceled = false
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                if (!change.pressed) break
                if (change.isConsumed || event.changes.any { it.id != pointerId && it.pressed }) {
                    canceled = true
                    break
                }
                val delta = change.position - previous
                previous = change.position
                if (!dragging) {
                    if ((change.position - down.position).getDistance() <= touchSlop) continue
                    dragging = true
                    onDragStart()
                }
                change.consume()
                onDrag(delta.y)
            }
            if (dragging) {
                dragging = false
                if (canceled) onDragCancel() else onDragEnd()
            }
        } finally {
            // 手势协程被取消（例如列表离开组合）时也要清掉拖拽状态，避免浮层/自动滚动残留。
            if (dragging) onDragCancel()
        }
    }
}

/**
 * 可重排队列列表。
 *
 * 整行任意位置长按并拖动即可开始排序（右侧 DragHandle 仅是视觉提示）；
 * 拖拽时被拖项浮起、原位置显示空位、目标位置显示落位高亮与插入线，
 * 靠近列表上下边缘时按帧自动滚动，松手时通过 onReorder(ids) 提交新顺序。
 * 重复歌曲按独立 item.id 处理，绝不按 songUri 合并。
 *
 * @param directDelete true 时每项右侧显示明确的 X 删除按钮（歌单详情保持 false，使用更多菜单删除）
 * @param duplicateCountFor 可选：返回当前队列中同一 songUri 的条目数，用于重复徽标与“本歌单已添加 X 次”
 * @param sourceLabel 可选：来源名称（通常是当前歌单名）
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
    modifier: Modifier = Modifier,
    directDelete: Boolean = false,
    duplicateCountFor: ((QueueRow) -> Int)? = null,
    sourceLabel: String? = null
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val rowHeightPx = with(density) { QueueRowHeight.toPx() }
    val maxScrollSpeedPx = with(density) { 620.dp.toPx() }
    val latestRows by rememberUpdatedState(rows)
    val latestOnReorder by rememberUpdatedState(onReorder)

    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragFromIndex by remember { mutableIntStateOf(-1) }
    var dropTargetIndex by remember { mutableIntStateOf(-1) }
    var dragDelta by remember { mutableFloatStateOf(0f) }
    var dragStartTopPx by remember { mutableFloatStateOf(0f) }
    var dragStartScrollPx by remember { mutableFloatStateOf(0f) }
    var dragStartIds by remember { mutableStateOf<List<Long>>(emptyList()) }

    fun currentScrollPx(): Float =
        listState.firstVisibleItemIndex * rowHeightPx + listState.firstVisibleItemScrollOffset

    fun clearDragState() {
        draggingId = null
        dragFromIndex = -1
        dropTargetIndex = -1
        dragDelta = 0f
        dragStartTopPx = 0f
        dragStartScrollPx = 0f
        dragStartIds = emptyList()
    }

    fun updateDropTarget() {
        val from = dragFromIndex
        if (from < 0 || draggingId == null) return
        val scrollDelta = currentScrollPx() - dragStartScrollPx
        dropTargetIndex = computeQueueDropIndex(from, dragDelta, scrollDelta, rowHeightPx, latestRows.lastIndex)
    }

    fun beginDrag(id: Long) {
        if (draggingId != null) return
        val current = latestRows
        val from = current.indexOfFirst { it.id == id }
        if (from < 0) return
        val scrollPx = currentScrollPx()
        dragFromIndex = from
        dropTargetIndex = from
        dragDelta = 0f
        dragStartTopPx = from * rowHeightPx - scrollPx
        dragStartScrollPx = scrollPx
        dragStartIds = current.map { it.id }
        draggingId = id
    }

    fun applyDragDelta(deltaPx: Float) {
        if (draggingId == null) return
        dragDelta += deltaPx
        updateDropTarget()
    }

    fun finishDrag() {
        val activeId = draggingId ?: return
        val current = latestRows
        if (current.map { it.id } != dragStartIds) {
            clearDragState()
            return
        }
        val from = current.indexOfFirst { it.id == activeId }
        if (from >= 0 && from == dragFromIndex && from in current.indices) {
            val target = dropTargetIndex.coerceIn(0, current.lastIndex)
            if (target != from) {
                val ids = reorderQueueIds(current, from, target)
                if (ids != current.map { it.id }) latestOnReorder(ids)
            }
        }
        clearDragState()
    }

    // 队列在拖拽期间被外部修改时取消本次拖拽，避免把旧下标提交到新队列。
    LaunchedEffect(rows) {
        if (draggingId != null) clearDragState()
    }

    // 拖拽期间按帧自动滚动：只依赖拖拽中的状态与列表布局，滚到边界时 scrollBy 返回 0 自然停住。
    LaunchedEffect(draggingId, rowHeightPx, listState) {
        if (draggingId == null) return@LaunchedEffect
        val edgeZonePx = rowHeightPx * 1.2f
        var lastFrameNs = 0L
        while (isActive) {
            val nowNs = withFrameNanos { it }
            if (lastFrameNs == 0L) {
                lastFrameNs = nowNs
                continue
            }
            val dt = ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
            lastFrameNs = nowNs
            val viewportHeight = listState.layoutInfo.viewportSize.height
            if (viewportHeight <= 0) continue
            val floatingTop = dragStartTopPx + dragDelta
            val floatingBottom = floatingTop + rowHeightPx
            val upAmount = ((edgeZonePx - floatingTop) / edgeZonePx).coerceAtLeast(0f)
            val downAmount = ((floatingBottom - (viewportHeight - edgeZonePx)) / edgeZonePx).coerceAtLeast(0f)
            if (upAmount <= 0f && downAmount <= 0f) continue
            val direction = when {
                upAmount > 0f && downAmount > 0f ->
                    if (floatingTop + rowHeightPx / 2f < viewportHeight / 2f) -1f else 1f
                upAmount > 0f -> -1f
                else -> 1f
            }
            val intensity = maxOf(upAmount, downAmount).coerceIn(0f, 1f)
            val speed = maxScrollSpeedPx * (0.25f + 0.75f * intensity)
            val consumed = listState.scrollBy(direction * speed * dt)
            if (consumed != 0f) updateDropTarget()
        }
    }

    val activeId = draggingId
    val draggedRow = if (activeId != null) rows.firstOrNull { it.id == activeId } else null
    val draggedDuplicateCount = if (draggedRow != null) duplicateCountFor?.invoke(draggedRow) ?: 1 else 1
    val draggedSourceCount = if (draggedRow != null && duplicateCountFor != null) draggedDuplicateCount else null
    val visibleScrollPx = currentScrollPx()
    val viewportHeightPx = listState.layoutInfo.viewportSize.height
    val dropSlotY = if (
        draggedRow != null &&
        dropTargetIndex in rows.indices &&
        dropTargetIndex != dragFromIndex
    ) {
        dropTargetIndex * rowHeightPx - visibleScrollPx
    } else {
        null
    }
    val insertionY = if (draggedRow != null) {
        queueInsertionContentY(dragFromIndex, dropTargetIndex, rowHeightPx)?.minus(visibleScrollPx)
    } else null

    Box(modifier = modifier.clipToBounds()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            itemsIndexed(rows, key = { _, row -> row.id }) { index, row ->
                val isDragged = draggingId == row.id
                val duplicateCount = duplicateCountFor?.invoke(row) ?: 1
                val sourceCount = if (duplicateCountFor != null) duplicateCount else null
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(QueueRowHeight)
                        .pointerInput(row.id, rowHeightPx) {
                            detectRowLongPressDrag(
                                onDragStart = { beginDrag(row.id) },
                                onDrag = { deltaY -> if (draggingId == row.id) applyDragDelta(deltaY) },
                                onDragEnd = { if (draggingId == row.id) finishDrag() },
                                onDragCancel = { if (draggingId == row.id) clearDragState() }
                            )
                        }
                        .padding(vertical = QueueRowVerticalPadding)
                ) {
                    if (isDragged) {
                        // 被拖项的原位置显示空位；浮起的副本由下面的覆盖层绘制。
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(QueueRowShape)
                                .background(colors.primary.copy(alpha = 0.07f))
                                .border(1.dp, colors.primary.copy(alpha = 0.35f), QueueRowShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "拖动排序中…",
                                fontSize = 11.sp,
                                color = colors.primary.copy(alpha = 0.85f)
                            )
                        }
                    } else {
                        val isCurrent = row.id == currentItemId
                        QueueRowCard(
                            row = row,
                            index = index,
                            isCurrent = isCurrent,
                            duplicateCount = duplicateCount,
                            sourceCount = sourceCount,
                            sourceLabel = sourceLabel,
                            modifier = Modifier.fillMaxSize(),
                            containerColor = if (isCurrent) {
                                colors.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                colors.surfaceContainerLow
                            },
                            borderColor = if (isCurrent) colors.primary.copy(alpha = 0.38f) else null,
                            showActions = true,
                            directDelete = directDelete,
                            onClick = { onPlay(row) },
                            onDirectDelete = { onRemove(row) },
                            onDuplicate = { onDuplicate(row) },
                            onCopyToEnd = { onCopyToEnd(row) },
                            onRemove = { onRemove(row) }
                        )
                    }
                }
            }
        }

        if (draggedRow != null) {
            // 目标落位提示：半透明落位区 + 实色插入线，跟随自动滚动实时更新。
            if (dropSlotY != null && dropSlotY >= -rowHeightPx && dropSlotY <= viewportHeightPx + rowHeightPx) {
                Box(
                    Modifier
                        .offset { IntOffset(0, dropSlotY.roundToInt()) }
                        .fillMaxWidth()
                        .height(QueueRowHeight)
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.primary.copy(alpha = 0.10f))
                        .border(1.dp, colors.primary.copy(alpha = 0.40f), RoundedCornerShape(18.dp))
                )
            }
            if (insertionY != null && insertionY >= -rowHeightPx && insertionY <= viewportHeightPx + rowHeightPx) {
                Box(
                    Modifier
                        .offset { IntOffset(0, insertionY.roundToInt() - 2) }
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.primary)
                )
            }

            // 浮起的被拖项：放大、加阴影、高亮描边，不响应点击/菜单。
            Box(
                Modifier
                    .offset { IntOffset(0, (dragStartTopPx + dragDelta).roundToInt()) }
                    .zIndex(3f)
                    .fillMaxWidth()
                    .height(QueueRowHeight)
                    .padding(vertical = QueueRowVerticalPadding)
                    .shadow(
                        16.dp,
                        QueueRowShape,
                        ambientColor = colors.primary.copy(alpha = 0.45f),
                        spotColor = colors.primary.copy(alpha = 0.50f)
                    )
                    .graphicsLayer {
                        scaleX = 1.03f
                        scaleY = 1.03f
                    }
            ) {
                QueueRowCard(
                    row = draggedRow,
                    index = dragFromIndex.coerceAtLeast(0),
                    isCurrent = draggedRow.id == currentItemId,
                    duplicateCount = draggedDuplicateCount,
                    sourceCount = draggedSourceCount,
                    sourceLabel = sourceLabel,
                    modifier = Modifier.fillMaxSize(),
                    containerColor = colors.surfaceContainerHigh,
                    borderColor = colors.primary.copy(alpha = 0.80f),
                    showActions = false,
                    directDelete = directDelete,
                    onClick = null,
                    onDirectDelete = {},
                    onDuplicate = {},
                    onCopyToEnd = {},
                    onRemove = {}
                )
            }
        }
    }
}

@Composable
private fun QueueRowCard(
    row: QueueRow,
    index: Int,
    isCurrent: Boolean,
    duplicateCount: Int,
    sourceCount: Int?,
    sourceLabel: String?,
    modifier: Modifier,
    containerColor: Color,
    borderColor: Color?,
    showActions: Boolean,
    directDelete: Boolean,
    onClick: (() -> Unit)?,
    onDirectDelete: () -> Unit,
    onDuplicate: () -> Unit,
    onCopyToEnd: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }
    val borderModifier = if (borderColor != null) {
        Modifier.border(1.dp, borderColor, QueueRowShape)
    } else {
        Modifier
    }
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Row(
        modifier = modifier
            .clip(QueueRowShape)
            .background(containerColor)
            .then(borderModifier)
            .then(clickModifier)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
            if (isCurrent) {
                Icon(
                    Icons.Rounded.GraphicEq,
                    contentDescription = "正在播放",
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp)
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
        Artwork(row.song.artworkUri, row.song.uri, 42.dp, corner = 10.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.song.title.ifBlank { "未知歌曲" },
                    fontSize = 14.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (duplicateCount > 1) {
                    Spacer(Modifier.width(5.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer
                    ) {
                        Text(
                            "×$duplicateCount",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                row.song.artist.ifBlank { "未知歌手" },
                fontSize = 12.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sourceText = buildString {
                val label = sourceLabel?.takeIf { it.isNotBlank() }
                if (label != null) append("来源：").append(label)
                if (sourceCount != null) {
                    if (isNotEmpty()) append(" · ")
                    append("本歌单已添加 ").append(sourceCount).append(" 次")
                }
            }
            if (sourceText.isNotEmpty()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    sourceText,
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        if (showActions) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { menuOpen = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "更多操作：${row.song.title}",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("在下一行插入副本") },
                        onClick = { menuOpen = false; onDuplicate() }
                    )
                    DropdownMenuItem(
                        text = { Text("复制一份到末尾") },
                        onClick = { menuOpen = false; onCopyToEnd() }
                    )
                    if (!directDelete) {
                        DropdownMenuItem(
                            text = { Text("从队列移除", color = colors.error) },
                            onClick = { menuOpen = false; onRemove() }
                        )
                    }
                }
            }
            if (directDelete) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.errorContainer.copy(alpha = 0.7f))
                        .clickable(onClick = onDirectDelete),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "删除 ${row.song.title}",
                        tint = colors.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        // 仅作为拖拽手柄的视觉提示；整行任意位置长按都可以拖动。
        Box(
            Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (isCurrent) colors.primary.copy(alpha = 0.14f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.DragHandle,
                contentDescription = null,
                tint = if (isCurrent) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.70f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
