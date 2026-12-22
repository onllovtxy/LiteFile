package com.dualpanefm.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dualpanefm.app.model.PaneSide
import com.dualpanefm.app.model.PaneState
import com.dualpanefm.app.model.ThemeMode
import com.dualpanefm.app.model.TransferMode
import com.dualpanefm.app.ui.theme.LocalPaneColors

@Composable
fun OppositeSelectionBanner(
    sourcePane: PaneState,
    onCopyHere: () -> Unit,
    onMoveHere: () -> Unit,
    onClear: () -> Unit
) {
    val paneColors = LocalPaneColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(paneColors.activeHeaderBg)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = "${sourcePane.side.label}已选 ${sourcePane.selectedPaths.size} 项",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        SmallPillAction(label = "复制到此", onClick = onCopyHere, isPrimary = true)
        Spacer(modifier = Modifier.width(6.dp))
        SmallPillAction(label = "移动到此", onClick = onMoveHere, isPrimary = true)
        Spacer(modifier = Modifier.width(6.dp))
        SmallPillAction(label = "取消", onClick = onClear, isPrimary = false)
    }
    HorizontalDivider(thickness = 0.5.dp, color = paneColors.paneDivider)
}

@Composable
private fun SmallPillAction(
    label: String,
    onClick: () -> Unit,
    isPrimary: Boolean
) {
    Text(
        text = label,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        color = if (isPrimary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (isPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
fun NormalBottomToolbar(
    showHidden: Boolean,
    themeMode: ThemeMode,
    onBookmarksClick: () -> Unit,
    onSyncClick: () -> Unit,
    onCreateFolder: () -> Unit,
    onCreateFile: () -> Unit,
    onRefreshClick: () -> Unit,
    onSortClick: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleFilter: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenPermissionSettings: () -> Unit
) {
    val paneColors = LocalPaneColors.current
    var showCreateMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().background(paneColors.toolbarBg)) {
        HorizontalDivider(thickness = 0.5.dp, color = paneColors.paneDivider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarButton(
                icon = Icons.Rounded.Bookmarks,
                label = "书签",
                onClick = onBookmarksClick,
                modifier = Modifier.weight(1f)
            )
            ToolbarButton(
                icon = Icons.Rounded.SyncAlt,
                label = "同步",
                onClick = onSyncClick,
                modifier = Modifier.weight(1f)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                ToolbarButton(
                    icon = Icons.Rounded.Add,
                    label = "新建",
                    onClick = { showCreateMenu = true },
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(
                    expanded = showCreateMenu,
                    onDismissRequest = { showCreateMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("新建文件夹") },
                        onClick = {
                            showCreateMenu = false
                            onCreateFolder()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("新建文件") },
                        onClick = {
                            showCreateMenu = false
                            onCreateFile()
                        }
                    )
                }
            }
            ToolbarButton(
                icon = Icons.Rounded.Refresh,
                label = "刷新",
                onClick = onRefreshClick,
                modifier = Modifier.weight(1f)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                ToolbarButton(
                    icon = Icons.Rounded.MoreVert,
                    label = "更多",
                    onClick = { showMoreMenu = true },
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("排序方式") },
                        onClick = {
                            showMoreMenu = false
                            onSortClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(if (showHidden) "隐藏 . 开头文件" else "显示隐藏文件") },
                        onClick = {
                            showMoreMenu = false
                            onToggleHidden()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("筛选当前目录") },
                        onClick = {
                            showMoreMenu = false
                            onToggleFilter()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("外观：${themeMode.label}") },
                        onClick = {
                            showMoreMenu = false
                            onCycleTheme()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("存储权限设置") },
                        onClick = {
                            showMoreMenu = false
                            onOpenPermissionSettings()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SelectionBottomToolbar(
    activeSide: PaneSide,
    selectedCount: Int,
    canExtractSingle: Boolean,
    onTransfer: (TransferMode) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onCompress: () -> Unit,
    onExtract: () -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    onShare: () -> Unit,
    onProperties: () -> Unit,
    onCancelSelection: () -> Unit
) {
    val paneColors = LocalPaneColors.current
    var showMoreMenu by remember { mutableStateOf(false) }
    val arrowLabel = if (activeSide == PaneSide.LEFT) "→" else "←"
    val directionIcon = if (activeSide == PaneSide.LEFT) {
        Icons.AutoMirrored.Rounded.ArrowForward
    } else {
        Icons.AutoMirrored.Rounded.ArrowBack
    }

    Column(modifier = Modifier.fillMaxWidth().background(paneColors.activeHeaderBg)) {
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.primary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarButton(
                icon = Icons.Rounded.ContentCopy,
                label = "复制$arrowLabel",
                tint = MaterialTheme.colorScheme.primary,
                onClick = { onTransfer(TransferMode.COPY) },
                modifier = Modifier.weight(1f)
            )
            ToolbarButton(
                icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                label = "移动$arrowLabel",
                tint = MaterialTheme.colorScheme.primary,
                onClick = { onTransfer(TransferMode.MOVE) },
                modifier = Modifier.weight(1f)
            )
            ToolbarButton(
                icon = Icons.Rounded.DriveFileRenameOutline,
                label = "重命名",
                enabled = selectedCount == 1,
                onClick = onRename,
                modifier = Modifier.weight(1f)
            )
            ToolbarButton(
                icon = Icons.Rounded.Delete,
                label = "删除",
                tint = MaterialTheme.colorScheme.error,
                onClick = onDelete,
                modifier = Modifier.weight(1f)
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                ToolbarButton(
                    icon = Icons.Rounded.MoreVert,
                    label = "更多($selectedCount)",
                    onClick = { showMoreMenu = true },
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("全选当前栏") },
                        onClick = {
                            showMoreMenu = false
                            onSelectAll()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("反选当前栏") },
                        onClick = {
                            showMoreMenu = false
                            onInvertSelection()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("压缩为 ZIP") },
                        onClick = {
                            showMoreMenu = false
                            onCompress()
                        }
                    )
                    if (canExtractSingle) {
                        DropdownMenuItem(
                            text = { Text("解压") },
                            onClick = {
                                showMoreMenu = false
                                onExtract()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("分享选中文件") },
                        onClick = {
                            showMoreMenu = false
                            onShare()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("属性") },
                        onClick = {
                            showMoreMenu = false
                            onProperties()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("取消选择") },
                        leadingIcon = {
                            Icon(
                                imageVector = directionIcon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            showMoreMenu = false
                            onCancelSelection()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolbarButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(54.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
