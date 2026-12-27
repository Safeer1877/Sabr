package app.sabr.ui.reading

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.sabr.R
import app.sabr.core.hadith.Hadith
import app.sabr.core.quran.Quran
import app.sabr.core.quran.Sura
import app.sabr.core.quran.beginning
import app.sabr.core.touch.Feelings
import app.sabr.core.touch.Pulse
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.design.rememberFeeling
import app.sabr.ui.feed.Signs
import app.sabr.ui.screens.keepingMarks

/** The letters the Qur'an is written in here: Amiri Quran, made for exactly this text. */
val QuranLetters = FontFamily(Font(R.font.amiri_quran))

/** The Arabic of an ayah. Its signs stand high above and far below the letters, so its lines need room. */
fun quranStyle(sizeSp: Int): TextStyle = TextStyle(
    fontFamily = QuranLetters,
    fontSize = sizeSp.sp,
    lineHeight = (sizeSp * LINE).sp,
    textDirection = TextDirection.Rtl,
    textAlign = TextAlign.Start,
    localeList = LocaleList("ar"),
)

/** The sura's name as the user knows it: in Arabic letters, or in Latin ones. */
@Composable
fun Sura.name(): String = if (isLatin()) latin else arabic

/** Whether the app speaks a language with Latin letters now. */
@Composable
fun isLatin(): Boolean = stringResource(R.string.content_language) == "en"

/** Such as "Al-Baqara 2:255". */
@Composable
fun placeOf(quran: Quran, ayah: Int): String =
    stringResource(R.string.quran_place, quran.sura(ayah).name(), quran.reference(ayah))

/** A translation as it was published. The numbers of its notes stand back, so that they do not disturb. */
@Composable
fun withQuietNotes(text: String): AnnotatedString {
    val quiet = SpanStyle(color = LocalWindowColors.current.inkSoft, fontSize = NOTE_SIZE.em)
    return remember(text, quiet) {
        AnnotatedString(
            text,
            NOTE.findAll(text).map {
                AnnotatedString.Range(quiet, it.range.first, it.range.last + 1)
            }.toList(),
        )
    }
}

/** For the few words on Home, where the notes cannot be opened. */
fun String.withoutNotes(): String = replace(NOTE, "")

private val NOTE = Regex("""\[\d+]""")

@Composable
fun Waiting() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    CircularProgressIndicator(color = LocalWindowColors.current.ink, trackColor = LocalWindowColors.current.groove)
}

@Composable
fun RoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    feeling: List<Pulse> = Feelings.tap,
) {
    val feedback = rememberFeeling(feeling)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button) {
                feedback()
                onClick()
            },
    ) { Icon(icon, contentDescription = label, modifier = Modifier.size(24.dp)) }
}

/** Keeps something for later, or lets it go again. */
@Composable
fun KeepButton(isKept: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) = RoundButton(
    icon = if (isKept) Signs.kept else Signs.keep,
    label = stringResource(if (isKept) R.string.keep_undo else R.string.keep),
    onClick = onToggle,
    modifier = modifier,
    feeling = if (isKept) Feelings.letGo else Feelings.kept,
)

/** An ayah in a list: where it is, how it begins, and what it means. */
@Composable
fun AyahRow(quran: Quran, ayah: Int, meaning: String?, onOpen: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = Spacing.lg, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(placeOf(quran, ayah), style = MaterialTheme.typography.titleMedium)
        Text(
            quran.beginning(ayah).keepingMarks(),
            style = quranStyle(LIST_SIZE),
            modifier = Modifier.fillMaxWidth(),
        )
        meaning?.let {
            Text(
                withQuietNotes(it.beginning(MEANING_LETTERS)),
                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                color = LocalWindowColors.current.inkSoft,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Arabic with its vowel signs needs more room between the lines than other words of the app. */
@Composable
fun TextStyle.forHadith(): TextStyle = if (isLatin()) this else copy(lineHeight = lineHeight * ROOMY)

/** Where a hadith stands and how sound it is, such as "Narrated by Muslim (Authentic)". */
@Composable
fun sourceOf(hadith: Hadith): String = hadith.sourceIn(LocalContext.current)

fun Hadith.sourceIn(context: Context): String =
    context.getString(R.string.hadith_source, source.trimEnd('.', '۔'), grade.trimEnd('.', '۔'))

@Composable
fun HadithRow(hadith: Hadith, onOpen: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = Spacing.lg, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            hadith.text.beginning(HADITH_LETTERS),
            style = MaterialTheme.typography.bodyLarge.forHadith(),
        )
        Text(
            sourceOf(hadith),
            style = MaterialTheme.typography.labelMedium,
            color = LocalWindowColors.current.inkSoft,
        )
    }
}

private const val NOTE_SIZE = 0.62f

/** What the font was drawn for. Any closer, and a sign where to pause hangs below a word of the line above. */
private const val LINE = 2.45f
private const val ROOMY = 1.3f
private const val LIST_SIZE = 23
private const val MEANING_LETTERS = 130
private const val HADITH_LETTERS = 260
