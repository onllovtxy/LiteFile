package com.dualpanefm.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dualpanefm.app.data.StorageHelper
import com.dualpanefm.app.model.ConflictAction
import com.dualpanefm.app.model.ConflictDecision
import com.dualpanefm.app.model.ConflictPrompt
import com.dualpanefm.app.model.FileFormatters
import com.dualpanefm.app.model.FileItem
import com.dualpanefm.app.model.OperationProgress
import com.dualpanefm.app.model.PaneSide
import com.dualpanefm.app.model.PropertiesInfo
import com.dualpanefm.app.model.SortField
import com.dualpanefm.app.model.SortOrder
import com.dualpanefm.app.model.ThemeMode
import com.dualpanefm.app.model.TransferMode
import com.dualpanefm.app.shizuku.ShizukuState
import com.dualpanefm.app.ui.theme.LocalPaneColors

@Composable
fun ItemActionsDialog(
    side: PaneSide,
    item: FileItem,
    onDismiss: () -> Unit,
    onCopyToOpposite: () -> Unit,
    onMoveToOpposite: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onToggleSelect: () -> Unit,
    onCompress: () -> Unit,
    onExtract: () -> Unit,
    onOpenWithSystem: () -> Unit,
    onPreview: () -> Unit,
    onShare: () -> Unit,
    onProperties: () -> Unit
) {
    val copyLabel = if (side == PaneSide.LEFT) "复制 >>" else "<< 复制"
    val moveLabel = if (side == PaneSide.LEFT) "移动 >>" else "<< 移动"
    val tint = MaterialTheme.colorScheme.onSurface
    val actions = buildList {
        add(ActionMenuItem(Icons.Rounded.ContentCopy, copyLabel, tint, onCopyToOpposite))
        add(ActionMenuItem(Icons.AutoMirrored.Rounded.DriveFileMove, moveLabel, tint, onMoveToOpposite))
        add(ActionMenuItem(Icons.Rounded.Delete, "删除", tint, onDelete))
        add(ActionMenuItem(Icons.Rounded.DriveFileRenameOutline, "重命名", tint, onRename))
        add(ActionMenuItem(Icons.Rounded.FolderZip, "压缩", tint, onCompress))
        if (item.isArchivePreviewable) {
            add(ActionMenuItem(Icons.Rounded.Unarchive, "解压", tint, onExtract))
        }
        add(ActionMenuItem(Icons.Rounded.CheckBox, "多选", tint, onToggleSelect))
        add(ActionMenuItem(Icons.Rounded.Info, "属性", tint, onProperties))
        if (!item.isDirectory) {
            add(ActionMenuItem(Icons.Rounded.Share, "分享", tint, onShare))
            add(ActionMenuItem(Icons.AutoMirrored.Rounded.OpenInNew, "打开方式", tint, onOpenWithSystem))
            if (item.isPreviewable) {
                add(ActionMenuItem(Icons.Rounded.Visibility, "预览", tint, onPreview))
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(14.dp),
        title = {
            Column {
                Text(
                    text = item.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (item.isDirectory) "文件夹" else FileFormatters.formatSize(item.size),
                    fontSize = 11.5.sp,
                    color = LocalPaneColors.current.subtleText
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                actions.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { action ->
                            ActionMenuCell(
                                item = action,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

private data class ActionMenuItem(
    val icon: ImageVector,
    val label: String,
    val tint: Color,
    val onClick: () -> Unit
)

@Composable
private fun ActionMenuCell(
    item: ActionMenuItem,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = item.onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp)
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = item.tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = item.label,
            color = item.tint,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TextInputDialog(
    title: String,
    initialValue: String,
    placeholder: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(14.dp),
        title = { Text(text = title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text(placeholder) },
                modifier = Modifier.fillMaxWidth()
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text) },
                enabled = text.trim().isNotEmpty()
            ) {
                Text(confirmLabel)
            }
        }
    )
}

@Composable
fun DeleteConfirmDialog(
    items: List<FileItem>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val message = if (items.size == 1) {
        val item = items.first()
        if (item.isDirectory) {
            "确定要永久删除文件夹「${item.name}」及其中的全部内容吗？"
        } else {
            "确定要永久删除文件「${item.name}」吗？"
        }
    } else {
        "确定要永久删除选中的 ${items.size} 个项目吗？文件夹内的所有内容也会被删除。"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(14.dp),
        title = {
            Text(
                text = "确认删除",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error
            )
        },
        text = { Text(text = message, fontSize = 13.5.sp) },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
fun PathJumpDialog(
    side: PaneSide,
    initialPath: String,
    onDismiss: () -> Unit,
    onJump: (String) -> Unit
) {
    var pathInput by remember(initialPath) { mutableStateOf(initialPath) }
    val bookmarks = remember { StorageHelper.quickBookmarks() }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(14.dp),
        title = {
            Text(
                text = "跳转路径（${side.label}）",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(modifier = Modifier.heightIn(max = 380.dp)) {
                OutlinedTextField(
                    value = pathInput,
                    onValueChange = { pathInput = it },
                    singleLine = true,
                    label = { Text("绝对路径") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "常用目录",
                    fontSize = 12.sp,
                    color = LocalPaneColors.current.subtleText,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    bookmarks.forEach { bookmark ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJump(bookmark.path) }
                                .padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = bookmark.label, fontSize = 13.5.sp)
                                Text(
                                    text = StorageHelper.formatDisplayPath(bookmark.path),
                                    fontSize = 11.sp,
                                    color = LocalPaneColors.current.subtleText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            TextButton(onClick = { onJump(pathInput) }) { Text("前往") }
        }
    )
}

@Composable
fun SortOptionsDialog(
    currentField: SortField,
    currentOrder: SortOrder,
    onDismiss: () -> Unit,
    onApply: (SortField, SortOrder) -> Unit
) {
    var selectedField by remember { mutableStateOf(currentField) }
    var selectedOrder by remember { mutableStateOf(currentOrder) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(14.dp),
        title = { Text("排序方式", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                SortField.entries.forEach { field ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedField = field }
                            .padding(vertical = 4.dp)
                    ) {
                        RadioButton(selected = selectedField == field, onClick = { selectedField = field })
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "按${field.label}", fontSize = 14.sp)
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SortOrder.entries.forEach { order ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedOrder = order }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = selectedOrder == order, onClick = { selectedOrder = order })
                            Text(text = order.label, fontSize = 14.sp)
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            TextButton(onClick = { onApply(selectedField, selectedOrder) }) { Text("确定") }
        }
    )
}

@Composable
fun SettingsDialog(
    themeMode: ThemeMode,
    shizukuEnabled: Boolean,
    shizukuState: ShizukuState,
    onSelectTheme: (ThemeMode) -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onToggleShizuku: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val paneColors = LocalPaneColors.current
    val shizukuSwitchChecked = shizukuEnabled && shizukuState.isGranted

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(14.dp),
        title = { Text("设置", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BrightnessMedium,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "外观",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = themeMode.label,
                        fontSize = 12.sp,
                        color = paneColors.subtleText
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = mode == themeMode
                        Text(
                            text = mode.label,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                )
                                .clickable { onSelectTheme(mode) }
                                .padding(horizontal = 6.dp, vertical = 8.dp)
                        )
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    thickness = 0.5.dp,
                    color = paneColors.hairline
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenPermissionSettings)
                        .padding(vertical = 8.dp, horizontal = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "存储权限设置",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "管理所有文件访问权限",
                            fontSize = 11.5.sp,
                            color = paneColors.subtleText
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = paneColors.subtleText,
                        modifier = Modifier.size(18.dp)
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    thickness = 0.5.dp,
                    color = paneColors.hairline
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleShizuku(!shizukuSwitchChecked) }
                        .padding(vertical = 6.dp, horizontal = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Shizuku 权限",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = shizukuState.description(shizukuSwitchChecked),
                            fontSize = 11.5.sp,
                            color = paneColors.subtleText
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = shizukuSwitchChecked,
                        onCheckedChange = onToggleShizuku
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

@Composable
fun PropertiesDialog(
    info: PropertiesInfo?,
    isLoading: Boolean,
    error: String?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(14.dp),
        title = { Text("属性", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            when {
                isLoading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("正在统计大小与数量...", fontSize = 13.sp)
                    }
                }

                error != null -> Text(error, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)

                info != null -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PropertyRow("名称", info.name)
                        PropertyRow("路径", info.path)
                        PropertyRow(
                            "大小",
                            "${FileFormatters.formatSize(info.totalSize)} (${info.totalSize} B)"
                        )
                        if (info.isDirectory || info.isMultiple) {
                            PropertyRow("包含", "${info.folderCount} 个文件夹，${info.fileCount} 个文件")
                        }
                        if (info.isSymlink) {
                            PropertyRow("类型", "符号链接")
                        }
                        PropertyRow("修改时间", FileFormatters.formatFullDate(info.lastModified))
                        if (!info.isMultiple) {
                            PropertyRow("权限", info.permissions)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

@Composable
private fun PropertyRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$label：",
            fontSize = 12.5.sp,
            color = LocalPaneColors.current.subtleText,
            modifier = Modifier.width(68.dp)
        )
        Text(
            text = value,
            fontSize = 12.5.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun ProgressDialog(
    progress: OperationProgress,
    onCancel: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        shape = RoundedCornerShape(14.dp),
        title = { Text(progress.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = progress.currentName.ifEmpty { "正在处理..." },
                    fontSize = 12.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    modifier = Modifier.fillMaxWidth()
                )
                val detail = buildString {
                    append("${progress.completedItems}/${progress.totalItems} 项")
                    if (progress.totalBytes > 0L) {
                        append("  ·  ${FileFormatters.formatSize(progress.bytesCopied)} / ${FileFormatters.formatSize(progress.totalBytes)}")
                    }
                }
                Text(
                    text = detail,
                    fontSize = 11.5.sp,
                    color = LocalPaneColors.current.subtleText
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) { Text("取消") }
        }
    )
}

@Composable
fun ConflictDialog(
    prompt: ConflictPrompt,
    onDecision: (ConflictDecision?) -> Unit
) {
    var applyToAll by remember(prompt.fileName) { mutableStateOf(false) }

    val desc = if (prompt.isSameLocation && prompt.mode == TransferMode.COPY) {
        "当前目录已存在「${prompt.fileName}」，请选择操作方式（自动重命名将创建副本）。"
    } else if (prompt.isDirectory) {
        "目标目录已存在同名文件夹「${prompt.fileName}」，覆盖将合并目录内容。"
    } else {
        buildString {
            append("目标目录已存在同名文件「${prompt.fileName}」。\n")
            append("源：${FileFormatters.formatSize(prompt.sourceSize)} · ${FileFormatters.formatCompactDate(prompt.sourceModified)}\n")
            append("目标：${FileFormatters.formatSize(prompt.targetSize)} · ${FileFormatters.formatCompactDate(prompt.targetModified)}")
        }
    }

    AlertDialog(
        onDismissRequest = { onDecision(null) },
        shape = RoundedCornerShape(14.dp),
        title = { Text("文件冲突", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Text(text = desc, fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { applyToAll = !applyToAll }
                ) {
                    Checkbox(checked = applyToAll, onCheckedChange = { applyToAll = it })
                    Text("应用到全部后续冲突", fontSize = 13.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ConflictOptionRow("自动重命名（保留两者）") {
                        onDecision(ConflictDecision(ConflictAction.RENAME, applyToAll))
                    }
                    if (!prompt.isSameLocation) {
                        ConflictOptionRow(if (prompt.isDirectory) "合并文件夹（覆盖同名）" else "覆盖目标文件") {
                            onDecision(ConflictDecision(ConflictAction.OVERWRITE, applyToAll))
                        }
                    }
                    ConflictOptionRow("跳过") {
                        onDecision(ConflictDecision(ConflictAction.SKIP, applyToAll))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { onDecision(null) }) { Text("取消操作") }
        },
        confirmButton = {}
    )
}

@Composable
private fun ConflictOptionRow(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = MaterialTheme.colorScheme.primary,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
    )
}

enum class ExtractDestination {
    SUBFOLDER,
    CURRENT_DIR,
    OPPOSITE_DIR
}

@Composable
fun ExtractDialog(
    side: PaneSide,
    item: FileItem,
    folderName: String,
    oppositePath: String,
    onDismiss: () -> Unit,
    onExtract: (ExtractDestination) -> Unit
) {
    val oppositeLabel = side.opposite().label
    val oppositeDisplay = StorageHelper.formatDisplayPath(oppositePath)
    var selected by remember { mutableStateOf(ExtractDestination.SUBFOLDER) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(14.dp),
        title = {
            Column {
                Text(text = "解压文件", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.name,
                    fontSize = 11.5.sp,
                    color = LocalPaneColors.current.subtleText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column {
                ExtractOptionRow(
                    title = "解压到同名文件夹",
                    subtitle = "$folderName/",
                    selected = selected == ExtractDestination.SUBFOLDER,
                    onClick = { selected = ExtractDestination.SUBFOLDER }
                )
                ExtractOptionRow(
                    title = "解压到当前目录",
                    subtitle = StorageHelper.formatDisplayPath(item.toFile().parent ?: ""),
                    selected = selected == ExtractDestination.CURRENT_DIR,
                    onClick = { selected = ExtractDestination.CURRENT_DIR }
                )
                ExtractOptionRow(
                    title = "解压到${oppositeLabel}目录",
                    subtitle = oppositeDisplay,
                    selected = selected == ExtractDestination.OPPOSITE_DIR,
                    onClick = { selected = ExtractDestination.OPPOSITE_DIR }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
        confirmButton = {
            TextButton(onClick = { onExtract(selected) }) { Text("解压") }
        }
    )
}

@Composable
private fun ExtractOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = LocalPaneColors.current.subtleText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
