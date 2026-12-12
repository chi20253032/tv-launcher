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
        _state.value = when {
            !Shizuku.pingBinder() -> ShizukuState.NotRunning
            Shizuku.isPreV11() -> ShizukuState.NotRunning
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> ShizukuState.NoPermission
            else -> ShizukuState.Ready
        }
    }

    fun requestPermission() {
        if (Shizuku.pingBinder() && !Shizuku.shouldShowRequestPermissionRationale()) {
            Shizuku.requestPermission(REQUEST_CODE)
        }
    }

    private suspend fun obtain(): IShellService = bindMutex.withLock {
        service?.takeIf { it.asBinder().pingBinder() }?.let { return it }
        val d = CompletableDeferred<IShellService>()
        pending = d
        withContext(Dispatchers.Main) { Shizuku.bindUserService(serviceArgs, connection) }
        withTimeout(10_000) { d.await() }
    }

    suspend fun exec(command: String): ShellResult = withContext(Dispatchers.IO) {
        check(state.value == ShizukuState.Ready) { "Shizuku is not ready" }
        val raw = obtain().exec(command)
        val lines = raw.split('\n', limit = 2)
        val code = lines[0].toIntOrNull() ?: -1
        val rest = lines.getOrElse(1) { "" }
        // stdout and stderr were joined by a single newline; best effort split
        val idx = rest.lastIndexOf('\n')
        ShellResult(code, if (idx >= 0) rest.substring(0, idx) else rest, if (idx >= 0) rest.substring(idx + 1) else "")
    }
}
