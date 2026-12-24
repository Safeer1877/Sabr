package app.sabr.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.content.Meaning
import app.sabr.content.ReflectionLibrary
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.pressDepth
import app.sabr.ui.design.rememberPress

@Composable
fun VersePassage(library: ReflectionLibrary, modifier: Modifier = Modifier, startAt: String? = null) {
    val verses = library.verses
    if (verses.isEmpty()) return
    var index by rememberSaveable {
        mutableIntStateOf(
            verses.indexOfFirst { it.reference == startAt }.coerceAtLeast(0),
        )
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(TestTags.VERSE),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        AnimatedContent(
            targetState = index,
            transitionSpec = { fadeIn(tween(FADE_MILLIS)) togetherWith fadeOut(tween(FADE_MILLIS / 2)) },
            label = "verse",
        ) { shown ->
            val verse = verses[shown % verses.size]
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                Text(
                    text = verse.arabic.keepingMarks(),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        textDirection = TextDirection.Rtl,
                        textAlign = TextAlign.Right,
                        fontFamily = FontFamily.Default,
                        lineHeight = MaterialTheme.typography.headlineSmall.lineHeight * ARABIC_LINE_HEIGHT,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
                MeaningText(verse.meaning, MaterialTheme.typography.bodyLarge)
                VerseSource(verse.reference)
            }
        }
        QuietButton(
            text = stringResource(R.string.reflection_next),
            onClick = { index += 1 },
            modifier = Modifier.align(Alignment.End),
        )
    }
}

/** A sign where to pause belongs to the word before it, so a line must never begin with one. The text itself is not touched. */
internal fun String.keepingMarks(): String = replace(PAUSE_MARK, NO_BREAK_SPACE)

private val PAUSE_MARK = Regex(" (?=[\u06D6-\u06DC])")
private const val NO_BREAK_SPACE = "\u00A0"

/** The meaning in the reader's language. Arabic readers see only the original. */
@Composable
internal fun MeaningText(meaning: Meaning, style: TextStyle, color: Color = MaterialTheme.colorScheme.onSurface) {
    meaning.inLanguage(stringResource(R.string.content_language))?.let {
        Text(it, style = style.copy(textDirection = TextDirection.Content), color = color)
    }
}

/** Arabic and Urdu readers read the Arabic script, so Latin letters would only be in the way. */
@Composable
internal fun needsTransliteration(): Boolean = stringResource(R.string.content_language) == "en"

@Composable
private fun VerseSource(reference: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = stringResource(R.string.reflection_reference, reference),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (stringResource(R.string.content_language) != "ar") {
            Text(
                text = stringResource(R.string.reflection_attribution),
                style = MaterialTheme.typography.labelMedium,
                color = LocalWindowColors.current.inkSoft,
            )
        }
    }
}

@Composable
fun TasbihCounter(library: ReflectionLibrary, modifier: Modifier = Modifier) {
    val remembrances = library.remembrances
    if (remembrances.isEmpty()) return
    var index by rememberSaveable { mutableIntStateOf(0) }
    var count by rememberSaveable { mutableIntStateOf(0) }
    val remembrance = remembrances[index % remembrances.size]
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = remembrance.arabic,
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Default),
            textAlign = TextAlign.Center,
        )
        if (needsTransliteration()) {
            Text(
                text = remembrance.transliteration,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
        MeaningText(
            meaning = remembrance.meaning,
            style = MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center),
            color = LocalWindowColors.current.inkSoft,
        )
        TasbihBead(count = count, onCount = { count += 1 })
        QuietButton(
            text = stringResource(R.string.tasbih_next),
            onClick = {
                index += 1
                count = 0
            },
        )
    }
}

/**
 * A large bead to press, like one bead of a misbaha. Every press sinks it, ripples and
 * taps the finger; every 33rd gives a firmer tap, the length of one round of dhikr.
 */
@Composable
private fun TasbihBead(count: Int, onCount: () -> Unit) {
    val colors = LocalWindowColors.current
    val onBead = when {
        colors.solid.luminance() < HALF_BRIGHT -> Color.White
        colors.isDark -> colors.onInk
        else -> colors.ink
    }
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    val press = rememberPress(interaction)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(vertical = Spacing.sm)
            .size(TASBIH_SIZE.dp)
            .pressDepth(press)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = Color.White),
                role = Role.Button,
            ) {
                val next = count + 1
                view.performHapticFeedback(
                    if (next % ROUND == 0) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.KEYBOARD_TAP,
                )
                onCount()
            }
            .testTag(TestTags.TASBIH),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawBead(colors.solid, colors.solidDeep) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedContent(
                targetState = count,
                transitionSpec = {
                    (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
                },
                label = "tasbihCount",
            ) { shown ->
                Text(
                    text = stringResource(R.string.tasbih_count, shown),
                    style = MaterialTheme.typography.displaySmall,
                    color = onBead,
                )
            }
            Text(
                text = stringResource(R.string.tasbih_tap),
                style = MaterialTheme.typography.labelMedium,
                color = onBead,
            )
        }
    }
}

@Suppress("MagicNumber")
private fun DrawScope.drawBead(hue: Color, deep: Color) {
    val radius = size.minDimension / 2
    drawCircle(
        brush = Brush.radialGradient(
            0f to lerp(hue, Color.White, 0.35f),
            0.62f to hue,
            1f to lerp(hue, deep, 0.7f),
            center = Offset(center.x - radius * 0.3f, center.y - radius * 0.35f),
            radius = radius * 1.5f,
        ),
    )
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.6f), Color.Transparent),
            center = Offset(center.x - radius * 0.35f, center.y - radius * 0.45f),
            radius = radius * 0.45f,
        ),
    )
    drawCircle(
        brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.05f))),
        radius = radius - 1.dp.toPx(),
        style = Stroke(1.5.dp.toPx()),
    )
}

private const val TASBIH_SIZE = 156
private const val ROUND = 33
private const val HALF_BRIGHT = 0.4f
private const val FADE_MILLIS = 400
private const val ARABIC_LINE_HEIGHT = 1.5f
