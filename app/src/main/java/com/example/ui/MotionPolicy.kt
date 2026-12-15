package com.example.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.compositionLocalOf

/**
 * CompositionLocal exposing the resolved reduced-motion state (combining Android's
 * system ANIMATOR_DURATION_SCALE == 0f with the persisted in-app CareerProfile setting).
 */
val LocalReducedMotion = compositionLocalOf { false }

/**
 * Safely reads Android's global animator duration scale.
 * Returns true when animations are disabled at the OS level (scale <= 0f),
 * falling back to 1f (standard motion) on restricted devices.
 */
fun isSystemReducedMotionEnabled(context: Context): Boolean {
    val scale =
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        } catch (_: Throwable) {
            1f
        }
    return scale <= 0f
}

/**
 * Resolves the effective reduced-motion policy from the OS animator scale and
 * the persisted in-app user preference.
 */
fun resolveReducedMotion(
    systemReducedMotion: Boolean,
    userReducedMotionEnabled: Boolean,
): Boolean = systemReducedMotion || userReducedMotionEnabled
