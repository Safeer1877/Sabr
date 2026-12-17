package app.sabr.system

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ServiceEvent {
    APP_STARTED,
    PROTECTION_STARTED,
    PROTECTION_STOPPED,
    UNEXPECTED_RESTART,
    TUNNEL_FAILED,
    TUNNEL_RECOVERED,
    ESTABLISH_FAILED,
    CONSENT_MISSING,
    REVOKED_IN_SETTINGS,
    REARMED,
    NETWORK_CHANGED,
    QUERY_FAILED,
    CRASHED,
}

data class LoggedEvent(val atEpochMillis: Long, val event: ServiceEvent, val detail: String)

class EventLog(context: Context, private val wallClock: () -> Long) {

    private val preferences = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    private val mutableEvents = MutableStateFlow(read())
    val events: StateFlow<List<LoggedEvent>> = mutableEvents.asStateFlow()

    @Synchronized
    fun record(event: ServiceEvent, detail: String = "") {
        val entry = LoggedEvent(wallClock(), event, sanitize(detail))
        val updated = (mutableEvents.value + entry).takeLast(MAX_EVENTS)
        preferences.edit(
            commit = true,
        ) { putString(KEY_EVENTS, updated.joinToString(LINE_SEPARATOR, transform = ::encode)) }
        mutableEvents.value = updated
    }

    @Synchronized
    fun markServiceRunning(isRunning: Boolean) {
        preferences.edit(commit = true) { putBoolean(KEY_SERVICE_RUNNING, isRunning) }
    }

    fun wasServiceRunning(): Boolean = preferences.getBoolean(KEY_SERVICE_RUNNING, false)

    private fun read(): List<LoggedEvent> = preferences.getString(KEY_EVENTS, null)
        ?.split(LINE_SEPARATOR)
        ?.mapNotNull(::decode)
        .orEmpty()

    private fun encode(entry: LoggedEvent): String =
        listOf(entry.atEpochMillis.toString(), entry.event.name, entry.detail).joinToString(FIELD_SEPARATOR)

    private fun decode(line: String): LoggedEvent? {
        val fields = line.split(FIELD_SEPARATOR, limit = FIELD_COUNT)
        if (fields.size != FIELD_COUNT) return null
        val event = ServiceEvent.entries.firstOrNull { it.name == fields[1] } ?: return null
        return fields[0].toLongOrNull()?.let { LoggedEvent(it, event, fields[2]) }
    }

    private fun sanitize(detail: String): String =
        detail.replace(LINE_SEPARATOR, " ").replace(FIELD_SEPARATOR, " ").take(MAX_DETAIL_LENGTH)

    private companion object {
        const val FILE_NAME = "diagnostics"
        const val KEY_EVENTS = "events"
        const val KEY_SERVICE_RUNNING = "service_running"
        const val LINE_SEPARATOR = "\n"
        const val FIELD_SEPARATOR = "\t"
        const val FIELD_COUNT = 3
        const val MAX_EVENTS = 80
        const val MAX_DETAIL_LENGTH = 160
    }
}

fun Throwable?.summary(): String = this?.let { error ->
    val origin = error.stackTrace.firstOrNull { it.className.startsWith("app.sabr") } ?: error.stackTrace.firstOrNull()
    "${error.javaClass.simpleName}: ${error.message.orEmpty()} at ${origin?.className?.substringAfterLast(
        '.',
    )}.${origin?.methodName}"
}.orEmpty()
