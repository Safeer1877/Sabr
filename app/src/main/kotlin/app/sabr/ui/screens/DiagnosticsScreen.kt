package app.sabr.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sabr.BuildConfig
import app.sabr.R
import app.sabr.system.LoggedEvent
import app.sabr.system.ServiceEvent
import app.sabr.ui.Spacing
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DiagnosticsScreen(events: StateFlow<List<LoggedEvent>>, onBack: () -> Unit) {
    val context = LocalContext.current
    val logged by events.collectAsStateWithLifecycle()
    val copiedMessage = stringResource(R.string.diagnostics_copied)
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(bottom = Spacing.xl),
    ) {
        ScreenHeader(stringResource(R.string.diagnostics_title), onBack)
        Paragraph(stringResource(R.string.diagnostics_intro))
        OutlinedButton(
            onClick = {
                val report = diagnosticsReport(logged)
                context.getSystemService<ClipboardManager>()?.setPrimaryClip(
                    ClipData.newPlainText(REPORT_LABEL, report),
                )
                Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.md),
        ) {
            Text(stringResource(R.string.diagnostics_copy))
        }
        if (logged.isEmpty()) Paragraph(stringResource(R.string.diagnostics_empty))
        logged.asReversed().forEach { entry ->
            SettingRow(
                title = stringResource(entry.event.label()),
                detail = listOf(
                    formatTime(entry.atEpochMillis),
                    entry.detail,
                ).filter(String::isNotBlank).joinToString(" · "),
            )
        }
    }
}

private fun diagnosticsReport(events: List<LoggedEvent>): String = buildString {
    appendLine("Sabr ${BuildConfig.VERSION_NAME} diagnostics")
    appendLine(
        "Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
    )
    events.forEach { appendLine("${formatTime(it.atEpochMillis)}  ${it.event.name}  ${it.detail}".trimEnd()) }
}

private fun formatTime(epochMillis: Long): String = DateTimeFormatter.ofPattern(TIME_PATTERN, Locale.getDefault())
    .format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

private fun ServiceEvent.label(): Int = when (this) {
    ServiceEvent.APP_STARTED -> R.string.event_app_started
    ServiceEvent.PROTECTION_STARTED -> R.string.event_protection_started
    ServiceEvent.PROTECTION_STOPPED -> R.string.event_protection_stopped
    ServiceEvent.UNEXPECTED_RESTART -> R.string.event_unexpected_restart
    ServiceEvent.TUNNEL_FAILED -> R.string.event_tunnel_failed
    ServiceEvent.TUNNEL_RECOVERED -> R.string.event_tunnel_recovered
    ServiceEvent.ESTABLISH_FAILED -> R.string.event_establish_failed
    ServiceEvent.CONSENT_MISSING -> R.string.event_consent_missing
    ServiceEvent.REVOKED_IN_SETTINGS -> R.string.event_revoked
    ServiceEvent.REARMED -> R.string.event_rearmed
    ServiceEvent.NETWORK_CHANGED -> R.string.event_network_changed
    ServiceEvent.QUERY_FAILED -> R.string.event_query_failed
    ServiceEvent.ROUTES_UNCONFIRMED -> R.string.event_routes_unconfirmed
    ServiceEvent.STATE_SAVE_FAILED -> R.string.event_state_save_failed
    ServiceEvent.CRASHED -> R.string.event_crashed
}

private const val REPORT_LABEL = "Sabr diagnostics"
private const val TIME_PATTERN = "d MMM HH:mm:ss"
