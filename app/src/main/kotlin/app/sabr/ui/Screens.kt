package app.sabr.ui

import android.net.VpnService
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sabr.R
import app.sabr.core.guard.NightWindow
import app.sabr.core.journey.Guidance
import app.sabr.core.journey.MomentKind
import app.sabr.core.journey.Suggestion
import app.sabr.core.journey.Trigger
import app.sabr.core.practice.NextStep
import app.sabr.core.practice.Step
import app.sabr.core.prayer.PrayerCalculator
import app.sabr.core.protection.Beginning
import app.sabr.ui.reading.ReadingViewModel
import app.sabr.ui.screens.AdhkarScreen
import app.sabr.ui.screens.AllowlistScreen
import app.sabr.ui.screens.AllyGateScreen
import app.sabr.ui.screens.AllyScreen
import app.sabr.ui.screens.BeadsScreen
import app.sabr.ui.screens.CalmScreen
import app.sabr.ui.screens.CityScreen
import app.sabr.ui.screens.CooldownActions
import app.sabr.ui.screens.CooldownScreen
import app.sabr.ui.screens.CreditsScreen
import app.sabr.ui.screens.DhikrScreen
import app.sabr.ui.screens.DiagnosticsScreen
import app.sabr.ui.screens.DiaryActions
import app.sabr.ui.screens.DiaryScreen
import app.sabr.ui.screens.GuardSetupScreen
import app.sabr.ui.screens.HardenedScreen
import app.sabr.ui.screens.HeartScreen
import app.sabr.ui.screens.HelpAction
import app.sabr.ui.screens.HomeActions
import app.sabr.ui.screens.HomeScreen
import app.sabr.ui.screens.MosqueScreen
import app.sabr.ui.screens.MoveScreen
import app.sabr.ui.screens.OnboardingScreen
import app.sabr.ui.screens.PausedAppsScreen
import app.sabr.ui.screens.PictureAppsScreen
import app.sabr.ui.screens.PrayerScreen
import app.sabr.ui.screens.PrayerSettingsScreen
import app.sabr.ui.screens.ProtectScreen
import app.sabr.ui.screens.ProtectionActions
import app.sabr.ui.screens.ProtectionScreen
import app.sabr.ui.screens.QiblaScreen
import app.sabr.ui.screens.RemindersActions
import app.sabr.ui.screens.RemindersScreen
import app.sabr.ui.screens.RemindersState
import app.sabr.ui.screens.SettingsScreen
import app.sabr.ui.screens.SetupScreen
import app.sabr.ui.screens.StepOfNow
import app.sabr.ui.screens.StrengthScreen
import app.sabr.ui.screens.SuggestionNotice
import app.sabr.ui.screens.Tab
import app.sabr.ui.screens.TawbahScreen
import app.sabr.ui.screens.WelcomeActions
import app.sabr.ui.screens.YearsActions
import app.sabr.ui.screens.YearsScreen
import app.sabr.ui.screens.rememberNeedsUser
import app.sabr.ui.screens.shareText
import java.time.ZoneId

/** [begin] turns protection on. The very first time it also sets up what should stay away. */
internal class Activation(val wasDeclined: Boolean, val begin: (Beginning?) -> Unit)

/** Where the user is. Deeper screens slide in from the side; the calm moments rise gently into view. */
internal enum class Screen(val depth: Int, val isCalm: Boolean = false, val tab: Tab? = null) {
    ONBOARDING(0),
    HOME(TAB, tab = Tab.HOME),
    PRAYER(TAB, tab = Tab.PRAYER),
    QURAN(TAB, tab = Tab.QURAN),
    HADITH(TAB, tab = Tab.HADITH),
    HEART(TAB, tab = Tab.HEART),
    GUARD(SUBPAGE),
    PROTECT(SUBPAGE),
    STRENGTH(DEEPEST),
    COOLDOWN(DEEPEST, isCalm = true),
    CALM(PAGE, isCalm = true),
    SETTINGS(PAGE),
    SETUP(DEEPEST),
    GUARD_SETUP(DEEPEST),
    PAUSED_APPS(DEEPEST),
    PICTURE_APPS(DEEPEST),
    ALLY(DEEPEST),
    ALLY_GATE(DEEPEST),
    PRAYER_SETTINGS(PAGE),
    MOSQUE(SUBPAGE),
    REMINDERS(PAGE),
    QIBLA(PAGE),
    CITY(SUBPAGE),
    TAWBAH(PAGE),
    ADHKAR(PAGE),
    DHIKR(SUBPAGE),
    BEADS(PAGE),
    JOURNEY(PAGE),
    HARDENED(INNERMOST),
    DIAGNOSTICS(SUBPAGE),
    CREDITS(SUBPAGE),
    ALLOWLIST(INNERMOST),
    FIND(PAGE),
    ASK(PAGE),
    FEED(PAGE),
    KEPT(PAGE),
    MOMENT(PAGE, isCalm = true),
    READER(SUBPAGE),
    WAY(PAGE),
    TRANSLATIONS(DEEPEST),
    RECITERS(DEEPEST),
    YEARS(PAGE),
    MOVE(SUBPAGE),
}

private const val TAB = 1
private const val PAGE = 2
private const val SUBPAGE = 3
private const val DEEPEST = 4
private const val INNERMOST = 5
private const val LONGER_WAIT_MINUTES = 15

/** The sura that is read on Fridays. */
private const val KAHF = 18

internal fun SabrUiState.screen(): Screen = when {
    !isOnboarded -> Screen.ONBOARDING
    destination == Destination.COOLDOWN && cooldown == null -> Screen.HOME
    // Whoever never turned protection on is led through it first.
    destination == Destination.GUARD && !settings.hasBegun -> Screen.PROTECT
    !hasCity && destination in NEEDS_CITY -> Screen.PRAYER
    else -> Screen.valueOf(destination.name)
}

private val NEEDS_CITY = setOf(Destination.QIBLA, Destination.PRAYER_SETTINGS, Destination.MOSQUE)

/** One of the five places, with its own [scroll]. */
@Composable
internal fun Place(
    tab: Tab,
    state: SabrUiState,
    viewModel: MainViewModel,
    day: PrayerDay,
    scroll: ScrollState,
    companion: CompanionViewModel = viewModel(),
    reading: ReadingViewModel = viewModel(),
) {
    val go = viewModel::navigate
    when (tab) {
        Tab.HOME -> HomeScreen(
            practice = companion.practice.collectAsStateWithLifecycle().value,
            needsUser = rememberNeedsUser(state),
            words = rememberWordsOfToday(reading),
            step = rememberNextStep(day, companion),
            actions = HomeActions(
                onNavigate = {
                    if (it == Destination.MOMENT) reading.openMoment(Destination.HOME)
                    go(it)
                },
                onStep = {
                    companion.take(it)
                    viewModel.begin(it.step, reading, companion)
                },
            ),
            scroll = scroll,
        )
        Tab.PRAYER -> {
            val settings by companion.prayers.settings.collectAsStateWithLifecycle()
            PrayerScreen(settings, day, onNavigate = go, onSave = companion.prayers::save, scroll = scroll)
        }
        Tab.QURAN -> QuranPlace(viewModel, scroll)
        Tab.HADITH -> HadithPlace(viewModel, scroll)
        Tab.HEART -> {
            val journey by companion.journey.collectAsStateWithLifecycle()
            val practice by companion.practice.collectAsStateWithLifecycle()
            HeartScreen(journey, practice, companion.reflections, companion::nextBead, go, scroll)
        }
    }
}

/** Opens what Home offered. */
private fun MainViewModel.begin(step: Step, reading: ReadingViewModel, companion: CompanionViewModel) = navigate(
    when (step) {
        Step.PRAYER -> Destination.PRAYER
        Step.MORNING, Step.EVENING -> Destination.ADHKAR
        Step.KAHF -> {
            reading.openSura(KAHF, Destination.HOME)
            companion.changeToday { copy(openedKahf = true) }
            Destination.READER
        }
        Step.PAGES -> {
            reading.open(null, Destination.HOME)
            Destination.READER
        }
        Step.MOMENT -> {
            reading.openMoment(Destination.HOME)
            Destination.MOMENT
        }
    },
)

/** What Home offers now. That it was offered is noted, so that what is always left makes room. */
@Composable
private fun rememberNextStep(day: PrayerDay, companion: CompanionViewModel): StepOfNow {
    val practice by companion.practice.collectAsStateWithLifecycle()
    val now = remember(day, practice) {
        val next = NextStep(day.times, day.now, ZoneId.systemDefault())
        val step = next.of(practice)
        StepOfNow(step, next.part, next.prayer?.name, practice.pageGoal - practice.on(today()).pages)
    }
    LifecycleResumeEffect(now.step, now.part) {
        companion.offer(now)
        onPauseOrDispose { }
    }
    return now
}

/** Every screen that is not one of the five places. */
@Composable
internal fun CurrentScreen(
    screen: Screen,
    state: SabrUiState,
    viewModel: MainViewModel,
    activation: Activation,
    onLook: () -> Unit,
    companion: CompanionViewModel = viewModel(),
) {
    val go = viewModel::navigate
    when (screen) {
        Screen.ONBOARDING -> OnboardingScreen(
            WelcomeActions(companion.prayers, companion::finishWelcome),
        )
        Screen.COOLDOWN -> state.cooldown?.let { cooldown ->
            CooldownScreen(
                cooldown = cooldown,
                dayNumber = state.dayNumber,
                guard = state.settings.guard,
                reflections = viewModel.reflections,
                actions = cooldownActions(viewModel, companion),
            )
        }
        Screen.SETTINGS -> SettingsScreen(state, go, onLook, onBack = { viewModel.leave(Destination.SETTINGS) })
        Screen.SETUP -> SetupScreen(health = state.health, onDone = { go(Destination.GUARD) })
        Screen.DIAGNOSTICS -> DiagnosticsScreen(events = viewModel.events, onBack = { go(Destination.SETTINGS) })
        Screen.CREDITS -> CreditsScreen(viewModel.reflections.credits, onBack = { go(Destination.SETTINGS) })
        Screen.PROTECT -> ProtectScreen(
            state.settings,
            activation.wasDeclined,
            activation.begin,
            onBack = { viewModel.leave(Destination.GUARD) },
        )
        Screen.GUARD -> Protection(state, viewModel, activation, companion)
        Screen.STRENGTH, Screen.ALLOWLIST, Screen.HARDENED -> StrengthScreens(screen, state, viewModel)
        Screen.GUARD_SETUP, Screen.PAUSED_APPS, Screen.PICTURE_APPS, Screen.ALLY, Screen.ALLY_GATE ->
            GuardScreens(screen, state, viewModel)
        Screen.PRAYER_SETTINGS, Screen.MOSQUE, Screen.QIBLA, Screen.CITY, Screen.REMINDERS -> PrayerScreens(
            screen,
            viewModel,
        )
        Screen.READER, Screen.WAY, Screen.TRANSLATIONS, Screen.RECITERS, Screen.FIND, Screen.ASK, Screen.FEED, Screen.KEPT, Screen.MOMENT ->
            ReadingScreens(screen, viewModel, companion)
        Screen.YEARS -> Years(state.stars, viewModel, companion)
        Screen.MOVE -> MoveScreen(onBack = { viewModel.leave(Destination.MOVE) })
        else -> HeartScreens(screen, viewModel)
    }
}

/** The page of protection, and what it takes to turn it on again. */
@Composable
private fun Protection(
    state: SabrUiState,
    viewModel: MainViewModel,
    activation: Activation,
    companion: CompanionViewModel,
) {
    val context = LocalContext.current
    val journey by companion.journey.collectAsStateWithLifecycle()
    val suggestion = Guidance.suggest(journey, state.settings, ZoneId.systemDefault())
    val actions = ProtectionActions(
        onGuard = viewModel::changeGuard,
        onTurnOn = { activation.begin(null) },
        onTurnOff = viewModel::requestTurnOff,
        onRestart = {
            if (VpnService.prepare(context) == null) viewModel.restartProtection() else activation.begin(null)
        },
        onCancelChange = { viewModel.cancelCooldown() },
        onNavigate = viewModel::navigate,
        onBack = { viewModel.leave(Destination.GUARD) },
    )
    ProtectionScreen(state, actions) { suggestion?.let { SuggestionNotice(it) { viewModel.accept(it) } } }
}

@Composable
private fun StrengthScreens(screen: Screen, state: SabrUiState, viewModel: MainViewModel) {
    val go = viewModel::navigate
    when (screen) {
        Screen.ALLOWLIST -> AllowlistScreen(
            allowedHosts = state.settings.allowedHosts,
            suggestedSite = state.siteToUnlock,
            onAllow = viewModel::requestAllowSite,
            onRemove = {
                viewModel.requestChange(
                    state.settings.copy(allowedHosts = state.settings.allowedHosts - it),
                )
            },
            onBack = { go(Destination.STRENGTH) },
        )
        Screen.HARDENED -> HardenedScreen(
            state = state,
            onToggle = { enabled -> viewModel.requestChange(state.settings.copy(hardenedMode = enabled)) },
            onBack = { go(Destination.STRENGTH) },
        )
        else -> StrengthScreen(state, viewModel::requestChange, go, onBack = { go(Destination.GUARD) })
    }
}

@Composable
private fun Years(stars: Int, viewModel: MainViewModel, companion: CompanionViewModel) {
    val practice by companion.practice.collectAsStateWithLifecycle()
    val journey by companion.journey.collectAsStateWithLifecycle()
    val actions = YearsActions(
        onMove = { viewModel.navigate(Destination.MOVE) },
        onBack = { viewModel.leave(Destination.YEARS) },
    )
    YearsScreen(practice, journey, stars, actions)
}

/** Turns on what was suggested. All of it makes protection stronger, so none of it has to wait. */
private fun MainViewModel.accept(suggestion: Suggestion) {
    val settings = uiState.value.settings
    val guard = settings.guard
    when (suggestion) {
        Suggestion.NIGHT_GUARD -> {
            navigate(Destination.GUARD)
            changeGuard(guard.copy(night = guard.night ?: NightWindow.USUAL))
            if (guard.pausedApps.isEmpty()) navigate(Destination.PAUSED_APPS)
        }
        Suggestion.HIDE_SHORT_VIDEOS -> {
            navigate(Destination.GUARD)
            changeGuard(guard.copy(hideShortVideos = true))
        }
        Suggestion.ALLY -> navigate(Destination.ALLY)
        Suggestion.LONGER_WAIT -> requestChange(settings.copy(cooldownMinutes = LONGER_WAIT_MINUTES))
    }
}

/** What the user says about the wait goes into their private notes, whichever way it ends. */
@Composable
private fun cooldownActions(viewModel: MainViewModel, companion: CompanionViewModel): CooldownActions {
    val context = LocalContext.current
    val onStay = { reason: Trigger? ->
        if (reason != null && reason != Trigger.NEEDS_SITE) companion.record(MomentKind.OVERCAME, reason)
        viewModel.cancelCooldown()
    }
    return CooldownActions(
        onConfirm = {
            companion.record(MomentKind.LOOSENED, it)
            viewModel.confirmCooldown()
        },
        onStay = onStay,
        onLeave = { viewModel.navigate(Destination.GUARD) },
        // Whoever picks the phone up next finds Home, and nothing about protection.
        onPutAway = { viewModel.cancelCooldown(next = Destination.HOME) },
        onHelp = { reason, help ->
            onStay(reason)
            when (help) {
                HelpAction.TALK -> context.shareText(context.getString(R.string.calm_message_text))
                HelpAction.REST_AT_NIGHT -> viewModel.accept(Suggestion.NIGHT_GUARD)
                HelpAction.HIDE_SHORT_VIDEOS -> viewModel.accept(Suggestion.HIDE_SHORT_VIDEOS)
                HelpAction.READ -> viewModel.navigate(Destination.QURAN)
                HelpAction.BREATHE -> viewModel.navigate(Destination.CALM)
                HelpAction.WRITE -> viewModel.navigate(Destination.JOURNEY)
                HelpAction.UNLOCK_SITE -> viewModel.navigate(Destination.ALLOWLIST)
            }
        },
        onDhikr = companion::countDhikr,
    )
}

@Composable
private fun GuardScreens(screen: Screen, state: SabrUiState, viewModel: MainViewModel) {
    val guard = state.settings.guard
    val isCodeWrong by viewModel.allyGate.isCodeWrong.collectAsStateWithLifecycle()
    val onBack = { viewModel.navigate(Destination.GUARD) }
    when (screen) {
        Screen.GUARD_SETUP -> GuardSetupScreen(
            state.isGuardAllowed,
            onBack = { viewModel.leave(Destination.GUARD_SETUP) },
        )
        Screen.PAUSED_APPS -> PausedAppsScreen(
            chosen = guard.pausedApps,
            onSave = {
                viewModel.navigate(Destination.GUARD)
                viewModel.changeGuard(guard.copy(pausedApps = it))
            },
            onBack = onBack,
        )
        Screen.PICTURE_APPS -> PictureAppsScreen(
            unchecked = guard.uncheckedApps,
            onSave = {
                viewModel.navigate(Destination.GUARD)
                viewModel.changeGuard(guard.copy(uncheckedApps = it))
            },
            onBack = onBack,
        )
        Screen.ALLY -> AllyScreen(
            hasAlly = state.settings.allyLock != null,
            onSetCode = viewModel::setAlly,
            onRemove = { viewModel.setAlly(null) },
            onBack = onBack,
        )
        else -> AllyGateScreen(
            isWrong = isCodeWrong,
            onCode = viewModel.allyGate::useCode,
            onLongWait = viewModel.allyGate::startLongWait,
            onBack = onBack,
        )
    }
}

@Composable
private fun PrayerScreens(screen: Screen, viewModel: MainViewModel, companion: CompanionViewModel = viewModel()) {
    val settings by companion.prayers.settings.collectAsStateWithLifecycle()
    val prayer = settings
    val reminders by companion.reminders.settings.collectAsStateWithLifecycle()
    when {
        screen == Screen.REMINDERS -> RemindersScreen(
            RemindersState(prayer?.remind == true, prayer != null, companion.reminders.courtesy.isResting, reminders),
            RemindersActions(
                onPrayers = {
                    if (prayer == null) viewModel.navigate(Destination.CITY) else companion.remind(it)
                },
                onChange = companion.reminders::save,
                onBack = { viewModel.leave(Destination.REMINDERS) },
            ),
        )
        screen == Screen.CITY -> CityScreen(
            companion.prayers,
            onPick = {
                companion.pickCity(it)
                if (viewModel.isCityForReminders) companion.remind(true)
                viewModel.leave(Destination.CITY)
            },
            onBack = { viewModel.leave(Destination.CITY) },
        )
        prayer != null && screen == Screen.PRAYER_SETTINGS ->
            PrayerSettingsScreen(prayer, onSave = companion.prayers::save, onNavigate = viewModel::navigate)
        prayer != null && screen == Screen.MOSQUE ->
            MosqueScreen(
                prayer,
                rememberPrayerDay(PrayerCalculator(prayer)),
                companion.prayers::save,
            ) { viewModel.leave(Destination.MOSQUE) }
        prayer != null && screen == Screen.QIBLA ->
            QiblaScreen(
                prayer.city,
                PrayerCalculator(prayer).qiblaDegrees,
                onBack = { viewModel.navigate(Destination.PRAYER) },
            )
    }
}

@Composable
private fun HeartScreens(screen: Screen, viewModel: MainViewModel, companion: CompanionViewModel = viewModel()) {
    val journey by companion.journey.collectAsStateWithLifecycle()
    val onBack = { viewModel.navigate(Destination.HEART) }
    when (screen) {
        Screen.CALM -> CalmScreen(
            reflections = companion.reflections,
            intention = journey.intention,
            onDhikr = companion::countDhikr,
            onOvercame = {
                companion.record(MomentKind.OVERCAME)
                viewModel.navigate(Destination.HOME)
            },
            onDone = onBack,
        )
        Screen.TAWBAH -> TawbahScreen(companion.reflections, onDone = { trigger ->
            companion.record(MomentKind.SLIPPED, trigger)
            onBack()
        }, onBack = onBack)
        Screen.ADHKAR -> AdhkarScreen(
            companion.reflections,
            isMorningNow = rememberIsBeforeMidday(companion.prayers.calculator),
            onDhikr = companion::countDhikr,
            onFinished = { isMorning ->
                companion.changeToday { if (isMorning) copy(hadMorning = true) else copy(hadEvening = true) }
            },
            onBack = { viewModel.leave(Destination.ADHKAR) },
        )
        Screen.DHIKR -> {
            val practice by companion.practice.collectAsStateWithLifecycle()
            val onChoose = { index: Int? ->
                companion.chooseDhikr(index)
                viewModel.navigate(Destination.BEADS)
            }
            DhikrScreen(practice, companion.reflections, onChoose, onBack = { viewModel.leave(Destination.DHIKR) })
        }
        Screen.BEADS -> {
            val practice by companion.practice.collectAsStateWithLifecycle()
            BeadsScreen(
                practice,
                companion.reflections,
                onBead = companion::nextBead,
                onChange = { viewModel.navigate(Destination.DHIKR) },
                onBack = { viewModel.leave(Destination.BEADS) },
            )
        }
        else -> DiaryScreen(
            journey,
            DiaryActions(
                onWrite = companion::write,
                onRemove = { companion.changeJourney { remove(it) } },
                onIntention = { companion.changeJourney { withIntention(it) } },
                onLock = { companion.changeJourney { copy(isLocked = it) } },
                onErase = companion.eraseJourney,
                onBack = onBack,
            ),
        )
    }
}
