package app.sabr.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import app.sabr.R
import app.sabr.ui.Spacing
import app.sabr.ui.design.PrimaryButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class InstalledApp(val packageName: String, val name: String)

/** Which apps rest at prayer time and at night. The choice is saved once, not on every tap. */
@Composable
fun PausedAppsScreen(chosen: Set<String>, onSave: (Set<String>) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val apps by produceState<List<InstalledApp>?>(
        null,
    ) { value = withContext(Dispatchers.IO) { context.launchableApps() } }
    var selection by remember { mutableStateOf(chosen) }
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(R.string.guard_paused_apps), onBack)
        Paragraph(stringResource(R.string.guard_paused_apps_intro))
        val found = apps
        if (found == null) {
            CircularProgressIndicator(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(Spacing.lg),
            )
            return@ScreenColumn
        }
        PrimaryButton(
            text = stringResource(R.string.save),
            onClick = { onSave(selection) },
            enabled = selection != chosen,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        )
        GlassGroup {
            found.sortedBy { it.packageName !in chosen }.forEachIndexed { index, app ->
                if (index > 0) GroupDivider()
                SwitchRow(
                    title = app.name,
                    detail = stringResource(
                        if (app.packageName in selection) R.string.guard_app_rests else R.string.guard_app_open,
                    ),
                    checked = app.packageName in selection,
                    onCheckedChange = { selection = if (it) selection + app.packageName else selection - app.packageName },
                )
            }
        }
    }
}

private fun Context.launchableApps(): List<InstalledApp> {
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val essential = alwaysReachable.mapNotNull { packageManager.resolveActivity(it, 0)?.activityInfo?.packageName }
    return packageManager.queryIntentActivities(launcher, 0)
        .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(packageManager).toString()) }
        .filter { it.packageName != packageName && it.packageName !in essential }
        .distinctBy { it.packageName }
        .sortedBy { it.name.lowercase() }
}

/** Never offered: a phone call, a message, an alarm and the phone's settings must always be in reach. */
private val alwaysReachable = listOf(
    Intent(Intent.ACTION_DIAL),
    Intent(Intent.ACTION_SENDTO, "smsto:".toUri()),
    Intent(AlarmClock.ACTION_SHOW_ALARMS),
    Intent(Settings.ACTION_SETTINGS),
)
