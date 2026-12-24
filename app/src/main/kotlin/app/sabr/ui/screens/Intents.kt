package app.sabr.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri
import app.sabr.system.ProtectionNotifier

internal fun appDetailsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())

/** Android's own page for the lasting notice, where it can be made silent and small. */
internal fun statusNoticeIntent(context: Context): Intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    .putExtra(Settings.EXTRA_CHANNEL_ID, ProtectionNotifier.CHANNEL_ID)

fun Context.openFirstAvailable(intents: List<Intent>): Boolean =
    intents.any { intent -> runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
