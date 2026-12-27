package app.sabr.guard

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import app.sabr.appContainer
import app.sabr.core.guard.Pause
import app.sabr.core.prayer.PrayerName
import app.sabr.core.window.Light
import app.sabr.core.window.Scene
import app.sabr.core.window.Subject
import app.sabr.prayer.clock
import app.sabr.system.speakChosenLanguage
import app.sabr.ui.Destination
import app.sabr.ui.MainActivity
import app.sabr.ui.SabrTheme
import app.sabr.ui.design.LocalTouch
import app.sabr.ui.design.Touch
import app.sabr.ui.screens.PauseScreen
import app.sabr.ui.window.SabrWindow
import app.sabr.ui.window.WindowStage
import java.time.Instant

/** Shown over a resting app. It explains why, and never holds the user: closing it leads home. */
class PauseActivity : ComponentActivity() {

    private var seenAt = SystemClock.uptimeMillis()
    private var mayStepBackLate = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        speakChosenLanguage(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pause = intent.pause()
        mayStepBackLate = intent.getBooleanExtra(EXTRA_LATE_STEP, false)
        val prayer = (pause as? Pause.Prayer)?.name
        val until = pause?.let { clock(it.until) }.orEmpty()
        // Each prayer has its own light, and the doorway stands open in it.
        val light = prayer?.let { Light.of(it) } ?: Light.ISHA
        val bars = if (light.isDark) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(bars, bars)
        setContent {
            val stage = remember { WindowStage() }
            CompositionLocalProvider(LocalTouch provides remember { Touch(this) }) {
                SabrTheme(light) {
                    BackHandler { if (pause != null || !isDoorsOwnStepBack()) close() else mayStepBackLate = false }
                    stage.scene = Scene(light, subject = if (prayer != null) Subject.Doorway else Subject.Moon)
                    SabrWindow(
                        stage,
                        { stage.compose(page = 0f, isRightToLeft = false, horizon = null, isAtPlaces = false) },
                    ) {
                        PauseScreen(
                            pause = pause,
                            until = until,
                            reflections = appContainer.reflections,
                            onPrayed = {
                                if (pause is Pause.Prayer) appContainer.pauses.markPrayed(pause)
                                finish()
                            },
                            onOpenGuard = {
                                startActivity(MainActivity.openIntent(this@PauseActivity, Destination.GUARD))
                                finish()
                            },
                            onClose = ::close,
                        )
                    }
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) seenAt = SystemClock.uptimeMillis()
    }

    /**
     * The door steps back out of Android's page before it opens this one. On a busy phone that step can
     * arrive late, here, and would take the reason away before anybody has read it. If the door never saw
     * its step arrive, the first one here counts as its own, however late. The next one always leaves.
     */
    private fun isDoorsOwnStepBack(): Boolean =
        mayStepBackLate || SystemClock.uptimeMillis() - seenAt < LATE_STEP_MILLIS

    private fun close() {
        goHome()
        finish()
    }

    companion object {
        private const val EXTRA_PRAYER = "prayer"
        private const val EXTRA_AT = "at"
        private const val EXTRA_UNTIL = "until"
        private const val EXTRA_JUMUAH = "jumuah"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_LATE_STEP = "late_step"
        private const val DAY_DONE = "day"
        private const val DOOR = "door"
        private const val LATE_STEP_MILLIS = 700L

        fun intent(context: Context, pause: Pause): Intent {
            val intent = Intent(context, PauseActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_UNTIL, pause.until.toEpochMilli())
            if (pause is Pause.Prayer) {
                intent.putExtra(EXTRA_PRAYER, pause.name.name)
                    .putExtra(EXTRA_AT, pause.at.toEpochMilli())
                    .putExtra(EXTRA_JUMUAH, pause.isJumuah)
            }
            if (pause is Pause.DayDone) intent.putExtra(EXTRA_KIND, DAY_DONE)
            return intent
        }

        /** Shown instead of a page of Android that the user asked Sabr to keep closed. */
        fun doorIntent(context: Context, mayStepBackLate: Boolean): Intent =
            Intent(context, PauseActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_KIND, DOOR)
                .putExtra(EXTRA_LATE_STEP, mayStepBackLate)

        /** Null at the door. */
        private fun Intent.pause(): Pause? {
            val kind = getStringExtra(EXTRA_KIND)
            if (kind == DOOR) return null
            val until = Instant.ofEpochMilli(getLongExtra(EXTRA_UNTIL, 0))
            if (kind == DAY_DONE) return Pause.DayDone(until)
            val prayer = PrayerName.entries.firstOrNull { it.name == getStringExtra(EXTRA_PRAYER) } ?: return Pause.Night(until)
            return Pause.Prayer(
                prayer,
                Instant.ofEpochMilli(getLongExtra(EXTRA_AT, 0)),
                until,
                getBooleanExtra(EXTRA_JUMUAH, false),
            )
        }
    }
}
