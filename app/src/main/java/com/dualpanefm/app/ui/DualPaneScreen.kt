package com.dualpanefm.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dualpanefm.app.data.StorageHelper
import com.dualpanefm.app.model.PaneSide
import com.dualpanefm.app.model.TransferMode
import com.dualpanefm.app.ui.components.ArchivePreviewDialog
import com.dualpanefm.app.ui.components.AudioPreviewDialog
import com.dualpanefm.app.ui.components.ConflictDialog
import com.dualpanefm.app.ui.components.DeleteConfirmDialog
import com.dualpanefm.app.ui.components.ExtractDestination
import com.dualpanefm.app.ui.components.ExtractDialog
import com.dualpanefm.app.ui.components.FilePane
import com.dualpanefm.app.ui.components.ImageViewerDialog
import com.dualpanefm.app.ui.components.ItemActionsDialog
import com.dualpanefm.app.ui.components.NormalBottomToolbar
import com.dualpanefm.app.ui.components.OppositeSelectionBanner
import com.dualpanefm.app.ui.components.PathJumpDialog
import com.dualpanefm.app.ui.components.PdfPreviewDialog
import com.dualpanefm.app.ui.components.ProgressDialog
import com.dualpanefm.app.ui.components.PropertiesDialog
import com.dualpanefm.app.ui.components.SelectionBottomToolbar
import com.dualpanefm.app.ui.components.SettingsDialog
import com.dualpanefm.app.ui.components.SortOptionsDialog
import com.dualpanefm.app.ui.components.TextInputDialog
import com.dualpanefm.app.ui.components.TextPreviewDialog
import com.dualpanefm.app.ui.components.VideoPreviewDialog
import com.dualpanefm.app.ui.theme.LocalPaneColors
import java.io.File

@Composable
fun DualPaneScreen(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val paneColors = LocalPaneColors.current

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onPermissionChecked()
    }

    fun requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                context.startActivity(StorageHelper.createAllFilesPermissionIntent(context))
            }.onFailure {
                viewModel.emitMessage("无法打开权限设置，请在系统设置中手动授予")
            }
        } else {
            legacyPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    fun openWithSystem(file: File) {
        StorageHelper.openFileWithSystem(context, file).onFailure {
            viewModel.emitMessage("未找到可打开此文件的应用")
        }
    }

    fun shareFiles(files: List<File>) {
        StorageHelper.shareFiles(context, files).onFailure { err ->
            viewModel.emitMessage(err.message ?: "分享失败")
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onPermissionChecked()
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = state.hasStoragePermission && (
        state.activeDialog != null ||
            state.activePane.isSelectionMode ||
            state.activePane.isFilterVisible ||
            !StorageHelper.isAtStorageRoot(state.activePane.currentPath)
        )
    ) {
        viewModel.handleBackPress()
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 58.dp)
            )
        },
        containerColor = paneColors.paneBg
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(paneColors.topBarBg)
                .statusBarsPadding()
                .background(paneColors.paneBg)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Compact top bar with full-width active path/stats and overflow menu
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .background(paneColors.topBarBg)
                    .padding(horizontal = 10.dp)
            ) {
                if (state.hasStoragePermission) {
                    val activePane = state.activePane
                    val topPath = if (activePane.currentPath.endsWith('/')) {
                        activePane.currentPath
                    } else {
                        "${activePane.currentPath}/"
                    }
                    val diskPart = if (activePane.freeSpaceText.isNotEmpty() && activePane.totalSpaceText.isNotEmpty()) {
                        val free = activePane.freeSpaceText.replace(" ", "")
                        val total = activePane.totalSpaceText.replace(" ", "")
                        "  磁盘:$free/$total"
                    } else if (activePane.freeSpaceText.isNotEmpty()) {
                        "  磁盘:${activePane.freeSpaceText.replace(" ", "")}"
                    } else {
                        ""
                    }
                    val topMeta = if (activePane.isSelectionMode) {
                        "已选:${activePane.selectedPaths.size} 项$diskPart"
                    } else {
                        "文件夹:${activePane.folderCount} 文件:${activePane.fileCount}$diskPart"
                    }
                    var showTopMenu by remember { mutableStateOf(false) }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { viewModel.showPathJumpDialog(state.activeSide) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = topPath,
                            color = paneColors.topBarContent,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.StartEllipsis
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = topMeta,
                            color = paneColors.subtleText,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Box {
                        IconButton(
                            onClick = { showTopMenu = true },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "更多操作",
                                tint = paneColors.topBarContent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showTopMenu,
                            onDismissRequest = { showTopMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("排序方式") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showTopMenu = false
                                    viewModel.showSortDialog()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (state.showHidden) "隐藏 . 开头文件" else "显示隐藏文件") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (state.showHidden) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showTopMenu = false
                                    viewModel.toggleShowHidden()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("筛选当前目录") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showTopMenu = false
                                    viewModel.toggleFilterVisible()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("切换活动栏") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.SwapHoriz,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    showTopMenu = false
                                    viewModel.setActiveSide(state.activeSide.opposite())
                                }
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.FolderCopy,
                        contentDescription = null,
                        tint = paneColors.topBarContent,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "LiteFile",
                        color = paneColors.topBarContent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = paneColors.paneDivider)

            if (!state.hasStoragePermission) {
                PermissionRequiredView(onGrantClick = ::requestStorageAccess)
            } else {
                // Main left / right dual panes (50% / 50%)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    FilePane(
                        state = state.leftPane,
                        isActive = state.activeSide == PaneSide.LEFT,
                        onActivate = { viewModel.setActiveSide(PaneSide.LEFT) },
                        onParentClick = { viewModel.navigateUp(PaneSide.LEFT) },
                        onItemClick = { item -> viewModel.handleItemClick(PaneSide.LEFT, item, ::openWithSystem) },
                        onItemLongClick = { item -> viewModel.showItemActions(PaneSide.LEFT, item) },
                        onToggleSelect = { item -> viewModel.toggleItemSelection(PaneSide.LEFT, item) },
                        onRangeSelect = { item -> viewModel.rangeSelect(PaneSide.LEFT, item) },
                        onFilterChange = { q -> viewModel.updateFilterQuery(PaneSide.LEFT, q) },
                        onFilterClose = { viewModel.toggleFilterVisible(PaneSide.LEFT) },
                        onGoRoot = { viewModel.navigateTo(PaneSide.LEFT, StorageHelper.primaryStoragePath()) },
                        getScrollPosition = { path -> viewModel.getScrollPosition(PaneSide.LEFT, path) },
                        saveScrollPosition = { path, index, offset ->
                            viewModel.saveScrollPosition(PaneSide.LEFT, path, index, offset)
                        },
                        modifier = Modifier.weight(1f)
                    )

                    // Crisp spine divider separating the two panes
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(paneColors.paneDivider)
                    )

                    FilePane(
                        state = state.rightPane,
                        isActive = state.activeSide == PaneSide.RIGHT,
                        onActivate = { viewModel.setActiveSide(PaneSide.RIGHT) },
                        onParentClick = { viewModel.navigateUp(PaneSide.RIGHT) },
                        onItemClick = { item -> viewModel.handleItemClick(PaneSide.RIGHT, item, ::openWithSystem) },
                        onItemLongClick = { item -> viewModel.showItemActions(PaneSide.RIGHT, item) },
                        onToggleSelect = { item -> viewModel.toggleItemSelection(PaneSide.RIGHT, item) },
                        onRangeSelect = { item -> viewModel.rangeSelect(PaneSide.RIGHT, item) },
                        onFilterChange = { q -> viewModel.updateFilterQuery(PaneSide.RIGHT, q) },
                        onFilterClose = { viewModel.toggleFilterVisible(PaneSide.RIGHT) },
                        onGoRoot = { viewModel.navigateTo(PaneSide.RIGHT, StorageHelper.primaryStoragePath()) },
                        getScrollPosition = { path -> viewModel.getScrollPosition(PaneSide.RIGHT, path) },
                        saveScrollPosition = { path, index, offset ->
                            viewModel.saveScrollPosition(PaneSide.RIGHT, path, index, offset)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // If opposite pane still has selected items while browsing destination, show quick paste bar
                if (!state.activePane.isSelectionMode && state.inactivePane.isSelectionMode) {
                    OppositeSelectionBanner(
                        sourcePane = state.inactivePane,
                        onCopyHere = {
                            viewModel.transferToOpposite(
                                sourceSide = state.inactivePane.side,
                                items = state.inactivePane.selectedItems,
                                mode = TransferMode.COPY
                            )
                        },
                        onMoveHere = {
                            viewModel.transferToOpposite(
                                sourceSide = state.inactivePane.side,
                                items = state.inactivePane.selectedItems,
                                mode = TransferMode.MOVE
                            )
                        },
                        onClear = { viewModel.clearSelection(state.inactivePane.side) }
                    )
                }

                // Context-aware bottom toolbar
                val activePane = state.activePane
                if (activePane.isSelectionMode) {
                    val singleSelected = activePane.selectedItems.singleOrNull()
                    SelectionBottomToolbar(
                        activeSide = state.activeSide,
                        selectedCount = activePane.selectedPaths.size,
                        canExtractSingle = singleSelected?.isArchivePreviewable == true,
                        onTransfer = { mode ->
                            viewModel.transferToOpposite(
                                sourceSide = state.activeSide,
                                items = activePane.selectedItems,
                                mode = mode
                            )
                        },
                        onRename = {
                            val single = singleSelected ?: return@SelectionBottomToolbar
                            viewModel.showRenameDialog(state.activeSide, single)
                        },
                        onDelete = {
                            viewModel.showDeleteDialog(state.activeSide, activePane.selectedItems)
                        },
                        onCompress = {
                            viewModel.showCompressDialog(state.activeSide, activePane.selectedItems)
                        },
                        onExtract = {
                            val single = singleSelected ?: return@SelectionBottomToolbar
                            viewModel.showExtractDialog(state.activeSide, single)
                        },
                        onSelectAll = { viewModel.selectAll(state.activeSide) },
                        onInvertSelection = { viewModel.invertSelection(state.activeSide) },
                        onShare = { shareFiles(activePane.selectedItems.map { it.toFile() }) },
                        onProperties = { viewModel.showProperties(activePane.selectedItems) },
                        onCancelSelection = { viewModel.clearSelection(state.activeSide) }
                    )
                } else {
                    NormalBottomToolbar(
                        onBookmarksClick = { viewModel.showPathJumpDialog(state.activeSide) },
                        onSyncClick = { viewModel.syncOppositePaneToActive() },
                        onCreateFolder = { viewModel.showCreateDialog(isFolder = true) },
                        onCreateFile = { viewModel.showCreateDialog(isFolder = false) },
                        onRefreshClick = { viewModel.refreshBoth() },
                        onSettingsClick = { viewModel.showSettingsDialog() }
                    )
                }
            }
        }
    }

    // Dialog host
    when (val dialog = state.activeDialog) {
        is ActiveDialog.ItemActions -> {
            ItemActionsDialog(
                side = dialog.side,
                item = dialog.item,
                onDismiss = viewModel::dismissDialog,
                onCopyToOpposite = {
                    viewModel.transferToOpposite(dialog.side, listOf(dialog.item), TransferMode.COPY)
                },
                onMoveToOpposite = {
                    viewModel.transferToOpposite(dialog.side, listOf(dialog.item), TransferMode.MOVE)
                },
                onRename = { viewModel.showRenameDialog(dialog.side, dialog.item) },
                onDelete = { viewModel.showDeleteDialog(dialog.side, listOf(dialog.item)) },
                onToggleSelect = {
                    viewModel.dismissDialog()
                    viewModel.toggleItemSelection(dialog.side, dialog.item)
                },
                onCompress = { viewModel.showCompressDialog(dialog.side, listOf(dialog.item)) },
                onExtract = { viewModel.showExtractDialog(dialog.side, dialog.item) },
                onOpenWithSystem = {
                    viewModel.dismissDialog()
                    openWithSystem(dialog.item.toFile())
                },
                onPreview = { viewModel.openPreview(dialog.item) },
                onShare = {
                    viewModel.dismissDialog()
                    shareFiles(listOf(dialog.item.toFile()))
                },
                onProperties = { viewModel.showProperties(listOf(dialog.item)) }
            )
        }

        is ActiveDialog.CreateEntry -> {
            TextInputDialog(
                title = if (dialog.isFolder) "新建文件夹（${dialog.side.label}）" else "新建文件（${dialog.side.label}）",
                initialValue = "",
                placeholder = if (dialog.isFolder) "请输入文件夹名称" else "请输入文件名，例如 note.txt",
                confirmLabel = "创建",
                onDismiss = viewModel::dismissDialog,
                onConfirm = { name -> viewModel.createEntry(dialog.side, name, dialog.isFolder) }
            )
        }

        is ActiveDialog.RenameEntry -> {
            TextInputDialog(
                title = "重命名",
                initialValue = dialog.item.name,
                placeholder = "请输入新名称",
                confirmLabel = "确定",
                onDismiss = viewModel::dismissDialog,
                onConfirm = { newName -> viewModel.renameEntry(dialog.side, dialog.item, newName) }
            )
        }

        is ActiveDialog.DeleteConfirm -> {
            DeleteConfirmDialog(
                items = dialog.items,
                onDismiss = viewModel::dismissDialog,
                onConfirm = { viewModel.deleteEntries(dialog.side, dialog.items) }
            )
        }

        is ActiveDialog.Compress -> {
            TextInputDialog(
                title = "压缩为 ZIP（${dialog.items.size} 项）",
                initialValue = dialog.defaultName,
                placeholder = "请输入压缩包文件名，例如 archive.zip",
                confirmLabel = "压缩",
                onDismiss = viewModel::dismissDialog,
                onConfirm = { name -> viewModel.compressEntries(dialog.side, dialog.items, name) }
            )
        }

        is ActiveDialog.Extract -> {
            val oppositePath = if (dialog.side == PaneSide.LEFT) {
                state.rightPane.currentPath
            } else {
                state.leftPane.currentPath
            }
            val currentDir = dialog.item.toFile().parent ?: if (dialog.side == PaneSide.LEFT) {
                state.leftPane.currentPath
            } else {
                state.rightPane.currentPath
            }
            ExtractDialog(
                side = dialog.side,
                item = dialog.item,
                folderName = dialog.folderName,
                oppositePath = oppositePath,
                onDismiss = viewModel::dismissDialog,
                onExtract = { destination ->
                    val targetDir = when (destination) {
                        ExtractDestination.SUBFOLDER -> File(currentDir, dialog.folderName).absolutePath
                        ExtractDestination.CURRENT_DIR -> currentDir
                        ExtractDestination.OPPOSITE_DIR -> oppositePath
                    }
                    viewModel.extractArchive(dialog.side, dialog.item, targetDir)
                }
            )
        }

        is ActiveDialog.PathJump -> {
            PathJumpDialog(
                side = dialog.side,
                initialPath = dialog.initialPath,
                onDismiss = viewModel::dismissDialog,
                onJump = { path ->
                    viewModel.dismissDialog()
                    viewModel.navigateTo(dialog.side, path)
                }
            )
        }

        is ActiveDialog.SortOptions -> {
            SortOptionsDialog(
                currentField = dialog.currentField,
                currentOrder = dialog.currentOrder,
                onDismiss = viewModel::dismissDialog,
                onApply = viewModel::applySort
            )
        }

        is ActiveDialog.Settings -> {
            SettingsDialog(
                themeMode = state.themeMode,
                shizukuEnabled = state.shizukuEnabled,
                shizukuState = state.shizukuState,
                onSelectTheme = viewModel::setThemeMode,
                onOpenPermissionSettings = {
                    viewModel.dismissDialog()
                    requestStorageAccess()
                },
                onToggleShizuku = viewModel::onShizukuToggle,
                onDismiss = viewModel::dismissDialog
            )
        }

        is ActiveDialog.Properties -> {
            PropertiesDialog(
                info = dialog.info,
                isLoading = dialog.isLoading,
                error = dialog.error,
                onDismiss = viewModel::dismissDialog
            )
        }

        is ActiveDialog.TextPreview -> {
            val previewFile = File(dialog.content.path)
            TextPreviewDialog(
                content = dialog.content,
                isLoading = dialog.isLoading,
                onDismiss = viewModel::dismissDialog,
                onCopyAll = { viewModel.emitMessage("已复制到剪贴板") },
                onShare = { shareFiles(listOf(previewFile)) },
                onOpenWithSystem = { openWithSystem(previewFile) }
            )
        }

        is ActiveDialog.ImageViewer -> {
            ImageViewerDialog(
                item = dialog.item,
                onDismiss = viewModel::dismissDialog,
                onShare = { shareFiles(listOf(dialog.item.toFile())) },
                onOpenWithSystem = { openWithSystem(dialog.item.toFile()) }
            )
        }

        is ActiveDialog.PdfPreview -> {
            PdfPreviewDialog(
                item = dialog.item,
                onDismiss = viewModel::dismissDialog,
                onShare = { shareFiles(listOf(dialog.item.toFile())) },
                onOpenWithSystem = { openWithSystem(dialog.item.toFile()) }
            )
        }

        is ActiveDialog.AudioPreview -> {
            AudioPreviewDialog(
                item = dialog.item,
                onDismiss = viewModel::dismissDialog,
                onShare = { shareFiles(listOf(dialog.item.toFile())) },
                onOpenWithSystem = { openWithSystem(dialog.item.toFile()) }
            )
        }

        is ActiveDialog.VideoPreview -> {
            VideoPreviewDialog(
                item = dialog.item,
                onDismiss = viewModel::dismissDialog,
                onShare = { shareFiles(listOf(dialog.item.toFile())) },
                onOpenWithSystem = { openWithSystem(dialog.item.toFile()) }
            )
        }

        is ActiveDialog.ArchivePreview -> {
            ArchivePreviewDialog(
                item = dialog.item,
                listing = dialog.listing,
                isLoading = dialog.isLoading,
                error = dialog.error,
                onDismiss = viewModel::dismissDialog,
                onExtract = { viewModel.showExtractDialog(state.activeSide, dialog.item) },
                onShare = { shareFiles(listOf(dialog.item.toFile())) },
                onOpenWithSystem = { openWithSystem(dialog.item.toFile()) }
            )
        }

        null -> Unit
    }

    // Active file transfer/delete progress overlay
    state.operationProgress?.let { progress ->
        if (state.conflictPrompt == null) {
            ProgressDialog(
                progress = progress,
                onCancel = viewModel::cancelActiveOperation
            )
        }
    }

    // File conflict prompt overlay
    state.conflictPrompt?.let { prompt ->
        ConflictDialog(
            prompt = prompt,
            onDecision = viewModel::resolveConflict
        )
    }
}

@Composable
private fun PermissionRequiredView(onGrantClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.FolderCopy,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "需要文件访问权限",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "为了实现左右双栏浏览、复制、移动、重命名和删除本地文件，请授予“所有文件访问权限”。",
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            color = LocalPaneColors.current.subtleText,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))
        Button(
            onClick = onGrantClick,
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(text = "前往授权", fontSize = 14.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
        }
    }
}
