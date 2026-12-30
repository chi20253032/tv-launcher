package com.example.m3etvlauncher.shizuku

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.example.m3etvlauncher.BuildConfig
import com.example.m3etvlauncher.IShellService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku

enum class ShizukuState { NotRunning, NoPermission, Ready }

data class ShellResult(val code: Int, val out: String, val err: String) {
    val ok get() = code == 0
}

object ShizukuManager {
    private const val REQUEST_CODE = 4242

    private val _state = MutableStateFlow(ShizukuState.NotRunning)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    @Volatile private var service: IShellService? = null
    private var pending: CompletableDeferred<IShellService>? = null
    private val bindMutex = Mutex()

    private val serviceArgs = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, ShellService::class.java.name)
    ).daemon(false).processNameSuffix("shell").debuggable(BuildConfig.DEBUG).version(BuildConfig.VERSION_CODE)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                val s = IShellService.Stub.asInterface(binder)
                service = s
                pending?.complete(s)
            }
        }
        override fun onServiceDisconnected(name: ComponentName?) { service = null }
    }

    private val binderReceived = Shizuku.OnBinderReceivedListener { refresh() }
    private val binderDead = Shizuku.OnBinderDeadListener { service = null; refresh() }
    private val permissionResult = Shizuku.OnRequestPermissionResultListener { _, _ -> refresh() }

    fun init() {
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionResult)
        refresh()
    }

    fun refresh() {
        // Shizuku calls throw "binder haven't been received" while the binder is still arriving or
        // after the server died; that crashed the app at start-up. Treat it as not running.
        _state.value = runCatching {
            when {
                !Shizuku.pingBinder() -> ShizukuState.NotRunning
                Shizuku.isPreV11() -> ShizukuState.NotRunning
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> ShizukuState.NoPermission
                else -> ShizukuState.Ready
            }
        }.getOrDefault(ShizukuState.NotRunning)
    }

    /** Returns false when the user chose "deny and don't ask again" in Shizuku. */
    fun requestPermission(): Boolean {
        return runCatching {
            if (!Shizuku.pingBinder()) return false
            if (Shizuku.shouldShowRequestPermissionRationale()) return false
            Shizuku.requestPermission(REQUEST_CODE)
            true
        }.getOrDefault(false)
    }

    private suspend fun obtain(): IShellService = bindMutex.withLock {
        service?.takeIf { it.asBinder().pingBinder() }?.let { return it }
        val d = CompletableDeferred<IShellService>()
        pending = d
        withContext(Dispatchers.Main) { Shizuku.bindUserService(serviceArgs, connection) }
        withTimeout(10_000) { d.await() }
    }

    /** Every command run through Shizuku with its result, newest first (shown in diagnostics). */
    data class LogEntry(val time: Long, val command: String, val code: Int, val error: String)
    private val _commandLog = MutableStateFlow<List<LogEntry>>(emptyList())
    val commandLog: StateFlow<List<LogEntry>> = _commandLog.asStateFlow()
    private fun record(cmd: String, code: Int, err: String) {
        val e = LogEntry(System.currentTimeMillis(), cmd.take(200), code, err.take(300))
        _commandLog.value = (listOf(e) + _commandLog.value).take(200)
    }

    suspend fun exec(command: String): ShellResult = withContext(Dispatchers.IO) {
        if (state.value != ShizukuState.Ready) { record(command, -1, "Shizuku が使えません"); error("Shizuku が使えません") }
        val result = runCatching {
            val parts = obtain().exec(command).split('\u0000')
            ShellResult(parts[0].toIntOrNull() ?: -1, parts.getOrElse(1) { "" }, parts.getOrElse(2) { "" })
        }.getOrElse { record(command, -1, it.message ?: it.toString()); throw it }
        record(command, result.code, result.err)
        result
    }

    /** Version of the running Shizuku server, or null. */
    fun serverVersion(): Int? = runCatching { Shizuku.getVersion() }.getOrNull()
    fun serverUid(): Int? = runCatching { Shizuku.getUid() }.getOrNull()

    /** exec that never throws; returns null stdout when Shizuku is unavailable or command fails. */
    suspend fun tryExec(command: String): ShellResult? =
        runCatching { exec(command) }.getOrNull()

    /** Like [tryExec], but the command stays out of the diagnostics log: it carries something the user sent. */
    suspend fun quietExec(command: String): ShellResult? = withContext(Dispatchers.IO) {
        if (state.value != ShizukuState.Ready) return@withContext null
        runCatching { obtain().exec(command).split('\u0000').let { ShellResult(it[0].toIntOrNull() ?: -1, it.getOrElse(1) { "" }, it.getOrElse(2) { "" }) } }.getOrNull()
    }

    suspend fun setLocales(tags: String): String = guarded { obtain().setLocales(tags) }
    suspend fun setTimeZone(id: String): String = guarded { obtain().setTimeZone(id) }
    suspend fun startDream(): String = guarded { obtain().startDream() }

    /** Neither is written to the command log: they carry what the user types. */
    suspend fun injectKey(code: Int): Boolean = withContext(Dispatchers.IO) { runCatching { obtain().injectKey(code) }.getOrDefault(false) }
    suspend fun injectText(text: String): Boolean = withContext(Dispatchers.IO) { runCatching { obtain().injectText(text) }.getOrDefault(false) }

    suspend fun injectTouch(action: Int, x: Float, y: Float): Boolean = withContext(Dispatchers.IO) { runCatching { obtain().injectTouch(action, x, y) }.getOrDefault(false) }
    suspend fun injectPad(code: Int, down: Boolean): Boolean = withContext(Dispatchers.IO) { runCatching { obtain().injectPad(code, down) }.getOrDefault(false) }
    suspend fun capture(width: Int, quality: Int): ByteArray? = withContext(Dispatchers.IO) { runCatching { obtain().capture(width, quality) }.getOrNull() }

    /** Runs a binder call; returns an error message instead of throwing. */
    private suspend fun guarded(block: suspend () -> String): String = withContext(Dispatchers.IO) {
        if (state.value != ShizukuState.Ready) return@withContext "Shizuku が使えません"
        runCatching { block() }.getOrElse { it.message ?: it.toString() }
    }

    val ready: Boolean get() = state.value == ShizukuState.Ready
}
