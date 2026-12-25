package app.sabr.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.sabr.R
import app.sabr.ui.Spacing
import app.sabr.ui.design.PrimaryButton

/**
 * Asks for the accessibility permission, after saying plainly what it allows and what Sabr does and
 * does not do with it. Nobody should grant this without knowing.
 */
@Composable
fun GuardSetupScreen(isAllowed: Boolean, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    // Back from Android's settings with the permission given, there is nothing left to do here.
    LaunchedEffect(isAllowed) { if (isAllowed) onBack() }
    val way = rememberGuardWay()
    ScreenColumn {
        ScreenHeader(stringResource(R.string.guard_setup_title), onBack)
        if (way.step == GuardStep.first(way.isLong)) Paragraph(stringResource(R.string.guard_setup_intro))
        GuardWaySteps(way)
        PrimaryButton(
            text = stringResource(way.button),
            onClick = way::open,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        )
        GuardFacts()
    }
}

/** What Sabr does with the accessibility permission and what it never does, wherever it is asked for. */
@Composable
fun GuardFacts() {
    FactRow(Icons.Filled.Check, stringResource(R.string.guard_setup_does))
    FactRow(Icons.Filled.Close, stringResource(R.string.guard_setup_never))
    FactRow(Icons.Filled.Lock, stringResource(R.string.guard_setup_control))
}
