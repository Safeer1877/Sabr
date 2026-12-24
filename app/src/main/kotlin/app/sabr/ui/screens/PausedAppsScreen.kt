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

/** Which apps rest at prayer time and at night. */
@Composable
fun PausedAppsScreen(chosen: Set<String>, onSave: (Set<String>) -> Unit, onBack: () -> Unit) = AppChoiceScreen(
    texts = AppChoiceTexts(
        title = R.string.guard_paused_apps,
        intro = R.string.guard_paused_apps_intro,
        chosen = R.string.guard_app_rests,
        other = R.string.guard_app_open,
    ),
    chosen = chosen,
    offersEssentialApps = false,
    onSave = onSave,
    onBack = onBack,
)

/** Which apps the picture check leaves alone. */
@Composable
fun PictureAppsScreen(unchecked: Set<String>, onSave: (Set<String>) -> Unit, onBack: () -> Unit) = AppChoiceScreen(
    texts = AppChoiceTexts(
        title = R.string.guard_picture_apps,
        intro = R.string.guard_picture_apps_intro,
        chosen = R.string.guard_app_unchecked,
        other = R.string.guard_app_checked,
        isChosenOff = true,
    ),
    chosen = unchecked,
    offersEssentialApps = true,
    onSave = onSave,
    onBack = onBack,
)

/** [isChosenOff]: a chosen app has its switch off, because choosing it means less, not more. */
private class AppChoiceTexts(
    val title: Int,
    val intro: Int,
    val chosen: Int,
    val other: Int,
    val isChosenOff: Boolean = false,
)

/** The choice is saved once, not on every tap. */
@Composable
private fun AppChoiceScreen(
    texts: AppChoiceTexts,
    chosen: Set<String>,
    offersEssentialApps: Boolean,
    onSave: (Set<String>) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val apps by produceState<List<InstalledApp>?>(
        null,
    ) { value = withContext(Dispatchers.IO) { context.launchableApps(offersEssentialApps) } }
    var selection by remember { mutableStateOf(chosen) }
    BackHandler(onBack = onBack)
    ScreenColumn {
        ScreenHeader(stringResource(texts.title), onBack)
        Paragraph(stringResource(texts.intro))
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
                    detail = stringResource(if (app.packageName in selection) texts.chosen else texts.other),
                    checked = (app.packageName in selection) != texts.isChosenOff,
                    onCheckedChange = {
                        selection = if (it != texts.isChosenOff) selection + app.packageName else selection - app.packageName
                    },
                )
            }
        }
    }
}

private fun Context.launchableApps(offersEssentialApps: Boolean): List<InstalledApp> {
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val essential = alwaysReachable.mapNotNull { packageManager.resolveActivity(it, 0)?.activityInfo?.packageName }
    return packageManager.queryIntentActivities(launcher, 0)
        .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(packageManager).toString()) }
        .filter { it.packageName != packageName && (offersEssentialApps || it.packageName !in essential) }
        .distinctBy { it.packageName }
        .sortedBy { it.name.lowercase() }
}

/** Never offered to rest: a phone call, a message, an alarm and the phone's settings must always be in reach. */
private val alwaysReachable = listOf(
    Intent(Intent.ACTION_DIAL),
    Intent(Intent.ACTION_SENDTO, "smsto:".toUri()),
    Intent(AlarmClock.ACTION_SHOW_ALARMS),
    Intent(Settings.ACTION_SETTINGS),
)
