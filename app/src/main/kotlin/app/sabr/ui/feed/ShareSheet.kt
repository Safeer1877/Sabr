package app.sabr.ui.feed

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.sabr.R
import app.sabr.core.feed.FeedCard
import app.sabr.core.hadith.Hadith
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.ChoicePills
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.Sheet
import app.sabr.ui.reading.FindPlace
import app.sabr.ui.screens.SwitchRow
import app.sabr.ui.screens.openFirstAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The two shapes a picture can have: the whole screen of a phone, or a post. */
enum class PictureShape(val wide: Int, val high: Int, val label: Int) {
    STORY(wide = 1080, high = 1920, R.string.share_story),
    POST(wide = 1080, high = 1350, R.string.share_post),
}

/** Lets the user see the picture before anyone else does. */
@Composable
fun BoxScope.ShareSheet(
    place: FindPlace,
    card: FeedCard?,
    feed: Feed?,
    onShared: (FeedCard) -> Unit,
    onClose: () -> Unit,
) {
    var shown by remember { mutableStateOf<FeedCard?>(null) }
    if (card != null) shown = card
    var shape by rememberSaveable { mutableStateOf(PictureShape.STORY) }
    var hasArabic by rememberSaveable { mutableStateOf(false) }
    Sheet(card != null, stringResource(R.string.share_title), onClose, highest = TALL) {
        val now = shown ?: return@Sheet
        val hadith = feed?.hadiths?.get(now.id) ?: return@Sheet
        val arabic by produceState<Hadith?>(null, now.id, place.language) {
            value = if (place.language == "ar") null else place.books.hadiths("ar")[now.id]
        }
        val scene = remember(now.id) { LivingScene(feed.scenes[feed.cards.indexOf(now).coerceAtLeast(0)], now.id) }
        val pictures = rememberPictures(
            PictureWords(wordsOf(now, hadith), arabic?.text.takeIf { hasArabic }),
            scene,
            shape,
        )
        Preview(pictures, shape)
        ChoicePills(
            options = PictureShape.entries,
            selected = shape,
            label = { stringResource(it.label) },
            onSelect = { shape = it },
        )
        if (arabic != null) {
            SwitchRow(
                title = stringResource(R.string.share_arabic),
                detail = stringResource(R.string.share_arabic_detail),
                checked = hasArabic,
                onCheckedChange = { hasArabic = it },
            )
        }
        ShareButton(pictures) {
            onShared(now)
            onClose()
        }
    }
}

@Composable
private fun Preview(pictures: List<Bitmap>?, shape: PictureShape) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
) {
    val size = Modifier.height(
        PREVIEW.dp,
    ).aspectRatio(shape.wide.toFloat() / shape.high).clip(RoundedCornerShape(18.dp))
    if (pictures == null) Box(size.background(LocalWindowColors.current.groove))
    pictures?.forEach { Image(it.asImageBitmap(), stringResource(R.string.share_picture), size) }
}

@Composable
private fun ShareButton(pictures: List<Bitmap>?, onShared: () -> Unit) {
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
        Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        enabled = pictures != null,
    )
}

/** Drawn away from the screen, because a picture is larger than what is shown of it. */
@Composable
private fun rememberPictures(words: PictureWords, scene: LivingScene, shape: PictureShape): List<Bitmap>? {
    val painter = rememberPicturePainter()
    val key = listOf(words.words.hadith.id, words.arabic != null, shape)
    val pictures by produceState<List<Bitmap>?>(null, key) {
        value = null
        value = withContext(Dispatchers.Default) { painter.paint(words, scene, shape) }
    }
    return pictures
}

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
private const val QUALITY = 95
