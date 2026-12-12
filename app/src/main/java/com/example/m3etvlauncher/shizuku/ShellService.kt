package com.example.m3etvlauncher.shizuku

import androidx.annotation.Keep
import com.example.m3etvlauncher.IShellService
import kotlin.system.exitProcess

/**
 * Runs inside the Shizuku-spawned process (uid shell or root).
 * Must keep a public no-arg constructor (or Context constructor).
 */
@Keep
class ShellService : IShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String): String {
        val process = ProcessBuilder("sh", "-c", command).start()
        val out = process.inputStream.bufferedReader().readText()
        val err = process.errorStream.bufferedReader().readText()
        val code = process.waitFor()
        return "$code\n${out.trimEnd()}\n${err.trimEnd()}"
    }
}
