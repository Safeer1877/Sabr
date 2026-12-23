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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.sabr.R
import app.sabr.ui.Spacing
import app.sabr.ui.design.GlassButton
import app.sabr.ui.design.PrimaryButton

/**
 * Asks for the accessibility permission, after saying plainly what it allows and what Sabr does and
 * does not do with it. Nobody should grant this without knowing.
 */
@Composable
fun GuardSetupScreen(isAllowed: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.guard_setup_title), onBack)
        Paragraph(stringResource(R.string.guard_setup_intro))
        GlassGroup {
            FactRow(Icons.Filled.Check, stringResource(R.string.guard_setup_does))
            GroupDivider()
            FactRow(Icons.Filled.Close, stringResource(R.string.guard_setup_never))
            GroupDivider()
            FactRow(Icons.Filled.Lock, stringResource(R.string.guard_setup_control))
        }
        SectionTitle(stringResource(R.string.guard_setup_how_title))
        GlassGroup { FactRow(Icons.Filled.Info, stringResource(R.string.guard_setup_how)) }
        val wide = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
        if (isAllowed) {
            PrimaryButton(stringResource(R.string.setup_continue), onClick = onBack, modifier = wide)
        } else {
            PrimaryButton(
                text = stringResource(R.string.guard_setup_agree),
                onClick = {
                    context.openFirstAvailable(
                        listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), appDetailsIntent(context)),
                    )
                },
                modifier = wide,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                SectionTitle(stringResource(R.string.guard_setup_grey_title))
                Paragraph(stringResource(R.string.guard_setup_grey))
                GlassButton(
                    text = stringResource(R.string.guard_setup_app_info),
                    onClick = { context.openFirstAvailable(listOf(appDetailsIntent(context))) },
                    modifier = wide,
                )
            }
        }
    }
}
