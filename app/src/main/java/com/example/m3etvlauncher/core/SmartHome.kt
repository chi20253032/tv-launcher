package com.example.m3etvlauncher.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

/** Lights, switches and scenes of a Home Assistant server the user entered. The token stays on this device, outside backups. */
object SmartHome {
    @Serializable data class Config(val url: String = "", val token: String = "")
    data class Entity(val id: String, val name: String, val state: String) {
        val domain get() = id.substringBefore('.')
        val on get() = state in setOf("on", "open", "playing", "heat", "cool", "auto")
        /** Scenes and scripts are only started. */
        val oneShot get() = domain == "scene" || domain == "script" || domain == "button"
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val KINDS = setOf("light", "switch", "fan", "cover", "scene", "script", "climate", "media_player", "input_boolean", "button")
    val config = MutableStateFlow<Config?>(null)
    val entities = MutableStateFlow<List<Entity>>(emptyList())
    private fun file(ctx: Context) = File(ctx.noBackupFilesDir, "smart_home.json")

    fun load(ctx: Context): Config = config.value ?: (runCatching { json.decodeFromString(Config.serializer(), file(ctx).readText()) }.getOrNull() ?: Config()).also { config.value = it }
    fun save(ctx: Context, c: Config) { file(ctx).writeText(json.encodeToString(Config.serializer(), c)); config.value = c; entities.value = emptyList() }

    /** "http://192.168.1.5:8123"; null when it isn't an address the token may be sent to. */
    fun cleanUrl(text: String): String? {
        val t = text.trim().trimEnd('/').let { if ("://" in it) it else "http://$it" }
        val u = runCatching { URL(t) }.getOrNull() ?: return null
        if (u.protocol !in setOf("http", "https") || u.host.isBlank() || u.userInfo != null) return null
        return "${u.protocol}://${u.host}" + (if (u.port > 0) ":${u.port}" else "")
    }

    private fun call(c: Config, path: String, body: String? = null): String {
        val u = URL(c.url + path)
        // Without encryption the token may only travel inside the house.
        if (u.protocol == "http") check(InetAddress.getByName(u.host).let { it.isSiteLocalAddress || it.isLoopbackAddress || it.isLinkLocalAddress }) { "家の外のアドレスには https が必要です" }
        val h = u.openConnection() as HttpURLConnection
        try {
            h.connectTimeout = 5_000; h.readTimeout = 8_000; h.instanceFollowRedirects = false
            h.setRequestProperty("Authorization", "Bearer ${c.token}"); h.setRequestProperty("Content-Type", "application/json")
            if (body != null) { h.requestMethod = "POST"; h.doOutput = true; h.outputStream.use { it.write(body.toByteArray()) } }
            when (h.responseCode) { in 200..299 -> Unit; 401, 403 -> error("トークンが正しくありません"); else -> error("サーバーの返事: ${h.responseCode}") }
            return h.inputStream.bufferedReader().readText()
        } finally { h.disconnect() }
    }

    fun parse(text: String): List<Entity> = json.parseToJsonElement(text).jsonArray.mapNotNull { e ->
        val o = e.jsonObject; val id = o["entity_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        if (id.substringBefore('.') !in KINDS) return@mapNotNull null
        Entity(id, (o["attributes"] as? JsonObject)?.get("friendly_name")?.jsonPrimitive?.contentOrNull ?: id, o["state"]?.jsonPrimitive?.contentOrNull.orEmpty())
    }.sortedWith(compareBy({ it.domain }, { it.name }))

    /** Null when it worked, otherwise why not. */
    suspend fun refresh(ctx: Context): String? = withContext(Dispatchers.IO) {
        val c = load(ctx); if (c.url.isBlank() || c.token.isBlank()) return@withContext "アドレスとトークンを入れてください"
        runCatching { entities.value = parse(call(c, "/api/states")) }.exceptionOrNull()?.let { why(it) }
    }

    suspend fun toggle(ctx: Context, id: String): String? = withContext(Dispatchers.IO) {
        val c = load(ctx); if (c.url.isBlank()) return@withContext "スマートホームが未設定です"
        if (!Regex("[a-z_]+\\.[a-z0-9_]+").matches(id)) return@withContext "機器が見つかりません"
        val service = when (id.substringBefore('.')) { "scene", "script" -> "turn_on"; "button" -> "press"; "media_player" -> "media_play_pause"; else -> "toggle" }
        runCatching {
            call(c, "/api/services/${id.substringBefore('.')}/$service", "{\"entity_id\":\"$id\"}")
            kotlinx.coroutines.delay(400); entities.value = parse(call(c, "/api/states"))
        }.exceptionOrNull()?.let { why(it) }
    }

    private fun why(e: Throwable) = if (e is IllegalStateException) e.message ?: "失敗しました" else "サーバーにつながりません（${e.javaClass.simpleName}）"
}
