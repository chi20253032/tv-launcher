package com.example.m3etvlauncher.core

sealed interface Route {
    data object Home : Route
    data object Onboarding : Route
    data object Search : Route
    data class Detail(val type: String, val id: Int) : Route
    data object Watchlist : Route
    data object Notifications : Route
    data object QuickSettings : Route
    data object Inputs : Route
    data class LiveTv(val inputId: String, val passthrough: Boolean, val channelId: Long = -1) : Route
    data object Recents : Route
    data object AllApps : Route
    data class AppInfo(val pkg: String) : Route
    data object Profiles : Route
    data object PowerMenu : Route

    // Our own system settings
    data object Settings : Route
    data object Network : Route
    data object Bluetooth : Route
    data object Display : Route
    data object Sound : Route
    data object Apps : Route
    data object Storage : Route
    data object DateLanguage : Route
    data object Accessibility : Route
    data object Developer : Route
    data object DeviceInfo : Route
    data object LauncherSettings : Route
    data object History : Route
    data object Keyboard : Route
    data object HomeLayout : Route
    data object Usage : Route
    data object ShizukuDiag : Route
    data class Folder(val id: String) : Route
    data object Buttons : Route
    data object QrBackup : Route
    data object SettingsSearch : Route
    data object Remote : Route
    data object Guide : Route
    data object Automation : Route
    data class RuleEdit(val id: String) : Route
    data object UserWords : Route
    data object Learned : Route
    data class LearnedEdit(val key: String) : Route
    data object Macros : Route
    data class MacroEdit(val id: String) : Route
    data object PanelSetup : Route
    data object SelfCheck : Route
    data object SmartHome : Route
    data object ThemeSets : Route
}
