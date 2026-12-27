package app.sabr.ui.feed

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sabr.R
import app.sabr.core.feed.FeedCard
import app.sabr.core.hadith.Hadith
import app.sabr.core.hadith.spokenParts
import app.sabr.core.quran.beginning
import app.sabr.core.touch.Feelings
import app.sabr.prayer.label
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.LocalTouch
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.rememberMotionEnabled
import app.sabr.ui.reading.KeepButton
import app.sabr.ui.reading.RoundButton
import app.sabr.ui.reading.TopicName
import app.sabr.ui.reading.forHadith
import app.sabr.ui.reading.isLatin
import app.sabr.ui.reading.sourceOf
import kotlinx.coroutines.flow.first

/** What a card says, with everything it needs to be drawn, on the screen or in a picture. */
class CardWords(val hadith: Hadith, val subject: String, val topic: String, val source: String)

@Composable
fun wordsOf(card: FeedCard, hadith: Hadith): CardWords {
    val topic = TopicName.of(card.subject)?.let { stringResource(it.label) }.orEmpty()
    return CardWords(hadith, card.subject, topic, sourceOf(hadith))
}

class CardActions(
    val onLike: () -> Unit,
    val onKeep: () -> Unit,
    val onShare: () -> Unit,
    val onOpen: () -> Unit,
    val onMore: () -> Unit,
)

/** One hadith of the feed: its words over a drawing that lives while it is looked at, and what can be done with it. */
@Composable
fun FeedCardView(
    words: CardWords,
    scene: LivingScene,
    isLooked: Boolean,
    isLiked: Boolean,
    isKept: Boolean,
    actions: CardActions,
) {
    val touch = LocalTouch.current
    var given by remember { mutableStateOf<Offset?>(null) }
    val current by rememberUpdatedState(actions)
    val liked by rememberUpdatedState(isLiked)
    Column(Modifier.padding(horizontal = SIDE.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(CORNER.dp))
                .pointerInput(words.hadith.id) {
                    detectTapGestures(
                        onDoubleTap = { at ->
                            given = at
                            touch.play(Feelings.kept)
                            if (!liked) current.onLike()
                        },
                    ) { current.onOpen() }
                },
        ) {
            Scene(scene, isLooked, Modifier.matchParentSize())
            CardText(words, scene.kind)
            GivenHeart(given) { given = null }
        }
        Actions(isLiked, isKept, actions)
    }
}

/** Draws the scene anew only while it is looked at, and not more often than the eye needs for what is so slow. */
@Composable
private fun Scene(scene: LivingScene, isLooked: Boolean, modifier: Modifier) {
    val moves = rememberMotionEnabled()
    var time by remember(scene) { mutableFloatStateOf(if (moves) 0f else STILL) }
    LaunchedEffect(scene, isLooked, moves) {
        if (!isLooked || !moves) return@LaunchedEffect
        var last = 0L
        while (true) {
            withInfiniteAnimationFrameMillis { now ->
                if (last == 0L) last = now
                if (now - last >= FRAME_MILLIS) {
                    time += (now - last).coerceAtMost(LONGEST_MILLIS) / MILLIS
                    last = now
                }
            }
        }
    }
    val isMirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.clearAndSetSemantics {}) {
        with(scene) { draw(time, isMirrored) }
        veil(scene.kind)
    }
}

/** Quiet shade behind the words, so that they can be read over every drawing. */
fun DrawScope.veil(kind: SceneKind) {
    val strength = VEILS[kind] ?: VEIL
    drawRect(
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = strength * VEIL_EDGE),
            VEIL_FROM to Color.Black.copy(alpha = strength),
            VEIL_TO to Color.Black.copy(alpha = strength),
            1f to Color.Black.copy(alpha = strength * VEIL_EDGE),
        ),
    )
}

@Composable
private fun CardText(words: CardWords, kind: SceneKind) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val text = remember(words) { words.hadith.text.beginning(LONGEST_ON_CARD) }
    val isWhole = text == words.hadith.text
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = maxWidth * HIGH)
            .padding(horizontal = 24.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        SubjectOf(words)
        Text(
            withSpoken(text),
            style = MaterialTheme.typography.titleLarge.forHadith()
                .copy(fontSize = sizeFor(text.length).sp, textDirection = TextDirection.Content)
                .let { it.copy(lineHeight = it.fontSize * if (isLatin()) LATIN_LINE else ARABIC_LINE) },
            color = CARD_INK,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (kind in TALL_TOPS) 62.dp else 26.dp, bottom = 22.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (!isWhole) {
                Text(
                    stringResource(R.string.feed_read_all),
                    style = MaterialTheme.typography.labelLarge,
                    color = CARD_LIGHT,
                )
            }
            Text(words.source, style = MaterialTheme.typography.labelMedium, color = CARD_INK.copy(alpha = QUIET))
        }
    }
}

@Composable
private fun SubjectOf(words: CardWords) {
    val sign = Signs.of(LocalContext.current)[words.subject]
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (sign != null) {
            Canvas(Modifier.size(26.dp).clearAndSetSemantics {}) { drawSign(sign, size.width, center, CARD_LIGHT) }
        }
        Text(words.topic, style = MaterialTheme.typography.labelLarge, color = CARD_LIGHT)
    }
}

/** What was said stands in full light; the names of those who passed it on are quieter. */
fun withSpoken(text: String): AnnotatedString {
    val said = spokenParts(text)
    return buildAnnotatedString {
        append(text)
        if (said.isEmpty()) return@buildAnnotatedString
        var from = 0
        (said + listOf(text.length..text.length)).forEach { part ->
            if (part.first > from) {
                addStyle(
                    SpanStyle(CARD_INK.copy(alpha = QUIET), fontWeight = FontWeight.Medium),
                    from,
                    part.first,
                )
            }
            from = part.last + 1
        }
    }
}

/** Few words may be large. */
fun sizeFor(letters: Int): Int = SIZES.first { letters <= it.first }.second

/** A heart that rises from where the finger tapped twice. */
@Composable
private fun BoxScope.GivenHeart(at: Offset?, onGone: () -> Unit) {
    val heart = Signs.of(LocalContext.current)["heart"]
    val risen = remember { Animatable(0f) }
    LaunchedEffect(at) {
        if (at == null) return@LaunchedEffect
        risen.snapTo(0f)
        risen.animateTo(1f, tween(HEART_MILLIS, easing = LinearOutSlowInEasing))
        onGone()
    }
    if (at == null || heart == null) return
    Canvas(Modifier.matchParentSize().clearAndSetSemantics {}) {
        val part = risen.value
        val grown = (part * HEART_GROWS).coerceAtMost(1f)
        val side = 96.dp.toPx() * grown
        val centre = at - Offset(0f, 46.dp.toPx() * part)
        drawCircle(CARD_LIGHT.copy(alpha = (1f - part) * HEART_GLOW), side, centre)
        withTransform({
            translate(centre.x - side / 2, centre.y - side / 2)
            scale(side / Signs.BOX, side / Signs.BOX, Offset.Zero)
        }) { drawPath(heart, Color.White.copy(alpha = ((1f - part) * 2).coerceAtMost(1f))) }
    }
}

@Composable
private fun Actions(isLiked: Boolean, isKept: Boolean, actions: CardActions) = Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
    verticalAlignment = Alignment.CenterVertically,
) {
    RoundButton(
        if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
        stringResource(if (isLiked) R.string.feed_unlike else R.string.feed_like),
        actions.onLike,
        Modifier.testTag(TestTags.FEED_LIKE),
        feeling = if (isLiked) Feelings.letGo else Feelings.kept,
    )
    KeepButton(isKept, actions.onKeep)
    RoundButton(Icons.Filled.Share, stringResource(R.string.share), actions.onShare, Modifier.testTag(TestTags.SHARE))
    Spacer(Modifier.weight(1f))
    QuietButton(stringResource(R.string.feed_explain), actions.onOpen)
    RoundButton(Icons.Filled.MoreVert, stringResource(R.string.feed_more_of_card), actions.onMore)
}

val CARD_INK = Color(0xFFFFFAF0)
val CARD_LIGHT = Color(0xFFFFDDA8)
const val LONGEST_ON_CARD = 620
const val LATIN_LINE = 1.42f
const val ARABIC_LINE = 1.85f
private val SIZES = listOf(110 to 29, 180 to 25, 280 to 22, 420 to 19, Int.MAX_VALUE to 17)

/** Where a drawing is bright behind the words, it needs more shade. */
private val VEILS = mapOf(
    SceneKind.DUNES to 0.42f,
    SceneKind.MOUNTAINS to 0.42f,
    SceneKind.LANTERNS to 0.3f,
    SceneKind.RAIN to 0.3f,
    SceneKind.GARDEN to 0.36f,
)

/** What hangs or stands at the top of these needs room above the words. */
private val TALL_TOPS = setOf(SceneKind.LANTERNS, SceneKind.NIGHT, SceneKind.SEA)
private const val VEIL = 0.24f
private const val VEIL_EDGE = 0.45f
private const val VEIL_FROM = 0.22f
private const val VEIL_TO = 0.8f
private const val QUIET = 0.8f
private const val SIDE = 12
private const val CORNER = 30
private const val HIGH = 1.2f
private const val STILL = 6f
private const val FRAME_MILLIS = 24L
private const val LONGEST_MILLIS = 100L
private const val MILLIS = 1000f
private const val HEART_MILLIS = 900
private const val HEART_GROWS = 4f
private const val HEART_GLOW = 0.35f
