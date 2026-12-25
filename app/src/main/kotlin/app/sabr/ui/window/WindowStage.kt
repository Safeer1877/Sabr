package app.sabr.ui.window

import androidx.compose.foundation.ScrollState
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sabr.core.practice.BeadPlace
import app.sabr.core.window.Drop
import app.sabr.core.window.Scene
import app.sabr.core.window.ScenePlace
import app.sabr.core.window.Subject
import app.sabr.core.window.Water
import kotlin.math.ceil
import kotlin.math.floor

/**
 * What the screens tell the window. A screen says how far it has scrolled or that the number should
 * spin; the window picks it up without anything on the screen being laid out again.
 */
@Stable
class WindowStage {
    /** The parts of the scene that come from the app's state, set as a whole. */
    var scene by mutableStateOf(Scene())
    var scroll by mutableFloatStateOf(0f)

    /** The same for a page that is not one of the places. */
    var pageScroll by mutableFloatStateOf(0f)
    var height by mutableFloatStateOf(DEFAULT_HEIGHT)
        private set

    /** The same for each of the places. Several of them are laid out at once, so that one can swipe. */
    private val heights = mutableStateMapOf<Int, Float>()

    /** Keeps [height] dp free for the object of a place, or of a page that stands alone when [place] is null. */
    fun makeRoom(place: Int?, height: Float) {
        if (place == null) this.height = height else heights[place] = height
    }

    /** Between two places the room changes as smoothly as the finger moves. */
    private fun heightAt(page: Float): Float {
        val before = heights[floor(page).toInt()]
        val after = heights[ceil(page).toInt()]
        val part = page - floor(page)
        return if (before == null || after == null) before ?: after ?: height else before + (after - before) * part
    }

    /** What the object must stay below, for a page with something of its own at the top. */
    var top by mutableFloatStateOf(0f)
    var held by mutableFloatStateOf(0f)
    val beads = Beads()
    var spins by mutableIntStateOf(0)
    var nudges by mutableIntStateOf(0)

    /** What has fallen on the glass, see [app.sabr.core.window.Water]. */
    var drops by mutableStateOf(emptyList<Drop>())
        private set
    var tiltX by mutableFloatStateOf(0f)
    var tiltY by mutableFloatStateOf(0f)

    /** The part of the tilt that comes from a finger moving over the glass. */
    var leanX by mutableFloatStateOf(0f)
    var leanY by mutableFloatStateOf(0f)

    /** What the welcome shows. */
    var greeting by mutableStateOf<Subject>(Subject.Word)

    /** Which of the five places the welcome shows when it greets with one of them. */
    var greetingPage by mutableFloatStateOf(0f)

    /** While the welcome is open the window shows what it asks for, not what is set. */
    var isWelcome by mutableStateOf(false)

    /** Whether the welcome shows the arches of the guard instead of a place. */
    var isGreetingArches by mutableStateOf(true)

    /** Lights the arches the user asks for in the welcome, before anything protects yet. */
    var greetingLayers by mutableStateOf(emptyList<Boolean>())

    /** The pages that were read, or the days one came by, while the page about them is open. */
    var count by mutableStateOf<Int?>(null)

    /** Set by the qibla page while the compass speaks. */
    var needle by mutableStateOf<Subject.Needle?>(null)

    /** When the breathing began, on the clock of the frames. */
    var breathSince by mutableLongStateOf(0L)

    /** Lets a drop fall on the glass at a place in dp from the top left corner of the window. */
    fun drop(x: Float, y: Float, weight: Float = 1f) {
        drops = Water.fall(drops, Drop(x, y, System.nanoTime(), weight))
    }

    /** The whole scene of this moment. */
    fun compose(page: Float, isRightToLeft: Boolean, horizon: Float?, isAtPlaces: Boolean): Scene = scene.copy(
        held = held,
        layers = if (isWelcome) greetingLayers else scene.layers,
        beads = sculpted(beads.place.count),
        beadsLit = beads.place.count,
        beadSteps = beads.steps,
        spins = spins,
        nudges = nudges,
        drops = drops,
        tiltX = tiltX + leanX,
        tiltY = tiltY + leanY,
        place = ScenePlace(
            if (isAtPlaces) page else greetingPage,
            isRightToLeft,
            if (isAtPlaces) scroll else pageScroll,
            if (isAtPlaces) heightAt(page) else height,
            top,
            horizon,
        ),
    )

    private companion object {
        const val DEFAULT_HEIGHT = 460f
    }
}

/** The string of beads as the window shows it. The place itself is part of the user's record. */
@Stable
class Beads {
    var place by mutableStateOf(BeadPlace())
        private set

    /** How far the string has moved since the window opened. */
    var steps by mutableIntStateOf(0)
        private set

    fun show(next: BeadPlace) {
        if (next == place) return
        if (next == place.next()) steps++
        place = next
    }
}

val LocalWindowStage = staticCompositionLocalOf { WindowStage() }

/** Which of the places on the horizon this is, or null on any other page. */
val LocalPlaceIndex = staticCompositionLocalOf<Int?> { null }

/**
 * Room at the top of a page for what floats in the window. [share] is its part of the screen's height,
 * and [above] is how far below the top of the screen the page begins.
 */
@Composable
fun StageSpace(
    modifier: Modifier = Modifier,
    above: Dp = safeTop(),
    share: Float = stageShare(),
    top: Dp = stageTop(),
) {
    val stage = LocalWindowStage.current
    val place = LocalPlaceIndex.current
    val density = LocalDensity.current
    val height = with(density) { LocalWindowInfo.current.containerSize.height.toDp() } * share
    SideEffect {
        stage.makeRoom(place, height.value)
        stage.top = top.value
    }
    Spacer(modifier.fillMaxWidth().height((height - above).coerceAtLeast(0.dp)))
}

/**
 * The same room, but only as much of it as [below] leaves over, so that a page fits the screen without
 * scrolling. [available] is the height for both. Below a part of the usual size the page scrolls after all.
 */
@Composable
fun StageAbove(
    available: Dp,
    above: Dp,
    modifier: Modifier = Modifier,
    below: @Composable () -> Unit,
) {
    val stage = LocalWindowStage.current
    val place = LocalPlaceIndex.current
    val density = LocalDensity.current
    val screen = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val top = stageTop()
    SideEffect { stage.top = top.value }
    val most = (screen * stageShare() - above).coerceAtLeast(0.dp)
    Layout(contents = listOf({ Spacer(modifier) }, below)) { (space, rest), limits ->
        val free = limits.copy(minHeight = 0)
        val words = rest.map { it.measure(free) }
        val left = available.roundToPx() - words.sumOf { it.height }
        val height = left.coerceIn((most * LEAST).roundToPx(), most.roundToPx())
        stage.makeRoom(place, height.toDp().value + above.value)
        val room = space.map { it.measure(Constraints.fixed(limits.maxWidth, height)) }
        // What is left over goes between the words and whatever stands last, at the bottom.
        val spare = (left - height).coerceAtLeast(0)
        layout(limits.maxWidth, height + spare + words.sumOf { it.height }) {
            room.forEach { it.place(0, 0) }
            var y = height
            words.forEachIndexed { index, part ->
                if (index == words.lastIndex) y += spare
                part.placeRelative(0, y)
                y += part.height
            }
        }
    }
}

/** Where a page clear of the status bar and the notch begins. */
@Composable
fun safeTop(): Dp = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this).toDp() }

/** The number sits a little higher on a small phone, so that the words below it are still in view. */
@Composable
fun stageShare(): Float = with(LocalDensity.current) {
    if (LocalWindowInfo.current.containerSize.height.toDp().value < SHORT) SMALL_SHARE else SHARE
}

/** On a small phone the objects keep a little below the edge, so that they do not reach into the title. */
@Composable
fun stageTop(): Dp = with(LocalDensity.current) {
    if (LocalWindowInfo.current.containerSize.height.toDp().value < SHORT) SMALL_TOP.dp else 0.dp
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

/** The same for a page that is not one of the places. */
@Composable
fun FollowPage(scroll: ScrollState) {
    val stage = LocalWindowStage.current
    val density = LocalDensity.current.density
    LaunchedEffect(stage, scroll, density) {
        snapshotFlow { scroll.value }.collect { stage.pageScroll = it / density }
    }
}

private const val SHORT = 700
private const val SHARE = 0.56f
private const val SMALL_SHARE = 0.47f
private const val SMALL_TOP = 34

/** The object never gets less room than this part of the usual. */
private const val LEAST = 0.62f
