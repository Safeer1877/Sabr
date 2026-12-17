package app.sabr.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri

internal fun appDetailsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())

fun Context.openFirstAvailable(intents: List<Intent>): Boolean =
    intents.any { intent -> runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
