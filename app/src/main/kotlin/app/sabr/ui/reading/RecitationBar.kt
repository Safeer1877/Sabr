package app.sabr.ui.reading

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.recitation.Recitation
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.WindowColors
import app.sabr.ui.design.rememberTapFeedback

class RecitationActions(
    val onPlay: (Int) -> Unit = {},
    val onToggle: () -> Unit = {},
    val onSkip: (Int) -> Unit = {},
    val onRepeat: (Int) -> Unit = {},
    val onClose: () -> Unit = {},
)

/** The voice: back, pause, on, how often each ayah is said, and an end to it. */
@Composable
fun RecitationBar(now: Recitation, actions: RecitationActions, modifier: Modifier = Modifier) {
    val colors = LocalWindowColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(colors.groove)
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        RoundButton(Icons.Filled.Close, stringResource(R.string.listen_stop), actions.onClose)
        if (now.hasFailed) {
            Text(
                stringResource(R.string.listen_failed),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            RoundButton(Icons.Filled.PlayArrow, stringResource(R.string.listen_again), actions.onToggle)
        } else {
            RoundButton(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                stringResource(R.string.listen_back),
                { actions.onSkip(-1) },
            )
            PlayPause(now, actions.onToggle)
            RoundButton(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                stringResource(R.string.listen_next),
                { actions.onSkip(1) },
            )
            Repeat(now.times, actions.onRepeat)
        }
    }
}

@Composable
private fun PlayPause(now: Recitation, onToggle: () -> Unit) {
    val colors = LocalWindowColors.current
    val feedback = rememberTapFeedback()
    val label = stringResource(if (now.isPlaying) R.string.listen_pause else R.string.listen_play)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(colors.ink)
            .clickable(role = Role.Button) {
                feedback()
                onToggle()
            }
            .semantics { contentDescription = label },
    ) {
        when {
            now.isLoading -> CircularProgressIndicator(
                color = colors.onInk,
                trackColor = colors.onInk.copy(alpha = FAINT),
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(24.dp),
            )
            now.isPlaying -> Canvas(Modifier.size(20.dp)) {
                listOf(PAUSE_LEFT, 1f - PAUSE_LEFT).forEach { x ->
                    val along = size.width * x
                    drawLine(
                        colors.onInk,
                        Offset(along, 3.dp.toPx()),
                        Offset(along, size.height - 3.dp.toPx()),
                        4.dp.toPx(),
                        StrokeCap.Round,
                    )
                }
            }
            else -> Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = colors.onInk)
        }
    }
}

/** Says every ayah once, three or ten times, for learning by heart. */
@Composable
private fun Repeat(times: Int, onRepeat: (Int) -> Unit) {
    val next = REPEATS[(REPEATS.indexOf(times) + 1) % REPEATS.size]
    val label = stringResource(R.string.listen_times, times)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button) { onRepeat(next) }
            .semantics { contentDescription = label },
    ) { Text(stringResource(R.string.listen_times_short, times), style = MaterialTheme.typography.titleMedium) }
}

/** The leaf of a page. It fills with light from below as the page is read, and glows once it was read to its end. */
@Composable
fun PageLight(share: Float, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalWindowColors.current
    val feedback = rememberTapFeedback()
    val lit by animateFloatAsState(share, spring(dampingRatio = 0.8f, stiffness = 160f), label = "read")
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button) {
                feedback()
                onClick()
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Canvas(
            Modifier.size(26.dp),
        ) { drawLeaf(center, Size(size.width * LEAF_WIDE, size.height * LEAF_HIGH), lit, colors) }
    }
}

/** One page as a small leaf, filled as high as [share]. */
fun DrawScope.drawLeaf(centre: Offset, leaf: Size, share: Float, colors: WindowColors, glows: Boolean = true) {
    val filled = share.coerceIn(0f, 1f)
    val glow = colors.light.copy(alpha = GLOW * filled * filled)
    val reach = leaf.height * REACH
    if (glows) drawCircle(Brush.radialGradient(listOf(glow, glow.copy(alpha = 0f)), centre, reach), reach, centre)
    val corner = centre - Offset(leaf.width / 2, leaf.height / 2)
    val round = CornerRadius(leaf.width * ROUND)
    drawRoundRect(colors.ink.copy(alpha = FAINT), corner, leaf, round)
    val high = leaf.height * filled
    if (high < 1f) return
    clipRect(top = corner.y + leaf.height - high) {
        drawRoundRect(if (colors.isDark) colors.light else colors.ink, corner, leaf, round)
    }
}

@Composable
fun IconWord(icon: ImageVector, text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val feedback = rememberTapFeedback()
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button) {
                feedback()
                onClick()
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

private val REPEATS = listOf(1, 3, 10)
private const val FAINT = 0.3f
private const val PAUSE_LEFT = 0.28f
private const val LEAF_WIDE = 0.42f
private const val LEAF_HIGH = 0.58f
private const val GLOW = 0.8f
private const val ROUND = 0.16f
private const val REACH = 1.5f
