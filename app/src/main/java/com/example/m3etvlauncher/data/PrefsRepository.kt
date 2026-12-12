package com.example.m3etvlauncher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore by preferencesDataStore("launcher_prefs")

enum class ThemeSeed(val argb: Long, val label: String) {
    Banner(0, "フォーカス中のアプリ"), Dynamic(0, "システム"), Violet(0xFF6750A4, "バイオレット"),
    Ocean(0xFF006A6A, "オーシャン"), Sunset(0xFFB3261E, "サンセット"), Forest(0xFF386A20, "フォレスト"),
}

@Serializable
data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val favorites: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val kids: Boolean = false,
    val allowed: Set<String> = emptySet(),   // kids mode: only these apps
    val avatar: Int = 0,
    val dailyLimitMin: Int = 0,              // kids mode: 0 = unlimited
)

/** Home rows in display order; users can reorder and hide them. */
enum class HomeRow(val label: String) {
    WatchNext("続きを見る"), Favorites("お気に入り"), Trending("話題の作品"),
    Channels("アプリのチャンネル"), TvApps("TV アプリ"), OtherApps("その他のアプリ"),
}

@Serializable
data class RowSetting(val row: HomeRow, val visible: Boolean = true)

enum class BackgroundMode(val label: String) { Banner("フォーカス中のアプリ"), Image("画像（URL）"), None("なし") }

@Serializable
data class WatchItem(val id: Int, val type: String, val title: String, val poster: String?)

/** One reversible change made through our own settings screens. */
@Serializable
data class HistoryEntry(
    val label: String,
    val namespace: String,
    val key: String,
    val oldValue: String?,
    val newValue: String,
    val time: Long = System.currentTimeMillis(),
)

@Serializable
data class Prefs(
    val profiles: List<Profile> = listOf(Profile(id = "default", name = "メイン")),
    val currentProfileId: String = "default",
    val disabledLaunchers: Set<String> = emptySet(),
    val themeSeed: ThemeSeed = ThemeSeed.Banner,
    val weatherCity: String = "東京",
    val weatherLat: Double = 35.6895,
    val weatherLon: Double = 139.6917,
    val tmdbKey: String = "",
    val watchlist: List<WatchItem> = emptyList(),
    val pin: String = "",
    val onboardingDone: Boolean = false,
    val history: List<HistoryEntry> = emptyList(),
    val screensaverUrls: List<String> = emptyList(),
    val screensaverLocalPhotos: Boolean = true,
    val volumeOverlay: Boolean = false,
    val previewVideos: Boolean = true,
    val homeRows: List<RowSetting> = HomeRow.entries.map { RowSetting(it) },
    val backgroundMode: BackgroundMode = BackgroundMode.Banner,
    val backgroundUrl: String = "",
    /** Automatically save a backup that survives uninstalling (see core.Backup). */
    val autoBackup: Boolean = false,
    val backupShizuku: Boolean = true,
    val backupDownloads: Boolean = true,
    /** Include the PIN and TMDB key in backups. */
    val backupSecrets: Boolean = false,
    /** Power saving: chosen manually in settings, never switched on automatically. */
    val ecoMode: Boolean = false,
    val ecoBlur: Boolean = true,      // in eco mode: plain background instead of blur
    val ecoVideo: Boolean = true,     // in eco mode: no video previews
    val ecoMotion: Boolean = true,    // in eco mode: shorter, calmer animations
    val ecoRefresh: Boolean = true,   // in eco mode: refresh weather/programs less often
    /** Screensaver. */
    val ssIntervalSec: Int = 10,
    val ssClock: Boolean = true,
    val ssWeather: Boolean = true,
    val ssShift: Boolean = true,      // move the clock slowly to avoid burn-in
    val ssShuffle: Boolean = true,
    /** Kids bedtime: hours (0-23), -1 = off. Kids profiles are locked from start to end. */
    val kidsBedStart: Int = -1,
    val kidsBedEnd: Int = -1,
    val searchHistory: List<String> = emptyList(),
    /** Re-apply keyboard / screensaver / volume overlay through Shizuku when they get reset. */
    val keepServices: Boolean = false,
) {
    val noBlur: Boolean get() = ecoMode && ecoBlur
    val noVideo: Boolean get() = ecoMode && ecoVideo
    val calmMotion: Boolean get() = ecoMode && ecoMotion
    val slowRefresh: Boolean get() = ecoMode && ecoRefresh

    /** True when [hour] falls in the kids bedtime window (which may wrap past midnight). */
    fun inBedtime(hour: Int): Boolean {
        if (kidsBedStart !in 0..23 || kidsBedEnd !in 0..23 || kidsBedStart == kidsBedEnd) return false
        return if (kidsBedStart < kidsBedEnd) hour in kidsBedStart until kidsBedEnd else hour >= kidsBedStart || hour < kidsBedEnd
    }

    /** Saved rows plus any rows added in newer versions. */
    val rows: List<RowSetting> get() = homeRows + HomeRow.entries.filter { r -> homeRows.none { it.row == r } }.map { RowSetting(it) }
    val profile: Profile get() = profiles.firstOrNull { it.id == currentProfileId } ?: profiles.first()

    /** User-entered key, else the one baked in at build time (TMDB_API_KEY secret). */
    val effectiveTmdbKey: String get() = tmdbKey.ifBlank { com.example.m3etvlauncher.BuildConfig.TMDB_API_KEY }
}

class PrefsRepository(private val context: Context) {
    private val key = stringPreferencesKey("prefs_json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val prefs: Flow<Prefs> = context.dataStore.data.map { p ->
        p[key]?.let { runCatching { json.decodeFromString<Prefs>(it) }.getOrNull() } ?: Prefs()
    }

    suspend fun current(): Prefs = prefs.first()

    suspend fun update(transform: (Prefs) -> Prefs) {
        context.dataStore.edit { p ->
            val cur = p[key]?.let { runCatching { json.decodeFromString<Prefs>(it) }.getOrNull() } ?: Prefs()
            p[key] = json.encodeToString(Prefs.serializer(), transform(cur))
        }
    }

    suspend fun updateProfile(transform: (Profile) -> Profile) = update { p ->
        p.copy(profiles = p.profiles.map { if (it.id == p.profile.id) transform(it) else it })
    }

    suspend fun toggleFavorite(pkg: String) = updateProfile {
        it.copy(favorites = if (pkg in it.favorites) it.favorites - pkg else it.favorites + pkg)
    }

    suspend fun moveFavorite(pkg: String, delta: Int) = updateProfile {
        val list = it.favorites.toMutableList()
        val i = list.indexOf(pkg)
        if (i < 0) return@updateProfile it
        list.add((i + delta).coerceIn(0, list.lastIndex), list.removeAt(i))
        it.copy(favorites = list)
    }

    suspend fun toggleHidden(pkg: String) = updateProfile {
        it.copy(hidden = if (pkg in it.hidden) it.hidden - pkg else it.hidden + pkg)
    }

    suspend fun addHistory(e: HistoryEntry) = update { it.copy(history = (listOf(e) + it.history).take(100)) }
}
