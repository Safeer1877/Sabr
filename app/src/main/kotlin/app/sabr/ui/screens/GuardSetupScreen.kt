package app.sabr.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.sabr.R
import app.sabr.ui.Spacing
import app.sabr.ui.design.PrimaryButton
import app.sabr.ui.design.QuietButton
import app.sabr.ui.design.SoftButton

/**
 * Asks for the accessibility permission, after saying plainly what it allows and what Sabr does and
 * does not do with it. Nobody should grant this without knowing.
 */
@Composable
fun GuardSetupScreen(isAllowed: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    // Back from Android's settings with the permission given, there is nothing left to do here.
    LaunchedEffect(isAllowed) { if (isAllowed) onBack() }
    ScreenColumn {
        ScreenHeader(stringResource(R.string.guard_setup_title), onBack)
        Paragraph(stringResource(R.string.guard_setup_intro))
        PhoneSketch(
            Sketch.Way(listOf(stringResource(R.string.sketch_installed_apps)), stringResource(R.string.sketch_guard)),
        )
        Paragraph(stringResource(R.string.guard_setup_how))
        PrimaryButton(
            text = stringResource(R.string.guard_setup_agree),
            onClick = {
                context.openFirstAvailable(
                    listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), appDetailsIntent(context)),
                )
            },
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
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var isHelpOpen by rememberSaveable { mutableStateOf(false) }
    if (isHelpOpen) {
        SectionTitle(stringResource(R.string.guard_setup_grey_title))
        Paragraph(stringResource(R.string.guard_setup_grey))
        SoftButton(
            text = stringResource(R.string.guard_setup_app_info),
            onClick = { context.openFirstAvailable(listOf(appDetailsIntent(context))) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        )
    } else {
        QuietButton(
            stringResource(R.string.guard_setup_grey_title),
            onClick = { isHelpOpen = true },
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
        )
    }
}
