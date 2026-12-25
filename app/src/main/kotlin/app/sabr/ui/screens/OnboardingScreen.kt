package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sabr.R
import app.sabr.core.practice.Hope
import app.sabr.core.prayer.City
import app.sabr.core.prayer.PrayerCalculator
import app.sabr.core.prayer.PrayerSettings
import app.sabr.core.touch.Feelings
import app.sabr.core.window.Subject
import app.sabr.prayer.PrayerStore
import app.sabr.prayer.clock
import app.sabr.prayer.label
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.rememberFeeling
import app.sabr.ui.window.LocalWindowStage
import app.sabr.ui.window.StageSpace
import app.sabr.ui.window.sculpted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone

/** The steps of the welcome. It invites, and asks for no permission: whatever needs one waits in the settings. */
private enum class Welcome { HELLO, HOPES, CITY, FIRST_DAY }

/** What the welcome needs from the rest of Sabr. */
class WelcomeActions(val prayers: PrayerStore, val onDone: (Set<Hope>) -> Unit)

@Composable
fun OnboardingScreen(actions: WelcomeActions, startAt: Int = 0) {
    var step by rememberSaveable { mutableIntStateOf(startAt) }
    var names by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var isPickingCity by rememberSaveable { mutableStateOf(false) }
    val hopes = names.mapTo(LinkedHashSet(), Hope::valueOf)
    val steps = Welcome.entries.filter { it != Welcome.CITY || Hope.PRAYER in hopes || startAt > 0 }
    val shown = steps[step.coerceAtMost(steps.lastIndex)]
    val onBack = { step = (step - 1).coerceAtLeast(0) }
    ShowInWindow(shown.takeUnless { isPickingCity })
    if (isPickingCity) {
        CityScreen(actions.prayers, onPick = {
            actions.prayers.save(PrayerSettings(it))
            isPickingCity = false
        }, onBack = { isPickingCity = false })
        return
    }
    BackHandler(enabled = step > 0, onBack = onBack)
    AnimatedContent(shown, transitionSpec = { stepTransition() }, label = "welcome") { now ->
        val place = steps.indexOf(now)
        val next = { step++ }
        when (now) {
            Welcome.HELLO -> StepPage(place, steps.size, null, R.string.welcome_begin, { next() }) { Hello() }
            Welcome.HOPES -> StepPage(place, steps.size, onBack, R.string.setup_continue, { next() }) {
                Hopes(hopes) { names = it.map(Hope::name) }
            }
            Welcome.CITY -> StepPage(place, steps.size, onBack, R.string.setup_continue, { next() }) {
                FirstCity(actions.prayers) { isPickingCity = true }
            }
            Welcome.FIRST_DAY -> StepPage(
                place,
                steps.size,
                onBack,
                R.string.welcome_start,
                { actions.onDone(hopes) },
                TestTags.WELCOME_DONE,
            ) { FirstDay() }
        }
    }
}

/** The name of Sabr greets, then the places the user hopes for, and at the end the first day. */
@Composable
private fun ShowInWindow(step: Welcome?) {
    val stage = LocalWindowStage.current
    val first = sculpted(1)
    val hasRoom = hasRoomForStage()
    SideEffect {
        stage.greeting = when (step) {
            Welcome.HELLO -> Subject.Word
            Welcome.FIRST_DAY -> Subject.Number(first)
            Welcome.HOPES, Welcome.CITY -> if (hasRoom) Subject.Places else Subject.Nothing
            null -> Subject.Nothing
        }
    }
}

@Composable
private fun Hello() {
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
    StepHeading(R.string.home_greeting, R.string.welcome_intro)
    Text(
        stringResource(R.string.welcome_touch),
        style = MaterialTheme.typography.bodyMedium,
        color = LocalWindowColors.current.inkSoft,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
    )
}

/** Turns the window to the place in Sabr that belongs to what was touched last. */
@Composable
private fun TurnTo(tab: Tab) {
    val stage = LocalWindowStage.current
    val page by animateFloatAsState(tab.ordinal.toFloat(), spring(stiffness = Spring.StiffnessLow), label = "hope")
    SideEffect { stage.greetingPage = page }
}

@Composable
private fun Hopes(chosen: Set<Hope>, onChange: (Set<Hope>) -> Unit) {
    val stage = LocalWindowStage.current
    var last by rememberSaveable { mutableStateOf(Hope.PRAYER) }
    TurnTo(last.place())
    StageOverChoices(HOPES_HEIGHT)
    StepHeading(R.string.welcome_wishes, R.string.welcome_wishes_detail)
    Hope.entries.forEach { hope ->
        SwitchRow(
            title = stringResource(hope.title()),
            detail = stringResource(hope.detail()),
            checked = hope in chosen,
            onCheckedChange = {
                last = hope
                if (it) stage.nudges++
                onChange(if (it) chosen + hope else chosen - hope)
            },
        )
    }
}

/** The big cities around the user, one tap away. Nothing has to be allowed and nothing has to be typed. */
@Composable
private fun FirstCity(prayers: PrayerStore, onOther: () -> Unit) {
    val stage = LocalWindowStage.current
    val settings by prayers.settings.collectAsStateWithLifecycle()
    val around by produceState(emptyList<City>()) {
        value = withContext(Dispatchers.IO) { prayers.cities.inTimeZone(TimeZone.getDefault().id, CITIES) }
    }
    val own = settings?.city
    TurnTo(Tab.PRAYER)
    StageOverChoices(CITY_HEIGHT)
    StepHeading(R.string.welcome_city, R.string.welcome_city_detail)
    (listOfNotNull(own) + around.filter { it.name != own?.name }).take(CITIES).forEach { city ->
        val isOwn = city == own
        SettingRow(
            title = city.name,
            detail = settings?.takeIf { isOwn }?.let { nextPrayer(it) } ?: city.country(),
            onClick = {
                prayers.save(PrayerSettings(city))
                stage.nudges++
            },
            modifier = Modifier.semantics { selected = isOwn },
            trailing = { if (isOwn) RowIcon(Icons.Filled.Check) },
        )
    }
    SettingRow(stringResource(R.string.welcome_city_other), "", onClick = onOther, trailing = { Chevron() })
}

/** What the choice of a city is good for, seen at once. */
@Composable
private fun nextPrayer(settings: PrayerSettings): String? {
    val next = PrayerCalculator(settings).next(Instant.now(), ZoneId.systemDefault()) ?: return null
    return "${stringResource(next.label())}  ${LocalContext.current.clock(next.moment)}"
}

@Composable
private fun FirstDay() {
    val stage = LocalWindowStage.current
    LaunchedEffect(stage) { stage.spins++ }
    StageSpace(above = stepTop(), share = DAY_SHARE)
    StepHeading(R.string.welcome_first_day, R.string.welcome_first_day_detail)
    FactRow(Icons.Filled.Settings, stringResource(R.string.welcome_gear))
}

/** The place in Sabr where a hope is at home. */
private fun Hope.place(): Tab = when (this) {
    Hope.PRAYER -> Tab.PRAYER
    Hope.QURAN -> Tab.QURAN
    Hope.DHIKR -> Tab.HEART
}

private fun Hope.title(): Int = when (this) {
    Hope.PRAYER -> R.string.wish_prayer
    Hope.QURAN -> R.string.wish_quran
    Hope.DHIKR -> R.string.wish_dhikr
}

private fun Hope.detail(): Int = when (this) {
    Hope.PRAYER -> R.string.wish_prayer_detail
    Hope.QURAN -> R.string.wish_quran_detail
    Hope.DHIKR -> R.string.wish_dhikr_detail
}

private const val HELLO_SHARE = 0.58f
private const val DAY_SHARE = 0.54f
private const val HOPES_HEIGHT = 530f
private const val CITY_HEIGHT = 560f
private const val CITIES = 3
private const val TOUCH = 1.2f
