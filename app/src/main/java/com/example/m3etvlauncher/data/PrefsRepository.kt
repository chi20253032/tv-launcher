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
    Custom(0, "好きな色"), Wallpaper(0, "壁紙の色"), Aurora(0xFF00A38D, "オーロラ（6.0 記念）"),
}

@Serializable
data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val favorites: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    /** Kept behind the phone's own lock: in no list or search until unlocked. */
    val locked: Set<String> = emptySet(),
    val kids: Boolean = false,
    val allowed: Set<String> = emptySet(),   // kids mode: only these apps
    val avatar: Int = 0,
    val dailyLimitMin: Int = 0,              // kids mode: 0 = unlimited
    val folders: List<AppFolder> = emptyList(),
    /** User order for the TV / other apps rows; apps not listed keep their natural order at the end. */
    val appOrder: List<String> = emptyList(),
    /** Kids mode: minutes per day for single apps (package → minutes). */
    val appLimits: Map<String, Int> = emptyMap(),
    /** Home mode schedule: switch to this profile automatically from this hour to that hour (-1 = manual only). */
    val autoFrom: Int = -1,
    val autoTo: Int = -1,
    /** Days the schedule applies (1 = Sunday … 7 = Saturday, as Calendar); empty = every day. */
    val autoDays: Set<Int> = emptySet(),
    /** TV home rows the user made: a name and apps (an empty row is not shown). */
    val customRows: List<AppFolder> = emptyList(),
    /** Kids: extra minutes granted for one day (the day is yyyy*1000 + day of year). */
    val bonusDay: Int = 0,
    val bonusMin: Int = 0,
) {
    /** Today's limit with any extra time granted today (0 = unlimited). */
    fun limitToday(): Int {
        if (dailyLimitMin <= 0) return 0
        val c = java.util.Calendar.getInstance()
        val today = c.get(java.util.Calendar.YEAR) * 1000 + c.get(java.util.Calendar.DAY_OF_YEAR)
        return dailyLimitMin + if (bonusDay == today) bonusMin else 0
    }
    fun withBonus(min: Int): Profile {
        val c = java.util.Calendar.getInstance()
        val today = c.get(java.util.Calendar.YEAR) * 1000 + c.get(java.util.Calendar.DAY_OF_YEAR)
        return copy(bonusDay = today, bonusMin = (if (bonusDay == today) bonusMin else 0) + min)
    }
}

/** The profile whose schedule covers [hour], if any. */
fun List<Profile>.scheduledFor(hour: Int, day: Int = 0): Profile? = firstOrNull { p ->
    (day == 0 || p.autoDays.isEmpty() || day in p.autoDays) &&
    p.autoFrom in 0..23 && p.autoTo in 0..23 && p.autoFrom != p.autoTo &&
        (if (p.autoFrom < p.autoTo) hour in p.autoFrom until p.autoTo else hour >= p.autoFrom || hour < p.autoTo)
}

/** Which home to show: decided from the device, or forced. */
enum class UiMode(val label: String) { Auto("自動（端末に合わせる）"), Tv("テレビ"), Phone("スマホ・タブレット") }

enum class ThemeMode(val label: String) { Dark("ダーク"), Light("ライト"), Black("ブラック（有機 EL 向け）"), Auto("時間帯で自動（朝昼ライト・夜ダーク・深夜ブラック）") }

/** The mode in effect at [hour] (0-23): Auto follows the time of day. */
fun ThemeMode.atHour(hour: Int): ThemeMode = if (this != ThemeMode.Auto) this else when (hour) { in 7..16 -> ThemeMode.Light; in 17..22 -> ThemeMode.Dark; else -> ThemeMode.Black }

enum class AppSort(val label: String) { Name("名前順"), Recent("最近使った順"), Installed("インストールが新しい順") }

@Serializable
data class AppFolder(val id: String = UUID.randomUUID().toString(), val name: String, val apps: List<String> = emptyList(), val asRow: Boolean = false, val cardSize: CardSize? = null)

/** How many cards fit on one row: smaller cards show more apps at once. */
enum class CardSize(val label: String, val scale: Float) { Small("小（多く表示）", 0.75f), Normal("標準", 1f), Large("大", 1.25f) }

/** Actions that remote buttons (color keys, number keys) can run. */
enum class KeyAction(val label: String) {
    None("なし"), Search("検索"), Notifications("通知"), QuickSettings("クイック設定"), Settings("設定"),
    AllApps("すべてのアプリ"), Inputs("入力切替"), Screensaver("スクリーンセーバー"), Home("ホーム"), App("アプリを起動"),
    NotificationShade("通知パネルを開く"), Sleep("画面オフ"), Guide("番組表"), Remote("スマホリモコン"),
}

@Serializable
data class KeyBinding(val action: KeyAction = KeyAction.None, val pkg: String = "")

/** Apps whose per-app limit is reached, given today's minutes per package. */
fun appsOverLimit(limits: Map<String, Int>, todayMinutes: Map<String, Long>): Set<String> =
    limits.filter { (pkg, min) -> min > 0 && (todayMinutes[pkg] ?: 0L) >= min }.keys

/** Sort [apps] by the user's saved [order]; apps missing from it keep their relative order after the ordered ones. */
fun <T> orderBy(apps: List<T>, order: List<String>, key: (T) -> String): List<T> {
    if (order.isEmpty()) return apps
    val idx = order.withIndex().associate { it.value to it.index }
    return apps.withIndex().sortedWith(compareBy({ idx[key(it.value)] ?: Int.MAX_VALUE }, { it.index })).map { it.value }
}

/** Move [pkg] by [delta] within [visible] and return the new full order list. */
fun moveInOrder(visible: List<String>, pkg: String, delta: Int): List<String> {
    val list = visible.toMutableList()
    val i = list.indexOf(pkg)
    if (i < 0) return list
    list.add((i + delta).coerceIn(0, list.lastIndex), list.removeAt(i))
    return list
}

/** Home rows in display order; users can reorder and hide them. */
enum class HomeRow(val label: String) {
    /** What is playing now, with buttons; only there while something plays. */
    NowPlaying("再生中"),
    WatchNext("続きを見る"), Favorites("お気に入り"),
    /** Apps usually opened around this time of day. */
    Suggested("この時間によく使うアプリ"), Folders("フォルダ"), Recent("最近使ったアプリ"), Trending("話題の作品"),
    Channels("アプリのチャンネル"), TvApps("TV アプリ"), OtherApps("その他のアプリ"), Widgets("ウィジェット"),
    /** The user's own rows (each a name and apps), in their order. */
    Custom("自分で作った行"),
}

@Serializable
data class RowSetting(val row: HomeRow, val visible: Boolean = true)

enum class BackgroundMode(val label: String) { Generated("アプリの色から生成"), Banner("フォーカス中のアプリの画像（ぼかし）"), Image("画像（URL）"), None("なし") }

enum class TintScope(val label: String) { All("画面全体"), Accent("ボタンと枠の色だけ"), Backdrop("背景だけ") }

enum class BackdropStyle(val label: String) { Mesh("メッシュ"), Gradient("グラデーション"), Shapes("シェイプ"), Solid("単色") }

/** A widget on the phone home: its host id and height in rows (~100dp each). */
@Serializable
/** [stacked]: shown in one swipeable stack together with the widget before it. */
data class PhoneWidget(val id: Int, val rows: Int = 2, val stacked: Boolean = false,
    /** Its place on the phone home: page and cell; -1 = wherever it fits. [span]: width in cells, 0 = the full width. */
    val page: Int = 0, val col: Int = -1, val row: Int = -1, val span: Int = 0)

/** A saved phone home: apps with their places, folders, dock and widgets. */
@Serializable
data class PhoneLayout(val id: String = UUID.randomUUID().toString(), val name: String, val favorites: List<String> = emptyList(), val folders: List<AppFolder> = emptyList(),
    val dock: List<String> = emptyList(), val widgets: List<PhoneWidget> = emptyList())

/** The home as it is now, to be saved as [name]. */
fun Prefs.layoutNow(name: String, id: String = UUID.randomUUID().toString()) = PhoneLayout(id, name, profile.favorites, profile.folders, phoneDock, phoneWidgets)
fun Prefs.withLayout(l: PhoneLayout): Prefs = copy(phoneDock = l.dock, phoneWidgets = l.widgets, profiles = profiles.map { if (it.id == profile.id) it.copy(favorites = l.favorites, folders = l.folders) else it })

/** Widgets grouped into stacks, in order: a widget marked stacked joins the group before it. */
fun List<PhoneWidget>.stacks(): List<List<PhoneWidget>> = fold(mutableListOf<MutableList<PhoneWidget>>()) { acc, w ->
    if (w.stacked && acc.isNotEmpty()) acc.last() += w else acc += mutableListOf(w); acc
}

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
    /** Saved-settings format; [migrate] brings older saves up to date. */
    val schema: Int = 0,
    /** Compile the whole app to machine code (through Shizuku). */
    val fullCompile: Boolean = true,
    /** Check GitHub for a newer release. */
    val updateCheck: Boolean = true,
    /** How strong the motion is (calm / standard / bold). */
    val motionLevel: MotionLevel = MotionLevel.Standard,
    /** Custom names and icons for TV inputs (input id -> name / icon key). */
    val inputNames: Map<String, String> = emptyMap(),
    val inputIcons: Map<String, String> = emptyMap(),
    /** Long-press menu entries the user turned off (by label). */
    val menuHidden: Set<String> = emptySet(),
    /** M3E app open animation (the icon grows into the app). */
    val launchAnimation: Boolean = true,
    /** Offer to switch to an HDMI input when a device connects. */
    val hdmiPrompt: Boolean = true,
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
    /** TV home: what is focused, large above the rows. */
    val heroPanel: Boolean = true,
    val homeRows: List<RowSetting> = HomeRow.entries.map { RowSetting(it) },
    val backgroundMode: BackgroundMode = BackgroundMode.Generated,
    val backdropStyle: BackdropStyle = BackdropStyle.Mesh,
    val backdropMotion: Boolean = true,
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
    val cardSize: CardSize = CardSize.Normal,
    /** Group notifications by app in the notification list. */
    val groupNotifications: Boolean = true,
    /** Remote buttons: key name (RED, GREEN, YELLOW, BLUE, 1..9) → action. Number keys default to favorites. */
    val keyBindings: Map<String, KeyBinding> = emptyMap(),
    val numberKeysOpenFavorites: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.Dark,
    val paletteStyle: com.example.m3etvlauncher.core.PaletteStyle = com.example.m3etvlauncher.core.PaletteStyle.TonalSpot,
    val contrastLevel: com.example.m3etvlauncher.core.ContrastLevel = com.example.m3etvlauncher.core.ContrastLevel.Standard,
    val customSeed: Int = 0xFF6750A4.toInt(),
    /** With the "focused app" theme: how much of the UI follows the app's color. */
    val tintScope: TintScope = TintScope.All,
    /** Colors chosen by hand for single apps (package -> seed ARGB); they win over the extracted color. */
    val appSeeds: Map<String, Int> = emptyMap(),
    val allAppsSort: AppSort = AppSort.Name,
    val uiMode: UiMode = UiMode.Auto,
    /** Phone home: columns (0 = fit the screen), gestures. */
    val phoneColumns: Int = 0,
    val phoneSwipeDownNotifications: Boolean = true,
    val phoneDoubleTapSleep: Boolean = true,
    val phoneShowWallpaper: Boolean = true,
    val phoneWidgets: List<PhoneWidget> = emptyList(),
    val phoneNowPlaying: Boolean = true,
    val drawerByKind: Boolean = false,
    val language: com.example.m3etvlauncher.core.AppLanguage = com.example.m3etvlauncher.core.AppLanguage.Auto,
    /** Phone home layouts saved to switch between. */
    val phoneLayouts: List<PhoneLayout> = emptyList(),
    val iconPack: String = "",
    val themedIcons: Boolean = false,
    /** Per-app icon: package -> "builtin:<shape>" or "original" (overrides the icon pack for that app). */
    val appIcons: Map<String, String> = emptyMap(),
    /** Colour of the built-in icon pack: "app" (the app's own), "theme" (the launcher's colour), "mono". */
    val iconStyle: String = "app",
    /** TV home with an icon pack: true shows the pack's icons in place of banners. */
    val tvPackIcons: Boolean = true,
    /** Phone home gestures ("swipe_up", "swipe_down", "double_tap") -> action; missing keys use the defaults. */
    val phoneGestures: Map<String, KeyBinding> = emptyMap(),
    /** Apps in the phone dock, in order; empty = the first five home apps. */
    val phoneDock: List<String> = emptyList(),
    /** Rules the user made (core.Automation) and programmes to be told about. */
    val rules: List<com.example.m3etvlauncher.core.Rule> = emptyList(),
    val reminders: List<com.example.m3etvlauncher.core.Reminder> = emptyList(),
) {
    fun gesture(key: String): KeyBinding = phoneGestures[key] ?: when (key) {
        "swipe_up" -> KeyBinding(KeyAction.AllApps)
        "swipe_down" -> KeyBinding(if (phoneSwipeDownNotifications) KeyAction.NotificationShade else KeyAction.None)
        "double_tap" -> KeyBinding(if (phoneDoubleTapSleep) KeyAction.Sleep else KeyAction.None)
        "pinch_in" -> KeyBinding(KeyAction.AllApps)
        "two_down" -> KeyBinding(KeyAction.QuickSettings)
        else -> KeyBinding(KeyAction.None)
    }
    /** Theme mode in effect now (Auto resolved by the hour). */
    val effectiveThemeMode: ThemeMode get() = themeMode.atHour(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY))
    val noBlur: Boolean get() = ecoMode && ecoBlur
    val noVideo: Boolean get() = ecoMode && ecoVideo
    val calmMotion: Boolean get() = (ecoMode && ecoMotion) || motionLevel == MotionLevel.Calm
    val slowRefresh: Boolean get() = ecoMode && ecoRefresh

    /** True when [hour] falls in the kids bedtime window (which may wrap past midnight). */
    fun inBedtime(hour: Int): Boolean {
        if (kidsBedStart !in 0..23 || kidsBedEnd !in 0..23 || kidsBedStart == kidsBedEnd) return false
        return if (kidsBedStart < kidsBedEnd) hour in kidsBedStart until kidsBedEnd else hour >= kidsBedStart || hour < kidsBedEnd
    }

    /** Saved rows plus any rows added in newer versions. */
    val rows: List<RowSetting> get() {
        // Rows added in newer versions go right after the row that precedes them by default, not at the bottom.
        val out = homeRows.distinctBy { it.row }.toMutableList()
        for (r in HomeRow.entries) {
            if (out.any { it.row == r }) continue
            val prev = HomeRow.entries.take(r.ordinal).lastOrNull { p -> p != HomeRow.NowPlaying && out.any { it.row == p } }
            val next = HomeRow.entries.drop(r.ordinal + 1).firstOrNull { n -> out.any { it.row == n } }
            val at = when {
                r == HomeRow.NowPlaying -> 0   // only there while something plays, so it belongs on top
                prev != null -> out.indexOfFirst { it.row == prev } + 1
                next != null -> out.indexOfFirst { it.row == next }
                else -> out.size
            }
            out.add(at, RowSetting(r))
        }
        return out
    }
    val profile: Profile get() = profiles.firstOrNull { it.id == currentProfileId } ?: profiles.first()

    /** User-entered key, else the one baked in at build time (TMDB_API_KEY secret). */
    val effectiveTmdbKey: String get() = tmdbKey.ifBlank { com.example.m3etvlauncher.BuildConfig.TMDB_API_KEY }
}

const val SCHEMA = 4

/** Upgrades settings saved by older versions. */
fun migrate(p: Prefs): Prefs {
    var m = p
    // 4.0: the TV widgets row starts hidden for people who already set up their home.
    if (m.schema < 4 && m.homeRows.isNotEmpty() && m.homeRows.none { it.row == HomeRow.Widgets })
        m = m.copy(homeRows = m.homeRows + RowSetting(HomeRow.Widgets, visible = false))
    return m.copy(schema = SCHEMA)
}

class PrefsRepository(private val context: Context) {
    private val key = stringPreferencesKey("prefs_json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val prefs: Flow<Prefs> = context.dataStore.data.map { p ->
        read(p[key])
    }

    /** Never drops the user's settings: an unreadable save is kept aside instead of being overwritten silently. */
    private fun read(raw: String?): Prefs {
        if (raw == null) return Prefs(schema = SCHEMA)
        return runCatching { migrate(json.decodeFromString<Prefs>(raw)) }.getOrElse {
            runCatching { java.io.File(context.filesDir, "prefs_unreadable.json").writeText(raw) }
            Prefs(schema = SCHEMA)
        }
    }

    suspend fun current(): Prefs = prefs.first()

    suspend fun update(transform: (Prefs) -> Prefs) {
        context.dataStore.edit { p ->
            val cur = read(p[key])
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

    suspend fun moveApp(visible: List<String>, pkg: String, delta: Int) = updateProfile {
        val moved = moveInOrder(visible, pkg, delta)
        it.copy(appOrder = moved + it.appOrder.filter { p -> p !in moved })
    }

    suspend fun createFolder(name: String, firstApp: String?): String {
        val f = AppFolder(name = name.ifBlank { "フォルダ" }, apps = listOfNotNull(firstApp))
        updateProfile { it.copy(folders = it.folders + f) }
        return f.id
    }

    suspend fun addToFolder(id: String, pkg: String) = updateProfile {
        it.copy(folders = it.folders.map { f -> if (f.id == id && pkg !in f.apps) f.copy(apps = f.apps + pkg) else f })
    }

    suspend fun removeFromFolder(id: String, pkg: String) = updateProfile {
        it.copy(folders = it.folders.map { f -> if (f.id == id) f.copy(apps = f.apps - pkg) else f })
    }

    suspend fun renameFolder(id: String, name: String) = updateProfile {
        it.copy(folders = it.folders.map { f -> if (f.id == id) f.copy(name = name.ifBlank { f.name }) else f })
    }

    suspend fun deleteFolder(id: String) = updateProfile { it.copy(folders = it.folders.filter { f -> f.id != id }) }

    suspend fun toggleHidden(pkg: String) = updateProfile {
        it.copy(hidden = if (pkg in it.hidden) it.hidden - pkg else it.hidden + pkg)
    }

    suspend fun addHistory(e: HistoryEntry) = update { it.copy(history = (listOf(e) + it.history).take(100)) }
}

enum class MotionLevel(val label: String) { Calm("控えめ"), Standard("標準"), Bold("はっきり") }
