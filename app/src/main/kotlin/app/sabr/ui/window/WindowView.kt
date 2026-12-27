package app.sabr.ui.window

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.AssetManager
import android.opengl.EGL14
import android.opengl.GLSurfaceView
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import android.view.SurfaceHolder
import androidx.core.graphics.get
import app.sabr.core.window.Programs
import app.sabr.core.window.Scene
import app.sabr.core.window.Shape
import app.sabr.core.window.Shapes
import app.sabr.core.window.WindowMotion
import app.sabr.core.window.WindowPainter
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10

/**
 * The window behind every screen. It draws only when there is something new to see: every frame while
 * something moves, thirty a second while the air drifts, and none at all once everything is still.
 */
@SuppressLint("ViewConstructor") // Made only from Compose.
internal class WindowView(
    context: Context,
    first: Scene,
    onFailed: () -> Unit,
    onFirstFrame: () -> Unit,
) : GLSurfaceView(context) {
    private val painter = Renderer(context.assets, first, { post(onFirstFrame) }, { post(onFailed) })
    private var lastFrame = 0L
    private var isTicking = false
    private var isResting = false
    private val tick = Choreographer.FrameCallback(::onTick)

    var scene: Scene
        get() = painter.scene
        set(value) {
            if (value == painter.scene) return
            painter.scene = value
            drawAgain()
        }

    init {
        setEGLContextClientVersion(GL_VERSION)
        setEGLConfigChooser(SmoothEdges { post(onFailed) })
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        isFocusable = false
        setRenderer(painter)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        painter.widthInDp = width / resources.displayMetrics.density
        // Beyond this the eye sees no difference, but the battery does.
        if (width > WIDEST) holder.setFixedSize(WIDEST, height * WIDEST / width) else holder.setSizeFromLayout()
    }

    /**
     * Android holds back the whole page until this says that the window is painted. At the start that would leave
     * people in front of an empty screen until the graphics chip is ready, although the same sky already lies over
     * the window. Later nothing lies over it, so then the page does wait.
     */
    override fun surfaceRedrawNeededAsync(holder: SurfaceHolder, finishDrawing: Runnable) {
        if (painter.hasDrawn) super.surfaceRedrawNeededAsync(holder, finishDrawing) else finishDrawing.run()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        keepTicking()
    }

    override fun onDetachedFromWindow() {
        stopTicking()
        super.onDetachedFromWindow()
    }

    /**
     * Android's own way to pause makes the whole app wait until the picture that is being drawn is done, and to
     * wake it waits for the next one. A slow phone needs seconds for that, and then says that Sabr does not
     * answer. No pictures are drawn that nobody asks for, so it is enough to stop asking.
     */
    @SuppressLint("MissingSuperCall")
    override fun onPause() {
        isResting = true
        stopTicking()
    }

    @SuppressLint("MissingSuperCall")
    override fun onResume() {
        isResting = false
        drawAgain()
    }

    private fun drawAgain() {
        painter.isChanged = true
        painter.isMoving = true
        // Frames are counted on the main thread, whichever thread the change came from.
        if (Looper.myLooper() == Looper.getMainLooper()) keepTicking() else post(::keepTicking)
    }

    private fun keepTicking() {
        if (isTicking || isResting) return
        isTicking = true
        Choreographer.getInstance().postFrameCallback(tick)
    }

    private fun stopTicking() {
        isTicking = false
        Choreographer.getInstance().removeFrameCallback(tick)
    }

    private fun onTick(nanos: Long) {
        isTicking = false
        val drifts = scene.moves && scene.drifts && !painter.isTooSlow
        if (painter.needsFrame || (drifts && nanos - lastFrame >= DRIFT_NANOS)) {
            lastFrame = nanos
            requestRender()
        }
        if (painter.needsFrame || drifts) keepTicking()
    }

    private companion object {
        const val GL_VERSION = 2
        const val WIDEST = 1_200

        /** A little less than two frames at sixty a second, so that rounding never skips a third. */
        const val DRIFT_NANOS = 30_000_000L
    }
}

private class Renderer(
    private val assets: AssetManager,
    first: Scene,
    private val onFirstFrame: () -> Unit,
    private val onFailed: () -> Unit,
) : GLSurfaceView.Renderer {
    @Volatile private var drawnFrames = 0

    /** The screen was told of the first picture, and takes away what lay over it. */
    val hasDrawn: Boolean get() = drawnFrames >= 2

    /** Never an empty one, or a slow phone would show an empty window until the app's own arrives. */
    @Volatile var scene = first

    /** Set by the screen after every change, and cleared here before the scene is read, so none is ever missed. */
    @Volatile var isChanged = true

    /** Set by the screen when something changed, and cleared here once everything has come to rest. */
    @Volatile var isMoving = true

    val needsFrame: Boolean get() = isChanged || isMoving

    /** The phone cannot keep up even with the smallest picture, so the window stands still between changes. */
    @Volatile var isTooSlow = false
        private set

    @Volatile var widthInDp = 1f
    private var painter: WindowPainter? = null
    private lateinit var shapes: Map<String, Shape>
    private lateinit var motion: WindowMotion
    private val pace = Pace()
    private var pixelWidth = 1
    private var pixelHeight = 1
    private var last = 0L

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) = guarded {
        if (!::motion.isInitialized) {
            shapes = Shapes.read(assets.open("$FOLDER/shapes.bin").use { it.readBytes() })
            motion = WindowMotion(shapes)
        }
        val programs = Programs { name -> assets.open("$FOLDER/$name").use { it.readBytes().decodeToString() } }
        painter = WindowPainter(AndroidGraphics(), programs, shapes)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        pixelWidth = width
        pixelHeight = height
        isMoving = true
    }

    override fun onDrawFrame(gl: GL10?) = guarded {
        val now = System.nanoTime()
        val gap = now - last
        last = now
        isChanged = false
        val shown = scene
        val seconds = (gap / NANOS).coerceIn(0f, LONGEST_STEP)
        painter?.paint(
            motion,
            if (isTooSlow) shown.copy(moves = false) else shown,
            WindowPainter.Frame(pixelWidth, pixelHeight, pixelWidth / widthInDp, seconds, now, pace.skyScale),
        )
        // The first picture reaches the screen only after this returns, so it is told with the second.
        if (drawnFrames < 2 && ++drawnFrames == 2) onFirstFrame()
        pace.note(gap, isMoving && motion.isMoving)
        isTooSlow = pace.isTooSlow
        isMoving = motion.isMoving || drawnFrames < 2
    }

    /** The window is only beautiful, never needed. If a phone cannot draw it, a painted one takes its place. */
    private fun guarded(draw: () -> Unit) {
        runCatching(draw).onFailure {
            Log.w(TAG, "The window could not be drawn", it)
            painter = null
            onFailed()
        }
    }

    private companion object {
        const val FOLDER = "window"
        const val NANOS = 1_000_000_000f
        const val LONGEST_STEP = 0.05f
    }
}

/** Watches how long frames take, and paints the air smaller on a phone that cannot keep up. */
private class Pace {
    private var level = 0
    private var slow = 0
    val skyScale: Float get() = SCALES[level.coerceAtMost(SCALES.lastIndex)]
    val isTooSlow: Boolean get() = level > SCALES.lastIndex

    fun note(nanos: Long, wasSteady: Boolean) {
        val isSlow = nanos > if (level < SCALES.lastIndex) SLOW_NANOS else FAR_TOO_SLOW_NANOS
        slow = when {
            // After a rest the time since the last frame says nothing.
            !wasSteady || nanos > PAUSE_NANOS -> slow
            isSlow -> slow + 1
            else -> (slow - 1).coerceAtLeast(0)
        }
        if (slow > PATIENCE && !isTooSlow) {
            level++
            slow = 0
        }
    }

    private companion object {
        val SCALES = listOf(0.42f, 0.3f, 0.2f)
        const val SLOW_NANOS = 24_000_000L
        const val FAR_TOO_SLOW_NANOS = 55_000_000L
        const val PAUSE_NANOS = 400_000_000L
        const val PATIENCE = 24
    }
}

/** Asks for smooth edges first, then for less, and never gives up while the phone has any way to draw. */
private class SmoothEdges(private val onFailed: () -> Unit) : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        // This runs on Android's own drawing thread. Whatever goes wrong there may end that thread, but
        // must never end Sabr, because the same process keeps the filter running.
        Thread.currentThread().setUncaughtExceptionHandler { _, error ->
            Log.w(TAG, "The drawing thread ended", error)
            onFailed()
        }
        for (samples in listOf(SAMPLES, 0)) {
            val wish = intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL10.EGL_RED_SIZE, BITS, EGL10.EGL_GREEN_SIZE, BITS, EGL10.EGL_BLUE_SIZE, BITS,
                EGL10.EGL_DEPTH_SIZE, DEPTH, EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL10.EGL_SAMPLES, samples,
                EGL10.EGL_NONE,
            )
            egl.first(display, wish)?.let { return it }
        }
        return requireNotNull(
            egl.first(display, intArrayOf(EGL10.EGL_DEPTH_SIZE, 1, EGL10.EGL_NONE)),
        ) { "No way to draw" }
    }

    private fun EGL10.first(display: EGLDisplay, wish: IntArray): EGLConfig? {
        val configs = arrayOfNulls<EGLConfig>(1)
        val found = IntArray(1)
        return if (eglChooseConfig(display, wish, configs, 1, found) && found[0] > 0) configs[0] else null
    }

    private companion object {
        const val SAMPLES = 4
        const val BITS = 8
        const val DEPTH = 16
    }
}

private const val TAG = "SabrWindow"
