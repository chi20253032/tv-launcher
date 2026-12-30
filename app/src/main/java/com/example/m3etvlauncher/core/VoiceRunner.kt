package com.example.m3etvlauncher.core

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import com.example.m3etvlauncher.core.VoiceCommands.Command
import com.example.m3etvlauncher.data.KeyAction
import com.example.m3etvlauncher.data.KeyBinding
import com.example.m3etvlauncher.shizuku.ShizukuManager
import kotlinx.coroutines.delay

/** Does what was said, at the TV or into the phone; several commands in one sentence run in order. */
object VoiceRunner {
    /** What was done, in words. [search] gets a plain search. */
    suspend fun run(ctx: Context, text: String, apps: List<Pair<String, String>>, search: suspend (String) -> Unit): String {
        val list = VoiceCommands.parseAll(text, apps); val said = mutableListOf<String>()
        for ((i, c) in list.withIndex()) { if (i > 0) delay(700); said += one(ctx, c, apps, search) }
        return said.joinToString("、")
    }

    private suspend fun one(ctx: Context, c: Command, apps: List<Pair<String, String>>, search: suspend (String) -> Unit): String {
        val am = ctx.getSystemService(AudioManager::class.java); val s = AudioManager.STREAM_MUSIC; val show = AudioManager.FLAG_SHOW_UI
        val p = App.instance.prefs.current()
        return when (c) {
            is Command.Open -> Actions.app(ctx, p, c.pkg) ?: "「${apps.firstOrNull { it.first == c.pkg }?.second ?: c.pkg}」を開きました"
            is Command.SearchIn -> {
                if (p.profile.let { it.kids && c.pkg !in it.allowed }) return "キッズプロフィールでは使えないアプリです"
                val i = Intent(Intent.ACTION_SEARCH).setPackage(c.pkg).putExtra(SearchManager.QUERY, c.query)
                if (!Actions.open(ctx, i)) search(c.query); "検索: ${c.query}"
            }
            is Command.Search -> { search(c.query); "検索: ${c.query}" }
            is Command.Volume -> {
                if (c.percent != null) am.setStreamVolume(s, (am.getStreamMaxVolume(s) * c.percent + 50) / 100, show)
                else am.adjustStreamVolume(s, if (c.step > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, show)
                "音量を変えました"
            }
            is Command.Mute -> { am.adjustStreamVolume(s, if (c.on) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, show); "音量を変えました" }
            is Command.Shell -> if (p.profile.kids && "keyevent" !in c.cmd) "キッズプロフィールでは使えません" else if (ShizukuManager.tryExec(c.cmd)?.ok == true) c.label else "Shizuku が必要です"
            is Command.Do -> Actions.run(ctx, KeyBinding(c.action)) ?: c.action.label
        }
    }
}
