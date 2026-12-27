package app.sabr.ui

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sabr.R
import app.sabr.core.practice.Story
import app.sabr.core.protection.Beginning
import app.sabr.core.quran.Quran
import app.sabr.core.touch.Feelings
import app.sabr.core.window.Scene
import app.sabr.core.window.Subject
import app.sabr.ui.design.LocalTouch
import app.sabr.ui.design.rememberMotionEnabled
import app.sabr.ui.feed.LocalShare
import app.sabr.ui.feed.ShareBox
import app.sabr.ui.feed.ShareSheet
import app.sabr.ui.screens.AlwaysOnReminderDialog
import app.sabr.ui.screens.HORIZON_HEIGHT
import app.sabr.ui.screens.HorizonActions
import app.sabr.ui.screens.HorizonBar
import app.sabr.ui.screens.LookChoice
import app.sabr.ui.screens.LookSheet
import app.sabr.ui.screens.Places
import app.sabr.ui.screens.PlacesHeader
import app.sabr.ui.screens.Tab
import app.sabr.ui.screens.countdownText
import app.sabr.ui.screens.guardLayers
import app.sabr.ui.screens.rememberIsGuarding
import app.sabr.ui.screens.rememberNeedsUser
import app.sabr.ui.window.SabrWindow
import app.sabr.ui.window.WindowStage
import app.sabr.ui.window.sculpted
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SabrApp(
    viewModel: MainViewModel,
    day: PrayerDay,
    look: LookChoice,
    appearance: AppearanceStore,
    companion: CompanionViewModel = viewModel(),
) {
    val practice by companion.practice.collectAsStateWithLifecycle()
    LifecycleResumeEffect(companion) {
        companion.visit()
        onPauseOrDispose { }
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activation = rememberActivation(state, viewModel)
    val stage = remember { WindowStage() }
    var isLookOpen by rememberSaveable { mutableStateOf(false) }
    val screen = state.screen()
    stage.beads.show(practice.beads)
    val days = remember(practice) { Story(practice, today()).daysCame.coerceAtLeast(1) }
    val shownDay = rememberShownDay(days, state.isOnboarded, appearance, onStation = { stage.spins++ })
    val pager = rememberPagerState(initialPage = (screen.tab ?: Tab.HOME).ordinal) { Tab.entries.size }
    KeepPageAndTabTogether(pager, screen.tab, viewModel::navigate)

    if (screen != Screen.CALM) stage.breathSince = 0L else if (stage.breathSince == 0L) stage.breathSince = System.nanoTime()
    stage.isWelcome = !state.isOnboarded || screen == Screen.PROTECT
    stage.scene = Scene(
        light = look.light,
        material = look.look.material,
        subject = screen.subject(state, stage),
        // The light goes out only where protection is spoken of.
        isOn = rememberIsGuarding(state) || screen != Screen.GUARD,
        day = sculpted(shownDay),
        stars = days,
        layers = state.guardLayers(),
        sun = day.sun(LocalContext.current),
        read = practice.pages.size.toFloat() / Quran.PAGES,
        isLookOpen = isLookOpen,
    )
    val isAtHorizon = screen.tab != null
    val share = viewModel<ShareBox>()
    CompositionLocalProvider(LocalContentColor provides LocalWindowColors.current.ink, LocalShare provides share) {
        SabrWindow(stage, rememberScene(stage, pager, isAtHorizon)) {
            ScreenTransitions(state, screen, onLook = {
                viewModel.navigate(Destination.HOME)
                isLookOpen = true
            }, viewModel, activation) {
                val onSettings = { viewModel.navigate(Destination.SETTINGS) }
                val header = PlacesHeader(title(pager), isLookOpen, rememberNeedsUser(state), onSettings)
                LaunchedEffect(isLookOpen) { if (isLookOpen) viewModel.navigate(Destination.HOME) }
                Places(pager, header) { tab, scroll -> Place(tab, state, viewModel, day, scroll) }
            }
            MovingHorizon(pager, isAtHorizon, viewModel::navigate)
            LookSheet(
                isOpen = isLookOpen && isAtHorizon,
                choice = look,
                day = sculpted(shownDay),
                onSpin = { stage.spins++ },
                onClose = { isLookOpen = false },
            )
            ShareSheet(share)
        }
    }
    if (state.showAlwaysOnReminder) {
        AlwaysOnReminderDialog(state.reminderMentionsLockdown, onDismiss = viewModel::dismissAlwaysOnReminder)
    }
}

/** Asks for Android's VPN consent when it is missing, then turns protection on. */
@Composable
private fun rememberActivation(state: SabrUiState, viewModel: MainViewModel): Activation {
    val context = LocalContext.current
    var consentDeclined by rememberSaveable { mutableStateOf(false) }
    var beginning by remember { mutableStateOf<Beginning?>(null) }
    val turnOn = {
        if (!state.settings.hasBegun) viewModel.navigate(Destination.SETUP)
        viewModel.onVpnConsentGranted(beginning)
    }
    val vpnConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        consentDeclined = result.resultCode != Activity.RESULT_OK
        if (!consentDeclined) turnOn()
    }
    val beginActivation = { wished: Beginning? ->
        beginning = wished
        val consentIntent = VpnService.prepare(context)
        if (consentIntent != null) vpnConsent.launch(consentIntent) else turnOn()
    }
    LaunchedEffect(state.activationRequested, state.isOnboarded) {
        if (state.activationRequested && state.isOnboarded) {
            viewModel.navigate(Destination.GUARD)
            if (state.settings.hasBegun) beginActivation(null)
        }
        if (state.activationRequested) viewModel.setActivationRequested(false)
    }
    return Activation(consentDeclined, beginActivation)
}

/**
 * The number the window shows: the [days] one came by. When a new one has come since Sabr was last open, the
 * user first sees the day they knew, and then watches it roll over.
 */
@Composable
private fun rememberShownDay(days: Int, isOnboarded: Boolean, appearance: AppearanceStore, onStation: () -> Unit): Int {
    val touch = LocalTouch.current
    var shown by remember { mutableIntStateOf(appearance.lastSeenDay.takeIf { it in 1 until days } ?: days) }
    LaunchedEffect(days, isOnboarded) {
        if (!isOnboarded) {
            shown = days
            return@LaunchedEffect
        }
        if (shown != days) {
            delay(ROLL_AFTER_MILLIS)
            shown = days
            if (days in Story.STATIONS) {
                onStation()
                touch.play(Feelings.milestone)
            }
        }
        appearance.lastSeenDay = days
    }
    return shown
}

/** What hangs in the window on each screen. Pages that are read have only the air. */
private fun Screen.subject(state: SabrUiState, stage: WindowStage): Subject = when (this) {
    Screen.HOME, Screen.PRAYER, Screen.QURAN, Screen.HADITH, Screen.HEART, Screen.BEADS -> Subject.Places
    Screen.GUARD -> Subject.Arches
    Screen.WAY, Screen.YEARS -> stage.count?.let { Subject.Number(sculpted(it)) } ?: Subject.Nothing
    Screen.ONBOARDING, Screen.PROTECT, Screen.SETUP -> stage.greeting
    Screen.COOLDOWN -> Subject.Number(countdownText(state.cooldown))
    Screen.CALM -> Subject.Breath(stage.breathSince)
    Screen.QIBLA -> stage.needle ?: Subject.Nothing
    else -> Subject.Nothing
}

@Composable
private fun rememberScene(stage: WindowStage, pager: PagerState, isAtHorizon: Boolean): () -> Scene {
    val isRightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current
    val height = with(density) { LocalWindowInfo.current.containerSize.height.toDp().value }
    val bar = with(density) { WindowInsets.navigationBars.getBottom(density).toDp().value }
    val away by animateFloatAsState(if (isAtHorizon) 0f else 1f, horizonSpring, label = "horizon")
    val isAtPlaces by rememberUpdatedState(isAtHorizon)
    return remember(stage, pager, isRightToLeft, height, bar) {
        {
            stage.compose(
                page = pager.currentPage + pager.currentPageOffsetFraction,
                isRightToLeft = isRightToLeft,
                isAtPlaces = isAtPlaces,
                horizon = if (away >= 1f) null else height - bar - HORIZON_HEIGHT * (1f - away * GONE),
            )
        }
    }
}

/** The page under the finger decides the tab, and a tab that is chosen anywhere else moves the page. */
@Composable
private fun KeepPageAndTabTogether(pager: PagerState, tab: Tab?, onNavigate: (Destination) -> Unit) {
    val moves = rememberMotionEnabled()
    val last = remember { LastTab(tab) }
    LaunchedEffect(tab) {
        val wasAway = last.value == null
        last.value = tab
        if (tab == null || tab.ordinal == pager.currentPage) return@LaunchedEffect
        if (wasAway || !moves) pager.requestScrollToPage(tab.ordinal) else pager.animateScrollToPage(tab.ordinal)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage.takeUnless { pager.isScrollInProgress } }.filterNotNull().collect { page ->
            if (last.value != null && last.value?.ordinal != page) onNavigate(Tab.entries[page].destination)
        }
    }
}

private class LastTab(var value: Tab?)

@Composable
private fun BoxScope.MovingHorizon(
    pager: PagerState,
    isShown: Boolean,
    onNavigate: (Destination) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val away by animateFloatAsState(if (isShown) 0f else 1f, horizonSpring, label = "horizon")
    if (!isShown && away >= 1f) return
    HorizonBar(
        selected = Tab.entries[pager.targetPage],
        position = { pager.currentPage + pager.currentPageOffsetFraction },
        actions = HorizonActions(
            onOpen = { onNavigate(it.destination) },
            onDrag = { place ->
                val page = place.roundToInt()
                scope.launch { pager.scrollToPage(page, place - page) }
            },
            onDragEnd = { scope.launch { pager.animateScrollToPage(pager.currentPage) } },
        ),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .graphicsLayer { translationY = size.height * GONE * away },
    )
}

@Composable
private fun title(pager: PagerState): String {
    val tab = Tab.entries[pager.targetPage]
    return stringResource(if (tab == Tab.HOME) R.string.home_greeting else tab.label)
}

/** The five places count as one screen here, because the finger moves between them. */
@Composable
private fun ScreenTransitions(
    state: SabrUiState,
    screen: Screen,
    onLook: () -> Unit,
    viewModel: MainViewModel,
    activation: Activation,
    places: @Composable () -> Unit,
) {
    // The countdown screen stays drawn while it fades out, after its countdown has already ended.
    val lastCooldown = remember { LastCooldown() }
    state.cooldown?.let { lastCooldown.value = it }
    AnimatedContent(
        targetState = if (screen.tab != null) Screen.HOME else screen,
        transitionSpec = { screenTransition() },
        label = "screen",
    ) { shown ->
        if (shown == Screen.HOME) {
            places()
        } else {
            CurrentScreen(shown, state.copy(cooldown = lastCooldown.value), viewModel, activation, onLook)
        }
    }
}

private fun AnimatedContentTransitionScope<Screen>.screenTransition(): ContentTransform {
    val target = targetState
    val initial = initialState
    if (target.isCalm || initial.isCalm) {
        return (fadeIn(tween(ENTER_MILLIS, delayMillis = EXIT_MILLIS / 2)) + scaleIn(tween(ENTER_MILLIS), initialScale = 0.94f))
            .togetherWith(fadeOut(tween(EXIT_MILLIS)) + scaleOut(tween(EXIT_MILLIS), targetScale = 1.04f))
    }
    val direction = if (target.depth >= initial.depth) 1 else -1
    val slide = spring<IntOffset>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    return (
        fadeIn(tween(ENTER_MILLIS, delayMillis = EXIT_MILLIS / 2)) +
            slideInHorizontally(slide) { width -> direction * width / SLIDE_DIVISOR }
        ).togetherWith(
        fadeOut(tween(EXIT_MILLIS)) + slideOutHorizontally(slide) { width -> -direction * width / SLIDE_DIVISOR },
    )
}

private class LastCooldown {
    var value: CooldownUi? = null
}

private val horizonSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 260f)

/** How far the horizon sinks when it leaves, as a part of its height. */
private const val GONE = 1.25f
private const val ROLL_AFTER_MILLIS = 700L
private const val ENTER_MILLIS = 360
private const val EXIT_MILLIS = 180
private const val SLIDE_DIVISOR = 5
