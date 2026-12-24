package app.sabr.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.practice.Practice
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.WindowColors
import app.sabr.ui.design.rememberTapFeedback
import app.sabr.ui.today

/**
 * A reason to come by today: the few words of the day, and a light for each of the last seven days the
 * user was here. A day without light is only dark. Nothing is lost by it, and nothing is said about it.
 */
@Composable
fun DailyRow(practice: Practice, onOpen: () -> Unit) {
    val colors = LocalWindowColors.current
    val feedback = rememberTapFeedback()
    val isRightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val today = today()
    val visits = practice.visitsInARow(today)
    val hadMoment = practice.on(today).hadMoment
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button) {
                feedback()
                onOpen()
            }
            .testTag(TestTags.MOMENT_OPEN)
            .heightIn(min = 56.dp)
            .padding(horizontal = 14.dp, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.moment_title), style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    visits > 1 -> pluralStringResource(R.plurals.visits_in_a_row, visits, visits)
                    hadMoment -> stringResource(R.string.moment_seen)
                    else -> stringResource(R.string.moment_new)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSoft,
            )
        }
        val week = practice.week(today)
        Canvas(Modifier.size(width = 116.dp, height = 28.dp)) {
            week.forEachIndexed { index, isLit ->
                val along = size.width * (index + HALF) / week.size
                val place = Offset(if (isRightToLeft) size.width - along else along, center.y)
                drawDay(place, isLit, isOpen = index == week.lastIndex && !hadMoment, colors)
            }
        }
    }
}

/** One day. Today keeps a ring around it until its moment was seen. */
@Suppress("MagicNumber")
private fun DrawScope.drawDay(place: Offset, isLit: Boolean, isOpen: Boolean, colors: WindowColors) {
    if (isLit) {
        val halo = 10.dp.toPx()
        drawCircle(
            Brush.radialGradient(listOf(colors.light.copy(alpha = 0.85f), colors.light.copy(alpha = 0f)), place, halo),
            halo,
            place,
        )
    }
    val ink = if (isLit) (if (colors.isDark) colors.light else colors.ink) else colors.ink.copy(alpha = 0.26f)
    drawCircle(ink, (if (isLit) 4f else 2.5f).dp.toPx(), place)
    if (isOpen) drawCircle(colors.ink, 7.5.dp.toPx(), place, style = Stroke(1.5.dp.toPx()))
}

private const val HALF = 0.5f
