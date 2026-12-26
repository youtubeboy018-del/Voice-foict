package com.example.engine

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.abs

@SuppressLint("ClickableViewAccessibility")
@Composable
fun OpenWorldViewport(
    renderer: OpenWorldRenderer,
    modifier: Modifier = Modifier,
    onTapPick: (String?) -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val glView = remember {
        TouchOpenWorldGlView(context, renderer, onTapPick)
    }

    DisposableEffect(glView) {
        glView.onResume()
        onDispose {
            glView.onPause()
        }
    }

    AndroidView(
        factory = { glView },
        modifier = modifier
    )
}

@SuppressLint("ViewConstructor")
private class TouchOpenWorldGlView(
    context: Context,
    private val engineRenderer: OpenWorldRenderer,
    private val onTapPick: (String?) -> Unit
) : GLSurfaceView(context) {

    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private var isScaling = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isScaling = true
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val factor = detector.scaleFactor.coerceIn(0.75f, 1.35f)
                engineRenderer.orbitDistance = (engineRenderer.orbitDistance / factor).coerceIn(3.5f, 65f)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isScaling = false
            }
        }
    )

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(engineRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!engineRenderer.isPlaytest) {
            scaleDetector.onTouchEvent(event)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                lastX = event.x
                lastY = event.y
                downX = event.x
                downY = event.y
                moved = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (engineRenderer.isPlaytest && activePointerId == MotionEvent.INVALID_POINTER_ID) {
                    val idx = event.actionIndex
                    activePointerId = event.getPointerId(idx)
                    lastX = event.getX(idx)
                    lastY = event.getY(idx)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isScaling && activePointerId != MotionEvent.INVALID_POINTER_ID) {
                    val idx = event.findPointerIndex(activePointerId)
                    if (idx >= 0) {
                        val x = event.getX(idx)
                        val y = event.getY(idx)
                        val dx = x - lastX
                        val dy = y - lastY
                        if (abs(x - downX) > 16f || abs(y - downY) > 16f) {
                            moved = true
                        }
                        engineRenderer.orbitYawDeg -= dx * 0.35f
                        engineRenderer.orbitPitchDeg = (engineRenderer.orbitPitchDeg + dy * 0.25f).coerceIn(8f, 74f)
                        lastX = x
                        lastY = y
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val upId = event.getPointerId(event.actionIndex)
                if (upId == activePointerId) {
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (event.actionMasked == MotionEvent.ACTION_UP && !moved && !isScaling && !engineRenderer.isPlaytest) {
                    val tx = event.x
                    val ty = event.y
                    queueEvent {
                        val picked = engineRenderer.pickObjectId(tx, ty)
                        post { onTapPick(picked) }
                    }
                }
                activePointerId = MotionEvent.INVALID_POINTER_ID
            }
        }
        return true
    }
}
