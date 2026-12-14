package com.muteify.app.core.playback

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState as SessionState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.muteify.app.MainActivity
import com.muteify.app.MuteifyApplication
import com.muteify.app.R
import com.muteify.app.core.AppInfo
import com.muteify.app.core.common.AppLocale
import com.muteify.app.core.common.AppNotifications
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps music playing with the screen off or the app in the background: a media-playback
 * foreground service with a media notification and a [MediaSession] for the lock screen,
 * headset buttons and Bluetooth controls. It only mirrors [PlayerController]; the player
 * itself stays in the activity. Runs while there is a queue, and stops with it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackService : Service() {

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLocale.wrap(newBase))

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var controller: PlayerController
    private lateinit var library: FavoriteStore
    private lateinit var session: MediaSession
    private lateinit var wakeLock: PowerManager.WakeLock
    private var foreground = false

    private var shownKey: Any? = null
    private var sessionKey: Any? = null
    private var notifiedMeta: Any? = null
    private var lastPosition = 0L
    private var lastPositionAt = 0L
    private var artworkUrl: String? = null
    private var artwork: Bitmap? = null
    private var artworkJob: Job? = null
    private var isFavorite = false

    /** Unplugged headphones or a disconnected Bluetooth headset pause instead of playing out loud. */
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) controller.pause()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val container = (application as MuteifyApplication).container
        controller = container.player
        library = container.library
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "${AppInfo.NAME}:playback")
            .apply { setReferenceCounted(false) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(AppNotifications.PLAYBACK_CHANNEL, getString(R.string.playback_channel), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            },
        )
        session = MediaSession(this, AppInfo.NAME).apply {
            setCallback(SessionCallback())
            setSessionActivity(openAppIntent())
            isActive = true
        }
        ContextCompat.registerReceiver(
            this,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch { controller.state.collect(::render) }
        scope.launch {
            controller.state.map { it.current?.trackId }.distinctUntilChanged()
                .flatMapLatest { id -> if (id == null) flowOf(false) else library.observeIsFavorite(id) }
                .collect {
                    isFavorite = it
                    render(controller.state.value)
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android requires startForeground soon after startForegroundService, even if the
        // queue was cleared in the meantime; render() stops the service again in that case.
        render(controller.state.value, force = true)
        when (intent?.action) {
            ACTION_TOGGLE -> controller.toggle()
            ACTION_NEXT -> controller.next()
            ACTION_PREVIOUS -> controller.previous()
            ACTION_FAVORITE -> toggleFavorite()
            ACTION_STOP -> controller.stop()
        }
        return START_NOT_STICKY
    }

    /** Swiping the app away from recents ends the session, as the player view goes with it. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        controller.stop()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        unregisterReceiver(noisyReceiver)
        session.release()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun render(state: PlaybackState, force: Boolean = false) {
        val item = state.current
        if (item == null) {
            if (foreground || force) {
                // A started foreground service must call startForeground before stopping.
                if (!foreground) enterForeground(placeholderNotification())
                stopForeground(STOP_FOREGROUND_REMOVE)
            }
            foreground = false
            if (wakeLock.isHeld) wakeLock.release()
            stopSelf()
            return
        }

        val active = state.isPlaying || state.status == PlayerStatus.RESOLVING
        // Keep the CPU awake between songs too, while the next one is looked up and loaded.
        if (active && !wakeLock.isHeld) wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS)
        if (!active && wakeLock.isHeld) wakeLock.release()

        if (item.artworkUrl != artworkUrl) loadArtwork(item.artworkUrl)

        val duration = state.durationMs.takeIf { it > 0 } ?: item.durationMs ?: 0L
        val metaKey = listOf(item.trackId, duration / 1000, artwork)
        if (metaKey != sessionKey) {
            sessionKey = metaKey
            session.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, item.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, item.artist)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, duration)
                    .apply { artwork?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }
                    .build(),
            )
        }

        // The system moves the position on by itself; only status changes and seeks need an update.
        val now = SystemClock.elapsedRealtime()
        val expected = if (state.status == PlayerStatus.PLAYING) lastPosition + (now - lastPositionAt) else lastPosition
        val stateKey = listOf(item.trackId, state.status, state.hasNext, state.shuffleMode, isFavorite)
        if (force || stateKey != shownKey || abs(state.positionMs - expected) > POSITION_DRIFT_MS) {
            lastPosition = state.positionMs
            lastPositionAt = now
            session.setPlaybackState(
                SessionState.Builder()
                    .setActions(SESSION_ACTIONS)
                    // Android 13+ shows these next to previous/play/next in its media controls.
                    .addCustomAction(
                        SessionState.CustomAction.Builder(
                            CUSTOM_SHUFFLE,
                            getString(
                                when (state.shuffleMode) {
                                    ShuffleMode.OFF -> R.string.shuffle_on
                                    ShuffleMode.ON -> R.string.shuffle_smart_on
                                    ShuffleMode.SMART -> R.string.shuffle_off
                                },
                            ),
                            when (state.shuffleMode) {
                                ShuffleMode.OFF -> R.drawable.ic_notif_shuffle
                                ShuffleMode.ON -> R.drawable.ic_notif_shuffle_on
                                ShuffleMode.SMART -> R.drawable.ic_notif_shuffle_smart
                            },
                        ).build(),
                    )
                    .addCustomAction(
                        SessionState.CustomAction.Builder(
                            CUSTOM_FAVORITE,
                            getString(if (isFavorite) R.string.favorite_remove else R.string.favorite),
                            if (isFavorite) R.drawable.ic_notif_favorite else R.drawable.ic_notif_favorite_border,
                        ).build(),
                    )
                    .setState(state.status.toSessionState(), state.positionMs, if (state.status == PlayerStatus.PLAYING) 1f else 0f, now)
                    .build(),
            )
        }

        if (force || stateKey != shownKey || metaKey != notifiedMeta) {
            shownKey = stateKey
            notifiedMeta = metaKey
            val notification = buildNotification(state, item)
            if (foreground) {
                updateNotification(notification)
            } else {
                enterForeground(notification)
            }
        }
    }


    /**
     * Replaces the notification of the running service. It is a MediaStyle notification of
     * an active media session, which Android 13+ shows without POST_NOTIFICATIONS.
     */
    @SuppressLint("NotificationPermission")
    private fun updateNotification(notification: Notification) =
        getSystemService(NotificationManager::class.java).notify(AppNotifications.PLAYBACK_ID, notification)

    private fun enterForeground(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(AppNotifications.PLAYBACK_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(AppNotifications.PLAYBACK_ID, notification)
            }
            foreground = true
        } catch (e: IllegalStateException) {
            // Android 12+ refuses to start a foreground service from the background.
            Log.w(TAG, "could not enter the foreground", e)
        }
    }

    private fun loadArtwork(url: String?) {
        artworkUrl = url
        artwork = null
        artworkJob?.cancel()
        if (url == null) return
        artworkJob = scope.launch {
            val request = ImageRequest.Builder(this@PlaybackService)
                .data(url)
                .size(ARTWORK_SIZE)
                .allowHardware(false)
                .build()
            val result = SingletonImageLoader.get(this@PlaybackService).execute(request)
            if (artworkUrl != url) return@launch
            artwork = (result as? SuccessResult)?.image?.toBitmap()
            render(controller.state.value)
        }
    }

    private fun buildNotification(state: PlaybackState, item: QueueItem): Notification {
        val playing = state.isPlaying
        val actions = listOf(
            action(android.R.drawable.ic_media_previous, getString(R.string.action_previous), ACTION_PREVIOUS),
            if (playing) action(android.R.drawable.ic_media_pause, getString(R.string.action_pause), ACTION_TOGGLE)
            else action(android.R.drawable.ic_media_play, getString(R.string.action_play), ACTION_TOGGLE),
            action(android.R.drawable.ic_media_next, getString(R.string.action_next), ACTION_NEXT),
            if (isFavorite) action(R.drawable.ic_notif_favorite, getString(R.string.favorite_remove), ACTION_FAVORITE)
            else action(R.drawable.ic_notif_favorite_border, getString(R.string.favorite), ACTION_FAVORITE),
        )
        return Notification.Builder(this, AppNotifications.PLAYBACK_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_muteify)
            .setContentTitle(item.title)
            .setContentText(item.artist)
            .setLargeIcon(artwork)
            .setContentIntent(openAppIntent())
            .setDeleteIntent(serviceIntent(ACTION_STOP))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(playing)
            .apply { actions.forEach(::addAction) }
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2),
            )
            .build()
    }

    private fun placeholderNotification(): Notification =
        Notification.Builder(this, AppNotifications.PLAYBACK_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_muteify)
            .setContentTitle(getString(R.string.app_name))
            .build()

    private fun action(icon: Int, title: String, action: String) =
        Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), title, serviceIntent(action)).build()

    private fun serviceIntent(action: String): PendingIntent =
        PendingIntent.getService(
            this,
            action.hashCode(),
            Intent(this, PlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun openAppIntent(): PendingIntent =
        PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private inner class SessionCallback : MediaSession.Callback() {
        override fun onPlay() = controller.resume()
        override fun onPause() = controller.pause()
        override fun onSkipToNext() = controller.next()
        override fun onSkipToPrevious() = controller.previous()
        override fun onSeekTo(pos: Long) = controller.seekTo(pos)
        override fun onStop() = controller.stop()
        override fun onCustomAction(action: String, extras: android.os.Bundle?) {
            when (action) {
                CUSTOM_SHUFFLE -> controller.cycleShuffle()
                CUSTOM_FAVORITE -> toggleFavorite()
            }
        }
    }

    private fun toggleFavorite() {
        val id = controller.state.value.current?.trackId?.takeIf { it > 0 } ?: return
        val favorite = !isFavorite
        scope.launch { library.setFavorite(id, favorite) }
    }

    companion object {
        private const val TAG = "MuteifyPlayback"
        private const val ARTWORK_SIZE = 512
        private const val POSITION_DRIFT_MS = 2_000L
        /** Upper bound in case a release is ever missed; renewed on every state change. */
        private const val WAKE_LOCK_TIMEOUT_MS = 6 * 60 * 60 * 1000L
        private const val ACTION_TOGGLE = "com.muteify.app.playback.TOGGLE"
        private const val ACTION_NEXT = "com.muteify.app.playback.NEXT"
        private const val ACTION_PREVIOUS = "com.muteify.app.playback.PREVIOUS"
        private const val ACTION_STOP = "com.muteify.app.playback.STOP"
        private const val ACTION_FAVORITE = "com.muteify.app.playback.FAVORITE"
        private const val CUSTOM_SHUFFLE = "shuffle"
        private const val CUSTOM_FAVORITE = "favorite"
        private const val SESSION_ACTIONS = SessionState.ACTION_PLAY or SessionState.ACTION_PAUSE or
            SessionState.ACTION_PLAY_PAUSE or SessionState.ACTION_SKIP_TO_NEXT or
            SessionState.ACTION_SKIP_TO_PREVIOUS or SessionState.ACTION_SEEK_TO or SessionState.ACTION_STOP

        /** Starts the service; call while the app is in the foreground, when a queue starts. */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, PlaybackService::class.java))
        }

        private fun PlayerStatus.toSessionState(): Int = when (this) {
            PlayerStatus.PLAYING -> SessionState.STATE_PLAYING
            PlayerStatus.BUFFERING, PlayerStatus.RESOLVING -> SessionState.STATE_BUFFERING
            PlayerStatus.PAUSED -> SessionState.STATE_PAUSED
            PlayerStatus.IDLE -> SessionState.STATE_STOPPED
        }
    }
}
