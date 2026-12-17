package app.sabr.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleShortcut(intent)
        setContent {
            SabrTheme {
                SabrApp(viewModel)
            }
        }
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
            ACTION_TURN_ON -> viewModel.requestActivation()
        }
    }

    companion object {
        const val ACTION_REQUEST_TURN_OFF = "app.sabr.action.REQUEST_TURN_OFF"
        const val ACTION_TURN_ON = "app.sabr.action.TURN_ON"

        fun launchIntent(context: Context, action: String): Intent = Intent(context, MainActivity::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
