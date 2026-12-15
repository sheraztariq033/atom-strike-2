package com.example.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SuperweaponType
import com.example.data.WarheadMode
import com.example.game.GameHudState
import com.example.ui.theme.AegisCyan
import com.example.ui.theme.PrototypeGold

const val BATTLEFIELD_ASSISTIVE_LAYER_TAG = "battlefield_assistive_layer"
private const val RETICLE_KEY_STEP = 2.2f

/**
 * Reusable non-blocking Compose assistive and keyboard command layer mounted over
 * [com.example.render.AtomStrikeGlView] during active combat.
 *
 * Raw touch [android.view.MotionEvent] input passes directly through to the underlying GL viewport,
 * while keyboard, D-pad, Switch Access, and TalkBack users gain full tactical control.
 */
@Composable
fun BattlefieldAssistiveLayer(
    hud: GameHudState,
    onFocusChanged: (Boolean) -> Unit,
    onMoveReticle: (dx: Float, dz: Float) -> Unit,
    onCycleTarget: (direction: Int, wrap: Boolean) -> Boolean,
    onFireAtReticle: () -> Unit,
    onRedirectOrbitalBeam: () -> Boolean,
    onSelectWarhead: (WarheadMode) -> Unit,
    onFireSuperweapon: (SuperweaponType) -> Unit,
    onPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }

    val contentDesc = stringResource(R.string.battlefield_content_description)
    val cycleNextLabel = stringResource(R.string.action_cycle_next_target)
    val cyclePrevLabel = stringResource(R.string.action_cycle_previous_target)
    val fireSalvoLabel = stringResource(R.string.action_fire_salvo)
    val redirectBeamLabel = stringResource(R.string.action_redirect_orbital_beam)

    // Throttle TalkBack stateDescription updates to discrete, meaningful state transitions so
    // 20 Hz simulation HUD snapshots do not flood speech output.
    val throttledStateDescription =
        remember(
            hud.warheadMode,
            hud.lockedTargetLabel,
            hud.orbitalLaserActive,
            hud.orbitalLaserAutoSweep,
            hud.waveEnemiesRemaining,
        ) {
            buildBattlefieldStateDescription(
                warheadMode = hud.warheadMode,
                lockedTargetLabel = hud.lockedTargetLabel,
                orbitalLaserActive = hud.orbitalLaserActive,
                orbitalLaserAutoSweep = hud.orbitalLaserAutoSweep,
                waveEnemiesRemaining = hud.waveEnemiesRemaining,
            )
        }

    val focusBorderColor = if (hud.orbitalLaserActive) AegisCyan else PrototypeGold

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .testTag(BATTLEFIELD_ASSISTIVE_LAYER_TAG)
                .then(
                    if (isFocused) {
                        Modifier.border(width = 3.dp, color = focusBorderColor, shape = RectangleShape)
                    } else {
                        Modifier
                    },
                ).semantics {
                    contentDescription = contentDesc
                    role = Role.Button
                    stateDescription = throttledStateDescription
                    customActions =
                        listOf(
                            CustomAccessibilityAction(label = cycleNextLabel) {
                                onCycleTarget(1, true)
                            },
                            CustomAccessibilityAction(label = cyclePrevLabel) {
                                onCycleTarget(-1, true)
                            },
                            CustomAccessibilityAction(label = fireSalvoLabel) {
                                onFireAtReticle()
                                true
                            },
                            CustomAccessibilityAction(label = redirectBeamLabel) {
                                onRedirectOrbitalBeam()
                            },
                        )
                }.onFocusChanged { focusState ->
                    val focusedNow = focusState.isFocused
                    if (isFocused != focusedNow) {
                        isFocused = focusedNow
                        onFocusChanged(focusedNow)
                    }
                }.focusable()
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionUp, Key.W -> {
                            onMoveReticle(0f, -RETICLE_KEY_STEP)
                            true
                        }

                        Key.DirectionDown, Key.S -> {
                            onMoveReticle(0f, RETICLE_KEY_STEP)
                            true
                        }

                        Key.DirectionLeft, Key.A -> {
                            onMoveReticle(-RETICLE_KEY_STEP, 0f)
                            true
                        }

                        Key.DirectionRight, Key.D -> {
                            onMoveReticle(RETICLE_KEY_STEP, 0f)
                            true
                        }

                        Key.Tab -> {
                            // Cycle targets without creating a keyboard trap: once the boundary is
                            // reached (or no targets exist), return false so focus moves to CombatHud.
                            val dir = if (event.isShiftPressed) -1 else 1
                            onCycleTarget(dir, false)
                        }

                        Key.N -> {
                            onCycleTarget(1, true)
                            true
                        }

                        Key.P -> {
                            onCycleTarget(-1, true)
                            true
                        }

                        Key.Spacebar, Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> {
                            onFireAtReticle()
                            true
                        }

                        Key.One, Key.NumPad1 -> {
                            onSelectWarhead(WarheadMode.THERMOBARIC)
                            true
                        }

                        Key.Two, Key.NumPad2 -> {
                            onSelectWarhead(WarheadMode.CRYO_SHATTER)
                            true
                        }

                        Key.Three, Key.NumPad3 -> {
                            onSelectWarhead(WarheadMode.RAIL_LANCE)
                            true
                        }

                        Key.Q -> {
                            onFireSuperweapon(SuperweaponType.EMP_PULSE)
                            true
                        }

                        Key.E -> {
                            onFireSuperweapon(SuperweaponType.ORBITAL_LASER)
                            true
                        }

                        Key.R -> {
                            onFireSuperweapon(SuperweaponType.ATOM_STRIKE)
                            true
                        }

                        Key.Escape -> {
                            onPause()
                            true
                        }

                        else -> {
                            false
                        }
                    }
                },
    )
}

internal fun buildBattlefieldStateDescription(
    warheadMode: WarheadMode,
    lockedTargetLabel: String?,
    orbitalLaserActive: Boolean,
    orbitalLaserAutoSweep: Boolean,
    waveEnemiesRemaining: Int,
): String {
    val targetPart =
        if (lockedTargetLabel != null) {
            "Locked on $lockedTargetLabel"
        } else {
            "Manual aim"
        }
    val beamPart =
        when {
            orbitalLaserActive && orbitalLaserAutoSweep -> " Orbital beam auto-sweep active."
            orbitalLaserActive -> " Orbital beam active."
            else -> ""
        }
    return "Warhead: ${warheadMode.label}. $targetPart. $waveEnemiesRemaining threats remaining.$beamPart"
}
