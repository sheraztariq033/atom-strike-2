package com.example.ui

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.ui.theme.ObsidianBackdrop

enum class TacticalModalStyle {
    /** Centered modal dialog backed by a translucent dark scrim. */
    CENTERED,

    /** Left-docked side drawer with zero window dim so the live 3D battlefield preview stays bright. */
    SIDE_DRAWER,
}

/**
 * Shared accessible modal wrapper built on Compose [Dialog].
 *
 * Isolates TalkBack, Switch Access, and hardware keyboard focus at the Android window level,
 * exposes native dialog semantics plus a localized [paneTitle], hides system bars consistently
 * with MainActivity's immersive fullscreen mode, moves initial focus into the dialog container,
 * and routes Back/Escape/optional scrim taps through [onDismissRequest].
 */
@Composable
fun TacticalModalDialog(
    paneTitle: String,
    onDismissRequest: () -> Unit,
    style: TacticalModalStyle = TacticalModalStyle.CENTERED,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    scrimColor: Color = ObsidianBackdrop.copy(alpha = 0.80f),
    contentAlignment: Alignment =
        if (style == TacticalModalStyle.SIDE_DRAWER) {
            Alignment.CenterStart
        } else {
            Alignment.Center
        },
    contentPadding: PaddingValues = PaddingValues(0.dp),
    testTag: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val dialogFocusRequester = remember { FocusRequester() }
    val currentOnDismissRequest by rememberUpdatedState(onDismissRequest)

    // Block pointer events on the host window underneath the dialog (prevents touch leaks
    // during dialog mount/dismiss and guarantees pointer isolation in single-window test hosts).
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .consumeModalBackdropPointers(),
    )

    Dialog(
        onDismissRequest = {
            if (dismissOnBackPress || dismissOnClickOutside) {
                onDismissRequest()
            }
        },
        properties =
            DialogProperties(
                dismissOnBackPress = dismissOnBackPress,
                dismissOnClickOutside = dismissOnClickOutside,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window

        DisposableEffect(dialogWindow, style) {
            dialogWindow?.let { window ->
                // Clear platform dim so SIDE_DRAWER previews stay bright and CENTERED modals
                // rely on their Compose scrim without double-dimming.
                window.setDimAmount(0f)
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)

                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
            onDispose { }
        }

        LaunchedEffect(Unit) {
            runCatching { dialogFocusRequester.requestFocus() }
        }

        val containerModifier =
            Modifier
                .fillMaxSize()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .semantics { this.paneTitle = paneTitle }
                .focusRequester(dialogFocusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.key == Key.Escape) {
                        if (event.type == KeyEventType.KeyDown && dismissOnBackPress) {
                            onDismissRequest()
                        }
                        true
                    } else {
                        false
                    }
                }

        Box(modifier = containerModifier) {
            // Non-focusable backdrop scrim so keyboard Tab and TalkBack never land on the scrim
            val backdropModifier =
                Modifier
                    .fillMaxSize()
                    .then(
                        if (style == TacticalModalStyle.CENTERED) {
                            Modifier.background(scrimColor)
                        } else {
                            Modifier
                        },
                    ).then(
                        if (dismissOnClickOutside) {
                            Modifier.pointerInput(Unit) {
                                detectTapGestures(onTap = { currentOnDismissRequest() })
                            }
                        } else {
                            Modifier
                        },
                    )
            Box(modifier = backdropModifier)

            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(contentPadding),
                contentAlignment = contentAlignment,
                content = content,
            )
        }
    }
}
