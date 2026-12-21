package com.example.m3etvlauncher.core.remote

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** Pairings and whether this TV listens. Holds keys, so it lives outside backups. */
object RemoteStore {
    @Serializable
    data class Data(val id: String = UUID.randomUUID().toString(), val enabled: Boolean = false, val phones: List<Peer> = emptyList(), val tvs: List<Peer> = emptyList())

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _data = MutableStateFlow<Data?>(null)
    val data = _data.asStateFlow()
    private fun file(ctx: Context) = File(ctx.noBackupFilesDir, "remote.json")

    @Synchronized fun get(ctx: Context): Data = _data.value ?: run {
        val d = runCatching { json.decodeFromString(Data.serializer(), file(ctx).readText()) }.getOrNull()
        (d ?: Data().also { save(ctx, it) }).also { _data.value = it }
    }

    @Synchronized fun update(ctx: Context, f: (Data) -> Data) { val d = f(get(ctx)); save(ctx, d); _data.value = d }

    private fun save(ctx: Context, d: Data) {
        val tmp = File(ctx.noBackupFilesDir, "remote.tmp")
        tmp.writeText(json.encodeToString(Data.serializer(), d)); tmp.renameTo(file(ctx))
    }

    fun deviceName(ctx: Context): String = runCatching { android.provider.Settings.Global.getString(ctx.contentResolver, "device_name") }.getOrNull()?.takeIf { it.isNotBlank() } ?: android.os.Build.MODEL
}
