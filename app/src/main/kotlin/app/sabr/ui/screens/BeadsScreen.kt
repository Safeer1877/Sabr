package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.content.ReflectionLibrary
import app.sabr.core.practice.BeadPlace
import app.sabr.core.practice.Practice
import app.sabr.core.touch.Feelings
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.LocalTouch
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.drawBall
import app.sabr.ui.today
import app.sabr.ui.window.FollowPage
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.safeTop
import app.sabr.ui.window.stageShare
import kotlinx.coroutines.delay

/** The next bead: it moves along the string, falls on the glass and is felt. Returns whether it ends the round. */
@Composable
internal fun rememberNextBead(place: BeadPlace, onBead: () -> Unit): (Offset) -> Unit {
    val stage = LocalWindowStage.current
    val touch = LocalTouch.current
    val now by rememberUpdatedState(place)
    val next by rememberUpdatedState(onBead)
    return remember(stage, touch) {
        {
                at ->
            val after = now.next()
            next()
            stage.nudges++
            touch.play(if (after.isRoundDone) Feelings.roundDone else Feelings.bead(after.count, BeadPlace.ROUND))
            if (at != Offset.Unspecified) stage.drop(at.x, at.y, if (after.isRoundDone) ROUND_DROP else BEAD_DROP)
        }
    }
}

/**
 * A quiet room for counting. The beads hang at the top, where the eye is, and the whole page below them
 * counts, so that a thumb finds it without looking. It stays lit while one counts.
 */
@Composable
fun BeadsScreen(
    practice: Practice,
    reflections: ReflectionLibrary,
    onBead: () -> Unit,
    onChange: () -> Unit,
    onBack: () -> Unit,
) {
    val stage = LocalWindowStage.current
    val place = practice.beads
    val count = rememberNextBead(place, onBead)
    val label = stringResource(R.string.tasbih_tap)
    val said = stringResource(R.string.tasbih_count, place.count)
    var isPressed by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)
    FollowPage(rememberScrollState())
    SideEffect { stage.greetingPage = Tab.HEART.ordinal.toFloat() }
    StaysLit(practice.on(today()).dhikrCount)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(count) { countTaps({ isPressed = it }) { count(it) } }
            .semantics {
                contentDescription = said
                role = Role.Button
                onClick(label) {
                    count(Offset.Unspecified)
                    true
                }
            }
            .testTag(TestTags.BEADS_ROOM)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ScreenHeader(stringResource(R.string.beads_open), onBack) }
            QuietButton(
                stringResource(R.string.beads_change),
                onChange,
                Modifier.padding(end = Spacing.md).testTag(TestTags.DHIKR_OPEN),
            )
        }
        StageSpace(above = safeTop() + HEADER_HIGH.dp, share = stageShare() - LESS)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
        ) {
            SaidOnBeads(practice, reflections)
        }
        ThumbBead(isPressed)
        Text(
            stringResource(R.string.beads_anywhere),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = Spacing.sm, bottom = Spacing.md),
        )
    }
}

/** What is to be said now, and how much of it was said today. When a round is over, that is already the next one. */
@Composable
internal fun SaidOnBeads(practice: Practice, reflections: ReflectionLibrary, firstWords: String = "") {
    val place = practice.beads
    val shown = if (place.isRoundDone) place.next() else place
    val remembrance = reflections.at(shown)
    val said = practice.on(today()).dhikr[remembrance.key] ?: 0
    Text(
        remembrance.arabic,
        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Default),
        textAlign = TextAlign.Center,
        // Left to its own width, the newest Android breaks two short words into two lines.
        modifier = Modifier.fillMaxWidth(),
    )
    if (needsTransliteration()) {
        Text(
            remembrance.transliteration,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
    Text(
        when {
            place.isRoundDone && place.isOwn -> stringResource(R.string.beads_round_done)
            place.isRoundDone -> stringResource(R.string.beads_next)
            said == 0 -> firstWords
            else -> pluralStringResource(R.plurals.dhikr_today, said, said)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = LocalWindowColors.current.inkSoft,
        textAlign = TextAlign.Center,
    )
}

/** Shows where the thumb goes. It gives way under it, wherever on the page the thumb really is. */
@Composable
private fun ThumbBead(isPressed: Boolean) {
    val colors = LocalWindowColors.current
    val depth by animateFloatAsState(if (isPressed) 1f else 0f, spring(stiffness = PRESS), label = "bead")
    Canvas(Modifier.size(BEAD.dp)) {
        drawBall(center, size.minDimension / 2 * (IDLE - depth * GIVES), 1f, colors)
    }
}

/**
 * Every finger that is lifted counts one, also when the next one is already down, as with two thumbs that
 * take turns. A finger that moved away meant something else, such as the way back from the edge.
 */
private suspend fun PointerInputScope.countTaps(onPress: (Boolean) -> Unit, onTap: (Offset) -> Unit) {
    awaitPointerEventScope {
        val downs = mutableMapOf<PointerId, Offset>()
        while (true) {
            awaitPointerEvent().changes.forEach { change ->
                if (change.changedToDown()) downs[change.id] = change.position
                val from = downs[change.id]
                if (change.changedToUp() && from != null && (change.position - from).getDistance() < STRAY.dp.toPx()) {
                    onTap(change.position / density)
                }
                if (!change.pressed) downs.remove(change.id)
            }
            onPress(downs.isNotEmpty())
        }
    }
}

/** The screen stays on while one counts, and for a little longer. */
@Composable
private fun StaysLit(count: Int) {
    val view = LocalView.current
    LaunchedEffect(view, count) {
        try {
            view.keepScreenOn = true
            delay(LIT_MILLIS)
        } finally {
            view.keepScreenOn = false
        }
    }
}

private const val BEAD_DROP = 0.35f
private const val ROUND_DROP = 1.4f
private const val HEADER_HIGH = 72
private const val LESS = 0.04f
private const val BEAD = 176
private const val IDLE = 0.52f
private const val GIVES = 0.07f
private const val PRESS = 900f
private const val STRAY = 40
private const val LIT_MILLIS = 60_000L
