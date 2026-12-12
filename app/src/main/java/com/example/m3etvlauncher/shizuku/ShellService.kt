package com.example.m3etvlauncher.shizuku

import android.os.IBinder
import android.os.LocaleList
import androidx.annotation.Keep
import com.example.m3etvlauncher.IShellService
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Runs inside the Shizuku-spawned process (uid shell or root), so it holds shell permissions
 * such as CHANGE_CONFIGURATION and SET_TIME_ZONE. Hidden APIs are reached via reflection.
 */
@Keep
class ShellService : IShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String): String {
        val process = ProcessBuilder("sh", "-c", command).start()
        var err = ""
        val errThread = thread { err = process.errorStream.bufferedReader().readText() }
        val out = process.inputStream.bufferedReader().readText()
        errThread.join()
        val code = process.waitFor()
        return "$code\u0000${out.trimEnd()}\u0000${err.trimEnd()}"
    }

    override fun setLocales(tags: String): String = runCatching {
        val list = LocaleList.forLanguageTags(tags)
        val picker = Class.forName("com.android.internal.app.LocalePicker")
        picker.getMethod("updateLocales", LocaleList::class.java).invoke(null, list)
        ""
    }.getOrElse { it.cause?.message ?: it.message ?: it.toString() }

    override fun setTimeZone(id: String): String = runCatching {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("getService", String::class.java).invoke(null, "alarm") as IBinder
        val stub = Class.forName("android.app.IAlarmManager\$Stub")
        val am = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        am.javaClass.getMethod("setTimeZone", String::class.java).invoke(am, id)
        ""
    }.getOrElse { it.cause?.message ?: it.message ?: it.toString() }
}
