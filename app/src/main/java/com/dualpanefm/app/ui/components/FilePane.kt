package com.dualpanefm.app.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dualpanefm.app.data.StorageHelper
import com.dualpanefm.app.model.FileFormatters
import com.dualpanefm.app.model.FileItem
import com.dualpanefm.app.model.PaneState
import com.dualpanefm.app.ui.theme.LocalPaneColors

@Composable
fun FilePane(
    state: PaneState,
    isActive: Boolean,
    onActivate: () -> Unit,
    onHeaderClick: () -> Unit,
    onParentClick: () -> Unit,
    onItemClick: (FileItem) -> Unit,
    onItemLongClick: (FileItem) -> Unit,
    onItemIconClick: (FileItem) -> Unit,
    onFilterChange: (String) -> Unit,
    onFilterClose: () -> Unit,
    onGoRoot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val paneColors = LocalPaneColors.current
    val listState = rememberLazyListState()
    val displayPath = StorageHelper.formatDisplayPath(state.currentPath)
    val isAtRoot = StorageHelper.isAtStorageRoot(state.currentPath)

    // Scroll back to top cleanly when switching directory
    LaunchedEffect(state.currentPath) {
        listState.scrollToItem(0)
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(if (isActive) paneColors.paneBg else paneColors.inactivePaneBg)
            .clickable(interactionSource = null, indication = null, onClick = onActivate)
    ) {
        // Active pane top accent bar (MT / NP Manager signature cue)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(
                    if (isActive) paneColors.activeIndicator else paneColors.inactiveIndicator
                )
        )

        // Pane path header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isActive) paneColors.activeHeaderBg else paneColors.inactiveHeaderBg
                )
                .clickable {
                    onActivate()
                    onHeaderClick()
                }
                .padding(horizontal = 7.dp, vertical = 5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = displayPath,
                    color = if (isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    fontSize = 11.5.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(1.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val statsText = if (state.isSelectionMode) {
                    "已选 ${state.selectedPaths.size} 项"
                } else {
                    "夹:${state.folderCount} 文:${state.fileCount}"
                }
                Text(
                    text = statsText,
                    color = if (state.isSelectionMode) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        paneColors.subtleText
                    },
                    fontSize = 9.5.sp,
                    fontWeight = if (state.isSelectionMode) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.freeSpaceText.isNotEmpty()) {
                    Text(
                        text = state.freeSpaceText,
                        color = paneColors.subtleText,
                        fontSize = 9.sp,
                        maxLines = 1
                    )
                }
            }
        }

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
        } else {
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
                            item(key = "__parent__") {
                                ParentDirRow(onClick = onParentClick)
                                HorizontalDivider(thickness = 0.5.dp, color = paneColors.hairline)
                            }
                        }

                        if (!state.isLoading && state.items.isEmpty()) {
                            item(key = "__empty__") {
                                EmptyDirPlaceholder(isFiltered = state.filterQuery.isNotBlank())
                            }
                        }

                        items(
                            items = state.items,
                            key = { it.path }
                        ) { item ->
                            val selected = item.path in state.selectedPaths
                            FileRow(
                                item = item,
                                selected = selected,
                                isPaneActive = isActive,
                                onClick = { onItemClick(item) },
                                onLongClick = { onItemLongClick(item) },
                                onIconClick = { onItemIconClick(item) }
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
    val paneColors = LocalPaneColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clickable(onClick = onClick)
            .padding(start = 6.5.dp, end = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .background(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.DriveFolderUpload,
                contentDescription = "返回上级",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "..",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = "返回上级目录",
                color = paneColors.subtleText,
                fontSize = 9.5.sp,
                lineHeight = 11.sp,
                maxLines = 1
            )
        }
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
    onIconClick: () -> Unit
) {
    val paneColors = LocalPaneColors.current
    val rowBg = when {
        selected -> paneColors.selectedRowBg
        isPaneActive -> paneColors.paneBg
        else -> paneColors.inactivePaneBg
    }

    val metaText = buildString {
        if (item.isDirectory) {
            if (item.childCount != null) append("${item.childCount} 项") else append("目录")
        } else {
            append(FileFormatters.formatSize(item.size))
        }
        val dateStr = FileFormatters.formatCompactDate(item.lastModified)
        if (dateStr.isNotEmpty()) {
            append(" · ")
            append(dateStr)
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(rowBg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(end = 5.dp)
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

        // Icon tap target directly toggles multi-selection (classic MT Manager gesture)
        Box(
            modifier = Modifier
                .clickable(onClick = onIconClick)
                .padding(start = 4.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            FileTypeBadge(item = item, selected = selected)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 5.dp)
                .alpha(if (item.isHidden) 0.72f else 1f)
        ) {
            Text(
                text = if (item.isSymlink) "${item.name} ↗" else item.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = if (item.isDirectory) FontWeight.Medium else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = metaText,
                color = paneColors.subtleText,
                fontSize = 9.5.sp,
                lineHeight = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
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
