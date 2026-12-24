package app.sabr.ui.window

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.get
import app.sabr.core.window.Scene
import app.sabr.core.window.ScenePlace
import app.sabr.core.window.Subject

/**
 * What the screens tell the window. A screen says how far it has scrolled or that the number should
 * spin; the window picks it up without anything on the screen being laid out again.
 */
@Stable
class WindowStage {
    /** The parts of the scene that come from the app's state, set as a whole. */
    var scene by mutableStateOf(Scene())
    var scroll by mutableFloatStateOf(0f)
    var height by mutableFloatStateOf(DEFAULT_HEIGHT)
    var held by mutableFloatStateOf(0f)
    val beads = Beads()
    var spins by mutableIntStateOf(0)
    var nudges by mutableIntStateOf(0)
    var tiltX by mutableFloatStateOf(0f)
    var tiltY by mutableFloatStateOf(0f)

    /** The part of the tilt that comes from a finger moving over the glass. */
    var leanX by mutableFloatStateOf(0f)
    var leanY by mutableFloatStateOf(0f)

    /** Set by the qibla page while the compass speaks. */
    var needle by mutableStateOf<Subject.Needle?>(null)

    /** When the breathing began, on the clock of the frames. */
    var breathSince by mutableLongStateOf(0L)

    /** The whole scene of this moment. */
    fun compose(page: Float, isRightToLeft: Boolean, horizon: Float?): Scene = scene.copy(
        held = held,
        beads = sculpted(beads.count),
        beadSteps = beads.steps,
        spins = spins,
        nudges = nudges,
        tiltX = tiltX + leanX,
        tiltY = tiltY + leanY,
        place = ScenePlace(page, isRightToLeft, scroll, height, horizon),
    )

    companion object {
        /** The user's place on the string of beads outlives a turn of the phone. */
        val Saver = listSaver<WindowStage, Int>(
            save = { listOf(it.beads.count, it.beads.remembrance) },
            restore = { (count, remembrance) -> WindowStage().apply { beads.restore(count, remembrance) } },
        )
        private const val DEFAULT_HEIGHT = 460f
    }
}

/** A string of 33. After the last bead the next remembrance begins, the way tasbih is made by hand. */
@Stable
class Beads {
    var count by mutableIntStateOf(0)
        private set
    var remembrance by mutableIntStateOf(0)
        private set

    /** How far the string has moved since the window opened. */
    var steps by mutableIntStateOf(0)
        private set

    val isRoundDone: Boolean get() = count == ROUND

    fun next() {
        if (isRoundDone) {
            count = 0
            remembrance++
        }
        count++
        steps++
    }

    internal fun restore(count: Int, remembrance: Int) {
        this.count = count
        this.remembrance = remembrance
    }

    private companion object {
        const val ROUND = 33
    }
}

val LocalWindowStage = staticCompositionLocalOf { WindowStage() }

/**
 * Room at the top of a page for what floats in the window. [share] is its part of the screen's height,
 * and [above] is how far below the top of the screen the page begins.
 */
@Composable
fun StageSpace(modifier: Modifier = Modifier, above: Dp = safeTop(), share: Float = stageShare()) {
    val stage = LocalWindowStage.current
    val density = LocalDensity.current
    val height = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } * share
    SideEffect { stage.height = height.value }
    Spacer(modifier.fillMaxWidth().height((height - above).coerceAtLeast(0.dp)))
}

/** Where a page clear of the status bar and the notch begins. */
@Composable
private fun safeTop(): Dp = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() }

/** The number sits a little higher on a small phone, so that the words below it are still in view. */
@Composable
fun stageShare(): Float = with(LocalDensity.current) {
    if (LocalWindowInfo.current.containerSize.height.toDp().value < SHORT) SMALL_SHARE else SHARE
}

/** Lets the object rise and fade as [scroll], in pixels, moves the page up over it. */
@Composable
fun FollowScroll(scroll: () -> Float) {
    val stage = LocalWindowStage.current
    val density = LocalDensity.current.density
    LaunchedEffect(stage, density) {
        snapshotFlow(scroll).collect { stage.scroll = it / density }
    }
}

private const val SHORT = 700
private const val SHARE = 0.56f
private const val SMALL_SHARE = 0.47f
