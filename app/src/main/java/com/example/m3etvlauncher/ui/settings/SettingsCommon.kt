package com.example.m3etvlauncher.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.example.m3etvlauncher.core.App
import kotlinx.coroutines.launch

/** A system setting read through Shizuku; write() records undo history. */
class SettingState(val ns: String, val key: String, val label: String, val value: MutableState<String?>, private val write: (String) -> Unit) {
    fun set(v: String) { value.value = v; write(v) }
    val bool get() = value.value == "1"
    fun float(default: Float) = value.value?.toFloatOrNull() ?: default
    fun int(default: Int) = value.value?.toIntOrNull() ?: default
}

@Composable
fun rememberSetting(ns: String, key: String, label: String): SettingState {
    val scope = rememberCoroutineScope()
    val v = remember { mutableStateOf<String?>(null) }
    LaunchedEffect(ns, key) { v.value = App.instance.settings.get(ns, key) }
    return remember(ns, key) { SettingState(ns, key, label, v) { nv -> scope.launch { App.instance.settings.put(ns, key, nv, label) } } }
}
