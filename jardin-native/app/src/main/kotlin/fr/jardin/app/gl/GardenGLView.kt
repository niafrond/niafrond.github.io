package fr.jardin.app.gl

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import fr.jardin.core.gl.OrbitCamera
import kotlin.math.abs
import kotlin.math.hypot

/** Surface OpenGL ES 3.0 : 1 doigt = tourner, 2 doigts = zoom (pincement) et déplacement ; un toucher bref = sélection. */
@SuppressLint("ViewConstructor")
class GardenGLView(context: Context, val camera: OrbitCamera, onFrame: () -> Unit) : GLSurfaceView(context) {
    val gardenRenderer = GardenRenderer(camera, onFrame)
    var onCameraChanged: () -> Unit = {}
    var onTap: (Float, Float) -> Unit = { _, _ -> }
    var onGesture: (Boolean) -> Unit = {}

    private var lastX = 0f; private var lastY = 0f; private var lastDist = 0f; private var lastCx = 0f; private var lastCy = 0f
    private var downX = 0f; private var downY = 0f; private var downT = 0L; private var moved = false; private var multi = false

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 24, 0)
        setRenderer(gardenRenderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    private fun spread(e: MotionEvent) = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x; lastY = e.y; downX = e.x; downY = e.y; downT = e.eventTime; moved = false; multi = false
                onGesture(true)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                multi = true
                if (e.pointerCount >= 2) { lastDist = spread(e); lastCx = (e.getX(0) + e.getX(1)) / 2; lastCy = (e.getY(0) + e.getY(1)) / 2 }
            }
            MotionEvent.ACTION_MOVE -> {
                if (e.pointerCount >= 2) {
                    val d = spread(e); val cx = (e.getX(0) + e.getX(1)) / 2; val cy = (e.getY(0) + e.getY(1)) / 2
                    if (lastDist > 1f) camera.zoom((d / lastDist).toDouble())
                    camera.pan((cx - lastCx).toDouble(), (cy - lastCy).toDouble(), height.toDouble())
                    lastDist = d; lastCx = cx; lastCy = cy; moved = true
                    changed()
                } else if (!multi) {
                    val dx = e.x - lastX; val dy = e.y - lastY
                    if (abs(e.x - downX) > 8 || abs(e.y - downY) > 8) moved = true
                    if (moved) { camera.orbit(dx.toDouble(), dy.toDouble()); changed() }
                    lastX = e.x; lastY = e.y
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val i = if (e.actionIndex == 0) 1 else 0
                lastX = e.getX(i); lastY = e.getY(i)
            }
            MotionEvent.ACTION_UP -> {
                onGesture(false)
                if (!moved && !multi && e.eventTime - downT <= 450) onTap(e.x, e.y)
                onCameraChanged()
            }
            MotionEvent.ACTION_CANCEL -> onGesture(false)
        }
        return true
    }

    private fun changed() { requestRender(); onCameraChanged() }
}
