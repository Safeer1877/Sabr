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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val appearance by lazy { AppearanceStore(this) }
    private var currentThemeMode by mutableStateOf(ThemeMode.DARK)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleShortcut(intent)
        currentThemeMode = appearance.load()
        setContent {
            val dark = currentThemeMode.isDark(isSystemInDarkTheme())
            DisposableEffect(dark) {
                val bars = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                onDispose { }
            }
            SabrTheme(currentThemeMode) {
                SabrApp(viewModel, themeMode = currentThemeMode, onThemeMode = ::setThemeMode)
            }
        }
    }

    /** Switches between light, dark and the phone's own setting, and remembers the choice. */
    fun setThemeMode(mode: ThemeMode) {
        currentThemeMode = mode
        appearance.save(mode)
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
            ACTION_UNLOCK -> intent.getStringExtra(EXTRA_SITE)?.let(viewModel::openUnlock)
        }
    }

    companion object {
        const val ACTION_REQUEST_TURN_OFF = "app.sabr.action.REQUEST_TURN_OFF"
        const val ACTION_TURN_ON = "app.sabr.action.TURN_ON"

        private const val ACTION_UNLOCK = "app.sabr.action.UNLOCK"
        private const val EXTRA_SITE = "site"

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
