package app.sabr.recitation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.sabr.R
import app.sabr.appContainer
import app.sabr.core.quran.Quran
import app.sabr.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/** Keeps the recitation going while the screen is off, and lets headphones and the lock screen control it. */
class RecitationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val player get() = appContainer.recitation
    private lateinit var session: MediaSession
    private var isShown = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                applicationContext.getString(R.string.listen_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        session = MediaSession(this, "sabr-recitation").apply {
            setCallback(Controls())
            isActive = true
        }
        player.state.onEach(::show).launchIn(scope)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android gives a service that was started only a few seconds to show itself, whatever the state is.
        show(player.state.value, isStarting = true)
        when (intent?.action) {
            ACTION_TOGGLE -> player.toggle()
            ACTION_NEXT -> player.skip(1)
            ACTION_BACK -> player.skip(-1)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        session.release()
        super.onDestroy()
    }

    private suspend fun show(now: Recitation) {
        if (now.isOpen) session.setMetadata(metadata(now, appContainer.books.quran()))
        show(now, isStarting = false)
    }

    private fun show(now: Recitation, isStarting: Boolean) {
        if (!now.isOpen && !isStarting) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
            stopSelf()
            return
        }
        session.setPlaybackState(playbackState(now))
        val notification = notification(now)
        if (now.isPlaying || now.isLoading || isStarting) {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
            ServiceCompat.startForeground(this, NOTIFICATION, notification, type)
            isShown = true
        } else if (isShown) {
            // While it waits the notification stays, and can be swiped away.
            stopForeground(STOP_FOREGROUND_DETACH)
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification)
        }
    }

    private fun metadata(now: Recitation, quran: Quran): MediaMetadata = MediaMetadata.Builder()
        .putString(MediaMetadata.METADATA_KEY_TITLE, "${quran.sura(now.ayah).latin} ${quran.reference(now.ayah)}")
        .putString(MediaMetadata.METADATA_KEY_ARTIST, appContainer.reader.look.value.reciter.latin)
        .build()

    private fun playbackState(now: Recitation): PlaybackState {
        val state = when {
            now.isPlaying -> PlaybackState.STATE_PLAYING
            now.isLoading -> PlaybackState.STATE_BUFFERING
            else -> PlaybackState.STATE_PAUSED
        }
        return PlaybackState.Builder()
            .setState(state, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
            .setActions(
                PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                    PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP,
            )
            .build()
    }

    private fun notification(now: Recitation): Notification {
        val metadata = session.controller.metadata
        val isGoing = now.isPlaying || now.isLoading
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_focus)
            .setContentTitle(
                metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: applicationContext.getString(R.string.tab_quran),
            )
            .setContentText(metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST))
            .setContentIntent(open)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(isGoing)
            .addAction(action(android.R.drawable.ic_media_previous, R.string.listen_back, ACTION_BACK))
            .addAction(
                if (isGoing) {
                    action(android.R.drawable.ic_media_pause, R.string.listen_pause, ACTION_TOGGLE)
                } else {
                    action(android.R.drawable.ic_media_play, R.string.listen_play, ACTION_TOGGLE)
                },
            )
            .addAction(action(android.R.drawable.ic_media_next, R.string.listen_next, ACTION_NEXT))
            .setStyle(
                Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2),
            )
            .build()
    }

    private fun action(icon: Int, label: Int, action: String): Notification.Action = Notification.Action.Builder(
        android.graphics.drawable.Icon.createWithResource(this, icon),
        applicationContext.getString(label),
        PendingIntent.getForegroundService(
            this,
            action.hashCode(),
            Intent(this, RecitationService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE,
        ),
    ).build()

    private inner class Controls : MediaSession.Callback() {
        override fun onPlay() {
            if (!player.state.value.isPlaying) player.toggle()
        }

        override fun onPause() = player.pause()

        override fun onSkipToNext() = player.skip(1)

        override fun onSkipToPrevious() = player.skip(-1)

        override fun onStop() = player.close()
    }

    companion object {
        private const val CHANNEL = "recitation"
        private const val NOTIFICATION = 41
        private const val ACTION_TOGGLE = "app.sabr.TOGGLE"
        private const val ACTION_NEXT = "app.sabr.NEXT"
        private const val ACTION_BACK = "app.sabr.BACK"

        fun start(context: Context) {
            // Without this service it still plays, only not for long after the app was left.
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, RecitationService::class.java),
                )
            }
        }
    }
}
