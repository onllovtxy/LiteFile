package com.dualpanefm.app.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import com.dualpanefm.app.data.DirectoryListing
import com.dualpanefm.app.data.FileRepository
import com.dualpanefm.app.data.ShizukuFileReader
import com.dualpanefm.app.model.FileItem
import com.dualpanefm.app.model.PropertiesInfo
import com.dualpanefm.app.model.SortField
import com.dualpanefm.app.model.SortOrder
import com.dualpanefm.app.model.TextFileContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.io.IOException

enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    UNSUPPORTED,
    PERMISSION_REQUIRED,
    GRANTED
}

data class ShizukuState(
    val status: ShizukuStatus = ShizukuStatus.NOT_RUNNING,
    val uid: Int = -1
) {
    val isGranted: Boolean get() = status == ShizukuStatus.GRANTED

    val privilegeLabel: String
        get() = when (uid) {
            0 -> "Root"
            2000 -> "ADB / Shell"
            else -> if (uid > 0) "UID $uid" else "Shizuku"
        }

    fun description(channelEnabled: Boolean): String = when {
        status == ShizukuStatus.NOT_INSTALLED -> "未检测到 Shizuku 服务"
        status == ShizukuStatus.NOT_RUNNING -> "Shizuku 未运行，请先启动服务"
        status == ShizukuStatus.UNSUPPORTED -> "Shizuku 版本过低，请更新"
        status == ShizukuStatus.PERMISSION_REQUIRED -> "开启后请求授权以读取受限目录"
        channelEnabled -> "已开启（$privilegeLabel）"
        else -> "已关闭 · 开启后可读取受限目录"
    }
}

class ShizukuManager(
    private val context: Context,
    private val onPermissionResult: (granted: Boolean) -> Unit = {}
) : ShizukuFileReader {

    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(ShizukuState())
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    @Volatile
    private var channelEnabled: Boolean = false
    private val bindMutex = Mutex()
    @Volatile
    private var service: IShizukuFileService? = null
    @Volatile
    private var boundConnection: ServiceConnection? = null
    private var pendingBind: CompletableDeferred<IShizukuFileService?>? = null

    private val serviceArgs: Shizuku.UserServiceArgs by lazy {
        val versionCode = runCatching {
            val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
        }.getOrDefault(1)
        val debuggable = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        Shizuku.UserServiceArgs(ComponentName(appContext, ShizukuFileService::class.java))
            .daemon(false)
            .debuggable(debuggable)
            .processNameSuffix("shizuku_fs")
            .tag(SERVICE_TAG)
            .version(versionCode)
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        clearServiceRef()
        refreshStatus()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                refreshStatus()
                onPermissionResult(granted)
            }
        }

    init {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }
        refreshStatus()
    }

    fun dispose() {
        runCatching {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        }
        unbindServiceSafe()
    }

    fun refreshStatus(): ShizukuState {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val next = if (!alive) {
            clearServiceRef()
            if (isShizukuAppInstalled()) {
                ShizukuState(ShizukuStatus.NOT_RUNNING)
            } else {
                ShizukuState(ShizukuStatus.NOT_INSTALLED)
            }
        } else if (runCatching { Shizuku.isPreV11() }.getOrDefault(true)) {
            ShizukuState(ShizukuStatus.UNSUPPORTED)
        } else {
            val granted = runCatching {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
            if (granted) {
                val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
                ShizukuState(ShizukuStatus.GRANTED, uid = uid)
            } else {
                clearServiceRef()
                ShizukuState(ShizukuStatus.PERMISSION_REQUIRED)
            }
        }
        _state.value = next
        return next
    }

    fun requestPermission(): Boolean {
        val current = refreshStatus()
        if (current.status != ShizukuStatus.PERMISSION_REQUIRED) return false
        return runCatching {
            Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
            true
        }.getOrDefault(false)
    }

    fun openShizukuApp(): Boolean {
        val launchIntent = runCatching {
            appContext.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        }.getOrNull() ?: return false
        return runCatching {
            launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun setChannelEnabled(enabled: Boolean) {
        channelEnabled = enabled
        if (!enabled) {
            unbindServiceSafe()
        }
    }

    override fun isAvailable(): Boolean {
        if (!channelEnabled) return false
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) return false
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(true)) return false
        return runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    override suspend fun isDirectory(path: String): Boolean {
        val svc = getOrBindService() ?: return false
        return withContext(Dispatchers.IO) {
            runCatching { svc.isDirectory(path) }.getOrDefault(false)
        }
    }

    override suspend fun listDirectory(
        dirPath: String,
        sortField: SortField,
        sortOrder: SortOrder,
        showHidden: Boolean,
        filterQuery: String
    ): Result<DirectoryListing> = withContext(Dispatchers.IO) {
        runCatching {
            val svc = getOrBindService() ?: throw IOException("无法连接 Shizuku 文件服务")
            val bundle = svc.listDirectory(dirPath, showHidden, filterQuery)
                ?: throw IOException("Shizuku 返回空结果")
            val error = bundle.getString(ShizukuFileService.KEY_ERROR)
            if (!error.isNullOrEmpty()) {
                throw IOException(error)
            }
            val resolvedPath = bundle.getString(ShizukuFileService.KEY_RESOLVED_PATH) ?: dirPath
            val prefix = if (resolvedPath == "/") "/" else "${resolvedPath.trimEnd('/')}/"
            val names = bundle.getStringArrayList(ShizukuFileService.KEY_NAMES).orEmpty()
            val isDirs = bundle.getBooleanArray(ShizukuFileService.KEY_IS_DIRS) ?: BooleanArray(0)
            val isSymlinks = bundle.getBooleanArray(ShizukuFileService.KEY_IS_SYMLINKS) ?: BooleanArray(0)
            val sizes = bundle.getLongArray(ShizukuFileService.KEY_SIZES) ?: LongArray(0)
            val modifieds = bundle.getLongArray(ShizukuFileService.KEY_LAST_MODIFIEDS) ?: LongArray(0)
            val canReads = bundle.getBooleanArray(ShizukuFileService.KEY_CAN_READS) ?: BooleanArray(0)
            val canWrites = bundle.getBooleanArray(ShizukuFileService.KEY_CAN_WRITES) ?: BooleanArray(0)

            val items = ArrayList<FileItem>(names.size)
            for (i in names.indices) {
                val name = names[i]
                items.add(
                    FileItem(
                        path = "$prefix$name",
                        name = name,
                        isDirectory = isDirs.getOrElse(i) { false },
                        isSymlink = isSymlinks.getOrElse(i) { false },
                        size = sizes.getOrElse(i) { 0L },
                        lastModified = modifieds.getOrElse(i) { 0L },
                        childCount = null,
                        isHidden = name.startsWith("."),
                        canRead = canReads.getOrElse(i) { true },
                        canWrite = canWrites.getOrElse(i) { false }
                    )
                )
            }
            val sorted = FileRepository.sortItems(items, sortField, sortOrder)
            DirectoryListing(
                path = resolvedPath,
                items = sorted,
                folderCount = bundle.getInt(ShizukuFileService.KEY_FOLDER_COUNT, items.count { it.isDirectory }),
                fileCount = bundle.getInt(ShizukuFileService.KEY_FILE_COUNT, items.count { !it.isDirectory }),
                totalSpaceBytes = bundle.getLong(ShizukuFileService.KEY_TOTAL_SPACE, 0L),
                freeSpaceBytes = bundle.getLong(ShizukuFileService.KEY_FREE_SPACE, 0L)
            )
        }
    }

    override suspend fun getProperties(paths: List<String>): Result<PropertiesInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val svc = getOrBindService() ?: throw IOException("无法连接 Shizuku 文件服务")
                val bundle = svc.getProperties(paths.toTypedArray())
                    ?: throw IOException("Shizuku 返回空结果")
                val error = bundle.getString(ShizukuFileService.KEY_ERROR)
                if (!error.isNullOrEmpty()) {
                    throw IOException(error)
                }
                PropertiesInfo(
                    name = bundle.getString(ShizukuFileService.KEY_PROP_NAME).orEmpty(),
                    path = bundle.getString(ShizukuFileService.KEY_PROP_PATH).orEmpty(),
                    isMultiple = bundle.getBoolean(ShizukuFileService.KEY_PROP_IS_MULTIPLE, false),
                    isDirectory = bundle.getBoolean(ShizukuFileService.KEY_PROP_IS_DIR, false),
                    totalSize = bundle.getLong(ShizukuFileService.KEY_PROP_TOTAL_SIZE, 0L),
                    fileCount = bundle.getInt(ShizukuFileService.KEY_PROP_FILE_COUNT, 0),
                    folderCount = bundle.getInt(ShizukuFileService.KEY_PROP_FOLDER_COUNT, 0),
                    lastModified = bundle.getLong(ShizukuFileService.KEY_PROP_LAST_MODIFIED, 0L),
                    permissions = bundle.getString(ShizukuFileService.KEY_PROP_PERMISSIONS) ?: "-",
                    isSymlink = bundle.getBoolean(ShizukuFileService.KEY_PROP_IS_SYMLINK, false)
                )
            }
        }

    override suspend fun readTextFile(path: String, maxBytes: Int): Result<TextFileContent> =
        withContext(Dispatchers.IO) {
            runCatching {
                val svc = getOrBindService() ?: throw IOException("无法连接 Shizuku 文件服务")
                val info = svc.getFileInfo(path) ?: throw IOException("Shizuku 返回空结果")
                val error = info.getString(ShizukuFileService.KEY_ERROR)
                if (!error.isNullOrEmpty()) {
                    throw IOException(error)
                }
                val fileSize = info.getLong(ShizukuFileService.KEY_PROP_TOTAL_SIZE, 0L)
                val name = info.getString(ShizukuFileService.KEY_PROP_NAME).orEmpty()
                val resolvedPath = info.getString(ShizukuFileService.KEY_RESOLVED_PATH) ?: path
                val pfd = svc.openReadOnly(path) ?: throw IOException("无法打开文件")
                val toRead = minOf(fileSize, maxBytes.toLong()).toInt().coerceAtLeast(0)
                val buffer = ByteArray(toRead)
                var readTotal = 0
                ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                    while (readTotal < toRead) {
                        val n = input.read(buffer, readTotal, toRead - readTotal)
                        if (n <= 0) break
                        readTotal += n
                    }
                }
                val sampleSize = minOf(readTotal, 8192)
                val isBinary = (0 until sampleSize).any { buffer[it].toInt() == 0 }
                val text = if (isBinary) "" else String(buffer, 0, readTotal, Charsets.UTF_8)
                TextFileContent(
                    path = resolvedPath,
                    name = name,
                    text = text,
                    truncated = fileSize > maxBytes.toLong(),
                    isBinary = isBinary,
                    sizeBytes = fileSize
                )
            }
        }

    private suspend fun getOrBindService(): IShizukuFileService? {
        if (!isAvailable()) return null
        service?.takeIf { it.asBinder().pingBinder() }?.let { return it }

        return bindMutex.withLock {
            if (!isAvailable()) return@withLock null
            service?.takeIf { it.asBinder().pingBinder() }?.let { return@withLock it }

            val deferred = CompletableDeferred<IShizukuFileService?>()
            pendingBind = deferred
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                    val iface = binder?.let { IShizukuFileService.Stub.asInterface(it) }
                    service = iface
                    boundConnection = this
                    val uid = runCatching { iface?.uid ?: -1 }.getOrDefault(-1)
                    if (uid >= 0) {
                        _state.value = ShizukuState(ShizukuStatus.GRANTED, uid = uid)
                    }
                    if (!deferred.isCompleted) {
                        deferred.complete(iface)
                    }
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    clearServiceRef()
                    if (!deferred.isCompleted) {
                        deferred.complete(null)
                    }
                }
            }

            val bindStarted = withContext(Dispatchers.Main) {
                runCatching {
                    Shizuku.bindUserService(serviceArgs, connection)
                    true
                }.getOrDefault(false)
            }
            if (!bindStarted) {
                pendingBind = null
                return@withLock null
            }

            val bound = withTimeoutOrNull(BIND_TIMEOUT_MS) {
                deferred.await()
            }
            pendingBind = null
            if (bound == null || !channelEnabled) {
                withContext(Dispatchers.Main) {
                    runCatching { Shizuku.unbindUserService(serviceArgs, connection, true) }
                }
                clearServiceRef()
                return@withLock null
            }
            bound
        }
    }

    private fun clearServiceRef() {
        service = null
        boundConnection = null
        pendingBind?.let { if (!it.isCompleted) it.complete(null) }
        pendingBind = null
    }

    private fun unbindServiceSafe() {
        val conn = boundConnection
        clearServiceRef()
        if (conn != null) {
            runCatching {
                Shizuku.unbindUserService(serviceArgs, conn, true)
            }
        }
    }

    private fun isShizukuAppInstalled(): Boolean {
        return runCatching {
            appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val SERVICE_TAG = "litefile_shizuku_fs"
        private const val REQUEST_CODE_SHIZUKU = 0x517A
        private const val BIND_TIMEOUT_MS = 6_000L
    }
}
