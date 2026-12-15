package com.example.render

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.View
import com.example.R
import com.example.game.GameSimulation

@SuppressLint("ViewConstructor")
class AtomStrikeGlView(
    context: Context,
    private val simulation: GameSimulation,
    onCoreShaderFailure: (() -> Unit)? = null,
) : GLSurfaceView(context) {
    val renderer: AtomStrikeRenderer

    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 0, 16, 0)
        preserveEGLContextOnPause = true
        contentDescription = context.getString(R.string.battlefield_content_description)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        renderer = AtomStrikeRenderer(context.applicationContext, simulation, onCoreShaderFailure)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun dispose() {
        renderer.dispose()
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val index = event.actionIndex
                activePointerId = event.getPointerId(index)
                simulation.onBattlefieldScreenTouchDown(event.getX(index), event.getY(index))
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                if (activePointerId == MotionEvent.INVALID_POINTER_ID) {
                    activePointerId = event.getPointerId(index)
                    simulation.onBattlefieldScreenTouchDown(event.getX(index), event.getY(index))
                } else {
                    simulation.onBattlefieldScreenSecondaryTap(event.getX(index), event.getY(index))
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                    val index = event.findPointerIndex(activePointerId)
                    if (index >= 0) {
                        simulation.onBattlefieldScreenTouchMove(event.getX(index), event.getY(index))
                    }
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val actionIndex = event.actionIndex
                val liftedPointerId = event.getPointerId(actionIndex)
                if (liftedPointerId == activePointerId) {
                    val newIndex = if (actionIndex == 0) 1 else 0
                    if (newIndex < event.pointerCount) {
                        activePointerId = event.getPointerId(newIndex)
                        simulation.onBattlefieldScreenTouchMove(event.getX(newIndex), event.getY(newIndex))
                    } else {
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                        simulation.onBattlefieldTouchUp()
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                activePointerId = MotionEvent.INVALID_POINTER_ID
                simulation.onBattlefieldTouchUp()
                performClick()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                activePointerId = MotionEvent.INVALID_POINTER_ID
                simulation.onBattlefieldTouchUp()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
