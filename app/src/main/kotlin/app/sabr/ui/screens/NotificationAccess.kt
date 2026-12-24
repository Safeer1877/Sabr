package app.sabr.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sabr.system.canNotify

/** Whether Sabr may show notifications, and a way to ask that always leads somewhere. */
class NotificationAccess(val isAllowed: Boolean, val ask: () -> Unit)

/** Android asks at most twice. After that only its settings can change the answer, so they open instead. */
@Composable
fun rememberNotificationAccess(): NotificationAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var isAllowed by remember { mutableStateOf(context.canNotify()) }
    LifecycleResumeEffect(Unit) {
        isAllowed = context.canNotify()
        onPauseOrDispose { }
    }
    val openSettings = {
        val page = Intent(
            Settings.ACTION_APP_NOTIFICATION_SETTINGS,
        ).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        context.openFirstAvailable(listOf(page, appDetailsIntent(context)))
        Unit
    }
    var mayAskAgain by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        isAllowed = isGranted
        // No question was shown at all: the user said no before, for good.
        if (!isGranted && !mayAskAgain && activity?.mayAsk() != true) openSettings()
    }
    return NotificationAccess(isAllowed) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            mayAskAgain = activity?.mayAsk() == true
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openSettings()
        }
    }
}

private fun Activity.mayAsk(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
    ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS)
