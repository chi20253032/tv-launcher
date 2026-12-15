package com.example.m3etvlauncher.ui.components

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.compositionLocalOf
import com.example.m3etvlauncher.data.MotionLevel

/**
 * One place for the launcher's motion (M3E motion tokens: spatial springs move things, effect springs fade/color them).
 * The level setting makes everything calmer or bolder together.
 */
object Motion {
    @Volatile var level: MotionLevel = MotionLevel.Standard

    private fun damping(base: Float) = when (level) { MotionLevel.Calm -> 1f; MotionLevel.Standard -> base; MotionLevel.Bold -> (base - 0.2f).coerceAtLeast(0.35f) }
    private fun stiff(base: Float) = when (level) { MotionLevel.Calm -> base * 1.6f; MotionLevel.Standard -> base; MotionLevel.Bold -> base * 0.85f }

    /** Small things that move: icons, presses. */
    fun <T> fastSpatial(): SpringSpec<T> = spring(damping(0.6f), stiff(800f))
    /** Cards, sheets, the drawer. */
    fun <T> spatial(): SpringSpec<T> = spring(damping(0.8f), stiff(380f))
    /** Whole screens and big surfaces. */
    fun <T> slowSpatial(): SpringSpec<T> = spring(damping(0.8f), stiff(200f))
    /** Bouncy release (press out, landing). */
    fun <T> bounce(): SpringSpec<T> = spring(damping(0.45f), stiff(500f))
    /** Fades and color changes: no bounce. */
    fun <T> effects(): SpringSpec<T> = spring(1f, if (level == MotionLevel.Calm) 3000f else 1600f)
}

val LocalMotionLevel = compositionLocalOf { MotionLevel.Standard }
