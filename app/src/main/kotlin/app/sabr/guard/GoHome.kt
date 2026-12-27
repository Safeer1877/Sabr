package app.sabr.guard

import android.content.Context
import android.content.Intent

/**
 * Leads to the home screen. Android keeps the order of the screens that an app opens, so what Sabr opens
 * next lies above Home. The key for Home takes another way, and on a busy phone it arrives afterwards.
 */
fun Context.goHome() = startActivity(
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
)
