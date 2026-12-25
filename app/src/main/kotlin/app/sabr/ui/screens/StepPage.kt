package app.sabr.ui.screens

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.drawBall
import app.sabr.ui.design.edgeFade
import app.sabr.ui.reading.RoundButton
import app.sabr.ui.window.FollowPage
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.safeTop

/** One step: where the user is, what it is about, and the one button that leads on, always in reach. */
@Composable
fun StepPage(
    place: Int,
    count: Int,
    onBack: (() -> Unit)?,
    button: Int,
    onNext: () -> Unit,
    buttonTag: String = "",
    extra: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(Modifier.fillMaxWidth().height(STEP_HEADER.dp), contentAlignment = Alignment.Center) {
            StepLights(place, count)
            if (onBack != null) {
                RoundButton(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    stringResource(R.string.back),
                    onBack,
                    Modifier.align(Alignment.CenterStart).padding(start = Spacing.xs),
                )
            }
        }
        val scroll = rememberScrollState()
        FollowPage(scroll)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .edgeFade(top = 8.dp, bottom = 24.dp)
                .verticalScroll(scroll)
                .padding(bottom = Spacing.md),
            content = content,
        )
        PrimaryButton(
            stringResource(button),
            onNext,
            Modifier
                .testTag(buttonTag)
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = if (extra == null) Spacing.lg else Spacing.xs),
        )
        extra?.invoke()
    }
}

/** A light for every step. The ones that are done stay lit. */
@Composable
private fun StepLights(place: Int, count: Int) {
    val colors = LocalWindowColors.current
    val spoken = stringResource(R.string.welcome_step, place + 1, count)
    Row(
        Modifier.semantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val lit by animateFloatAsState(if (index <= place) 1f else 0f, label = "light")
            Canvas(Modifier.size(20.dp)) {
                val here = if (index == place) 1f else SMALLER
                drawCircle(colors.ink.copy(alpha = FAINT), radius = 3.dp.toPx())
                if (lit > 0f) drawBall(center, 5.dp.toPx() * here * lit, lit, colors)
            }
        }
    }
}

@Composable
fun StepHeading(title: Int, detail: Int) {
    UnderStage(stringResource(title), stringResource(detail), Modifier.padding(bottom = Spacing.md))
}

/** How far below the top of the screen the content of a step begins. */
@Composable
internal fun stepTop(): Dp = safeTop() + STEP_HEADER.dp

/** The next step comes from the side it lies on. */
fun <T : Comparable<T>> AnimatedContentTransitionScope<T>.stepTransition(): ContentTransform {
    val way = if (targetState > initialState) {
        AnimatedContentTransitionScope.SlideDirection.Start
    } else {
        AnimatedContentTransitionScope.SlideDirection.End
    }
    return (fadeIn() + slideIntoContainer(way, initialOffset = { it / PART })).togetherWith(
        fadeOut() + slideOutOfContainer(way, targetOffset = { it / PART }),
    )
}

/** On a small phone the choices need the whole page, and nothing floats above them. */
@Composable
internal fun hasRoomForStage(): Boolean = with(LocalDensity.current) {
    LocalWindowInfo.current.containerSize.height.toDp().value >= ROOMY
}

/** As much room for the window as the [words] and the button leave over, in dp, below the lights of the steps. */
@Composable
internal fun StageOverChoices(words: Float) {
    if (!hasRoomForStage()) return Spacer(Modifier.height(Spacing.xl))
    val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp().value }
    val share = (1 - words / height).coerceIn(LEAST_SHARE, MOST_SHARE)
    StageSpace(above = stepTop(), share = share, top = safeTop() + LIGHTS.dp)
}

private const val STEP_HEADER = 56
private const val LEAST_SHARE = 0.3f
private const val MOST_SHARE = 0.42f
private const val LIGHTS = 20
private const val ROOMY = 780
private const val PART = 4
private const val SMALLER = 0.7f
private const val FAINT = 0.3f
