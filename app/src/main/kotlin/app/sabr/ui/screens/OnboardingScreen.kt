package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sabr.R
import app.sabr.core.cooldown.Cooldown
import app.sabr.core.prayer.PrayerSettings
import app.sabr.core.protection.Beginning
import app.sabr.core.protection.Hope
import app.sabr.core.reminder.DailyReminder
import app.sabr.core.touch.Feelings
import app.sabr.core.window.Subject
import app.sabr.prayer.PrayerStore
import app.sabr.reminder.ReminderStore
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.drawBall
import app.sabr.ui.design.edgeFade
import app.sabr.ui.design.rememberFeeling
import app.sabr.ui.reading.RoundButton
import app.sabr.ui.window.FollowPage
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.safeTop
import app.sabr.ui.window.sculpted

/** The steps of the welcome. Each asks for one thing, and what is asked for is set up at once. */
private enum class Welcome { HELLO, WISHES, WAIT, REMINDERS, TURN_ON }

/** What the welcome needs from the rest of Sabr. */
class WelcomeActions(
    val prayers: PrayerStore,
    val reminders: ReminderStore,
    /** Asks Android for the filter, and then sets up what was wished for. */
    val onTurnOn: (Beginning) -> Unit,
)

@Composable
fun OnboardingScreen(wasDeclined: Boolean, actions: WelcomeActions, startAt: Int = 0) {
    var step by rememberSaveable { mutableIntStateOf(startAt) }
    var wishes by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var minutes by rememberSaveable { mutableIntStateOf(Cooldown.MINIMUM_MINUTES) }
    var isPickingCity by rememberSaveable { mutableStateOf(false) }
    val beginning = Beginning(wishes.mapTo(LinkedHashSet(), Hope::valueOf), minutes)
    val steps = Welcome.entries.filter {
        it != Welcome.REMINDERS || Hope.PRAYER in beginning.wishes || Hope.QURAN in beginning.wishes || startAt > 0
    }
    val shown = steps[step.coerceAtMost(steps.lastIndex)]
    val onBack = { step = (step - 1).coerceAtLeast(0) }
    ShowInWindow(if (isPickingCity) Welcome.REMINDERS else shown, minutes)
    if (isPickingCity) {
        CityScreen(actions.prayers, onPick = {
            actions.prayers.save(PrayerSettings(it, remind = true))
            isPickingCity = false
        }, onBack = { isPickingCity = false })
        return
    }
    BackHandler(enabled = step > 0, onBack = onBack)
    AnimatedContent(shown, transitionSpec = { stepTransition() }, label = "welcome") { now ->
        val place = steps.indexOf(now)
        when (now) {
            Welcome.HELLO -> StepPage(place, steps.size, null, R.string.welcome_begin, { step++ }) { Hello() }
            Welcome.WISHES -> StepPage(place, steps.size, onBack, R.string.setup_continue, { step++ }) {
                Wishes(beginning.wishes) { wishes = it.map(Hope::name) }
            }
            Welcome.WAIT -> StepPage(place, steps.size, onBack, R.string.setup_continue, { step++ }) {
                Wait(minutes) { minutes = it }
            }
            Welcome.REMINDERS -> StepPage(place, steps.size, onBack, R.string.setup_continue, { step++ }) {
                FirstReminders(actions, onCity = { isPickingCity = true })
            }
            Welcome.TURN_ON -> StepPage(
                place,
                steps.size,
                onBack,
                R.string.welcome_turn_on,
                { actions.onTurnOn(beginning) },
                TestTags.ONBOARDING_TURN_ON,
            ) { TurnOn(wasDeclined) }
        }
    }
}

/** The name of Sabr greets, and the time of the wait can be seen while it is chosen. */
@Composable
private fun ShowInWindow(step: Welcome, minutes: Int) {
    val stage = LocalWindowStage.current
    val digits = sculpted(minutes)
    val hasRoom = hasRoomForWishes()
    val isArches = stage.isGreetingArches
    SideEffect {
        stage.greeting = when (step) {
            Welcome.HELLO -> Subject.Word
            Welcome.WAIT -> Subject.Number(digits)
            Welcome.WISHES -> when {
                !hasRoom -> Subject.Nothing
                isArches -> Subject.Arches
                else -> Subject.Places
            }
            // Both are pages to read, with nothing in the window behind their words.
            Welcome.REMINDERS, Welcome.TURN_ON -> Subject.Nothing
        }
    }
}

/** One step: where the user is, what it is about, and the one button that leads on, always in reach. */
@Composable
fun StepPage(
    place: Int,
    count: Int,
    onBack: (() -> Unit)?,
    button: Int,
    onNext: () -> Unit,
    buttonTag: String = "",
    extra: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(Modifier.fillMaxWidth().height(STEP_HEADER.dp), contentAlignment = Alignment.Center) {
            StepLights(place, count)
            if (onBack != null) {
                RoundButton(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    stringResource(R.string.back),
                    onBack,
                    Modifier.align(Alignment.CenterStart).padding(start = Spacing.xs),
                )
            }
        }
        val scroll = rememberScrollState()
        FollowPage(scroll)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .edgeFade(top = 8.dp, bottom = 24.dp)
                .verticalScroll(scroll)
                .padding(bottom = Spacing.md),
            content = content,
        )
        PrimaryButton(
            stringResource(button),
            onNext,
            Modifier
                .testTag(buttonTag)
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = if (extra == null) Spacing.lg else Spacing.xs),
        )
        extra?.invoke()
    }
}

/** A light for every step. The ones that are done stay lit. */
@Composable
private fun StepLights(place: Int, count: Int) {
    val colors = LocalWindowColors.current
    val spoken = stringResource(R.string.welcome_step, place + 1, count)
    Row(
        Modifier.semantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val lit by animateFloatAsState(if (index <= place) 1f else 0f, label = "light")
            Canvas(Modifier.size(20.dp)) {
                val here = if (index == place) 1f else SMALLER
                drawCircle(colors.ink.copy(alpha = FAINT), radius = 3.dp.toPx())
                if (lit > 0f) drawBall(center, 5.dp.toPx() * here * lit, lit, colors)
            }
        }
    }
}

@Composable
private fun ColumnScope.Heading(title: Int, detail: Int) {
    UnderStage(stringResource(title), stringResource(detail), Modifier.padding(bottom = Spacing.md))
}

@Composable
private fun ColumnScope.Hello() {
    val stage = LocalWindowStage.current
    val density = LocalDensity.current.density
    val top = stepTop()
    val feedback = rememberFeeling(Feelings.drop(TOUCH))
    Box(
        Modifier.pointerInput(top) {
            detectTapGestures { finger ->
                feedback()
                stage.drop(finger.x / density, finger.y / density + top.value, TOUCH)
            }
        },
    ) { StageSpace(above = top, share = HELLO_SHARE) }
    Heading(R.string.onboarding_title, R.string.welcome_intro)
    Text(
        stringResource(R.string.welcome_touch),
        style = MaterialTheme.typography.bodyMedium,
        color = LocalWindowColors.current.inkSoft,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
    )
}

@Composable
private fun ColumnScope.Wishes(chosen: Set<Hope>, onChange: (Set<Hope>) -> Unit) {
    val stage = LocalWindowStage.current
    var last by rememberSaveable { mutableStateOf(Hope.PICTURES) }
    val place = last.place()
    val page by animateFloatAsState(
        (place ?: Tab.HOME).ordinal.toFloat(),
        spring(stiffness = Spring.StiffnessLow),
        label = "hope",
    )
    SideEffect {
        stage.greetingPage = page
        stage.isGreetingArches = place == null
        stage.greetingLayers = arches(chosen)
    }
    if (hasRoomForWishes()) {
        val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp().value }
        // As much as the four hopes and the button leave over, and below the lights of the steps.
        val share = (1 - WISHES_HEIGHT / height).coerceIn(WISHES_SHARE, WISHES_MOST)
        StageSpace(above = stepTop(), share = share, top = safeTop() + LIGHTS.dp)
    } else {
        Spacer(Modifier.height(Spacing.xl))
    }
    Heading(R.string.welcome_wishes, R.string.welcome_wishes_detail)
    Hope.entries.forEach { wish ->
        SwitchRow(
            title = stringResource(wish.title()),
            detail = stringResource(wish.detail()),
            checked = wish in chosen,
            onCheckedChange = {
                last = wish
                if (it) stage.nudges++
                onChange(if (it) chosen + wish else chosen - wish)
            },
        )
    }
}

@Composable
private fun ColumnScope.Wait(minutes: Int, onChange: (Int) -> Unit) {
    StageSpace(above = stepTop(), share = WAIT_SHARE)
    Heading(R.string.welcome_wait, R.string.welcome_wait_detail)
    WaitChoice(minutes, Alignment.CenterHorizontally, onChange)
}

@Composable
private fun ColumnScope.FirstReminders(actions: WelcomeActions, onCity: () -> Unit) {
    val prayer by actions.prayers.settings.collectAsStateWithLifecycle()
    val reminders by actions.reminders.settings.collectAsStateWithLifecycle()
    Spacer(Modifier.height(Spacing.xl))
    Heading(R.string.welcome_reminders, R.string.welcome_reminders_detail)
    val city = prayer
    SwitchRow(
        title = stringResource(R.string.reminders_prayers),
        detail = city?.city?.name ?: stringResource(R.string.prayer_choose_city),
        checked = city?.remind == true,
        onCheckedChange = { if (city == null) onCity() else actions.prayers.save(city.copy(remind = it)) },
    )
    val moment = reminders.daily[DailyReminder.MOMENT]
    val change = { minute: Int? ->
        val others = reminders.daily - DailyReminder.MOMENT
        actions.reminders.save(
            reminders.copy(daily = if (minute == null) others else others + (DailyReminder.MOMENT to minute)),
        )
    }
    SwitchRow(
        title = stringResource(R.string.moment_title),
        detail = stringResource(R.string.reminders_moment_detail),
        checked = moment != null,
        onCheckedChange = { change(if (it) DailyReminder.MOMENT.usualMinute else null) },
    )
    if (moment != null) TimeRow(stringResource(R.string.reminders_time), moment) { change(it) }
}

@Composable
private fun ColumnScope.TurnOn(wasDeclined: Boolean) {
    Spacer(Modifier.height(Spacing.md))
    Heading(R.string.welcome_ready, R.string.welcome_ready_detail)
    PhoneSketch(Sketch.Question(stringResource(android.R.string.ok)))
    FactRow(ImageVector.vectorResource(R.drawable.ic_key), stringResource(R.string.welcome_key))
    FactRow(Icons.Filled.Info, stringResource(R.string.welcome_limits))
    FactRow(Icons.Filled.Favorite, stringResource(R.string.welcome_control))
    AnimatedVisibility(visible = wasDeclined, enter = fadeIn() + expandVertically()) {
        Notice(stringResource(R.string.onboarding_vpn_declined))
    }
}

/** How far below the top of the screen the content of a step begins. */
@Composable
internal fun stepTop(): Dp = safeTop() + STEP_HEADER.dp

private fun AnimatedContentTransitionScope<Welcome>.stepTransition(): ContentTransform {
    val way = if (targetState > initialState) {
        AnimatedContentTransitionScope.SlideDirection.Start
    } else {
        AnimatedContentTransitionScope.SlideDirection.End
    }
    return (fadeIn() + slideIntoContainer(way, initialOffset = { it / PART })).togetherWith(
        fadeOut() + slideOutOfContainer(way, targetOffset = { it / PART }),
    )
}

/** On a small phone the four hopes need the whole page. */
@Composable
private fun hasRoomForWishes(): Boolean = with(LocalDensity.current) {
    LocalWindowInfo.current.containerSize.height.toDp().value >= ROOMY
}

/** The websites are guarded in any case; the other arches light up with the hopes, as they do on the page of the guard. */
private fun arches(chosen: Set<Hope>): List<Boolean> {
    val eyes = Hope.PICTURES in chosen
    return listOf(true, eyes, Hope.SCROLLING in chosen, eyes, false, false)
}

/** The place in Sabr where a hope is at home. The guard has no place of its own, only its arches. */
private fun Hope.place(): Tab? = when (this) {
    Hope.PICTURES, Hope.SCROLLING -> null
    Hope.PRAYER -> Tab.PRAYER
    Hope.QURAN -> Tab.QURAN
}

private fun Hope.title(): Int = when (this) {
    Hope.PICTURES -> R.string.wish_pictures
    Hope.SCROLLING -> R.string.wish_scrolling
    Hope.PRAYER -> R.string.wish_prayer
    Hope.QURAN -> R.string.wish_quran
}

private fun Hope.detail(): Int = when (this) {
    Hope.PICTURES -> R.string.wish_pictures_detail
    Hope.SCROLLING -> R.string.wish_scrolling_detail
    Hope.PRAYER -> R.string.wish_prayer_detail
    Hope.QURAN -> R.string.wish_quran_detail
}

private const val STEP_HEADER = 56
private const val HELLO_SHARE = 0.58f
private const val WISHES_SHARE = 0.3f
private const val WISHES_MOST = 0.38f
private const val WISHES_HEIGHT = 585f
private const val LIGHTS = 20
private const val ROOMY = 780
private const val WAIT_SHARE = 0.5f
private const val TOUCH = 1.2f
private const val PART = 4
private const val SMALLER = 0.7f
private const val FAINT = 0.3f
