package app.sabr.ui.design

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.OnGround
import app.sabr.ui.Spacing
import kotlinx.coroutines.launch

/**
 * A sheet of solid ground that rises from below, over at most [highest] of the screen. A tap beside it, a
 * pull down or Back closes it.
 */
@Composable
fun BoxScope.Sheet(
    isOpen: Boolean,
    title: String,
    onClose: () -> Unit,
    highest: Float = LOOKING_ON,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (isOpen) {
        // Asked only while it is open: Back then closes what was opened last.
        BackHandler(onBack = onClose)
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(onClose) { detectTapGestures { onClose() } },
        )
    }
    val slide = spring<IntOffset>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
    AnimatedVisibility(
        visible = isOpen,
        enter = slideInVertically(slide) { it },
        exit = slideOutVertically(slide) { it },
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        OnGround {
            CompositionLocalProvider(LocalContentColor provides LocalWindowColors.current.ink) {
                SheetContent(title, highest, onClose, content)
            }
        }
    }
}

@Composable
private fun SheetContent(
    title: String,
    highest: Float,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalWindowColors.current
    val scope = rememberCoroutineScope()
    val pulled = remember { Animatable(0f) }
    val most = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() * highest }
    Column(
        modifier = Modifier
            .graphicsLayer { translationY = pulled.value }
            .fillMaxWidth()
            .heightIn(max = most)
            .clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp))
            .background(colors.ground)
            // A tap on the sheet itself must not reach the window behind it.
            .pointerInput(Unit) { detectTapGestures { } }
            // What does not fit ends above the phone's own buttons, and never lies under them.
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = Spacing.lg),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (pulled.value > PULL.dp.toPx()) onClose() else scope.launch { pulled.animateTo(0f) }
                        },
                        onDragCancel = { scope.launch { pulled.animateTo(0f) } },
                    ) { _, amount -> scope.launch { pulled.snapTo((pulled.value + amount).coerceAtLeast(0f)) } }
                }
                .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.lg, bottom = Spacing.md)
                .semantics { heading() },
        )
        content()
    }
}

private const val PULL = 90

/** Leaves the window above the sheet in view, to see what changes there. */
private const val LOOKING_ON = 0.73f

/** For a sheet that is read. */
const val TALL_SHEET = 0.88f
