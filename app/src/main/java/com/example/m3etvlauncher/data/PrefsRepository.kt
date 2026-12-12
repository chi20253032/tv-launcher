package com.example.m3etvlauncher.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("launcher_prefs")

enum class ThemeSeed(val argb: Long, val label: String) {
    Dynamic(0, "壁紙"), Violet(0xFF6750A4, "バイオレット"), Ocean(0xFF006A6A, "オーシャン"),
    Sunset(0xFFB3261E, "サンセット"), Forest(0xFF386A20, "フォレスト"),
}

data class Prefs(
    val favorites: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val disabledLaunchers: Set<String> = emptySet(),
    val themeSeed: ThemeSeed = ThemeSeed.Dynamic,
)

class PrefsRepository(private val context: Context) {
    private object K {
        val FAV = stringPreferencesKey("favorites")          // ordered, '\n' joined
        val HIDDEN = stringSetPreferencesKey("hidden")
        val DISABLED = stringSetPreferencesKey("disabled_launchers")
        val THEME = stringPreferencesKey("theme_seed")
    }

    val prefs: Flow<Prefs> = context.dataStore.data.map { p: Preferences ->
        Prefs(
            favorites = p[K.FAV]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
            hidden = p[K.HIDDEN] ?: emptySet(),
            disabledLaunchers = p[K.DISABLED] ?: emptySet(),
            themeSeed = p[K.THEME]?.let { runCatching { ThemeSeed.valueOf(it) }.getOrNull() } ?: ThemeSeed.Dynamic,
        )
    }

    suspend fun toggleFavorite(pkg: String) = context.dataStore.edit { p ->
        val list = p[K.FAV]?.split('\n')?.filter { it.isNotBlank() }?.toMutableList() ?: mutableListOf()
        if (!list.remove(pkg)) list.add(pkg)
        p[K.FAV] = list.joinToString("\n")
    }

    suspend fun moveFavorite(pkg: String, delta: Int) = context.dataStore.edit { p ->
        val list = p[K.FAV]?.split('\n')?.filter { it.isNotBlank() }?.toMutableList() ?: return@edit
        val i = list.indexOf(pkg).takeIf { it >= 0 } ?: return@edit
        val j = (i + delta).coerceIn(0, list.lastIndex)
        list.add(j, list.removeAt(i))
        p[K.FAV] = list.joinToString("\n")
    }

    suspend fun toggleHidden(pkg: String) = context.dataStore.edit { p ->
        val s = p[K.HIDDEN].orEmpty().toMutableSet()
        if (!s.remove(pkg)) s.add(pkg)
        p[K.HIDDEN] = s
    }

    suspend fun setDisabledLaunchers(set: Set<String>) = context.dataStore.edit { it[K.DISABLED] = set }

    suspend fun setTheme(seed: ThemeSeed) = context.dataStore.edit { it[K.THEME] = seed.name }
}
