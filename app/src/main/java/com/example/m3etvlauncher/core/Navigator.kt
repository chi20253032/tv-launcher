package com.example.m3etvlauncher.core

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf

/** The screen stack that NavDisplay shows. */
class Navigator {
    val stack = mutableStateListOf<Route>(Route.Home)
    /** Bumped whenever Home should (re)take initial focus. */
    val homeFocusTick = mutableIntStateOf(0)
    fun go(r: Route) { if (stack.lastOrNull() != r) stack.add(r) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex); homeFocusTick.intValue++ }
    fun replace(r: Route) { stack.clear(); stack.add(r); if (r == Route.Home) homeFocusTick.intValue++ }
}
