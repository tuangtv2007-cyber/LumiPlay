package com.personal.vsmovtv.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class ScreenClass {
    COMPACT,  // < 600dp (portrait phones)
    MEDIUM,   // 600dp..899dp (landscape phones, small tablets)
    EXPANDED  // >= 900dp or Android TV
}

fun screenClassFor(maxWidth: Dp, isTv: Boolean): ScreenClass = when {
    isTv || maxWidth >= 900.dp -> ScreenClass.EXPANDED
    maxWidth >= 600.dp -> ScreenClass.MEDIUM
    else -> ScreenClass.COMPACT
}

fun gridColumnsFor(maxWidth: Dp): Int = when {
    maxWidth < 460.dp -> 3
    maxWidth < 720.dp -> 4
    maxWidth < 1000.dp -> 5
    else -> 6
}

fun horizontalPaddingFor(screenClass: ScreenClass): Dp = when (screenClass) {
    ScreenClass.COMPACT -> 16.dp
    ScreenClass.MEDIUM -> 20.dp
    ScreenClass.EXPANDED -> 28.dp
}

object MotionTokens {
    val CardSpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = 420f
    )
    val ScreenCrossfade = tween<Float>(durationMillis = 220)
    val HeroCrossfade = tween<Float>(durationMillis = 360)
}
