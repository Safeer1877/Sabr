package app.sabr.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.core.content.edit
import androidx.core.content.getSystemService
import app.sabr.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** What can be heard while hadiths are read. All of it was calculated: no instrument, no recording, no singer. */
enum class Bed(@param:StringRes val label: Int, @param:StringRes val detail: Int?, @param:RawRes val sound: Int?) {
    NONE(R.string.bed_none, null, null),
    RAIN(R.string.bed_rain, null, R.raw.bed_rain),
    SEA(R.string.bed_sea, null, R.raw.bed_sea),
    NIGHT(R.string.bed_night, null, R.raw.bed_night),
    HUM(R.string.bed_hum, R.string.bed_hum_detail, R.raw.bed_hum),
}

/**
 * Plays one of the [Bed]s without a seam: each round falls quiet at its end while the next already rises. It
 * makes way at once for a call or any other sound, and does not begin again by itself.
 */
class BedPlayer(private val context: Context, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("sabr_bed", Context.MODE_PRIVATE)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val mutableBed =
        MutableStateFlow(Bed.entries.firstOrNull { it.name == prefs.getString(KEY, null) } ?: Bed.NONE)

    /** What the user has chosen. It is heard between [start] and [stop]. */
    val bed: StateFlow<Bed> = mutableBed.asStateFlow()
    private var rounds: Job? = null
    private val players = mutableListOf<MediaPlayer>()

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { if (it < 0) stop() }
        .build()

    fun choose(bed: Bed) {
        mutableBed.value = bed
        prefs.edit { putString(KEY, bed.name) }
        stop()
        start()
    }

    fun start() {
        val sound = bed.value.sound ?: return
        if (rounds?.isActive == true) return
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        rounds = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val player = MediaPlayer.create(context, sound, attributes, AudioManager.AUDIO_SESSION_ID_GENERATE) ?: break
                players += player
                player.setVolume(LOUD, LOUD)
                player.setOnCompletionListener { done ->
                    players -= done
                    done.release()
                }
                player.start()
                delay((player.duration - RISE_MILLIS).coerceAtLeast(RISE_MILLIS))
            }
        }
    }

    fun stop() {
        rounds?.cancel()
        rounds = null
        players.forEach(MediaPlayer::release)
        players.clear()
        audio.abandonAudioFocusRequest(focus)
    }

    private companion object {
        const val KEY = "bed"

        /** Quiet, so that it stays under the words. */
        const val LOUD = 0.7f

        /** As long as each sound rises and falls, see scripts/sounds/beds.py. */
        const val RISE_MILLIS = 4_000L
    }
}
