package app.sabr.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.edgeFade
import app.sabr.ui.window.FollowScroll

/** The five places side by side, to swipe between. Every page keeps its own scroll. */
@Composable
fun Places(
    pager: PagerState,
    header: PlacesHeader,
    page: @Composable (Tab, ScrollState) -> Unit,
) {
    val scrolls = Tab.entries.map { rememberScrollState() }
    FollowScroll {
        val position = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, Tab.entries.size - 1f)
        val before = position.toInt()
        val after = (before + 1).coerceAtMost(Tab.entries.lastIndex)
        scrolls[before].value + (scrolls[after].value - scrolls[before].value) * (position - before)
    }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(pager, beyondViewportPageCount = 1) { index -> page(Tab.entries[index], scrolls[index]) }
        AnimatedVisibility(visible = !header.isHidden, enter = fadeIn(), exit = fadeOut()) { TopBar(header) }
    }
}

class PlacesHeader(val title: String, val isHidden: Boolean, val onLook: () -> Unit, val onSettings: () -> Unit)

@Composable
private fun TopBar(header: PlacesHeader) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = Spacing.lg, end = 14.dp, top = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Crossfade(header.title, Modifier.weight(1f), label = "title") { title ->
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        }
        LookButton(header.onLook)
        val settings = stringResource(R.string.settings_title)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = header.onSettings)
                .testTag(TestTags.SETTINGS_OPEN),
        ) { Icon(Icons.Filled.Settings, contentDescription = settings, modifier = Modifier.size(24.dp)) }
    }
}

@Composable
private fun LookButton(onClick: () -> Unit) {
    val ink = LocalWindowColors.current.ink
    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp)
            .testTag(TestTags.LOOK_OPEN),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Canvas(Modifier.size(22.dp)) { drawSunrise(ink) }
        Text(stringResource(R.string.look), style = MaterialTheme.typography.labelLarge)
    }
}

/** A light half above a line. */
@Suppress("MagicNumber")
private fun DrawScope.drawSunrise(ink: Color) {
    val stroke = Stroke(2.2.dp.toPx())
    val line = size.height * 0.72f
    drawLine(ink, Offset(0f, line), Offset(size.width, line), stroke.width)
    val side = size.width * 0.52f
    drawArc(
        ink,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = Offset((size.width - side) / 2, line - side / 2),
        size = Size(side, side),
    )
}

/** A page below one of the objects. Its text melts away under the title and above the horizon. */
@Composable
fun PlacePage(scroll: ScrollState, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier = Modifier
        .fillMaxSize()
        .aboveHorizon()
        .edgeFade(top = PLACE_FADE_TOP.dp, bottom = PLACE_FADE_BOTTOM.dp)
        .verticalScroll(scroll)
        .padding(bottom = PLACE_FADE_BOTTOM.dp),
    content = content,
)

/**
 * The part of the screen between the title and the horizon. A page must end there, not run on behind
 * them: whoever jumps to a button, with TalkBack or a keyboard, would otherwise find it covered.
 */
@Composable
fun Modifier.aboveHorizon(): Modifier {
    val density = LocalDensity.current
    val navigation = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    return padding(top = placeTop(), bottom = navigation + (HORIZON_HEIGHT + CLEAR_AIR).dp)
}

/** Where the places begin, just below the title. */
@Composable
fun placeTop(): Dp = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() } + HEADER.dp

private const val HEADER = 46

/** Between the end of a page and the places on the horizon, in dp. */
private const val CLEAR_AIR = 6
internal const val PLACE_FADE_TOP = 42
private const val PLACE_FADE_BOTTOM = 60
