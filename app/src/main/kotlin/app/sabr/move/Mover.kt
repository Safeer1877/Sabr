package app.sabr.move

import android.content.Context
import android.net.Uri
import app.sabr.AppContainer
import app.sabr.core.move.Luggage
import app.sabr.core.move.MoveFile
import app.sabr.core.move.Opened
import app.sabr.core.move.Steadfast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

/** How saving or opening the file went. */
enum class MoveResult { WRITTEN, JOINED, WRONG_PASSWORD, UNKNOWN, FAILED }

/**
 * Carries everything that is the user's own to another phone, in a file only their password opens. It goes
 * where the user puts it. Sabr itself never sends it anywhere (invariant P1).
 */
class Mover(private val context: Context, private val container: AppContainer, private val wallClock: () -> Long) {

    suspend fun write(to: Uri, password: String): MoveResult = withContext(Dispatchers.Default) {
        runCatching {
            val file = MoveFile.seal(pack().encode(), password)
            withContext(Dispatchers.IO) {
                // "wt" also shortens a file that was longer before.
                checkNotNull(context.contentResolver.openOutputStream(to, "wt")).use { it.write(file) }
            }
            MoveResult.WRITTEN
        }.getOrDefault(MoveResult.FAILED)
    }

    suspend fun open(from: Uri, password: String): MoveResult = withContext(Dispatchers.Default) {
        val file = runCatching {
            withContext(Dispatchers.IO) {
                checkNotNull(context.contentResolver.openInputStream(from)).use { it.readAtMost(MoveFile.MOST_BYTES) }
            }
        }.getOrNull() ?: return@withContext MoveResult.UNKNOWN
        when (val opened = MoveFile.open(file, password)) {
            Opened.WrongPassword -> MoveResult.WRONG_PASSWORD
            Opened.Unknown -> MoveResult.UNKNOWN
            is Opened.Content -> {
                Luggage.decode(opened.text)?.let {
                    unpack(it)
                    MoveResult.JOINED
                } ?: MoveResult.UNKNOWN
            }
        }
    }

    private fun pack(): Luggage {
        val settings = container.protection.currentProtection().settings
        return Luggage(
            practice = container.practice.value.value,
            journey = container.journeys.value.value,
            taste = container.taste.value.value,
            steadfast = Steadfast(
                settings.protectedSinceEpochMillis.takeIf { settings.isOn },
                container.stars.total(settings),
                wallClock(),
            ),
            prayer = container.prayers.settings.value,
            waitMinutes = settings.cooldownMinutes,
            guard = settings.guard,
        )
    }

    private fun unpack(luggage: Luggage) {
        container.practice.update { it.joined(luggage.practice) }
        container.journeys.update { it.joined(luggage.journey) }
        container.taste.update { it.joined(luggage.taste) }
        if (container.prayers.settings.value == null) luggage.prayer?.let(container.prayers::save)
        val now = wallClock()
        val mine = container.protection.currentProtection().settings
        val stars = luggage.stars(container.stars.total(mine), now)
        container.protection.request(luggage.strengthen(mine, now))
        // After the change of settings, which counts the days of this phone up to now.
        stars?.let(container.stars::adopt)
    }

    /** Null for a file that is larger than any Sabr writes. */
    private fun InputStream.readAtMost(bytes: Int): ByteArray? {
        val content = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER)
        while (true) {
            val read = read(buffer)
            if (read < 0) return content.toByteArray()
            content.write(buffer, 0, read)
            if (content.size() > bytes) return null
        }
    }

    private companion object {
        const val BUFFER = 64 * 1024
    }
}
