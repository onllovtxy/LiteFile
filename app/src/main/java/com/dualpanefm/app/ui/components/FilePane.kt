package com.dualpanefm.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DriveFolderUpload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dualpanefm.app.data.StorageHelper
import com.dualpanefm.app.model.FileItem
import com.dualpanefm.app.model.PaneState
import com.dualpanefm.app.model.canSaveSettledScrollPosition
import com.dualpanefm.app.ui.theme.LocalPaneColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp

@Composable
fun FilePane(
    state: PaneState,
    isActive: Boolean,
    onActivate: () -> Unit,
    onParentClick: () -> Unit,
    onItemClick: (FileItem) -> Unit,
    onItemLongClick: (FileItem) -> Unit,
    onToggleSelect: (FileItem) -> Unit,
    onRangeSelect: (FileItem) -> Unit,
    onFilterChange: (String) -> Unit,
    onFilterClose: () -> Unit,
    onGoRoot: () -> Unit,
    getScrollPosition: (String) -> Pair<Int, Int>?,
    saveScrollPosition: (String, Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val paneColors = LocalPaneColors.current
    val listState = rememberLazyListState()
    val latestState = rememberUpdatedState(state)
    val isAtRoot = StorageHelper.isAtStorageRoot(state.currentPath)

    LaunchedEffect(state.currentPath) {
        val path = state.currentPath
        val parentRowCount = if (StorageHelper.isAtStorageRoot(path)) 0 else 1
        val savedPosition = getScrollPosition(path)

        // Reset the old visual offset without touching the saved position for this path.
        listState.scrollToItem(0, 0)

        if (savedPosition != null && (savedPosition.first > 0 || savedPosition.second > 0)) {
            val loadedItemCount = snapshotFlow {
                val current = latestState.value
                val itemCount = if (current.currentPath == path) current.items.size else 0
                Pair(
                    current.currentPath == path && !current.isLoading && itemCount > 0 &&
                        listState.layoutInfo.totalItemsCount >= itemCount + parentRowCount,
                    itemCount
                )
            }.first { it.first }.second
            val maxIndex = (loadedItemCount + parentRowCount - 1).coerceAtLeast(0)
            val targetIndex = savedPosition.first.coerceIn(0, maxIndex)
            listState.scrollToItem(targetIndex, savedPosition.second)
        }

        // Only persist positions once this directory's real rows are loaded and laid out.
        snapshotFlow {
            val current = latestState.value
            Triple(
                canSaveSettledScrollPosition(
                    currentPath = current.currentPath,
                    expectedPath = path,
                    isLoading = current.isLoading,
                    itemCount = current.items.size
                ),
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset
            )
        }.collect { (ready, index, offset) ->
            if (ready) saveScrollPosition(path, index, offset)
        }
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(if (isActive) paneColors.paneBg else paneColors.inactivePaneBg)
            .clickable(interactionSource = null, indication = null, onClick = onActivate)
    ) {
        // Active pane top indicator line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(
                    if (isActive) paneColors.activeIndicator else paneColors.inactiveIndicator
                )
        )

        // Inline quick filter bar
        if (state.isFilterVisible) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = paneColors.subtleText,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (state.filterQuery.isEmpty()) {
                        Text(
                            text = "筛选名称...",
                            color = paneColors.subtleText,
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = state.filterQuery,
                        onValueChange = onFilterChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 11.5.sp
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                IconButton(
                    onClick = onFilterClose,
                    modifier = Modifier.size(20.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭筛选",
                        tint = paneColors.subtleText,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        if (state.isLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = paneColors.hairline
            )
        } else if (state.isFilterVisible) {
            HorizontalDivider(thickness = 0.5.dp, color = paneColors.paneDivider)
        }

        // Body content
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.errorMessage != null -> {
                    RestrictedOrErrorState(
                        message = state.errorMessage,
                        canGoUp = !isAtRoot,
                        onGoUp = onParentClick,
                        onGoRoot = onGoRoot
                    )
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (!isAtRoot) {
                            item(key = "__parent__", contentType = "parent") {
                                ParentDirRow(onClick = onParentClick)
                                HorizontalDivider(thickness = 0.5.dp, color = paneColors.hairline)
                            }
                        }

                        if (!state.isLoading && state.items.isEmpty()) {
                            item(key = "__empty__", contentType = "empty") {
                                EmptyDirPlaceholder(isFiltered = state.filterQuery.isNotBlank())
                            }
                        }

                        items(
                            items = state.items,
                            key = { it.path },
                            contentType = { "file" }
                        ) { item ->
                            val selected = item.path in state.selectedPaths
                            FileRow(
                                item = item,
                                selected = selected,
                                isPaneActive = isActive,
                                onClick = { onItemClick(item) },
                                onLongClick = { onItemLongClick(item) },
                                onToggleSelect = { onToggleSelect(item) },
                                onRangeSelect = { onRangeSelect(item) }
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = paneColors.hairline)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParentDirRow(onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clickable(onClick = onClick)
            .padding(start = 8.5.dp, end = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .background(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.DriveFolderUpload,
                contentDescription = "返回上级",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = "..",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    item: FileItem,
    selected: Boolean,
    isPaneActive: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onRangeSelect: () -> Unit
) {
    val paneColors = LocalPaneColors.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val softLimitPx = with(density) { 56.dp.toPx() }
    val triggerPx = with(density) { 26.dp.toPx() }

    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var rawDragPx by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableStateOf(false) }
    var springJob by remember { mutableStateOf<Job?>(null) }

    val rowBg = when {
        selected -> paneColors.selectedRowBg
        isPaneActive -> paneColors.paneBg
        else -> paneColors.inactivePaneBg
    }

    val backdropColor = if (selected) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        paneColors.selectedRowBg
    }

    val draggableState = rememberDraggableState { delta ->
        rawDragPx += delta
        val damped = applyRubberBandDamping(rawDragPx, softLimitPx)
        val nowArmed = abs(damped) >= triggerPx
        if (nowArmed && !armed) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        armed = nowArmed
        dragOffsetX = damped
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds()
            .drawBehind {
                val offset = dragOffsetX
                if (offset != 0f) {
                    val progress = (abs(offset) / triggerPx).coerceIn(0f, 1f)
                    drawRect(color = backdropColor.copy(alpha = progress * 0.85f))
                }
            }
            .draggable(
                state = draggableState,
                orientation = Orientation.Horizontal,
                onDragStarted = {
                    springJob?.cancel()
                    springJob = null
                    rawDragPx = 0f
                    armed = false
                },
                onDragStopped = {
                    val shouldToggle = armed
                    val selectRange = rawDragPx > 0f
                    val startX = dragOffsetX
                    rawDragPx = 0f
                    armed = false
                    if (shouldToggle) {
                        if (selectRange) onRangeSelect() else onToggleSelect()
                    }
                    springJob = scope.launch {
                        animate(
                            initialValue = startX,
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) { value, _ ->
                            dragOffsetX = value
                        }
                    }
                }
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .graphicsLayer { translationX = dragOffsetX }
                .background(rowBg)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
                .padding(end = 6.dp)
        ) {
            // Left selection accent stripe
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .fillMaxHeight()
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary else rowBg
                    )
            )

            Box(
                modifier = Modifier
                    .padding(start = 6.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                FileTypeBadge(item = item)
            }

            Text(
                text = if (item.isSymlink) "${item.name} ↗" else item.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                fontWeight = if (selected || item.isDirectory) FontWeight.Medium else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
                    .alpha(if (item.isHidden) 0.68f else 1f)
            )
        }
    }
}

private fun applyRubberBandDamping(rawPx: Float, softLimitPx: Float): Float {
    val magnitude = abs(rawPx)
    val sign = if (rawPx >= 0f) 1f else -1f
    val damped = softLimitPx * (1f - exp(-magnitude / softLimitPx))
    return sign * damped
}

@Composable
private fun EmptyDirPlaceholder(isFiltered: Boolean) {
    val paneColors = LocalPaneColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 12.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.FolderOpen,
            contentDescription = null,
            tint = paneColors.subtleText.copy(alpha = 0.5f),
            modifier = Modifier.size(30.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isFiltered) "无匹配项" else "空文件夹",
            color = paneColors.subtleText,
            fontSize = 11.5.sp
        )
    }
}

@Composable
private fun RestrictedOrErrorState(
    message: String,
    canGoUp: Boolean,
    onGoUp: () -> Unit,
    onGoRoot: () -> Unit
) {
    val paneColors = LocalPaneColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = paneColors.subtleText,
            modifier = Modifier.size(28.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            color = paneColors.subtleText,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = if (canGoUp) onGoUp else onGoRoot,
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = if (canGoUp) "返回上级" else "回到根目录",
                fontSize = 11.sp
            )
        }
    }
}
