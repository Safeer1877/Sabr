package app.sabr.guard

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.sabr.appContainer
import app.sabr.core.guard.Pause
import app.sabr.core.prayer.PrayerName
import app.sabr.prayer.clock
import app.sabr.ui.SabrTheme
import app.sabr.ui.ThemeMode
import app.sabr.ui.design.StudioBackground
import app.sabr.ui.screens.PauseScreen
import java.time.Instant

/** Shown over a resting app. It explains why, and never holds the user: closing it leads home. */
class PauseActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // This screen is always dark, so its status bar icons are always light.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val pause = intent.pause()
        val until = clock(pause.until)
        setContent {
            SabrTheme(ThemeMode.DARK) {
                BackHandler(onBack = ::goHome)
                StudioBackground {
                    PauseScreen(
                        prayer = (pause as? Pause.Prayer)?.name,
                        until = until,
                        reflections = appContainer.reflections,
                        onPrayed = {
                            if (pause is Pause.Prayer) appContainer.pauses.markPrayed(pause)
                            finish()
                        },
                        onClose = ::goHome,
                    )
                }
            }
        }
    }

    /** The screen may still be open from an earlier rest. It should give today's reason. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        finish()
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
