package app.sabr.ui.reading

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.touch.Feelings
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.LocalTouch
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.feed.Signs
import app.sabr.ui.feed.drawSign
import app.sabr.ui.screens.Chevron
import app.sabr.ui.screens.PlacePage
import app.sabr.ui.screens.RowGroup
import app.sabr.ui.screens.SettingRow
import app.sabr.ui.screens.UnderStage
import app.sabr.ui.screens.placeTop
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.stageShare

class HadithActions(
    val onChoose: (Set<String>) -> Unit = {},
    val onShow: () -> Unit = {},
    val onAsk: () -> Unit = {},
    val onKept: () -> Unit = {},
)

/**
 * The place of the hadiths, under its lamp. Someone touches what they need, one thing or several, and is
 * shown what the Prophet, peace be upon him, said about it. Whoever touches nothing gets a mixture.
 */
@Composable
fun HadithScreen(
    needs: Set<String>,
    kept: Int,
    actions: HadithActions,
    scroll: ScrollState = rememberScrollState(),
) {
    PlacePage(scroll, foot = { ShowButton(needs.size, actions.onShow) }) {
        StageSpace(above = placeTop(), share = stageShare() - LOWER)
        UnderStage(stringResource(R.string.hadith_needs), stringResource(R.string.hadith_needs_detail))
        Needs(needs, actions.onChoose)
        RowGroup {
            SettingRow(
                title = stringResource(R.string.ask_title),
                detail = stringResource(R.string.hadith_ask_detail),
                modifier = Modifier.testTag(TestTags.HADITH_ASK),
                onClick = actions.onAsk,
                trailing = { Chevron() },
            )
            SettingRow(
                title = stringResource(R.string.hadith_kept_title),
                detail = if (kept == 0) {
                    stringResource(
                        R.string.kept_none,
                    )
                } else {
                    pluralStringResource(R.plurals.kept_count, kept, kept)
                },
                onClick = actions.onKept,
                trailing = { Chevron() },
            )
        }
    }
}

/** Always in reach, however many needs are in view. */
@Composable
private fun ShowButton(count: Int, onShow: () -> Unit) =
    PrimaryButton(
        text = when (count) {
            0 -> stringResource(R.string.hadith_for_you)
            else -> pluralStringResource(R.plurals.hadith_show, count, count)
        },
        onClick = onShow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.lg, end = Spacing.lg, bottom = Spacing.sm)
            .testTag(TestTags.HADITH_SHOW),
    )

@Composable
private fun Needs(chosen: Set<String>, onChoose: (Set<String>) -> Unit) {
    // Whatever is chosen stays in view when the page is opened again.
    var isAll by rememberSaveable { mutableStateOf(TopicName.entries.drop(FIRST).any { it.key in chosen }) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        val shown = if (isAll) TopicName.entries else TopicName.entries.take(FIRST)
        val inRow = needsInRow()
        shown.chunked(inRow).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { topic ->
                    val isChosen = topic.key in chosen
                    Need(topic, isChosen, Modifier.weight(1f)) {
                        onChoose(if (isChosen) chosen - topic.key else chosen + topic.key)
                    }
                }
                repeat(inRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        QuietButton(
            stringResource(if (isAll) R.string.hadith_needs_fewer else R.string.hadith_needs_more),
            { isAll = !isAll },
            Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

/** With large letters fewer stand in a row, so that no word is broken in two. */
@Composable
private fun needsInRow(): Int {
    val letters = LocalDensity.current.fontScale
    return when {
        letters < LARGE_LETTERS -> IN_ROW
        letters < HUGE_LETTERS -> IN_ROW - 1
        else -> IN_ROW - 2
    }
}

/** A round drop. Light runs into it from where it is touched, and the window behind it makes rings. */
@Composable
private fun Need(topic: TopicName, isChosen: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val colors = LocalWindowColors.current
    val stage = LocalWindowStage.current
    val touch = LocalTouch.current
    val sign = Signs.of(LocalContext.current)[topic.key]
    val filled by animateFloatAsState(
        if (isChosen) 1f else 0f,
        spring(FILL_DAMPING, Spring.StiffnessMediumLow),
        label = "need",
    )
    var middle by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current.density
    Column(
        modifier = modifier
            .toggleable(isChosen, interactionSource = null, indication = null, role = Role.Checkbox) {
                touch.play(if (isChosen) Feelings.letGo else Feelings.drop(DROP))
                if (!isChosen) stage.drop(middle.x / density, middle.y / density, DROP)
                onToggle()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(
            Modifier
                .size(DROP_SIZE.dp)
                .onGloballyPositioned { middle = it.boundsInWindow().center },
        ) {
            val radius = size.minDimension / 2
            if (filled > 0f) {
                val halo = Brush.radialGradient(
                    listOf(colors.light.copy(alpha = HALO * filled), colors.light.copy(alpha = 0f)),
                    center,
                    radius * WIDE,
                )
                drawCircle(halo, radius * WIDE)
            }
            drawCircle(colors.groove, radius)
            drawCircle(colors.ink, radius * filled)
            val mark = lerp(colors.ink, colors.onInk, filled.coerceIn(0f, 1f))
            sign?.let { drawSign(it, size.width * SIGN * (1f + GROWS * filled), center, mark) }
        }
        Text(
            stringResource(topic.label),
            style = MaterialTheme.typography.labelMedium,
            color = colors.ink,
            textAlign = TextAlign.Center,
        )
    }
}

/** The lamp hangs higher here than other objects, because there is much to choose from below it. */
private const val LOWER = 0.17f
private const val IN_ROW = 4
private const val LARGE_LETTERS = 1.2f
private const val HUGE_LETTERS = 1.5f
private const val FIRST = 12
private const val DROP = 0.55f
private const val DROP_SIZE = 60
private const val FILL_DAMPING = 0.7f
private const val HALO = 0.5f
private const val WIDE = 1.45f
private const val SIGN = 0.46f
private const val GROWS = 0.08f
