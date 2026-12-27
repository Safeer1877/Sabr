package app.sabr.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sabr.appContainer
import app.sabr.system.speakChosenLanguage
import app.sabr.ui.design.LocalTouch
import app.sabr.ui.design.Touch
import app.sabr.ui.screens.LookChoice

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val appearance by lazy { AppearanceStore(this) }
    private val touch by lazy { Touch(this) }
    private var look by mutableStateOf(Look())

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        speakChosenLanguage(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleShortcut(intent)
        look = appearance.load()
        setContent {
            val calculator by appContainer.prayers.calculator.collectAsStateWithLifecycle()
            val day = rememberPrayerDay(calculator)
            val light = if (look.followsSky) day.sky else look.light
            DisposableEffect(light) {
                val bars = if (light.isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                window.setBackgroundDrawable(light.colors.skyMiddle.color.toArgb().toDrawable())
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                onDispose { }
            }
            CompositionLocalProvider(LocalTouch provides touch) {
                SabrTheme(light) { SabrApp(viewModel, day, LookChoice(look, light, ::changeLook), appearance) }
            }
        }
    }

    /** Changes the light Sabr is seen in, and remembers it. */
    fun changeLook(chosen: Look) {
        look = chosen
        appearance.save(chosen)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcut(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResumed()
    }

    private fun handleShortcut(intent: Intent?) {
        when (intent?.action) {
            ACTION_REQUEST_TURN_OFF -> viewModel.requestTurnOff()
            ACTION_TURN_ON -> viewModel.setActivationRequested(true)
            ACTION_OPEN -> Destination.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_PAGE) }
                ?.takeIf { it in fromOutside }?.let(viewModel::navigate)
            ACTION_UNLOCK -> intent.getStringExtra(EXTRA_SITE)?.let(viewModel::openUnlock)
        }
    }

    companion object {
        const val ACTION_REQUEST_TURN_OFF = "app.sabr.action.REQUEST_TURN_OFF"
        const val ACTION_TURN_ON = "app.sabr.action.TURN_ON"

        private const val ACTION_UNLOCK = "app.sabr.action.UNLOCK"
        private const val EXTRA_SITE = "site"
        private const val ACTION_OPEN = "app.sabr.action.OPEN"
        private const val EXTRA_PAGE = "page"

        /** The only pages that a reminder or the door leads to. */
        private val fromOutside = setOf(Destination.PRAYER, Destination.ADHKAR, Destination.MOMENT, Destination.GUARD)

        /** Opens the [page] that a reminder is about. */
        fun openIntent(context: Context, page: Destination): Intent =
            launchIntent(context, ACTION_OPEN).putExtra(EXTRA_PAGE, page.name)

        /** Opens the page where [site] can be unlocked. It only fills the field in; the user decides there. */
        fun unlockIntent(
            context: Context,
            site: String,
        ): Intent = launchIntent(context, ACTION_UNLOCK).putExtra(EXTRA_SITE, site)

        fun launchIntent(context: Context, action: String): Intent = Intent(context, MainActivity::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
