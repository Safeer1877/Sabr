package app.sabr.guard

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.sabr.appContainer
import app.sabr.core.guard.Pause
import app.sabr.core.prayer.PrayerName
import app.sabr.ui.SabrTheme
import app.sabr.ui.ThemeMode
import app.sabr.ui.design.StudioBackground
import app.sabr.ui.screens.PauseScreen
import java.time.Instant
import java.util.Date

/** Shown instead of a resting app. It explains why, and never holds the user: Home always works. */
class PauseActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val pause = intent.pause()
        val until = DateFormat.getTimeFormat(this).format(Date.from(pause.until))
        setContent {
            SabrTheme(ThemeMode.DARK) {
                StudioBackground {
                    PauseScreen(
                        prayer = (pause as? Pause.Prayer)?.name,
                        until = until,
                        reflections = appContainer.reflections,
                        onPrayed = {
                            if (pause is Pause.Prayer) appContainer.pauses.markPrayed(pause)
                            finish()
                        },
                        onClose = ::finish,
                    )
                }
            }
        }
    }

    companion object {
        private const val EXTRA_PRAYER = "prayer"
        private const val EXTRA_AT = "at"
        private const val EXTRA_UNTIL = "until"

        fun intent(context: Context, pause: Pause): Intent {
            val intent = Intent(context, PauseActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_UNTIL, pause.until.toEpochMilli())
            if (pause is Pause.Prayer) {
                intent.putExtra(EXTRA_PRAYER, pause.name.name).putExtra(EXTRA_AT, pause.at.toEpochMilli())
            }
            return intent
        }

        private fun Intent.pause(): Pause {
            val until = Instant.ofEpochMilli(getLongExtra(EXTRA_UNTIL, 0))
            val prayer = PrayerName.entries.firstOrNull { it.name == getStringExtra(EXTRA_PRAYER) } ?: return Pause.Night(until)
            return Pause.Prayer(prayer, Instant.ofEpochMilli(getLongExtra(EXTRA_AT, 0)), until)
        }
    }
}
