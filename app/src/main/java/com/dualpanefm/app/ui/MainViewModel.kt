package com.dualpanefm.app.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dualpanefm.app.data.DirectoryListing
import com.dualpanefm.app.data.FileRepository
import com.dualpanefm.app.data.StorageHelper
import com.dualpanefm.app.model.ArchiveListing
import com.dualpanefm.app.model.ConflictDecision
import com.dualpanefm.app.model.ConflictPrompt
import com.dualpanefm.app.model.FileFormatters
import com.dualpanefm.app.model.FileItem
import com.dualpanefm.app.model.OperationProgress
import com.dualpanefm.app.model.PaneScrollPositions
import com.dualpanefm.app.model.PaneSide
import com.dualpanefm.app.model.PaneState
import com.dualpanefm.app.model.PropertiesInfo
import com.dualpanefm.app.model.RangeSelectionController
import com.dualpanefm.app.model.SortField
import com.dualpanefm.app.model.SortOrder
import com.dualpanefm.app.model.TextFileContent
import com.dualpanefm.app.model.ThemeMode
import com.dualpanefm.app.model.TransferMode
import com.dualpanefm.app.shizuku.ShizukuManager
import com.dualpanefm.app.shizuku.ShizukuState
import com.dualpanefm.app.shizuku.ShizukuStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

sealed interface ActiveDialog {
    data class ItemActions(val side: PaneSide, val item: FileItem) : ActiveDialog
    data class CreateEntry(val side: PaneSide, val isFolder: Boolean) : ActiveDialog
    data class RenameEntry(val side: PaneSide, val item: FileItem) : ActiveDialog
    data class DeleteConfirm(val side: PaneSide, val items: List<FileItem>) : ActiveDialog
    data class Compress(val side: PaneSide, val items: List<FileItem>, val defaultName: String) : ActiveDialog
    data class Extract(val side: PaneSide, val item: FileItem, val folderName: String) : ActiveDialog
    data class PathJump(val side: PaneSide, val initialPath: String) : ActiveDialog
    data class SortOptions(val currentField: SortField, val currentOrder: SortOrder) : ActiveDialog
    data object Settings : ActiveDialog
    data class Properties(val info: PropertiesInfo?, val isLoading: Boolean, val error: String? = null) : ActiveDialog
    data class TextPreview(val content: TextFileContent, val isLoading: Boolean = false) : ActiveDialog
    data class ImageViewer(val item: FileItem) : ActiveDialog
    data class PdfPreview(val item: FileItem) : ActiveDialog
    data class AudioPreview(val item: FileItem) : ActiveDialog
    data class VideoPreview(val item: FileItem) : ActiveDialog
    data class ArchivePreview(
        val item: FileItem,
        val listing: ArchiveListing? = null,
        val isLoading: Boolean = true,
        val error: String? = null
    ) : ActiveDialog
}

data class MainUiState(
    val hasStoragePermission: Boolean = false,
    val activeSide: PaneSide = PaneSide.LEFT,
    val leftPane: PaneState,
    val rightPane: PaneState,
    val sortField: SortField = SortField.NAME,
    val sortOrder: SortOrder = SortOrder.ASC,
    val showHidden: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val shizukuEnabled: Boolean = false,
    val shizukuState: ShizukuState = ShizukuState(),
    val activeDialog: ActiveDialog? = null,
    val operationProgress: OperationProgress? = null,
    val conflictPrompt: ConflictPrompt? = null
) {
    val activePane: PaneState get() = if (activeSide == PaneSide.LEFT) leftPane else rightPane
    val inactivePane: PaneState get() = if (activeSide == PaneSide.LEFT) rightPane else leftPane
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var pendingEnableShizuku = false
    private val initialShizukuEnabled = prefs.getBoolean(KEY_SHIZUKU_ENABLED, false)
    private val shizukuManager = ShizukuManager(
        context = application,
        onPermissionResult = { granted ->
            viewModelScope.launch {
                handleShizukuPermissionResult(granted)
            }
        }
    ).apply {
        setChannelEnabled(initialShizukuEnabled)
    }
    private val repository = FileRepository(shizukuFileReader = shizukuManager)
    private val rootPath = StorageHelper.primaryStoragePath()

    private val _uiState = MutableStateFlow(
        MainUiState(
            hasStoragePermission = StorageHelper.hasAllFilesAccess(application),
            leftPane = PaneState(
                side = PaneSide.LEFT,
                currentPath = sanitizeSavedPath(prefs.getString(KEY_LEFT_PATH, null))
            ),
            rightPane = PaneState(
                side = PaneSide.RIGHT,
                currentPath = sanitizeSavedPath(prefs.getString(KEY_RIGHT_PATH, null))
            ),
            sortField = loadSortField(),
            sortOrder = loadSortOrder(),
            showHidden = prefs.getBoolean(KEY_SHOW_HIDDEN, false),
            themeMode = loadThemeMode(),
            shizukuEnabled = initialShizukuEnabled,
            shizukuState = shizukuManager.state.value
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private data class CachedListing(
        val listing: DirectoryListing,
        val sortField: SortField,
        val sortOrder: SortOrder,
        val showHidden: Boolean
    )

    private var leftLoadJob: Job? = null
    private var rightLoadJob: Job? = null
    private var leftLoadGen = 0L
    private var rightLoadGen = 0L
    private var leftCache: CachedListing? = null
    private var rightCache: CachedListing? = null
    private var operationJob: Job? = null
    private var conflictDeferred: CompletableDeferred<ConflictDecision?>? = null
    private val rangeSelection = RangeSelectionController()
    private val leftScrollPositions = PaneScrollPositions()
    private val rightScrollPositions = PaneScrollPositions()

    init {
        viewModelScope.launch {
            shizukuManager.state.collect { s ->
                _uiState.update { it.copy(shizukuState = s) }
            }
        }
        if (_uiState.value.hasStoragePermission) {
            refreshBoth()
        }
    }

    override fun onCleared() {
        shizukuManager.dispose()
        super.onCleared()
    }

    fun onPermissionChecked() {
        val wasShizukuAvailable = _uiState.value.shizukuEnabled && _uiState.value.shizukuState.isGranted
        val currentShizuku = shizukuManager.refreshStatus()
        val granted = StorageHelper.hasAllFilesAccess(getApplication())
        val wasGranted = _uiState.value.hasStoragePermission
        _uiState.update { it.copy(hasStoragePermission = granted, shizukuState = currentShizuku) }
        val isShizukuAvailableNow = _uiState.value.shizukuEnabled && currentShizuku.isGranted
        if (granted && !wasGranted) {
            refreshBoth()
        } else if (granted && isShizukuAvailableNow != wasShizukuAvailable) {
            clearCache(PaneSide.LEFT)
            clearCache(PaneSide.RIGHT)
            refreshBoth()
        } else if (granted && _uiState.value.leftPane.items.isEmpty() && _uiState.value.leftPane.errorMessage == null) {
            refreshBoth()
        }
    }

    fun onShizukuToggle(enable: Boolean) {
        if (!enable) {
            pendingEnableShizuku = false
            setShizukuChannelEnabled(false)
            return
        }

        val status = shizukuManager.refreshStatus()
        when (status.status) {
            ShizukuStatus.GRANTED -> {
                pendingEnableShizuku = false
                setShizukuChannelEnabled(true)
            }

            ShizukuStatus.PERMISSION_REQUIRED -> {
                pendingEnableShizuku = true
                if (!shizukuManager.requestPermission()) {
                    pendingEnableShizuku = false
                    setShizukuChannelEnabled(false)
                    dismissDialog()
                    emitMessage("发起 Shizuku 授权失败，请确认 Shizuku 正在运行")
                }
            }

            ShizukuStatus.NOT_RUNNING -> {
                pendingEnableShizuku = false
                setShizukuChannelEnabled(false, shouldRefresh = false)
                val opened = shizukuManager.openShizukuApp()
                dismissDialog()
                emitMessage(
                    if (opened) {
                        "请先在 Shizuku 中启动服务，再返回开启"
                    } else {
                        "Shizuku 服务未运行，请先启动 Shizuku"
                    }
                )
            }

            ShizukuStatus.NOT_INSTALLED -> {
                pendingEnableShizuku = false
                setShizukuChannelEnabled(false, shouldRefresh = false)
                dismissDialog()
                emitMessage("未检测到 Shizuku，请先安装并启动 Shizuku 或 Sui")
            }

            ShizukuStatus.UNSUPPORTED -> {
                pendingEnableShizuku = false
                setShizukuChannelEnabled(false, shouldRefresh = false)
                dismissDialog()
                emitMessage("当前 Shizuku 版本过低，请更新后重试")
            }
        }
    }

    private fun handleShizukuPermissionResult(granted: Boolean) {
        val shouldEnable = pendingEnableShizuku
        pendingEnableShizuku = false
        if (granted && shouldEnable) {
            setShizukuChannelEnabled(true)
            emitMessage("Shizuku 通道已开启")
        } else if (!granted) {
            setShizukuChannelEnabled(false, shouldRefresh = false)
            emitMessage("已拒绝 Shizuku 授权，通道保持关闭")
        }
    }

    private fun setShizukuChannelEnabled(enabled: Boolean, shouldRefresh: Boolean = true) {
        val changed = _uiState.value.shizukuEnabled != enabled
        prefs.edit().putBoolean(KEY_SHIZUKU_ENABLED, enabled).apply()
        shizukuManager.setChannelEnabled(enabled)
        _uiState.update { it.copy(shizukuEnabled = enabled, shizukuState = shizukuManager.state.value) }
        if (shouldRefresh && changed) {
            clearCache(PaneSide.LEFT)
            clearCache(PaneSide.RIGHT)
            refreshBoth()
        }
    }

    fun getScrollPosition(side: PaneSide, path: String): Pair<Int, Int>? =
        scrollPositionsStore(side).get(path)

    fun saveScrollPosition(side: PaneSide, path: String, index: Int, offset: Int) {
        scrollPositionsStore(side).save(path, index, offset)
    }

    private fun scrollPositionsStore(side: PaneSide): PaneScrollPositions =
        if (side == PaneSide.LEFT) leftScrollPositions else rightScrollPositions

    fun setActiveSide(side: PaneSide) {
        if (_uiState.value.activeSide != side) {
            _uiState.update { it.copy(activeSide = side) }
        }
    }

    fun navigateTo(side: PaneSide, targetPath: String) {
        val clean = targetPath.trim().ifEmpty { rootPath }
        val file = File(clean)
        if (!file.exists() || !file.isDirectory) {
            if (shizukuManager.isAvailable()) {
                viewModelScope.launch {
                    if (shizukuManager.isDirectory(clean)) {
                        commitNavigateTo(side, file.absolutePath)
                    } else {
                        emitMessage("目录不存在：$clean")
                    }
                }
                return
            }
            emitMessage("目录不存在：$clean")
            return
        }
        commitNavigateTo(side, file.absolutePath)
    }

    private fun commitNavigateTo(side: PaneSide, newPath: String) {
        setActiveSide(side)
        rangeSelection.clear(side)
        val pathChanged = paneState(side).currentPath != newPath
        if (pathChanged) {
            clearCache(side)
        }
        updatePane(side) {
            it.copy(
                currentPath = newPath,
                items = if (pathChanged) emptyList() else it.items,
                selectedPaths = emptySet(),
                filterQuery = "",
                isFilterVisible = false
            )
        }
        savePanePath(side, newPath)
        loadPane(side, newPath)
    }

    fun navigateUp(side: PaneSide) {
        val current = paneState(side).currentPath
        if (StorageHelper.isAtStorageRoot(current)) return
        val parent = StorageHelper.parentPath(current) ?: return
        navigateTo(side, parent)
    }

    fun syncOppositePaneToActive() {
        val active = _uiState.value.activePane
        val opposite = _uiState.value.activeSide.opposite()
        navigateTo(opposite, active.currentPath)
        setActiveSide(active.side)
        emitMessage("已将${opposite.label}同步至当前目录")
    }

    fun refreshBoth() {
        val state = _uiState.value
        if (!state.hasStoragePermission) return
        if (state.leftPane.currentPath == state.rightPane.currentPath) {
            // Avoid scanning the same directory twice concurrently (e.g. cold start).
            val targetPath = state.leftPane.currentPath
            val sortField = state.sortField
            val sortOrder = state.sortOrder
            val showHidden = state.showHidden
            leftLoadJob?.cancel()
            rightLoadJob?.cancel()
            val leftGen = ++leftLoadGen
            val rightGen = ++rightLoadGen
            val job = viewModelScope.launch {
                updatePane(PaneSide.LEFT) { it.copy(isLoading = true, errorMessage = null) }
                updatePane(PaneSide.RIGHT) { it.copy(isLoading = true, errorMessage = null) }
                val result = repository.listDirectory(
                    dirPath = targetPath,
                    sortField = sortField,
                    sortOrder = sortOrder,
                    showHidden = showHidden,
                    filterQuery = ""
                )
                result.onSuccess { listing ->
                    if (leftGen == leftLoadGen) {
                        leftCache = CachedListing(listing, sortField, sortOrder, showHidden)
                        applyListingToPane(PaneSide.LEFT, listing)
                    }
                    if (rightGen == rightLoadGen) {
                        rightCache = CachedListing(listing, sortField, sortOrder, showHidden)
                        applyListingToPane(PaneSide.RIGHT, listing)
                    }
                }.onFailure { err ->
                    val msg = err.message ?: "无法读取目录"
                    if (leftGen == leftLoadGen) applyErrorToPane(PaneSide.LEFT, msg)
                    if (rightGen == rightLoadGen) applyErrorToPane(PaneSide.RIGHT, msg)
                }
            }
            leftLoadJob = job
            rightLoadJob = job
            return
        }
        loadPane(PaneSide.LEFT)
        loadPane(PaneSide.RIGHT)
    }

    fun refreshPane(side: PaneSide) {
        loadPane(side)
    }

    fun toggleFilterVisible(side: PaneSide = _uiState.value.activeSide) {
        setActiveSide(side)
        val pane = paneState(side)
        val nextVisible = !pane.isFilterVisible
        updatePane(side) {
            it.copy(
                isFilterVisible = nextVisible,
                filterQuery = if (nextVisible) it.filterQuery else ""
            )
        }
        if (!nextVisible && pane.filterQuery.isNotEmpty()) {
            val cached = validCache(side, pane.currentPath)
            if (cached != null) {
                applyListingToPane(side, cached.listing)
            } else {
                loadPane(side)
            }
        }
    }

    fun updateFilterQuery(side: PaneSide, query: String) {
        updatePane(side) { it.copy(filterQuery = query) }
        val pane = paneState(side)
        val cached = validCache(side, pane.currentPath)
        if (cached != null) {
            applyListingToPane(side, cached.listing)
        } else {
            loadPane(side)
        }
    }

    fun toggleItemSelection(side: PaneSide, item: FileItem) {
        setActiveSide(side)
        updatePane(side) { pane ->
            val next = if (item.path in pane.selectedPaths) {
                pane.selectedPaths - item.path
            } else {
                pane.selectedPaths + item.path
            }
            pane.copy(selectedPaths = next)
        }
    }

    fun rangeSelect(side: PaneSide, item: FileItem) {
        setActiveSide(side)
        updatePane(side) { pane ->
            val selectedPaths = rangeSelection.select(
                side = side,
                visiblePaths = pane.items.map { it.path },
                selectedPaths = pane.selectedPaths,
                targetPath = item.path
            )
            pane.copy(selectedPaths = selectedPaths)
        }
    }

    fun selectAll(side: PaneSide) {
        setActiveSide(side)
        updatePane(side) { pane ->
            pane.copy(selectedPaths = pane.items.map { it.path }.toSet())
        }
    }

    fun invertSelection(side: PaneSide) {
        setActiveSide(side)
        updatePane(side) { pane ->
            val next = pane.items.map { it.path }.filter { it !in pane.selectedPaths }.toSet()
            pane.copy(selectedPaths = next)
        }
    }

    fun clearSelection(side: PaneSide) {
        rangeSelection.clear(side)
        updatePane(side) { it.copy(selectedPaths = emptySet()) }
    }

    fun handleItemClick(side: PaneSide, item: FileItem, openWithSystem: (File) -> Unit) {
        setActiveSide(side)
        val pane = paneState(side)
        if (pane.isSelectionMode) {
            toggleItemSelection(side, item)
            return
        }
        if (item.isDirectory) {
            navigateTo(side, item.path)
            return
        }
        if (item.isPreviewable) {
            openPreview(item)
        } else {
            openWithSystem(item.toFile())
        }
    }

    fun showItemActions(side: PaneSide, item: FileItem) {
        setActiveSide(side)
        _uiState.update { it.copy(activeDialog = ActiveDialog.ItemActions(side, item)) }
    }

    fun showCreateDialog(isFolder: Boolean, side: PaneSide = _uiState.value.activeSide) {
        setActiveSide(side)
        _uiState.update { it.copy(activeDialog = ActiveDialog.CreateEntry(side, isFolder)) }
    }

    fun showRenameDialog(side: PaneSide, item: FileItem) {
        _uiState.update { it.copy(activeDialog = ActiveDialog.RenameEntry(side, item)) }
    }

    fun showDeleteDialog(side: PaneSide, items: List<FileItem>) {
        if (items.isEmpty()) return
        _uiState.update { it.copy(activeDialog = ActiveDialog.DeleteConfirm(side, items)) }
    }

    fun showCompressDialog(side: PaneSide, items: List<FileItem>) {
        if (items.isEmpty()) return
        setActiveSide(side)
        val defaultName = FileRepository.defaultArchiveName(items, paneState(side).currentPath)
        _uiState.update { it.copy(activeDialog = ActiveDialog.Compress(side, items, defaultName)) }
    }

    fun showExtractDialog(side: PaneSide, item: FileItem) {
        if (!item.isArchivePreviewable) return
        setActiveSide(side)
        val folderName = FileRepository.defaultExtractFolderName(item.name)
        _uiState.update { it.copy(activeDialog = ActiveDialog.Extract(side, item, folderName)) }
    }

    fun showPathJumpDialog(side: PaneSide) {
        setActiveSide(side)
        val current = paneState(side).currentPath
        _uiState.update { it.copy(activeDialog = ActiveDialog.PathJump(side, current)) }
    }

    fun showSortDialog() {
        val s = _uiState.value
        _uiState.update { it.copy(activeDialog = ActiveDialog.SortOptions(s.sortField, s.sortOrder)) }
    }

    fun showSettingsDialog() {
        val currentShizuku = shizukuManager.refreshStatus()
        _uiState.update {
            it.copy(
                shizukuState = currentShizuku,
                activeDialog = ActiveDialog.Settings
            )
        }
    }

    fun dismissDialog() {
        _uiState.update { it.copy(activeDialog = null) }
    }

    fun applySort(field: SortField, order: SortOrder) {
        prefs.edit()
            .putString(KEY_SORT_FIELD, field.name)
            .putString(KEY_SORT_ORDER, order.name)
            .apply()
        _uiState.update {
            it.copy(
                sortField = field,
                sortOrder = order,
                activeDialog = null
            )
        }
        refreshBoth()
    }

    fun toggleShowHidden() {
        val next = !_uiState.value.showHidden
        prefs.edit().putBoolean(KEY_SHOW_HIDDEN, next).apply()
        _uiState.update { it.copy(showHidden = next) }
        refreshBoth()
        emitMessage(if (next) "已显示隐藏文件" else "已隐藏以 . 开头的文件")
    }

    fun setThemeMode(mode: ThemeMode) {
        if (_uiState.value.themeMode == mode) return
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun createEntry(side: PaneSide, name: String, isFolder: Boolean) {
        val parentPath = paneState(side).currentPath
        viewModelScope.launch {
            val result = if (isFolder) {
                repository.createFolder(parentPath, name)
            } else {
                repository.createFile(parentPath, name)
            }
            result.onSuccess {
                dismissDialog()
                emitMessage(if (isFolder) "已创建文件夹：${it.name}" else "已创建文件：${it.name}")
                refreshMatchingPanes(parentPath)
            }.onFailure { err ->
                emitMessage(err.message ?: "创建失败")
            }
        }
    }

    fun renameEntry(side: PaneSide, item: FileItem, newName: String) {
        val parentPath = paneState(side).currentPath
        viewModelScope.launch {
            repository.rename(item.path, newName)
                .onSuccess {
                    dismissDialog()
                    clearSelection(side)
                    emitMessage("已重命名为：${it.name}")
                    refreshMatchingPanes(parentPath)
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "重命名失败")
                }
        }
    }

    fun deleteEntries(side: PaneSide, items: List<FileItem>) {
        dismissDialog()
        if (items.isEmpty()) return
        if (operationJob?.isActive == true) {
            emitMessage("已有文件操作正在进行")
            return
        }
        operationJob = viewModelScope.launch {
            try {
                val summary = repository.delete(items.map { it.path }) { progress ->
                    _uiState.update { it.copy(operationProgress = progress) }
                }
                clearSelection(side)
                val msg = buildString {
                    append("已删除 ${summary.succeeded} 项")
                    if (summary.failed > 0) {
                        append("，失败 ${summary.failed} 项")
                        summary.errors.firstOrNull()?.let { append("（$it）") }
                    }
                }
                emitMessage(msg)
            } catch (_: CancellationException) {
                emitMessage("已取消删除")
            } finally {
                _uiState.update { it.copy(operationProgress = null) }
                refreshBoth()
            }
        }
    }

    fun transferToOpposite(sourceSide: PaneSide, items: List<FileItem>, mode: TransferMode) {
        dismissDialog()
        if (items.isEmpty()) return
        val targetSide = sourceSide.opposite()
        val targetPath = paneState(targetSide).currentPath
        if (operationJob?.isActive == true) {
            emitMessage("已有文件操作正在进行")
            return
        }

        operationJob = viewModelScope.launch {
            try {
                val summary = repository.transfer(
                    sourcePaths = items.map { it.path },
                    targetDirPath = targetPath,
                    mode = mode,
                    onConflict = { prompt -> askConflictDecision(prompt) },
                    onProgress = { progress ->
                        _uiState.update { it.copy(operationProgress = progress) }
                    }
                )
                clearSelection(sourceSide)
                val msg = buildString {
                    append("${mode.label}完成：成功 ${summary.succeeded} 项")
                    if (summary.skipped > 0) append("，跳过 ${summary.skipped} 项")
                    if (summary.failed > 0) {
                        append("，失败 ${summary.failed} 项")
                        summary.errors.firstOrNull()?.let { append("（$it）") }
                    } else if (summary.errors.isNotEmpty()) {
                        append("（${summary.errors.first()}）")
                    }
                }
                emitMessage(msg)
            } catch (_: CancellationException) {
                emitMessage("已取消${mode.label}")
            } finally {
                conflictDeferred?.complete(null)
                conflictDeferred = null
                _uiState.update {
                    it.copy(
                        operationProgress = null,
                        conflictPrompt = null
                    )
                }
                refreshBoth()
            }
        }
    }

    fun compressEntries(side: PaneSide, items: List<FileItem>, rawArchiveName: String) {
        if (items.isEmpty()) return
        if (operationJob?.isActive == true) {
            emitMessage("已有文件操作正在进行")
            return
        }
        val cleanBase = FileRepository.validateEntryName(rawArchiveName).getOrElse { err ->
            emitMessage(err.message ?: "文件名无效")
            return
        }
        val finalName = if (cleanBase.lowercase(java.util.Locale.ROOT).endsWith(".zip")) {
            cleanBase
        } else {
            "$cleanBase.zip"
        }
        val outputDirPath = paneState(side).currentPath
        if (File(outputDirPath, finalName).exists()) {
            emitMessage("已存在同名文件：$finalName")
            return
        }
        dismissDialog()
        operationJob = viewModelScope.launch {
            try {
                repository.compressToZip(
                    sourcePaths = items.map { it.path },
                    outputDirPath = outputDirPath,
                    archiveName = finalName,
                    onProgress = { progress ->
                        _uiState.update { it.copy(operationProgress = progress) }
                    }
                ).onSuccess { zipFile ->
                    clearSelection(side)
                    emitMessage("已压缩：${zipFile.name}")
                }.onFailure { err ->
                    emitMessage(err.message ?: "压缩失败")
                }
            } catch (_: CancellationException) {
                emitMessage("已取消压缩")
            } finally {
                _uiState.update { it.copy(operationProgress = null) }
                refreshBoth()
            }
        }
    }

    fun extractArchive(side: PaneSide, item: FileItem, targetDirPath: String) {
        dismissDialog()
        if (operationJob?.isActive == true) {
            emitMessage("已有文件操作正在进行")
            return
        }
        operationJob = viewModelScope.launch {
            try {
                val summary = repository.extractZip(
                    zipPath = item.path,
                    targetDirPath = targetDirPath,
                    onConflict = { prompt -> askConflictDecision(prompt) },
                    onProgress = { progress ->
                        _uiState.update { it.copy(operationProgress = progress) }
                    }
                )
                clearSelection(side)
                val msg = buildString {
                    append("解压完成：成功 ${summary.succeeded} 项")
                    if (summary.skipped > 0) append("，跳过 ${summary.skipped} 项")
                    if (summary.failed > 0) {
                        append("，失败 ${summary.failed} 项")
                        summary.errors.firstOrNull()?.let { append("（$it）") }
                    } else if (summary.errors.isNotEmpty()) {
                        append("（${summary.errors.first()}）")
                    }
                }
                emitMessage(msg)
            } catch (_: CancellationException) {
                emitMessage("已取消解压")
            } finally {
                conflictDeferred?.complete(null)
                conflictDeferred = null
                _uiState.update {
                    it.copy(
                        operationProgress = null,
                        conflictPrompt = null
                    )
                }
                refreshBoth()
            }
        }
    }

    fun resolveConflict(decision: ConflictDecision?) {
        val deferred = conflictDeferred
        conflictDeferred = null
        _uiState.update { it.copy(conflictPrompt = null) }
        deferred?.complete(decision)
    }

    fun cancelActiveOperation() {
        conflictDeferred?.complete(null)
        conflictDeferred = null
        operationJob?.cancel()
        _uiState.update { it.copy(operationProgress = null, conflictPrompt = null) }
    }

    fun showProperties(items: List<FileItem>) {
        if (items.isEmpty()) return
        _uiState.update {
            it.copy(activeDialog = ActiveDialog.Properties(info = null, isLoading = true))
        }
        viewModelScope.launch {
            repository.getProperties(items.map { it.path })
                .onSuccess { info ->
                    _uiState.update {
                        if (it.activeDialog is ActiveDialog.Properties) {
                            it.copy(activeDialog = ActiveDialog.Properties(info = info, isLoading = false))
                        } else it
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        if (it.activeDialog is ActiveDialog.Properties) {
                            it.copy(
                                activeDialog = ActiveDialog.Properties(
                                    info = null,
                                    isLoading = false,
                                    error = err.message ?: "读取属性失败"
                                )
                            )
                        } else it
                    }
                }
        }
    }

    fun openPreview(item: FileItem) {
        when {
            item.isImagePreviewable -> {
                _uiState.update { it.copy(activeDialog = ActiveDialog.ImageViewer(item)) }
            }

            item.isPdfPreviewable -> {
                _uiState.update { it.copy(activeDialog = ActiveDialog.PdfPreview(item)) }
            }

            item.isAudioPreviewable -> {
                _uiState.update { it.copy(activeDialog = ActiveDialog.AudioPreview(item)) }
            }

            item.isVideoPreviewable -> {
                _uiState.update { it.copy(activeDialog = ActiveDialog.VideoPreview(item)) }
            }

            item.isArchivePreviewable -> {
                _uiState.update { it.copy(activeDialog = ActiveDialog.ArchivePreview(item = item, isLoading = true)) }
                viewModelScope.launch {
                    repository.listZipEntries(item.path)
                        .onSuccess { listing ->
                            _uiState.update {
                                val current = it.activeDialog
                                if (current is ActiveDialog.ArchivePreview && current.item.path == item.path) {
                                    it.copy(activeDialog = current.copy(listing = listing, isLoading = false))
                                } else it
                            }
                        }
                        .onFailure { err ->
                            _uiState.update {
                                val current = it.activeDialog
                                if (current is ActiveDialog.ArchivePreview && current.item.path == item.path) {
                                    it.copy(
                                        activeDialog = current.copy(
                                            isLoading = false,
                                            error = err.message ?: "无法读取该压缩包"
                                        )
                                    )
                                } else it
                            }
                        }
                }
            }

            item.isTextPreviewable -> {
                val placeholder = TextFileContent(
                    path = item.path,
                    name = item.name,
                    text = "",
                    truncated = false,
                    isBinary = false,
                    sizeBytes = item.size
                )
                _uiState.update {
                    it.copy(activeDialog = ActiveDialog.TextPreview(content = placeholder, isLoading = true))
                }
                viewModelScope.launch {
                    repository.readTextFile(item.path)
                        .onSuccess { content ->
                            _uiState.update {
                                val current = it.activeDialog
                                if (current is ActiveDialog.TextPreview && current.content.path == item.path) {
                                    it.copy(activeDialog = ActiveDialog.TextPreview(content = content, isLoading = false))
                                } else it
                            }
                        }
                        .onFailure { err ->
                            dismissDialog()
                            emitMessage(err.message ?: "打开文本失败")
                        }
                }
            }
        }
    }

    fun handleBackPress(): Boolean {
        val state = _uiState.value
        if (state.activeDialog != null) {
            dismissDialog()
            return true
        }
        if (state.activePane.isSelectionMode) {
            clearSelection(state.activeSide)
            return true
        }
        if (state.activePane.isFilterVisible) {
            toggleFilterVisible(state.activeSide)
            return true
        }
        if (!StorageHelper.isAtStorageRoot(state.activePane.currentPath)) {
            navigateUp(state.activeSide)
            return true
        }
        return false
    }

    fun emitMessage(message: String) {
        _messages.tryEmit(message)
    }

    private suspend fun askConflictDecision(prompt: ConflictPrompt): ConflictDecision? {
        val deferred = CompletableDeferred<ConflictDecision?>()
        conflictDeferred = deferred
        _uiState.update { it.copy(conflictPrompt = prompt) }
        return deferred.await()
    }

    private fun refreshMatchingPanes(changedDirPath: String) {
        val left = _uiState.value.leftPane.currentPath
        val right = _uiState.value.rightPane.currentPath
        if (left == changedDirPath) loadPane(PaneSide.LEFT)
        if (right == changedDirPath) loadPane(PaneSide.RIGHT)
    }

    private fun loadPane(side: PaneSide, pathOverride: String? = null) {
        val state = _uiState.value
        if (!state.hasStoragePermission) return
        val pane = paneState(side)
        val path = pathOverride ?: pane.currentPath
        val sortField = state.sortField
        val sortOrder = state.sortOrder
        val showHidden = state.showHidden

        if (side == PaneSide.LEFT) leftLoadJob?.cancel() else rightLoadJob?.cancel()
        val gen = if (side == PaneSide.LEFT) ++leftLoadGen else ++rightLoadGen

        val job = viewModelScope.launch {
            updatePane(side) { it.copy(isLoading = true, errorMessage = null) }
            val result = repository.listDirectory(
                dirPath = path,
                sortField = sortField,
                sortOrder = sortOrder,
                showHidden = showHidden,
                filterQuery = ""
            )
            val currentGen = if (side == PaneSide.LEFT) leftLoadGen else rightLoadGen
            if (gen != currentGen) return@launch

            result.onSuccess { listing ->
                val cached = CachedListing(listing, sortField, sortOrder, showHidden)
                if (side == PaneSide.LEFT) leftCache = cached else rightCache = cached
                applyListingToPane(side, listing)
            }.onFailure { err ->
                clearCache(side)
                applyErrorToPane(side, err.message ?: "无法读取目录")
            }
        }

        if (side == PaneSide.LEFT) {
            leftLoadJob = job
        } else {
            rightLoadJob = job
        }
    }

    private fun validCache(side: PaneSide, path: String): CachedListing? {
        val state = _uiState.value
        val cache = if (side == PaneSide.LEFT) leftCache else rightCache
        return cache?.takeIf {
            it.listing.path == path &&
                it.sortField == state.sortField &&
                it.sortOrder == state.sortOrder &&
                it.showHidden == state.showHidden
        }
    }

    private fun clearCache(side: PaneSide) {
        if (side == PaneSide.LEFT) leftCache = null else rightCache = null
    }

    private fun applyListingToPane(side: PaneSide, listing: DirectoryListing) {
        updatePane(side) { cur ->
            val trimmed = cur.filterQuery.trim()
            val visibleItems: List<FileItem>
            val folderCount: Int
            val fileCount: Int
            if (trimmed.isEmpty()) {
                visibleItems = listing.items
                folderCount = listing.folderCount
                fileCount = listing.fileCount
            } else {
                var folders = 0
                var files = 0
                visibleItems = listing.items.filter { item ->
                    val matched = item.name.contains(trimmed, ignoreCase = true)
                    if (matched) {
                        if (item.isDirectory) folders++ else files++
                    }
                    matched
                }
                folderCount = folders
                fileCount = files
            }
            val visiblePaths = visibleItems.mapTo(HashSet(visibleItems.size)) { it.path }
            cur.copy(
                currentPath = listing.path,
                items = visibleItems,
                selectedPaths = cur.selectedPaths.intersect(visiblePaths),
                isLoading = false,
                errorMessage = null,
                folderCount = folderCount,
                fileCount = fileCount,
                freeSpaceText = FileFormatters.formatSize(listing.freeSpaceBytes),
                totalSpaceText = FileFormatters.formatSize(listing.totalSpaceBytes),
                refreshVersion = cur.refreshVersion + 1
            )
        }
    }

    private fun applyErrorToPane(side: PaneSide, message: String) {
        updatePane(side) { cur ->
            cur.copy(
                items = emptyList(),
                selectedPaths = emptySet(),
                isLoading = false,
                errorMessage = message,
                folderCount = 0,
                fileCount = 0
            )
        }
    }

    private fun paneState(side: PaneSide): PaneState =
        if (side == PaneSide.LEFT) _uiState.value.leftPane else _uiState.value.rightPane

    private fun updatePane(side: PaneSide, transform: (PaneState) -> PaneState) {
        _uiState.update { state ->
            if (side == PaneSide.LEFT) {
                state.copy(leftPane = transform(state.leftPane))
            } else {
                state.copy(rightPane = transform(state.rightPane))
            }
        }
    }

    private fun sanitizeSavedPath(saved: String?): String {
        if (!saved.isNullOrBlank()) {
            val file = File(saved)
            if (file.exists() && file.isDirectory) return file.absolutePath
        }
        return rootPath
    }

    private fun savePanePath(side: PaneSide, path: String) {
        val key = if (side == PaneSide.LEFT) KEY_LEFT_PATH else KEY_RIGHT_PATH
        prefs.edit().putString(key, path).apply()
    }

    private fun loadSortField(): SortField =
        runCatching { SortField.valueOf(prefs.getString(KEY_SORT_FIELD, SortField.NAME.name)!!) }
            .getOrDefault(SortField.NAME)

    private fun loadSortOrder(): SortOrder =
        runCatching { SortOrder.valueOf(prefs.getString(KEY_SORT_ORDER, SortOrder.ASC.name)!!) }
            .getOrDefault(SortOrder.ASC)

    private fun loadThemeMode(): ThemeMode =
        runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)!!) }
            .getOrDefault(ThemeMode.SYSTEM)

    companion object {
        private const val PREFS_NAME = "dual_pane_fm_prefs"
        private const val KEY_LEFT_PATH = "left_path"
        private const val KEY_RIGHT_PATH = "right_path"
        private const val KEY_SORT_FIELD = "sort_field"
        private const val KEY_SORT_ORDER = "sort_order"
        private const val KEY_SHOW_HIDDEN = "show_hidden"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_SHIZUKU_ENABLED = "shizuku_enabled"
    }
}
