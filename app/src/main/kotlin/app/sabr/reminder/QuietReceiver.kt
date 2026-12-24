package app.sabr.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.sabr.appContainer

/** "Stop the adhan" on the notice itself. Taking the notice away ends its sound. */
class QuietReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) = context.appContainer.reminderNotifier.quiet()
}
