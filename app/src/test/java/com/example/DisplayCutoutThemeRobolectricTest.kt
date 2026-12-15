package com.example

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Looper
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class DisplayCutoutThemeRobolectricTest {
    @Test
    @Config(sdk = [28, 29, 30, 36])
    fun `base theme omits deprecated windowLayoutInDisplayCutoutMode and preserves windowBackground`() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val themedContext = ContextThemeWrapper(baseContext, R.style.Theme_MyApplication)

        val cutoutAttrs =
            themedContext.obtainStyledAttributes(
                R.style.Theme_MyApplication,
                intArrayOf(android.R.attr.windowLayoutInDisplayCutoutMode),
            )
        try {
            assertFalse(
                "Theme.MyApplication must not declare android:windowLayoutInDisplayCutoutMode",
                cutoutAttrs.hasValue(0),
            )
        } finally {
            cutoutAttrs.recycle()
        }

        val backgroundValue = TypedValue()
        assertTrue(
            "Theme.MyApplication must preserve android:windowBackground",
            themedContext.theme.resolveAttribute(android.R.attr.windowBackground, backgroundValue, true),
        )
        assertEquals(Color.parseColor("#0E1116"), backgroundValue.data)
    }

    @Test
    @Config(sdk = [28, 29])
    fun `MainActivity enableEdgeToEdge sets SHORT_EDGES cutout mode on API 28 to 29`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        try {
            val activity = controller.get()
            assertEquals(
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES,
                activity.window.attributes.layoutInDisplayCutoutMode,
            )
        } finally {
            controller.destroy()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    @Config(sdk = [30, 36])
    fun `MainActivity enableEdgeToEdge sets ALWAYS cutout mode on API 30 to 36`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        try {
            val activity = controller.get()
            assertTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            assertEquals(
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS,
                activity.window.attributes.layoutInDisplayCutoutMode,
            )
        } finally {
            controller.destroy()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
