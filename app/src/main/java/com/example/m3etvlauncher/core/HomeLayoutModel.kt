package com.example.m3etvlauncher.core

import com.example.m3etvlauncher.HomeUi
import com.example.m3etvlauncher.data.Prefs
import com.example.m3etvlauncher.data.PrefsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Phone home layout: the dock, the order of apps and empty places, and folders made by dropping one app on another. */
class HomeLayoutModel(private val scope: CoroutineScope, private val prefs: PrefsRepository, private val ui: () -> HomeUi) {
    private fun update(t: (Prefs) -> Prefs) = scope.launch { prefs.update(t) }

    /** Phone dock contents (keeps at most five). */
    fun editPhoneDock(f: (List<String>) -> List<String>) = update { p -> p.copy(phoneDock = f(p.phoneDock).distinct().take(5)) }
    /** Drag on the phone home: move [pkg] to [to] among [visible]; the dock is frozen so it doesn't shift. */
    fun reorderHome(visible: List<String>, pkg: String, to: Int, dock: List<String>) = update { p ->
        val l = visible.toMutableList(); l.remove(pkg); l.add(to.coerceIn(0, l.size), pkg)
        val fav = l + p.profile.favorites.filter { it !in l }
        p.copy(phoneDock = p.phoneDock.ifEmpty { dock }, profiles = p.profiles.map { if (it.id == p.profile.id) it.copy(favorites = fav) else it })
    }
    /** Phone home layout: apps and empty places ("_gap") in order. Trailing empty places are dropped unless [keepGaps]. */
    fun setHomeSlots(tokens: List<String>, dock: List<String>, keepGaps: Boolean = false) = update { p ->
        var t = tokens
        if (!keepGaps) t = t.dropLastWhile { it.startsWith(com.example.m3etvlauncher.ui.phone.GAP) }
        val fav = t + p.profile.favorites.filter { it !in t && !it.startsWith(com.example.m3etvlauncher.ui.phone.GAP) }
        p.copy(phoneDock = p.phoneDock.ifEmpty { dock }, profiles = p.profiles.map { if (it.id == p.profile.id) it.copy(favorites = fav) else it })
    }
    /** Drop one app onto another: they become a new folder (or join the folder the target is already in). */
    fun mergeIntoFolder(target: String, dragged: String, dock: List<String>) = update { p ->
        val prof = p.profile
        val folders = prof.folders + com.example.m3etvlauncher.data.AppFolder(name = "フォルダ", apps = listOf(target, dragged))
        val visible = ui().let { u -> (u.favorites.ifEmpty { u.otherApps + u.tvApps }).map { it.packageName } }
        val fav = (prof.favorites.ifEmpty { visible }) - target - dragged
        p.copy(phoneDock = p.phoneDock.ifEmpty { dock }, profiles = p.profiles.map { if (it.id == prof.id) it.copy(folders = folders, favorites = fav) else it })
    }
}
