package app.sabr.ui.feed

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.sabr.R
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.Sheet
import app.sabr.ui.design.SoftButton
import app.sabr.ui.screens.SwitchRow
import app.sabr.ui.screens.openFirstAvailable
import app.sabr.ui.screens.shareText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The two shapes a picture can have: the whole screen of a phone, or a post. */
enum class PictureShape(val wide: Int, val high: Int, val label: Int) {
    STORY(wide = 1080, high = 1920, R.string.share_story),
    POST(wide = 1080, high = 1350, R.string.share_post),
}

/** What is ready to be sent, and for which wish it was painted. */
private class Painted(val wish: Any, val shape: PictureShape, val pictures: List<Bitmap>)

/** Lets the user see the picture before anyone else does, and choose how it looks. */
@Composable
fun BoxScope.ShareSheet(box: ShareBox) {
    // It keeps showing the same while it goes down.
    var shown by remember { mutableStateOf<Shareable?>(null) }
    box.shown?.let { shown = it }
    Sheet(box.shown != null, stringResource(R.string.share_title), box::close, highest = TALL) {
        val what = shown ?: return@Sheet
        key(what) { Choices(what, box::close) }
    }
}

@Composable
private fun ColumnScope.Choices(what: Shareable, onClose: () -> Unit) {
    val context = LocalContext.current
    var look by remember { mutableStateOf(what.look) }
    var shape by rememberSaveable { mutableStateOf(PictureShape.STORY) }
    // An ayah comes with its meaning, unless the user leaves it out. A hadith gets its Arabic when they ask for it.
    var isFull by rememberSaveable { mutableStateOf(what is Shareable.OfAyah) }
    val original by produceState<String?>(null) { value = (what as? Shareable.OfHadith)?.original?.invoke() }
    val wish = listOf(look, shape, isFull)
    val painted = rememberPainted(what, wish, look, shape, original.takeIf { isFull }, isFull)
    val hasSwitch = original != null || (what as? Shareable.OfAyah)?.meaning != null
    Preview(painted, previewHeight(hasSwitch))
    ChoicePills(PictureShape.entries, shape, { stringResource(it.label) }, { shape = it })
    if (what is Shareable.OfAyah && what.meaning != null) {
        ShareSwitch(R.string.share_meaning, R.string.share_meaning_detail, isFull) { isFull = it }
    }
    if (original != null) ShareSwitch(R.string.share_arabic, R.string.share_arabic_detail, isFull) { isFull = it }
    val wide = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.xs)
    SoftButton(stringResource(R.string.share_other_look), { look = look.other() }, wide.testTag(TestTags.SHARE_LOOK))
    ShareButton(painted?.takeIf { it.wish == wish }?.pictures, wide) {
        what.onShared()
        onClose()
    }
    QuietButton(
        stringResource(R.string.feed_share_text),
        {
            context.shareText(what.text)
            what.onShared()
            onClose()
        },
        Modifier.align(Alignment.CenterHorizontally),
    )
}

@Composable
private fun ShareSwitch(title: Int, detail: Int, isOn: Boolean, onChange: (Boolean) -> Unit) =
    SwitchRow(stringResource(title), stringResource(detail), checked = isOn, onCheckedChange = onChange)

/** As much as the screen can spare, so that the button that shares is in view without scrolling. */
@Composable
private fun previewHeight(hasSwitch: Boolean): Dp {
    val density = LocalDensity.current
    val screen = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val phoneButtons = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val rest = if (hasSwitch) REST + SWITCH else REST
    return (screen * TALL - phoneButtons - rest.dp).coerceIn(LEAST_PREVIEW.dp, PREVIEW.dp)
}

/** The last picture stays until the next one is ready, so that nothing flickers. */
@Composable
private fun Preview(painted: Painted?, height: Dp) = Crossfade(painted, label = "picture") { now ->
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            .testTag(TestTags.SHARE_PREVIEW),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
    ) {
        val shape = now?.shape ?: PictureShape.STORY
        val size = Modifier
            .height(height)
            .aspectRatio(shape.wide.toFloat() / shape.high)
            .clip(RoundedCornerShape(18.dp))
        if (now == null) Box(size.background(LocalWindowColors.current.groove))
        now?.pictures?.forEach { Image(it.asImageBitmap(), stringResource(R.string.share_picture), size) }
    }
}

@Composable
private fun ShareButton(pictures: List<Bitmap>?, modifier: Modifier, onShared: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    PrimaryButton(
        stringResource(R.string.share),
        {
            val ready = pictures ?: return@PrimaryButton
            scope.launch {
                context.sharePictures(ready)
                onShared()
            }
        },
        modifier,
        enabled = pictures != null,
    )
}

/** Drawn away from the screen, because a picture is larger than what is shown of it. */
@Composable
private fun rememberPainted(
    what: Shareable,
    wish: Any,
    look: PictureLook,
    shape: PictureShape,
    original: String?,
    isFull: Boolean,
): Painted? {
    val painter = rememberPicturePainter()
    val painted by produceState<Painted?>(null, wish, original) {
        val pictures = when (what) {
            is Shareable.OfDays -> listOf(painter.paintDays(what.days, what.words, look, shape))
            is Shareable.OfAyah -> painter.paint(what.words(isFull), look, shape)
            is Shareable.OfHadith -> painter.paint(what.words(original), look, shape)
        }
        value = Painted(wish, shape, pictures)
    }
    return painted
}

internal fun Shareable.OfAyah.words(hasMeaning: Boolean) =
    PictureWords(
        arabic,
        meaning.takeIf {
            hasMeaning
        },
        place,
        credit.takeIf { hasMeaning }.orEmpty(),
        isQuran = true,
        "quran",
    )

internal fun Shareable.OfHadith.words(original: String?) =
    PictureWords(original, hadith.text, source, credit, sign = sign)

/** Hands the pictures to the app the user chooses. The last ones are thrown away, so nothing piles up. */
internal suspend fun Context.sharePictures(pictures: List<Bitmap>) {
    val uris = withContext(Dispatchers.IO) {
        val folder = File(cacheDir, "shared_pictures").apply {
            deleteRecursively()
            mkdirs()
        }
        pictures.mapIndexed { index, picture ->
            val file = File(folder, "sabr-${System.currentTimeMillis()}-${index + 1}.jpg")
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            FileProvider.getUriForFile(this@sharePictures, "$packageName.pictures", file)
        }
    }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    intent.setType("image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = ClipData.newRawUri(null, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    openFirstAvailable(listOf(Intent.createChooser(intent, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)))
}

private const val TALL = 0.92f
private const val PREVIEW = 330
private const val LEAST_PREVIEW = 150

/** What the title, the shapes and the three buttons need, and what a switch adds. */
private const val REST = 370
private const val SWITCH = 90
private const val QUALITY = 95
