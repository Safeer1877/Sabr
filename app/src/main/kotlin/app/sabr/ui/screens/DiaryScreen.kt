package app.sabr.ui.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.core.journey.DayPart
import app.sabr.core.journey.Entry
import app.sabr.core.journey.Journey
import app.sabr.core.journey.Mood
import app.sabr.core.journey.Pattern
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.drawBall
import app.sabr.ui.design.fieldColors
import app.sabr.ui.design.rememberTapFeedback
import app.sabr.ui.window.LocalWindowStage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class DiaryActions(
    val onWrite: (Entry) -> Unit,
    val onRemove: (Entry) -> Unit,
    val onIntention: (String) -> Unit,
    val onLock: (Boolean) -> Unit,
    val onErase: () -> Unit,
    val onBack: () -> Unit,
)

/** The user's private diary. It can stay behind the phone's own lock, and never shows in screenshots. */
@Composable
fun DiaryScreen(journey: Journey, actions: DiaryActions) {
    var isOpen by remember { mutableStateOf(!journey.isLocked) }
    BackHandler(onBack = actions.onBack)
    KeepOutOfPictures()
    if (journey.isLocked && !isOpen) {
        LockedDiary(onOpen = { isOpen = true }, onBack = actions.onBack)
    } else {
        OpenDiary(journey, actions)
    }
}

@Composable
private fun LockedDiary(onOpen: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val unlock = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) onOpen()
    }
    val title = stringResource(R.string.diary_title)
    // A phone whose lock was taken away has nothing to ask for, and must not shut the user out for good.
    val ask = { context.unlockIntent(title)?.let(unlock::launch) ?: onOpen() }
    LaunchedEffect(Unit) { ask() }
    ScreenColumn {
        ScreenHeader(title, onBack)
        Paragraph(stringResource(R.string.diary_locked))
        PrimaryButton(stringResource(R.string.diary_unlock), ask, wide)
    }
}

@Suppress("DEPRECATION") // The newer way needs Android 11 or another library, and this one works on every phone.
private fun Context.unlockIntent(title: String): Intent? =
    getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent(title, null)

@Composable
private fun OpenDiary(journey: Journey, actions: DiaryActions) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    var editing by rememberSaveable { mutableLongStateOf(0L) }
    val shownEntry = journey.entries.firstOrNull { it.at.toEpochMilli() == editing }
    var shownCount by rememberSaveable { mutableIntStateOf(FIRST_PAGES) }
    ScreenColumn {
        ScreenHeader(stringResource(R.string.diary_title), actions.onBack)
        WritingPage(shownEntry, prompt(today), onDone = { editing = 0L }, actions = actions)
        journey.memory(today, zone)?.let { memory ->
            SectionTitle(stringResource(R.string.diary_memory))
            Page(memory, zone, onClick = null)
        }
        if (journey.entries.isNotEmpty()) {
            SectionTitle(stringResource(R.string.diary_sky))
            MonthOfLight(journey, today, zone)
            SectionTitle(stringResource(R.string.diary_earlier))
            journey.entries.asReversed().take(shownCount).forEach { entry ->
                Page(entry, zone, onClick = { editing = entry.at.toEpochMilli() })
            }
            if (journey.entries.size > shownCount) {
                QuietButton(stringResource(R.string.diary_more), { shownCount += FIRST_PAGES }, beside)
            }
        }
        Intention(journey.intention, actions.onIntention)
        if (journey.overcame > 0) {
            SectionTitle(stringResource(R.string.journey_wins_title))
            Paragraph(pluralStringResource(R.plurals.journey_overcame, journey.overcame, journey.overcame))
        }
        PatternSection(journey.pattern(zone))
        DiaryPrivacy(journey.isLocked, actions)
    }
}

/** One question, five lights and a few lines. That is a whole day. */
@Composable
private fun WritingPage(entry: Entry?, prompt: String, onDone: () -> Unit, actions: DiaryActions) {
    val stage = LocalWindowStage.current
    val key = entry?.at?.toEpochMilli()
    var mood by rememberSaveable(key) { mutableStateOf(entry?.mood) }
    var text by rememberSaveable(key) { mutableStateOf(entry?.text.orEmpty()) }
    var isRemoving by remember(key) { mutableStateOf(false) }
    Text(
        stringResource(R.string.diary_mood),
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center,
        modifier = wide,
    )
    MoodRow(mood) { mood = it }
    TextField(
        value = text,
        onValueChange = { text = it.take(Journey.MAX_ENTRY) },
        placeholder = { Text(prompt) },
        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        minLines = 3,
        shape = MaterialTheme.shapes.medium,
        colors = fieldColors(),
        modifier = wide.testTag(TestTags.DIARY_TEXT),
    )
    PrimaryButton(
        text = stringResource(R.string.diary_keep),
        onClick = {
            actions.onWrite(Entry(entry?.at ?: Instant.now(), mood ?: Mood.CALM, text))
            stage.nudges++
            mood = null
            text = ""
            onDone()
        },
        enabled = mood != null || text.isNotBlank(),
        modifier = wide.testTag(TestTags.DIARY_SAVE),
    )
    if (entry != null) {
        Row(beside) {
            QuietButton(stringResource(R.string.cancel), onDone)
            QuietButton(
                stringResource(R.string.diary_remove),
                { isRemoving = true },
                color = LocalWindowColors.current.alarm,
            )
        }
    }
    if (entry != null && isRemoving) {
        SureDialog(
            title = stringResource(R.string.diary_remove_title),
            detail = stringResource(R.string.diary_remove_detail),
            confirm = stringResource(R.string.diary_remove),
            onDismiss = { isRemoving = false },
        ) {
            actions.onRemove(entry)
            onDone()
        }
    }
}

/** Five lights from hardly a glow to full. They say more than faces, and nobody has to smile. */
@Composable
private fun MoodRow(chosen: Mood?, onChoose: (Mood) -> Unit) {
    val colors = LocalWindowColors.current
    val feedback = rememberTapFeedback()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
    ) {
        Mood.entries.forEach { mood ->
            val isChosen = mood == chosen
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.medium)
                    .selectable(isChosen, role = Role.RadioButton) {
                        feedback()
                        onChoose(mood)
                    }
                    .padding(vertical = Spacing.sm),
            ) {
                Canvas(Modifier.size(56.dp)) {
                    val radius = size.minDimension * if (isChosen) CHOSEN_RADIUS else RESTING_RADIUS
                    drawBall(center, radius, mood.light, colors)
                }
                Text(
                    stringResource(mood.label()),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isChosen) colors.ink else colors.inkSoft,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The last five weeks as a small sky: every day with a page is a light, as bright as the day was. */
@Composable
private fun MonthOfLight(journey: Journey, today: LocalDate, zone: ZoneId) {
    val colors = LocalWindowColors.current
    val days = journey.entries.associateBy({ it.at.atZone(zone).toLocalDate() }, Entry::mood)
    val written = (0 until SKY_DAYS).count { today.minusDays(it.toLong()) in days }
    val description = pluralStringResource(R.plurals.diary_sky_days, written, written)
    Canvas(
        wide
            .height(148.dp)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        val columns = size.width / DAYS_PER_WEEK
        val rows = size.height / SKY_WEEKS
        repeat(SKY_DAYS) { index ->
            val mood = days[today.minusDays((SKY_DAYS - 1 - index).toLong())]
            val x = (index % DAYS_PER_WEEK + HALF) * columns
            val place =
                Offset(
                    if (layoutDirection == LayoutDirection.Rtl) size.width - x else x,
                    (index / DAYS_PER_WEEK + HALF) * rows,
                )
            if (mood == null) {
                drawCircle(colors.inkSoft.copy(alpha = 0.3f), 2.dp.toPx(), place)
            } else {
                drawBall(place, 6.dp.toPx(), mood.light, colors)
            }
        }
    }
}

@Composable
private fun Page(entry: Entry, zone: ZoneId, onClick: (() -> Unit)?) {
    val colors = LocalWindowColors.current
    val written = entry.at.atZone(zone)
    val day = written.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
    val open = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(open)
            .padding(horizontal = Spacing.lg, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Canvas(Modifier.size(28.dp)) { drawBall(center, 8.dp.toPx(), entry.mood.light, colors) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                "$day, " + stringResource(entry.mood.label()),
                style = MaterialTheme.typography.labelLarge,
                color = colors.inkSoft,
            )
            if (entry.text.isNotEmpty()) {
                Text(
                    entry.text,
                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                )
            }
        }
    }
}

/** The reason to begin at all. A hard moment shows it again. */
@Composable
private fun Intention(saved: String, onSave: (String) -> Unit) {
    var intention by rememberSaveable(saved) { mutableStateOf(saved) }
    SectionTitle(stringResource(R.string.journey_intention))
    Paragraph(stringResource(R.string.journey_intro))
    TextField(
        value = intention,
        onValueChange = { intention = it.take(Journey.MAX_INTENTION) },
        // The user may write in another language than the app speaks.
        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        minLines = 2,
        shape = MaterialTheme.shapes.medium,
        colors = fieldColors(),
        modifier = wide,
    )
    if (intention.trim() != saved) PrimaryButton(stringResource(R.string.save), { onSave(intention) }, wide)
}

@Composable
private fun PatternSection(pattern: Pattern) {
    if (pattern.dayPart == null && pattern.trigger == null) return
    SectionTitle(stringResource(R.string.journey_pattern_title))
    pattern.dayPart?.let { Paragraph(stringResource(R.string.journey_pattern_time, stringResource(it.label()))) }
    pattern.trigger?.let { Paragraph(stringResource(R.string.journey_pattern_trigger, stringResource(it.label()))) }
}

@Composable
private fun DiaryPrivacy(isLocked: Boolean, actions: DiaryActions) {
    val context = LocalContext.current
    var isErasing by remember { mutableStateOf(false) }
    val hasLock = remember { context.getSystemService(KeyguardManager::class.java).isDeviceSecure }
    SectionTitle(stringResource(R.string.about_privacy))
    Paragraph(stringResource(R.string.journey_privacy))
    SwitchRow(
        title = stringResource(R.string.diary_lock),
        detail = stringResource(if (hasLock) R.string.diary_lock_detail else R.string.diary_lock_none),
        checked = isLocked,
        enabled = hasLock,
        onCheckedChange = actions.onLock,
    )
    QuietButton(
        stringResource(R.string.journey_erase),
        { isErasing = true },
        beside,
        color = LocalWindowColors.current.alarm,
    )
    if (isErasing) {
        SureDialog(
            title = stringResource(R.string.diary_erase_title),
            detail = stringResource(R.string.diary_erase_detail),
            confirm = stringResource(R.string.diary_erase_yes),
            onDismiss = { isErasing = false },
            onConfirm = actions.onErase,
        )
    }
}

/** Asks before something is gone for good. Keeping it is the easier choice. */
@Composable
internal fun SureDialog(title: String, detail: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) =
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(title) },
        text = { Text(detail) },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.diary_erase_no)) } },
        dismissButton = {
            TextButton({
                onDismiss()
                onConfirm()
            }) { Text(confirm, color = LocalWindowColors.current.alarm) }
        },
    )

/** Keeps this page out of screenshots and out of the list of recent apps. */
@Composable
internal fun KeepOutOfPictures() {
    val window = LocalContext.current.findActivity()?.window ?: return
    DisposableEffect(window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

/** Another small question every day, so the page is never quite empty. */
@Composable
private fun prompt(day: LocalDate): String {
    val prompts = listOf(
        R.string.diary_prompt_1,
        R.string.diary_prompt_2,
        R.string.diary_prompt_3,
        R.string.diary_prompt_4,
        R.string.diary_prompt_5,
        R.string.diary_prompt_6,
        R.string.diary_prompt_7,
    )
    return stringResource(prompts[day.toEpochDay().mod(prompts.size)])
}

private val Mood.light: Float get() = ordinal / (Mood.entries.size - 1f)

private fun Mood.label(): Int = when (this) {
    Mood.HEAVY -> R.string.mood_heavy
    Mood.LOW -> R.string.mood_low
    Mood.CALM -> R.string.mood_calm
    Mood.GOOD -> R.string.mood_good
    Mood.LIGHT -> R.string.mood_light
}

private fun DayPart.label(): Int = when (this) {
    DayPart.LATE_NIGHT -> R.string.part_late_night
    DayPart.MORNING -> R.string.part_morning
    DayPart.AFTERNOON -> R.string.part_afternoon
    DayPart.EVENING -> R.string.part_evening
}

private val beside = Modifier.padding(horizontal = Spacing.lg)
private val wide = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)
private const val FIRST_PAGES = 20
private const val DAYS_PER_WEEK = 7
private const val SKY_WEEKS = 5
private const val SKY_DAYS = DAYS_PER_WEEK * SKY_WEEKS
private const val HALF = 0.5f
private const val CHOSEN_RADIUS = 0.36f
private const val RESTING_RADIUS = 0.25f
