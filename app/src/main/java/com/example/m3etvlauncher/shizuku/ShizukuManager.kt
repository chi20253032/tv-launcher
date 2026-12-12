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

    suspend fun exec(command: String): ShellResult = withContext(Dispatchers.IO) {
        check(state.value == ShizukuState.Ready) { "Shizuku が使えません" }
        val parts = obtain().exec(command).split('\u0000')
        ShellResult(parts[0].toIntOrNull() ?: -1, parts.getOrElse(1) { "" }, parts.getOrElse(2) { "" })
    }

    /** exec that never throws; returns null stdout when Shizuku is unavailable or command fails. */
    suspend fun tryExec(command: String): ShellResult? =
        runCatching { exec(command) }.getOrNull()

    suspend fun setLocales(tags: String): String = guarded { obtain().setLocales(tags) }
    suspend fun setTimeZone(id: String): String = guarded { obtain().setTimeZone(id) }

    /** Runs a binder call; returns an error message instead of throwing. */
    private suspend fun guarded(block: suspend () -> String): String = withContext(Dispatchers.IO) {
        if (state.value != ShizukuState.Ready) return@withContext "Shizuku が使えません"
        runCatching { block() }.getOrElse { it.message ?: it.toString() }
    }

    val ready: Boolean get() = state.value == ShizukuState.Ready
}
