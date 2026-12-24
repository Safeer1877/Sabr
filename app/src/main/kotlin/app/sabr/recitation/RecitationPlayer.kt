package app.sabr.recitation

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import app.sabr.content.BookLibrary
import app.sabr.core.quran.Quran
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

/** What is being recited. */
data class Recitation(
    /** The ayah in the whole Qur'an, or 0 when nothing is open. */
    val ayah: Int = 0,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    /** The last try to fetch an ayah failed, most likely because there is no internet. */
    val hasFailed: Boolean = false,
    /** Says every ayah this many times, to learn it by heart. */
    val times: Int = 1,
) {
    val isOpen: Boolean get() = ayah > 0
}

/** Recites ayah after ayah to the end of the sura. All of it happens on the main thread. */
class RecitationPlayer(
    private val context: Context,
    private val books: BookLibrary,
    private val store: RecitationStore,
    scope: CoroutineScope,
    private val reciter: () -> Reciter,
) {
    private val scope = CoroutineScope(scope.coroutineContext + Dispatchers.Main)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val mutableState = MutableStateFlow(Recitation())
    val state: StateFlow<Recitation> = mutableState.asStateFlow()
    private var player: MediaPlayer? = null
    private var fetching: Job? = null
    private var ahead: Job? = null
    private var said = 0

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    /** A call or another player makes the recitation wait. It is never made quieter under other sound. */
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener { if (it < 0) pause() }
        .build()

    fun play(ayah: Int) {
        said = 0
        begin(ayah)
    }

    fun toggle() {
        val now = state.value
        val player = player
        when {
            !now.isOpen -> Unit
            now.isPlaying || now.isLoading -> pause()
            player == null || now.hasFailed -> begin(now.ayah)
            else -> start(player)
        }
    }

    fun pause() {
        fetching?.cancel()
        player?.takeIf { it.isPlaying }?.pause()
        mutableState.value = state.value.copy(isPlaying = false, isLoading = false)
    }

    /** Goes [steps] ayahs on or back, but stays inside the Qur'an. */
    fun skip(steps: Int) {
        val now = state.value
        if (now.isOpen) play((now.ayah + steps).coerceIn(1, Quran.AYAHS))
    }

    fun repeat(times: Int) {
        mutableState.value = state.value.copy(times = times)
    }

    fun close() {
        pause()
        release()
        ahead?.cancel()
        audio.abandonAudioFocusRequest(focus)
        mutableState.value = Recitation(times = state.value.times)
    }

    private fun begin(ayah: Int) {
        fetching?.cancel()
        release()
        mutableState.value = state.value.copy(ayah = ayah, isPlaying = false, isLoading = true, hasFailed = false)
        RecitationService.start(context)
        fetching = scope.launch {
            val quran = books.quran()
            val voice = reciter()
            try {
                val file = store.file(voice, quran, ayah)
                val next = MediaPlayer()
                player = next
                next.setAudioAttributes(attributes)
                next.setDataSource(file.path)
                next.setOnCompletionListener { onSaid(quran, ayah) }
                next.setOnErrorListener { _, _, _ ->
                    file.delete()
                    fail()
                    true
                }
                next.setOnPreparedListener(::start)
                next.prepareAsync()
                fetchNext(quran, voice, ayah)
            } catch (_: IOException) {
                fail()
            }
        }
    }

    private fun start(ready: MediaPlayer) {
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return pause()
        ready.start()
        mutableState.value = state.value.copy(isPlaying = true, isLoading = false, hasFailed = false)
        RecitationService.start(context)
    }

    private fun onSaid(quran: Quran, ayah: Int) {
        said++
        when {
            said < state.value.times -> player?.let(::start)
            ayah < quran.sura(ayah).last -> play(ayah + 1)
            else -> close()
        }
    }

    /** The next ayah is fetched while this one is heard, so there is no silence between them. */
    private fun fetchNext(quran: Quran, voice: Reciter, ayah: Int) {
        ahead?.cancel()
        if (ayah >= quran.sura(ayah).last) return
        ahead = scope.launch { runCatching { store.file(voice, quran, ayah + 1) } }
    }

    private fun fail() {
        release()
        mutableState.value = state.value.copy(isPlaying = false, isLoading = false, hasFailed = true)
    }

    private fun release() {
        player?.release()
        player = null
    }
}
