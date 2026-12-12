package com.example.m3etvlauncher.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/** Spring-driven focus progress using the theme's expressive spatial spec (0..1). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun animateFocus(focused: Boolean): State<Float> =
    animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "focus",
    )

fun Modifier.focusScale(progress: Float, max: Float = 1.1f) = graphicsLayer {
    val s = 1f + (max - 1f) * progress
    scaleX = s; scaleY = s
    shadowElevation = 24f * progress
}
